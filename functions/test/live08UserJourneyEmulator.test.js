"use strict";

const {before,after,test}=require("node:test");
const assert=require("node:assert/strict");
const {initializeApp,deleteApp}=require("firebase-admin/app");
const {getFirestore}=require("firebase-admin/firestore");
const {saveMyProfile}=require("../src/userProfile");
const rooms=require("../src/roomService");
const {sendRoomMessage}=require("../src/chatService");
const game=require("../src/game/sessionService");
const {getMyCareer}=require("../src/game/careerService");
const {productionRules}=require("../src/game/engine");
const {sendIdentityMessage}=require("../src/game/identityChatService");
const {sendLiarMessage}=require("../src/game/liarChatService");
const {sendForbiddenMessage}=require("../src/game/forbiddenChatService");
const {registerPushToken,notifyApprovedMember,notifyRoomActivity}=require("../src/pushService");
const {setUserBlock,reportChatMessage,requestAccountDeletion}
  =require("../src/safetyControls");
const {getModerationInbox,setModerationStatus}
  =require("../src/moderationService");

let app,db;
const auth=(uid,name)=>({auth:{uid,token:{name}}});
const owner=auth("live08-owner","구글 계정 표시명");
const invited=auth("live08-invited","다른 구글 계정 표시명");
const outsider=auth("live08-outsider","방 외부 계정");
const moderator={auth:{uid:"live08-admin",token:{talksullaeModerator:true}}};

before(async()=>{
  assert.ok(process.env.FIRESTORE_EMULATOR_HOST,
    "LIVE-08 requires Firestore Emulator; refusing real Firestore connections");
  app=initializeApp({projectId:"demo-talksullae"},"live08-user-journey");
  db=getFirestore(app);
});
after(async()=>{if(app)await deleteApp(app)});

