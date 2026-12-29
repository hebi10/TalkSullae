"use strict";

const {before,after,test}=require("node:test");
const assert=require("node:assert/strict");
const {initializeApp,deleteApp}=require("firebase-admin/app");
const {getFirestore}=require("firebase-admin/firestore");
const rooms=require("../src/roomService");
const games=require("../src/game/sessionService");
const records=require("../src/game/recordService");
const {productionRules}=require("../src/game/engine");

let app,db,sequence=0;
const BASE_TIME=1762935600000;
const DAY=86400001;
const auth=uid=>({auth:{uid,token:{name:uid}}});
const requestId=()=>"game06-qa-request-"+String(++sequence).padStart(12,"0");

async function makeRoom(size=4){
  const participants=["qa06-owner","qa06-player2","qa06-player3","qa06-player4"];
  while(participants.length<size)participants.push("qa06-player"+(participants.length+1));
  const owner=participants[0];
  const created=await rooms.createRoom(db,{...auth(owner),data:{
    name:"GAME-06 통합 검증방",description:"",requiresApproval:false
  }});
  const roomId=created.roomId;
  const invitation=await rooms.createInvitation(db,{...auth(owner),data:{roomId}});
  for(const uid of participants.slice(1)){
    await rooms.requestJoin(db,{...auth(uid),data:{code:invitation.code}});
  }
  return {roomId,owner,participants,ref:db.collection("rooms").doc(roomId)};
}

function action(roomId,sessionId,gameId,uid,expectedRevision,kind,extra={},at=BASE_TIME){
  return games.gameSessionAction(db,{...auth(uid),data:{
    roomId,sessionId,gameId,rulesVersion:1,expectedRevision,
    requestId:requestId(),payload:{kind,...extra}
  }},productionRules,()=>at);
}

async function create(room,gameId,mode="realtime"){
  return games.createGameSession(db,{...auth(room.owner),data:{
    roomId:room.roomId,gameId,mode,requestId:requestId()
  }});
}

before(async()=>{
  assert.ok(process.env.FIRESTORE_EMULATOR_HOST,"Firestore Emulator required");
  app=initializeApp({projectId:"demo-talksullae"},"game-06-integration-emulator");
  db=getFirestore(app);
});
after(async()=>{if(app)await deleteApp(app)});

