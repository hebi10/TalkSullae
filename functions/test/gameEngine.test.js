"use strict";

const {test} = require("node:test");
const assert = require("node:assert/strict");
const {
  changeLobby, lobbySnapshot,assertTransition,assertReadyToStart,
  validateTimer,validatePublicState,validatePhasePublicState,makeRuleRegistry,productionRules,publicSnapshot
} = require("../src/game/engine");
const {parseCreate,parseAction,validateSessionRef,submissionId} = require("../src/game/sessionService");

const roomId="12345678901234567890";
const sessionId="a".repeat(64);
const requestId="123e4567-e89b-42d3-a456-426614174001";
const session=()=>({
 schemaVersion:1,roomId,sessionId,gameId:"balance",rulesVersion:1,
 mode:"realtime",phase:"waiting",revision:0,round:1,
 participants:{owner:{ready:false}},phaseEndsAt:null,
 publicState:{},privateAssignments:{owner:{secret:"test"}}
});

test("lobby supports join, ready, unready without losing room participant identity",()=>{
  const first=changeLobby(session(),"member","join");
  assert.equal(first.phase,"waiting");
  assert.equal(first.participants.member.ready,false);
  const owner=changeLobby({...session(),participants:first.participants},"owner","set_ready",true);
  assert.equal(owner.phase,"waiting");
  const next=changeLobby({...session(),participants:owner.participants},"member","set_ready",true);
  assert.equal(next.phase,"ready");
  assertReadyToStart({...session(),phase:"ready",participants:next.participants});
  const rev=changeLobby({...session(),phase:"ready",participants:next.participants},"member","set_ready",false);
  assert.equal(rev.phase,"waiting");
});

test("lobby enforces minimum players, capacity and participant permissions",()=>{
  assert.throws(()=>assertReadyToStart(session()),/최소 인원/);
  assert.throws(()=>changeLobby(session(),"intruder","set_ready",true),/참가자/);
  assert.throws(()=>changeLobby({...session(),phase:"playing"},"other","join"),/시작된/);
  const ten=Object.fromEntries(Array.from({length:10},(_,i)=>["p"+i,{ready:true}]));
  assert.throws(()=>changeLobby({...session(),participants:ten},"next","join"),/가득/);
  assert.equal(lobbySnapshot({...session(),participants:ten}).ready,true);
});

test("phase transitions permit optional skip, but block terminal rewind",()=>{
  assertTransition("ready","playing");
  assertTransition("playing","voting");
  assertTransition("voting","voting");
  assertTransition("voting","reveal");
  assertTransition("reveal","finished");
  assert.throws(()=>assertTransition("finished","playing"),/이동/);
  assert.throws(()=>assertTransition("waiting","reveal"),/이동/);
  assert.throws(()=>assertTransition("playing","playing"),/이동/);
});

test("server timer has bounded durations and cannot accept zero or unbounded",()=>{
  assert.equal(validateTimer(5000),5000);
  assert.equal(validateTimer(86400000),86400000);
  assert.throws(()=>validateTimer(0));
  assert.throws(()=>validateTimer(100));
  assert.throws(()=>validateTimer(86400001));
});

test("public session projection is an allowlist excluding identities and role secrets",()=>{
  const projection=publicSnapshot(session());
  assert.equal(projection.gameId,"balance");
  assert.equal(projection.deadlineEpochMillis,null);
  assert.equal(projection.privateAssignments,undefined);
  assert.equal(projection.createdBy,undefined);
  assert.throws(()=>validatePublicState({privateAssignments:{owner:"secret"}}),/비공개/);
  assert.throws(()=>validatePublicState({options:["x".repeat(101)]}),/선택지/);
  assert.throws(()=>validatePhasePublicState({publishedResult:"비밀"}, "playing"),/결과 공개 전/);
  assert.deepEqual(validatePhasePublicState({publishedResult:"공개"}, "reveal"),
    {publishedResult:"공개"});
});