test("two distinct Google UIDs can join and chat, with least privilege and safety audit",async()=>{
  await saveMyProfile(db,{...owner,data:{nickname:"방장닉네임",avatar:"고양이"}});
  await saveMyProfile(db,{...invited,data:{nickname:"친구닉네임",avatar:"토끼"}});
  const created=await rooms.createRoom(db,{...owner,data:{
    name:"친구 모임채팅",description:"동아리 멤버만",requiresApproval:true
  }});
  const roomId=created.roomId;
  const roomRef=db.collection("rooms").doc(roomId);
  assert.equal((await roomRef.collection("members").doc(owner.auth.uid).get())
    .get("displayName"),"방장닉네임");

  const invitation=await rooms.createInvitation(db,{
    ...owner,data:{roomId}
  });
  const preview=await rooms.previewInvitation(db,{
    ...invited,data:{code:invitation.code}
  });
  assert.equal(preview.roomId,roomId);
  assert.equal(preview.roomName,"친구 모임채팅");
  assert.equal(preview.requiresApproval,true);
  assert.equal(preview.inviteHash,undefined);
  await assert.rejects(rooms.previewInvitation(db,{
    ...outsider,data:{code:"invalid-code"}
  }),e=>e.code==="invalid-argument");

  const join=await rooms.requestJoin(db,{
    ...invited,data:{code:invitation.code}
  });
  assert.equal(join.status,"pending");
  const requestId="123e4567-e89b-42d3-a456-426614174001";
  await assert.rejects(sendRoomMessage(db,{...invited,data:{
    roomId,requestId,text:"승인 전 공개되어서는 안 됩니다"
  }}),e=>e.code==="permission-denied");
  await assert.rejects(rooms.changeMember(db,{...invited,data:{
    roomId,targetUid:outsider.auth.uid,action:"approve"
  }}),e=>e.code==="permission-denied");

  const approved=await rooms.changeMember(db,{
    ...owner,data:{roomId,targetUid:invited.auth.uid,action:"approve"}
  });
  assert.equal(approved.status,"active");
  const first=await sendRoomMessage(db,{
    ...invited,data:{roomId,requestId,text:"모임에서 만나요"}
  });
  assert.equal(first.deduplicated,false);
  const repeated=await sendRoomMessage(db,{
    ...invited,data:{roomId,requestId,text:"모임에서 만나요"}
  });
  assert.equal(repeated.messageId,first.messageId);
  assert.equal(repeated.deduplicated,true);
  await assert.rejects(sendRoomMessage(db,{
    ...invited,data:{roomId,requestId,text:"같은 요청으로 다른 메시지"}
  }),e=>e.code==="already-exists");
  const stored=await roomRef.collection("messages").doc(first.messageId).get();
  assert.equal(stored.get("senderName"),"친구닉네임");
  assert.equal(stored.get("senderUid"),invited.auth.uid);
  await assert.rejects(sendRoomMessage(db,{...outsider,data:{
    roomId,requestId:"123e4567-e89b-42d3-a456-426614174002",text:"무단 전송"
  }}),e=>e.code==="permission-denied");

  const safety=await reportChatMessage(db,{...owner,data:{
    roomId,messageId:first.messageId,
    requestId:"123e4567-e89b-42d3-a456-426614174003",
    category:"abuse",details:"해당 메시지 운영 정책 위반 신고"
  }});
  assert.match(safety.reportId,/^[0-9a-f]{64}$/);
  await assert.rejects(getModerationInbox(db,{...owner,data:{}}),
    e=>e.code==="permission-denied");
  const reviewed=await setModerationStatus(db,{...moderator,data:{
    reportId:safety.reportId,
    requestId:"123e4567-e89b-42d3-a456-426614174004",
    status:"under_review",reason:"이용자 신고의 메시지 증거 검증 중"
  }});
  assert.equal(reviewed.status,"under_review");
  const blocked=await setUserBlock(db,{...owner,data:{
    targetUid:invited.auth.uid,blocked:true
  }});
  assert.equal(blocked.blocked,true);

  const active=await getMyCareer(db,{...owner,data:{}});
  const invitedStats=await getMyCareer(db,{...invited,data:{}});
  assert.equal(active.roomCount,1);
  assert.equal(invitedStats.roomCount,1);
  assert.equal(active.totalGames,0);
  await assert.rejects(getMyCareer(db,{...outsider,data:{
    uid:owner.auth.uid
  }}),e=>e.code==="invalid-argument");
  const session=await game.createGameSession(db,{...owner,data:{
    roomId,gameId:"balance",mode:"async",
    requestId:"live08-unique-async-session-00001"
  }});
  assert.equal(session.phase,"waiting");
  const found=await game.findActiveGameSession(db,{...owner,data:{roomId}});
  assert.equal(found.sessionId,session.sessionId);
  await assert.rejects(game.findActiveGameSession(db,{...outsider,data:{roomId}}),
    e=>e.code==="permission-denied");

  // Account deletion remains fail-closed while a room owner still has active
  // responsibility and while an active server game is in progress.
  const currentAuth={...owner,auth:{...owner.auth,token:{
    name:"구글 계정 표시명",auth_time:Math.floor(Date.now()/1000)
  }}};
  await assert.rejects(requestAccountDeletion(db,{...currentAuth,data:{
    expectedUid:owner.auth.uid,confirm:"DELETE"
  }}),e=>e.code==="failed-precondition");
  assert.equal((await db.collection("accountDeletionJobs")
    .doc(owner.auth.uid).get()).exists,false);
});