test("four different games finish in one persistent room without leaking state or duplicating season records",async()=>{
  const room=await makeRoom();
  const gameIds=["identity","liar","forbidden","balance"];
  const sessionIds=new Set();
  let at=BASE_TIME;

  for(const gameId of gameIds){
    const created=await create(room,gameId,gameId==="balance"?"async":"realtime");
    const sessionId=created.sessionId;
    const ref=room.ref.collection("gameSessions").doc(sessionId);
    assert.equal(created.phase,"waiting");
    assert.equal(created.revision,0);
    assert.ok(!sessionIds.has(sessionId));
    sessionIds.add(sessionId);

    const active=await games.findActiveGameSession(db,{
      ...auth(room.owner),data:{roomId:room.roomId}
    });
    assert.equal(active.sessionId,sessionId);
    assert.equal(active.gameId,gameId);
    assert.equal(active.joined,true);
    await assert.rejects(games.findActiveGameSession(db,{
      ...auth("qa06-outsider"),data:{roomId:room.roomId}
    }),e=>e.code==="permission-denied");
    await assert.rejects(create(room,"balance"),e=>e.code==="failed-precondition");
    await assert.rejects(action(room.roomId,sessionId,
      gameId==="identity"?"liar":"identity",room.owner,0,"set_ready",
      {ready:true},at),e=>e.code==="failed-precondition");

    let revision=created.revision;
    for(const uid of room.participants.slice(1)){
      revision=(await action(room.roomId,sessionId,gameId,uid,revision,"join",{},at)).revision;
    }
    for(const uid of room.participants){
      revision=(await action(room.roomId,sessionId,gameId,uid,revision,
        "set_ready",{ready:true},at)).revision;
    }
    const started=await action(room.roomId,sessionId,gameId,room.owner,
      revision,"start",{},at);
    assert.equal(started.phase,"playing");
    const session=await ref.get();
    assert.equal(session.get("gameId"),gameId);
    const history=await room.ref.collection("gameContentHistory").doc(gameId).get();
    assert.equal(history.get("keys").length,gameId==="forbidden"?4:1);
    for(const key of history.get("keys")){
      assert.match(key,/^[a-f0-9]{64}$/);
      assert.ok(!JSON.stringify(session.data()).includes(key));
    }
    assert.equal(Object.keys(session.get("participants")).length,4);
    assert.equal(session.get("publicState.publishedResult"),undefined);

    const view=await games.getMyGameSession(db,{
      ...auth(room.owner),data:{roomId:room.roomId,sessionId}
    });
    assert.equal(view.public.gameId,gameId);
    assert.equal(view.public.phase,"playing");
    assert.equal(view.public.privateAssignments,undefined);
    assert.equal(view.public.privateSubmissions,undefined);
    assert.equal(view.public.settlementId,undefined);
    if(gameId==="identity"){
      assert.equal(typeof view.personal.alias,"string");
    }else if(gameId==="liar"){
      const assignments=await ref.collection("privateAssignments").get();
      const topics=assignments.docs.map(doc=>doc.get("data.topic")).filter(Boolean);
      assert.equal(assignments.size,4);
      assert.equal(new Set(topics).size,1);
      assert.ok(!JSON.stringify(view.public).includes(topics[0]));
    }else if(gameId==="forbidden"){
      const own=(await ref.collection("privateAssignments").doc(room.owner).get())
        .get("data.forbiddenWord");
      assert.ok(Array.isArray(view.personal.otherWords));
      assert.equal(view.personal.otherWords.length,3);
      assert.ok(view.personal.otherWords.every(item=>item.word!==own));
    }
    await assert.rejects(games.getMyGameSession(db,{
      ...auth("qa06-outsider"),data:{roomId:room.roomId,sessionId}
    }),e=>e.code==="permission-denied");

    let state=started;
    for(let step=0;step<6 && state.phase!=="finished";step++){
      at+=DAY;
      state=await action(room.roomId,sessionId,gameId,room.owner,
        state.revision,"advance",{},at);
      if(state.phase==="reveal"){
        const me=await games.getMyGameSession(db,{...auth(room.owner),data:{roomId:room.roomId,sessionId}});
        assert.equal(typeof me.personal.result.rawScore,"number");
        assert.ok(Number.isSafeInteger(me.personal.result.seasonPoints));
        assert.equal(Object.hasOwn(me.public,"result"),false);
        const published=await ref.get();
        assert.ok(published.get("publicState.publishedResult"));
        await assert.rejects(action(room.roomId,sessionId,gameId,room.owner,
          state.revision,"cancel",{},at+1),err=>err.code==="failed-precondition");
        assert.equal((await ref.collection("results").get()).size,1);
        assert.equal((await room.ref.collection("recordEvents").doc(sessionId).get()).exists,true);
        for(const uid of room.participants){
          const stats=room.ref.collection("playerStats").doc(uid);
          assert.equal((await stats.collection("games").doc(sessionId).get()).exists,true);
        }
      }
    }
    assert.equal(state.phase,"finished",gameId+" must reach finished");
    const result=await ref.collection("results").doc("final").get();
    assert.equal(result.exists,true);
    assert.equal(result.get("gameId"),gameId);
    assert.equal((await room.ref.collection("recordSettlements").doc(sessionId).get()).exists,true);
    await assert.rejects(action(room.roomId,sessionId,gameId,room.owner,
      state.revision,"advance",{},at+1),e=>e.code==="failed-precondition");
    const inactive=await games.findActiveGameSession(db,{
      ...auth(room.owner),data:{roomId:room.roomId}
    });
    assert.equal(inactive.sessionId,null);
    at+=1000;
  }

  assert.equal((await room.ref.collection("recordSettlements").get()).size,4);
  assert.equal((await room.ref.collection("recordEvents").get()).size,4);
  assert.equal((await room.ref.collection("stats").doc("summary").get()).get("totalGames"),4);
  const season=records.currentSeason(at);
  const seasonScores=await room.ref.collection("seasons").doc(season).collection("scores").get();
  assert.equal(seasonScores.size,4);
  for(const uid of room.participants){
    const member=await room.ref.collection("members").doc(uid).get();
    assert.equal(member.get("status"),"active");
    const stats=await room.ref.collection("playerStats").doc(uid).get();
    assert.equal(stats.get("totalGames"),4);
    assert.equal(stats.get("achievements.first_game"),true);
    for(const gameId of gameIds){
      assert.equal(stats.get("games."+gameId+".plays"),1);
    }
    assert.equal((await room.ref.collection("playerStats").doc(uid).collection("games").get()).size,4);
    const seasonScore=await room.ref.collection("seasons").doc(season)
      .collection("scores").doc(uid).get();
    assert.equal(seasonScore.get("gamesPlayed"),4);
  }
  assert.equal((await room.ref.get()).get("memberCount"),4);
  assert.equal((await room.ref.get()).get("activeGameSessionId"),null);
});

