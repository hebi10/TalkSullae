"use strict";

const {before,after,test}=require("node:test");
const assert=require("node:assert/strict");
const {initializeApp,deleteApp}=require("firebase-admin/app");
const {getFirestore}=require("firebase-admin/firestore");
const rooms=require("../src/roomService");
const game=require("../src/game/sessionService");
const records=require("../src/game/recordService");
const {productionRules}=require("../src/game/engine");

let app,db,count=1;
const base=1762935600000;
const auth=(uid,name=uid)=>({auth:{uid,token:{name}}});
const req=()=> "records-request-"+String(count++).padStart(12,"0");
const action=(roomId,sessionId,uid,rev,kind,data={},at=base)=>
 game.gameSessionAction(db,{...auth(uid),data:{
   roomId,sessionId,gameId:"identity",rulesVersion:1,
   expectedRevision:rev,requestId:req(),payload:{kind,...data}
 }},productionRules,()=>at);
async function makeRoom(){
 const owner="owner-"+count++;
 const users=[owner,...Array.from({length:3},()=> "player-"+count++)];
 const created=await rooms.createRoom(db,{...auth(owner),data:{
   name:"경기 기록 검증방",description:"",requiresApproval:false
 }});
 const roomId=created.roomId;
 const invite=await rooms.createInvitation(db,{...auth(owner),data:{roomId}});
 for(const player of users.slice(1))await rooms.requestJoin(db,{...auth(player),data:{code:invite.code}});
 return {roomId,owner,users};
}
async function finishGame(room,at){
 const {roomId,owner,users}=room;
 const created=await game.createGameSession(db,{...auth(owner),data:{
   roomId,gameId:"identity",mode:"realtime",requestId:req()
 }});
 let revision=created.revision;
 const sessionId=created.sessionId;
 for(const player of users.slice(1)){
   revision=(await action(roomId,sessionId,player,revision,"join",{},at)).revision;
 }
 for(const player of users){
   revision=(await action(roomId,sessionId,player,revision,"set_ready",{ready:true},at)).revision;
 }
 const started=await action(roomId,sessionId,owner,revision,"start",{},at);
 const ref=db.collection("rooms").doc(roomId).collection("gameSessions").doc(sessionId);
 const assignments={};
 for(const player of users){
   assignments[player]=(await ref.collection("privateAssignments").doc(player).get()).get("data").alias;
 }
 const vote=await action(roomId,sessionId,owner,started.revision,"advance",{},at+180001);
 revision=vote.revision;
 for(const uid of users){
   const choice=Object.fromEntries(
     users.filter(u=>u!==uid).map(u=>[assignments[u],u])
   );
   revision=(await action(roomId,sessionId,uid,revision,"submit",
     {choice},at+180100)).revision;
 }
 const reveal=(await ref.get()).data();
 assert.equal(reveal.phase,"reveal");
 assert.equal(reveal.revision,revision);
 const ended=await action(roomId,sessionId,owner,reveal.revision,"advance",{},at+190201);
 return {sessionId,ref,reveal,ended};
}
before(async()=>{
 assert.ok(process.env.FIRESTORE_EMULATOR_HOST,"Firestore Emulator required");
 app=initializeApp({projectId:"demo-talksullae"},"record-service-emulator");
 db=getFirestore(app);
});
after(async()=>{if(app)await deleteApp(app)});
test("real game persists idempotent monthly season points and individual achievements",async()=>{
 const room=await makeRoom(),id=room.owner;
 const first=await finishGame(room,base);
 assert.equal(first.ended.phase,"finished");
 const parent=db.collection("rooms").doc(room.roomId);
 const season=records.currentSeason(base+190201);
 const myStats=await parent.collection("playerStats").doc(id).get();
 assert.equal(myStats.get("totalGames"),1);
 assert.equal(myStats.get("totalWins"),1);
 assert.equal(myStats.get("currentStreak"),1);
 assert.equal(myStats.get("achievements.first_game"),true);
 const score=await parent.collection("seasons").doc(season).collection("scores").doc(id).get();
 assert.equal(score.get("seasonPoints"),records.normalizedPoints("identity",300,4,true));
 assert.equal(score.get("gamesPlayed"),1);
 assert.equal((await parent.collection("recordEvents").get()).size,1);
 assert.equal((await parent.collection("recordSettlements").get()).size,1);
 const replay=await game.gameSessionAction(db,{...auth(room.owner),data:{
   roomId:room.roomId,sessionId:first.sessionId,gameId:"identity",rulesVersion:1,
   expectedRevision:first.ended.revision,requestId:"records-final-replay-key-111111111",
   payload:{kind:"advance"}
 }},productionRules,()=>base+190210).catch(e=>e);
 assert.equal(replay.code,"failed-precondition");
 assert.equal((await parent.collection("playerStats").doc(id).get()).get("totalGames"),1);
 assert.equal((await parent.collection("seasons").doc(season)
   .collection("scores").doc(id).get()).get("gamesPlayed"),1);
 const second=await finishGame(room,base+200000);
 assert.equal(second.ended.phase,"finished");
 const updated=await parent.collection("playerStats").doc(id).get();
 assert.equal(updated.get("totalGames"),2);
 assert.equal(updated.get("totalWins"),2);
 assert.equal(updated.get("currentStreak"),2);
 assert.equal(updated.get("bestStreak"),2);
 const points=(await parent.collection("seasons").doc(season).collection("scores").doc(id).get());
 assert.equal(points.get("gamesPlayed"),2);
 assert.equal(points.get("seasonPoints"),2*records.normalizedPoints("identity",300,4,true));
 assert.equal((await parent.collection("recordEvents").get()).size,2);
 assert.equal((await parent.collection("recordSettlements").get()).size,2);
});