test("four invited players transfer ownership, play all four games and recover results in the same room", async()=>{
  const players=["live08-1","live08-2","live08-3","live08-4"];
  const [former,host,third,fourth]=players;
  const waiting="live08-pending", external="live08-external";
  const users=[...players,waiting,external];
  const names=["민지","지훈","수빈","도윤","대기자","외부인"];
  const req=(uid,data)=>({...auth(uid,names[users.indexOf(uid)]),data});
  let seq=0, now=1762935600000;
  const id=()=>"123e4567-e89b-42d3-a456-"+String(++seq).padStart(12,"0");
  const devices=new Map(), delivered=[];
  const messaging={sendEach:async messages=>{
    delivered.push(...messages);
    return {successCount:messages.length,responses:messages.map(()=>({success:true}))};
  }};
  for(const [index,uid] of users.entries()){
    await saveMyProfile(db,req(uid,{nickname:names[index],avatar:"고양이"}));
    const device={deviceId:id(),token:"fixture-"+uid+"-"+"x".repeat(64),enabled:true,revision:1};
    devices.set(uid,device);
    await registerPushToken(db,req(uid,device));
  }

  const {roomId}=await rooms.createRoom(db,req(former,{
    name:"네 명의 게임방",description:"함께 플레이",requiresApproval:true
  }));
  const room=db.collection("rooms").doc(roomId);
  const {code}=await rooms.createInvitation(db,req(former,{roomId}));
  const denied=error=>error.code==="permission-denied";
  const change=(actor,targetUid,action)=>rooms.changeMember(db,req(actor,{roomId,targetUid,action}));
  const verifyDelivery=(kind,expected)=>{
    assert.deepEqual(delivered.map(m=>m.data.recipientUid).sort(),[...expected].sort());
    for(const item of delivered){
      assert.deepEqual(item.data,{roomId,kind,recipientUid:item.data.recipientUid});
      assert.equal(item.token,devices.get(item.data.recipientUid).token);
      assert.equal(item.notification,undefined);
    }
    delivered.length=0;
  };
  for(const uid of [...players.slice(1),waiting]){
    const preview=await rooms.previewInvitation(db,req(uid,{code}));
    assert.equal(preview.roomId,roomId);
    assert.equal(preview.requiresApproval,true);
    assert.equal(preview.inviteHash,undefined);
    assert.equal((await rooms.requestJoin(db,req(uid,{code}))).status,"pending");
    await assert.rejects(game.findActiveGameSession(db,req(uid,{roomId})),denied);
  }
  assert.equal((await notifyApprovedMember(db,roomId,waiting,messaging,()=>now)).sent,0);
  for(const uid of players.slice(1)){
    await change(uid===host?former:host,uid,"approve");
    await notifyApprovedMember(db,roomId,uid,messaging,()=>now);
    verifyDelivery("approved",[uid]);
    if(uid===host){
      await change(former,host,"transfer");
      await assert.rejects(change(former,third,"approve"),denied);
    }
  }
  const approved=await room.get();
  assert.equal(approved.get("ownerId"),host);
  assert.equal(approved.get("memberCount"),4);
  assert.equal(approved.get("pendingCount"),1);
  await sendRoomMessage(db,req(former,{roomId,requestId:id(),text:"다들 준비됐나요?"}));
  await notifyRoomActivity(db,roomId,"message",former,messaging,()=>now);
  verifyDelivery("message",[host,third,fourth]);

  const gameIds=["identity","liar","forbidden","balance"];
  for(const gameId of gameIds){
    now+=60000;
    const create={roomId,gameId,mode:gameId==="balance"?"async":"realtime",requestId:id()};
    await assert.rejects(game.createGameSession(db,req(former,create)),denied);
    const {sessionId}=await game.createGameSession(db,req(host,create));
    const session=room.collection("gameSessions").doc(sessionId);
    const restore=uid=>game.getMyGameSession(db,req(uid,{roomId,sessionId}));
    let revision=0;
    async function act(uid,kind,extra={}){
      const request=req(uid,{roomId,sessionId,gameId,rulesVersion:1,expectedRevision:revision,
        requestId:id(),payload:{kind,...extra}});
      const result=await game.gameSessionAction(db,request,productionRules,()=>now);
      revision=result.revision;
      // Lost acknowledgements must never create an extra action or settlement.
      if(kind==="submit"){
        const again=await game.gameSessionAction(db,request,productionRules,()=>now);
        assert.equal(again.deduplicated,true);
        assert.equal(again.revision,result.revision);
      }
      return result.phase;
    }
    async function advanceAtDeadline(){
      const snapshot=await session.get();
      now=snapshot.get("phaseEndsAt").toMillis()+1;
      revision=snapshot.get("revision");
      return act(host,"advance");
    }
    for(const uid of players){
      if(uid!==host)await act(uid,"join");
    }
    for(const uid of players)await act(uid,"set_ready",{ready:true});
    await assert.rejects(act(former,"start"),denied);
    assert.equal(await act(host,"start"),"playing");
    await notifyRoomActivity(db,roomId,"game",null,messaging,()=>now);
    verifyDelivery("game",players);
    for(const uid of [waiting,external])await assert.rejects(restore(uid),denied);

    const personal={};
    for(const uid of players){
      const found=await game.findActiveGameSession(db,req(uid,{roomId}));
      assert.equal(found.sessionId,sessionId);
      assert.equal(found.joined,true);
      const view=await restore(uid);
      assert.equal(view.public.privateAssignments,undefined);
      assert.equal(view.public.privateSubmissions,undefined);
      assert.equal(view.public.publicState.publishedResult,undefined);
      personal[uid]=view.personal;
    }
    if(gameId==="balance"){
      const choices=["A","B","A","B"];
      for(const [index,uid] of players.entries()){
        await act(uid,"submit",{choice:choices[index]});
        assert.equal((await restore(uid)).personal.ownChoice,choices[index]);
      }
      assert.equal(await act(host,"advance"),"voting");
      for(const [index,uid] of players.entries()){
        const target=(index+1)%players.length;
        await act(uid,"submit",{choice:{targetUid:players[target],prediction:choices[target]}});
      }
      assert.equal(await act(host,"advance"),"reveal");
    }else{
      const send={identity:sendIdentityMessage,liar:sendLiarMessage,forbidden:sendForbiddenMessage}[gameId];
      for(const [index,uid] of players.entries()){
        now+=1000;
        let text="이번 라운드의 단서 "+(index+1);
        if(gameId==="forbidden"){
          assert.equal(personal[uid].otherWords.length,3);
          assert.ok(personal[uid].otherWords.every(item=>item.uid!==uid));
          text=uid===former?personal[host].otherWords.find(item=>item.uid===uid).word:"12345";
        }
        const message=req(uid,{roomId,sessionId,requestId:id(),text});
        const sent=await send(db,message,()=>now);
        const replay=await send(db,message,()=>now+1);
        assert.equal(replay.deduplicated,true);
        assert.equal(replay.messageId,sent.messageId);
        if(gameId==="identity"){
          const row=await session.collection("publicMessages").doc(sent.messageId).get();
          assert.equal(row.get("alias"),personal[uid].alias);
          assert.equal(row.get("senderUid"),undefined);
          assert.equal(row.get("senderName"),undefined);
        }
        if(gameId==="forbidden")assert.equal(sent.triggered,uid===former);
      }
      assert.equal((await session.collection("publicMessages").get()).size,4);
      const phase=await advanceAtDeadline();
      if(gameId==="identity"){
        assert.equal(phase,"voting");
        for(const uid of players){
          const choice=Object.fromEntries(players.filter(p=>p!==uid).map(p=>[personal[p].alias,p]));
          await act(uid,"submit",{choice});
          const restored=await restore(uid);
          assert.equal(restored.personal.submitted,true);
          assert.equal(restored.personal.alias,personal[uid].alias);
        }
      }else if(gameId==="liar"){
        assert.equal(phase,"voting");
        const liar=players.find(p=>personal[p].role==="liar");
        const citizen=players.find(p=>personal[p].role==="citizen");
        assert.equal(personal[liar].topic,undefined);
        for(const uid of players)await act(uid,"submit",{choice:uid===liar?citizen:liar});
        assert.equal(await act(host,"advance"),"voting");
        await act(liar,"submit",{choice:personal[citizen].topic});
        assert.equal(await act(host,"advance"),"reveal");
      }else{
        assert.equal(phase,"reveal");
        assert.deepEqual((await session.get()).get("publicState.eliminatedUids"),[former]);
      }
    }
    const revealed=await session.get();
    assert.equal(revealed.get("phase"),"reveal");
    assert.equal(await advanceAtDeadline(),"finished");
    assert.equal((await session.collection("results").get()).size,1);
    assert.equal((await room.get()).get("activeGameSessionId"),null);
    for(const uid of players){
      const view=await restore(uid);
      assert.equal(view.public.phase,"finished");
      assert.equal(view.public.publicState.publishedResult,revealed.get("publicState.publishedResult"));
      assert.ok(Number.isSafeInteger(view.personal.result.seasonPoints));
      if(gameId==="identity")assert.equal(view.personal.result.rawScore,300);
      if(gameId==="balance")assert.equal(view.personal.result.rawScore,120);
    }
  }

  for(const uid of players){
    const career=await getMyCareer(db,req(uid,{}));
    assert.equal(career.totalGames,4);
    for(const gameId of gameIds)assert.equal(career.games[gameId].plays,1);
    assert.ok(career.achievements.includes("first_game"));
  }
  assert.equal((await room.collection("recordSettlements").get()).size,4);
  assert.equal((await room.collection("recordEvents").get()).size,4);
  await change(host,former,"remove");
  await assert.rejects(game.findActiveGameSession(db,req(former,{roomId})),denied);
  const retained=await getMyCareer(db,req(former,{scope:"retained"}));
  assert.equal(retained.roomCount,0);
  assert.equal(retained.totalGames,4);
  await setUserBlock(db,req(third,{targetUid:host,blocked:true}));
  await registerPushToken(db,req(fourth,{...devices.get(fourth),enabled:false,revision:2}));
  assert.equal((await registerPushToken(db,req(fourth,devices.get(fourth)))).applied,false);
  await notifyRoomActivity(db,roomId,"message",host,messaging,()=>now+60000);
  verifyDelivery("message",[]);
});