test("a cancelled round frees the room without producing a settlement",async()=>{
  const room=await makeRoom();
  const original=await create(room,"identity");
  const cancelled=await action(room.roomId,original.sessionId,"identity",
    room.owner,original.revision,"cancel");
  assert.equal(cancelled.phase,"cancelled");
  assert.equal((await room.ref.collection("recordSettlements").get()).size,0);
  assert.equal((await room.ref.collection("recordEvents").get()).size,0);
  await assert.rejects(action(room.roomId,original.sessionId,"identity",
    room.owner,cancelled.revision,"join"),e=>e.code==="failed-precondition");
  const next=await create(room,"forbidden");
  assert.notEqual(next.sessionId,original.sessionId);
  assert.equal((await games.findActiveGameSession(db,{
    ...auth(room.owner),data:{roomId:room.roomId}
  })).sessionId,next.sessionId);
  await action(room.roomId,next.sessionId,"forbidden",room.owner,
    next.revision,"cancel");
  assert.equal((await room.ref.get()).get("activeGameSessionId"),null);
  assert.equal((await room.ref.collection("recordSettlements").get()).size,0);
});

test("six players can join, ready and submit concurrently without allowing out-of-order input",async()=>{
  const room=await makeRoom(6);
  const {participants,owner,roomId}=room;
  const {sessionId}=await create(room,"identity");
  const ref=room.ref.collection("gameSessions").doc(sessionId);
  const act=(uid,rev,kind,payload={},at)=>action(roomId,sessionId,"identity",uid,rev,kind,payload,at);
  const joined=await Promise.all(participants.slice(1).map(uid=>act(uid,0,"join")));
  assert.equal(new Set(joined.map(r=>r.revision)).size,5);
  const ready=await Promise.all(participants.map(uid=>act(uid,5,"set_ready",{ready:true})));
  assert.equal(new Set(ready.map(r=>r.revision)).size,6);
  await assert.rejects(act(owner,5,"set_ready",{ready:false}),e=>e.code==="aborted");
  await assert.rejects(act(owner,10,"start"),e=>e.code==="aborted");
  const started=await act(owner,11,"start");
  const voting=await act(owner,started.revision,"advance",{},BASE_TIME+180001);
  const assignments=await ref.collection("privateAssignments").get();
  const submit=uid=>({auth:{uid},data:{
    roomId,sessionId,gameId:"identity",rulesVersion:1,expectedRevision:voting.revision,
    requestId:requestId(),payload:{kind:"submit",choice:Object.fromEntries(
      assignments.docs.filter(doc=>doc.id!==uid).map(doc=>[doc.get("data.alias"),doc.id]))}
  }});
  const requests=participants.map(submit);
  const send=req=>games.gameSessionAction(db,req,productionRules,()=>BASE_TIME+181000);
  await assert.rejects(send({...requests[0],data:{...requests[0].data,
    expectedRevision:started.revision}}),e=>e.code==="aborted");
  const results=await Promise.all(requests.map(send));
  assert.equal(new Set(results.map(r=>r.revision)).size,6);
  assert.equal(results.filter(r=>r.phase==="reveal").length,1);
  assert.equal((await ref.collection("privateSubmissions").get()).size,6);
  for(const req of requests)assert.equal((await send(req)).deduplicated,true);
  const final=await ref.collection("results").doc("final").get();
  assert.deepEqual(final.get("scoresByUid"),Object.fromEntries(participants.map(uid=>[uid,500])));
  for(const uid of participants){
    const view=await games.getMyGameSession(db,{...auth(uid),data:{roomId,sessionId}});
    const {rawScore,seasonPoints,verdicts}=view.personal.result;
    assert.equal(rawScore,500);
    assert.equal(seasonPoints,106);
    assert.equal(Object.hasOwn(verdicts,view.personal.alias),false);
    assert.deepEqual(Object.values(verdicts),Array(5).fill(true));
    assert.equal(JSON.stringify(view.public).includes("verdicts"),false);
  }
  assert.equal((await ref.get()).get("phase"),"reveal");
  await assert.rejects(send(submit(owner)),e=>e.code==="aborted");
  await Promise.all([1,2].map(()=>games.expireDueGameSessions(db,productionRules,()=>BASE_TIME+200000)));
  assert.equal((await ref.get()).get("phase"),"finished");
  assert.equal((await ref.collection("results").get()).size,1);
  for(const uid of participants){
    assert.equal((await room.ref.collection("playerStats").doc(uid).get()).get("totalGames"),1);
  }
});