test("finished friend records expose only same-room aggregate and bounded comparison",async()=>{
 const {getRoomFriendRecords}=require("../src/game/friendRecordService");
 const room=await makeRoom(),id=room.owner,targetUid=room.users[1];
 const game=await finishGame(room,base);
 const input={roomId:room.roomId,targetUid};
 const response=await getRoomFriendRecords(db,{...auth(id),data:input});
 assert.equal(response.friend.totalGames,1);
 assert.equal(response.reviewedGames,1);
 assert.equal(response.capped,false);
 assert.equal(response.comparison.sharedGames,1);
 assert.equal(response.comparison.ties,1);
 assert.equal(response.comparison.myIdentityAttempts,1);
 assert.equal(response.comparison.myIdentityHits,1);
 assert.equal(response.comparison.friendIdentityHits,0);
 assert.equal(response.comparison.friendIdentityAttempts,0);
 assert.equal(response.identitySuppressed,true);
 const summary=await getRoomFriendRecords(db,{...auth(id),data:{...input,includeComparison:false}});
 assert.equal(summary.comparisonLoaded,false);
 assert.equal(summary.reviewedGames,0);
 assert.deepEqual(summary.friend,response.friend);
 const serialized=JSON.stringify(response);
 assert.ok(!serialized.includes(game.sessionId));
 assert.ok(!serialized.includes(targetUid));
 for(const key of ["matches","alias","rawScore","scoresByUid","actorUid"])assert.ok(!serialized.includes(key));
 await assert.rejects(getRoomFriendRecords(db,{...auth("outsider"),data:input}),e=>e.code==="permission-denied");
 await assert.rejects(getRoomFriendRecords(db,{...auth(id),data:{...input,targetUid:"outsider"}}),e=>e.code==="permission-denied");
 const ref=db.collection("rooms").doc(room.roomId);
 await ref.collection("members").doc(targetUid).update({status:"removed"});
 await assert.rejects(getRoomFriendRecords(db,{...auth(id),data:input}),e=>e.code==="permission-denied");
 await ref.collection("members").doc(targetUid).update({status:"active"});
 await db.collection("accountDeletionJobs").doc(targetUid).set({status:"queued"});
 await assert.rejects(getRoomFriendRecords(db,{...auth(id),data:input}),e=>e.code==="permission-denied");
 await db.collection("accountDeletionJobs").doc(targetUid).delete();
 await ref.update({status:"archived"});
 await assert.rejects(getRoomFriendRecords(db,{...auth(id),data:input}),e=>e.code==="permission-denied");
});