test("only audited identity@1, liar@1 and forbidden@1 are registered",()=>{
  assert.equal(productionRules.supported("identity",1),true);
  assert.equal(productionRules.require("identity",1).gameId,"identity");
  assert.equal(productionRules.supported("liar",1),true);
  assert.equal(productionRules.require("liar",1).gameId,"liar");
  assert.equal(productionRules.supported("forbidden",1),true);
  assert.equal(productionRules.supported("balance",1),true);
  for(const id of []){
    assert.equal(productionRules.supported(id,1),false);
    assert.throws(()=>productionRules.require(id,1),/다음 개발 단계/);
  }
  assert.throws(()=>makeRuleRegistry([{gameId:"identity",rulesVersion:1}]));
});

test("create and action requests reject supplied server identities or invalid versions",()=>{
  const valid={roomId,gameId:"balance",mode:"async",requestId};
  assert.equal(parseCreate(valid).game.rulesVersion,1);
  assert.throws(()=>parseCreate({...valid,actorUid:"admin"}));
  assert.throws(()=>parseCreate({...valid,mode:"unsupported"}));
  assert.throws(()=>parseCreate({...valid,gameId:"invented"}));
  const env={roomId,sessionId,gameId:"balance",rulesVersion:1,
    expectedRevision:0,requestId,payload:{kind:"join"}};
  assert.equal(parseAction(env).payload.kind,"join");
  const count = gameCount => parseAction({...env,payload:{kind:"set_game_count",gameCount}});
  for (const n of [1,2,3,4,5]) assert.equal(count(n).payload.gameCount,n);
  for (const n of [0,6,-1,1.5,"3",true,undefined]) assert.throws(()=>count(n));
  assert.throws(()=>parseAction({...env,payload:{kind:"set_game_count",gameCount:3,totalScores:{me:100}}}));
  for(const change of [
    {score:2000},{uid:"admin"},{rulesVersion:2},{expectedRevision:-1},
    {payload:{kind:"set_ready",ready:"true"}},
    {payload:{kind:"start",role:"owner"}},
    {payload:{kind:"server_result",score:999}}
  ])assert.throws(()=>parseAction({...env,...change}));
  assert.deepEqual(validateSessionRef({roomId,sessionId}),{roomId,sessionId});
  assert.throws(()=>validateSessionRef({roomId,sessionId,uid:"u"}));
  assert.equal(submissionId("u",1,"voting"),submissionId("u",1,"voting"));
  assert.notEqual(submissionId("u",1,"voting"),submissionId("u",2,"voting"));
});

test("each game rotates content and keeps recent choices out of public sessions",()=>{
  const {rememberContent}=require("../src/game/contentRotation");
  const players=Array.from({length:10},(_,i)=>"p"+i);
  const minimum={identity:30,balance:24,liar:32,forbidden:48};
  for(const gameId of Object.keys(minimum)){
    const rule=productionRules.require(gameId,1);
    const all=rule.PROMPTS||rule.QUESTIONS||rule.TOPICS||rule.WORDS;
    assert.ok(all.length>=minimum[gameId]);
    assert.equal(new Set(all.map(value=>JSON.stringify(value))).size,all.length);
    let recent=[];
    for(let i=0;i<12;i++){
      const setup=rule.prepare({participants:players,session:{mode:"realtime"},recent},()=>0);
      assert.equal(setup.contentKeys.length,gameId==="forbidden"?10:1);
      assert.equal(new Set(setup.contentKeys).size,setup.contentKeys.length);
      for(const key of setup.contentKeys){
        assert.ok(!recent.includes(key));
        assert.ok(!JSON.stringify(setup.publicState).includes(key));
      }
      recent=rememberContent(gameId,recent,setup.contentKeys);
      assert.ok(recent.length<=(gameId==="forbidden"?30:8));
      validatePhasePublicState(setup.publicState,setup.phase);
    }
  }
});