test("leaving a four-player lobby frees the room for a smaller game",async()=>{
  const room=await makeRoom(),{roomId,owner,participants}=room;
  const {sessionId}=await create(room,"identity");
  const ref=room.ref.collection("gameSessions").doc(sessionId);
  const act=(id,rev,kind,payload)=>action(roomId,sessionId,"identity",id,rev,kind,payload);
  for(const [i,id] of participants.slice(1).entries())await act(id,i,"join");
  for(const [i,id] of participants.entries())await act(id,3+i,"set_ready",{ready:true});
  await rooms.leaveRoom(db,{...auth(participants[3]),data:{roomId}});
  const doc=await ref.get();
  assert.equal(doc.get("phase"),"cancelled");
  assert.equal(Object.keys(doc.get("participants")).length,3);
  assert.equal((await room.ref.get()).get("activeGameSessionId"),null);
  assert.equal((await create(room,"balance")).phase,"waiting");
});

test("a kick keeps a playable lobby, invalidates old intent and a day of inactivity releases it",async()=>{
  const room=await makeRoom(5),{roomId,owner,participants}=room;
  const {sessionId}=await create(room,"identity");
  const ref=room.ref.collection("gameSessions").doc(sessionId);
  const act=(id,rev,kind,payload)=>action(roomId,sessionId,"identity",id,rev,kind,payload);
  for(const [i,id] of participants.slice(1).entries())await act(id,i,"join");
  for(const [i,id] of participants.slice(0,4).entries())await act(id,4+i,"set_ready",{ready:true});
  await rooms.changeMember(db,{...auth(owner),data:{roomId,targetUid:participants[4],action:"remove"}});
  const doc=await ref.get();
  assert.equal(doc.get("phase"),"ready");
  assert.equal(Object.keys(doc.get("participants")).length,4);
  await assert.rejects(act(owner,8,"start"),err=>err.code==="aborted");
  const end=doc.get("phaseEndsAt").toMillis();
  await games.expireDueGameSessions(db,productionRules,()=>end-1);
  assert.equal((await ref.get()).get("phase"),"ready");
  await games.expireDueGameSessions(db,productionRules,()=>end+1);
  assert.equal((await ref.get()).get("phase"),"cancelled");
  assert.equal((await room.ref.get()).get("activeGameSessionId"),null);
  assert.equal((await ref.collection("results").get()).size,0);
});