test("monthly closure freezes tied winning score without copying personal identities",async()=>{
 const {closeAt,closeRoomSeason,getRoomSeasonClosure,removeSeasonScore,closeDueSeasons,seasonQueueRef}
   =require("../src/game/seasonClosure");
 const room=await makeRoom(),parent=db.collection("rooms").doc(room.roomId);
 const first=await finishGame(room,base);
 const seasonId=records.currentSeason(base+190201),ref=parent.collection("seasons").doc(seasonId);
 const due=closeAt(seasonId);
 const input={...auth(room.owner),data:{roomId:room.roomId,seasonId}};
 assert.equal((await seasonQueueRef(db,room.roomId,seasonId).get()).exists,true);
 assert.equal((await getRoomSeasonClosure(db,input,()=>due-1)).status,"closing");
 await assert.rejects(getRoomSeasonClosure(db,{...auth("not-a-member"),data:input.data},()=>due),e=>e.code==="permission-denied");
 const summary=await getRoomSeasonClosure(db,input,()=>due);
 assert.equal(summary.status,"closed");
 assert.equal(summary.winnerCount,4);
 assert.equal(summary.winningScore,records.normalizedPoints("identity",300,4,true));
 assert.equal(summary.gameCount,1);
 assert.equal(JSON.stringify(summary).includes(room.owner),false);
 assert.equal((await seasonQueueRef(db,room.roomId,seasonId).get()).exists,false);
 for(const uid of room.users){
   assert.equal(await removeSeasonScore(db,ref,uid,due+1000),true);
 }
 assert.deepEqual(await closeRoomSeason(db,room.roomId,seasonId,due+2000),summary);
 assert.equal((await ref.collection("scores").get()).empty,true);
 // A new settlement in the next month belongs to the new season and cannot change the old closure.
 const next=await finishGame(room,due+1000);
 assert.equal(next.ended.phase,"finished");
 const nextId=records.currentSeason(due+1000);
 assert.notEqual(nextId,seasonId);
 assert.equal((await parent.collection("seasons").doc(nextId).get()).get("gameCount"),1);
 assert.deepEqual((await ref.get()).get("finalResult"),summary);
 // Hourly queue also closes a season without an app visit.
 for(let i=0;i<10;i++){
   await closeDueSeasons(db,()=>closeAt(nextId));
   if((await parent.collection("seasons").doc(nextId).get()).get("finalResult.status")==="closed")break;
 }
 assert.equal((await parent.collection("seasons").doc(nextId).get()).get("finalResult.status"),"closed");
 assert.equal((await first.ref.get()).get("phase"),"finished");
});
test("legacy season closes before a winning score is removed and never promotes the runner-up",async()=>{
 const {removeSeasonScore,closeAt,closeRoomSeason}=require("../src/game/seasonClosure");
 const room=await makeRoom(),seasonId="2026-01";
 const ref=db.collection("rooms").doc(room.roomId).collection("seasons").doc(seasonId);
 await ref.set({seasonId,gameCount:2});
 await ref.collection("scores").doc(room.owner).set({seasonPoints:200});
 await ref.collection("scores").doc(room.users[1]).set({seasonPoints:100});
 assert.equal(await removeSeasonScore(db,ref,room.owner,closeAt(seasonId)-1),false);
 assert.equal((await ref.collection("scores").doc(room.owner).get()).exists,true);
 assert.equal(await removeSeasonScore(db,ref,room.owner,closeAt(seasonId)),true);
 const summary=await closeRoomSeason(db,room.roomId,seasonId,closeAt(seasonId)+1);
 assert.equal(summary.winningScore,200);
 assert.equal(summary.winnerCount,1);
 assert.equal((await ref.collection("scores").doc(room.users[1]).get()).get("seasonPoints"),100);
});