test("only the host can change the count before play and every player must reconfirm",async()=>{
  const room=await makeRoom();
  const {roomId,owner,participants}=room;
  const {sessionId}=await create(room,"identity");
  const act=(uid,rev,kind,data)=>action(roomId,sessionId,"identity",uid,rev,kind,data);
  for(const [i,id] of participants.slice(1).entries())await act(id,i,"join");
  for(const [i,id] of participants.entries())await act(id,3+i,"set_ready",{ready:true});
  await assert.rejects(act(participants[1],7,"set_game_count",{gameCount:3}),e=>e.code==="permission-denied");
  const updated=await act(owner,7,"set_game_count",{gameCount:3});
  assert.equal(updated.phase,"waiting");
  const {public:view}=await games.getMyGameSession(db,{...auth(owner),data:{roomId,sessionId}});
  assert.equal(view.gameNumber,1);
  assert.equal(view.gameCount,3);
  assert.ok(Object.values(view.participants).every(p=>!p.ready));
  await assert.rejects(act(owner,7,"set_ready",{ready:true}),e=>e.code==="aborted");
  await assert.rejects(act(owner,8,"start"),e=>e.code==="failed-precondition");
});

for(const gameId of ["identity","liar","forbidden","balance"]){
  test(gameId+" links independent games, settles each once and restores the total",async()=>{
    const room=await makeRoom(5);
    const {roomId,owner}=room;
    const roster=room.participants.slice(0,4);
    const observer=room.participants[4];
    const mode=gameId==="balance"?"async":"realtime";
    let {sessionId}=await create(room,gameId,mode);
    let at=BASE_TIME;
    const totals=Object.fromEntries(roster.map(uid=>[uid,0]));
    for(let number=1;number<=2;number++){
      const ref=room.ref.collection("gameSessions").doc(sessionId);
      const request={roomId,sessionId};
      let rev=0;
      const act=async(uid,kind,data={})=>{
        const next=await action(roomId,sessionId,gameId,uid,rev,kind,data,at);
        rev=next.revision;
        return next;
      };
      if(number===1){
        await act(owner,"set_game_count",{gameCount:2});
        for(const uid of roster.slice(1))await act(uid,"join");
      }else{
        const lobby=await ref.get();
        assert.equal(lobby.get("mode"),mode);
        assert.equal(lobby.get("round"),1);
        assert.deepEqual(lobby.get("participants"),Object.fromEntries(roster.map(uid=>[uid,{ready:false}])));
        assert.equal(lobby.get("submissionCount"),0);
        assert.deepEqual(lobby.get("publicState"),{});
        await assert.rejects(act(observer,"join"),e=>e.code==="failed-precondition");
        await assert.rejects(act(owner,"set_game_count",{gameCount:5}),e=>e.code==="failed-precondition");
        await assert.rejects(act(owner,"start"),e=>e.code==="failed-precondition");
      }
      for(const uid of roster)await act(uid,"set_ready",{ready:true});
      let state=await act(owner,"start");
      await assert.rejects(act(owner,"set_game_count",{gameCount:1}),e=>e.code==="failed-precondition");
      const view=await games.getMyGameSession(db,{...auth(owner),data:request});
      assert.equal(view.public.gameNumber,number);
      assert.equal(view.public.gameCount,2);
      assert.equal(view.personal?.result,undefined);
      if(gameId==="balance"){
        for(const uid of roster)await act(uid,"submit",{choice:"A"});
        await act(owner,"advance");
        for(const [index,uid] of roster.entries()){
          const correct=index===0 || index===number;
          await act(uid,"submit",{choice:{targetUid:roster[(index+1)%4],prediction:correct?"A":"B"}});
        }
      }
      for(let step=0;step<6&&state.phase!=="reveal";step++){
        at+=DAY;
        state=await act(owner,"advance");
      }
      assert.equal(state.phase,"reveal");
      const revealed=await games.getMyGameSession(db,{...auth(owner),data:request});
      assert.equal(revealed.personal.result.totalScores,undefined);
      const result=(await ref.collection("results").doc("final").get()).data();
      for(const uid of roster)totals[uid]+=result.scoresByUid[uid];
      const finish={...auth(owner),data:{roomId,sessionId,gameId,rulesVersion:1,
        expectedRevision:rev,requestId:requestId(),payload:{kind:"advance"}}};
      at+=DAY;
      const finishOnce=()=>games.gameSessionAction(db,finish,productionRules,()=>at);
      assert.equal((await finishOnce()).phase,"finished");
      assert.equal((await finishOnce()).deduplicated,true);
      const me=await games.getMyGameSession(db,{...auth(roster[1]),data:request});
      assert.equal(me.public.totalScores,undefined);
      assert.deepEqual(me.personal.result.totalScores,totals);
      await assert.rejects(games.getMyGameSession(db,{...auth(observer),data:request}),e=>e.code==="permission-denied");
      const found=await games.findActiveGameSession(db,{...auth(owner),data:{roomId}});
      if(number===1){
        assert.ok(found.joined && found.sessionId!==sessionId);
        sessionId=found.sessionId;
      }else{
        assert.equal(found.sessionId,null);
        const latest=uid=>games.findRecentCompletedGameSession(db,{...auth(uid),data:{roomId,gameId}});
        assert.equal((await latest(roster[2])).sessionId,sessionId);
        assert.equal((await latest(observer)).sessionId,null);
      }
    }
    if(gameId==="balance")assert.deepEqual(roster.map(uid=>totals[uid]),[240,140,140,40]);
    assert.equal((await room.ref.collection("recordSettlements").get()).size,2);
    assert.equal((await room.ref.collection("gameSessions").get()).size,2);
  });
}

test("deadline sweep opens one next lobby and losing a player closes the fixed roster",async()=>{
  const room=await makeRoom();
  const {owner,roomId,participants}=room;
  const {sessionId}=await create(room,"forbidden");
  let rev=0;
  const act=(uid,kind,data)=>action(roomId,sessionId,"forbidden",uid,rev++,kind,data);
  await act(owner,"set_game_count",{gameCount:5});
  for(const uid of participants.slice(1))await act(uid,"join");
  for(const uid of participants)await act(uid,"set_ready",{ready:true});
  await act(owner,"start");
  await games.expireDueGameSessions(db,productionRules,()=>BASE_TIME+2000000);
  const sweep=()=>games.expireDueGameSessions(db,productionRules,()=>BASE_TIME+3000000);
  await Promise.all([sweep(),sweep()]);
  const id=(await room.ref.get()).get("activeGameSessionId");
  assert.ok(id && id!==sessionId);
  assert.equal((await room.ref.collection("gameSessions").get()).size,2);
  await rooms.leaveRoom(db,{...auth(participants[3]),data:{roomId}});
  assert.equal((await room.ref.get()).get("activeGameSessionId"),null);
  assert.equal((await room.ref.collection("gameSessions").doc(id).get()).get("phase"),"cancelled");
  assert.equal((await room.ref.collection("recordSettlements").get()).size,1);
});
