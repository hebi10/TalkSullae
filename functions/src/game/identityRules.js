"use strict";

const {contentKey,freshPool}=require("./contentRotation");
const {randomInt} = require("node:crypto");
const {HttpsError} = require("firebase-functions/v2/https");

const ALIASES = Object.freeze([
  "고양이","토끼","부엉이","여우","강아지",
  "곰","사슴","호랑이","펭귄","코알라"
]);
const PROMPTS = Object.freeze([
  "우리 중 무인도에서 가장 오래 살아남을 사람은?",
  "우리 중 여행에서 길을 잃을 것 같은 사람은?",
  "우리 중 비밀을 가장 잘 지킬 것 같은 사람은?",
  "다시 학생이 된다면 가장 먼저 하고 싶은 일은?",
  "처음 만났을 때 친구들의 첫인상은 어땠나요?",
  "친구들과 하루 동안 가게를 연다면 무엇을 팔고 싶나요?",
  "약속에 한 시간 일찍 도착하면 무엇을 하나요?",
  "단체 사진을 찍기 직전 가장 먼저 하는 말은?",
  "친구가 갑자기 캠핑을 가자고 하면 무엇부터 챙기나요?",
  "우리끼리 예능을 찍는다면 내가 맡고 싶은 역할은?",
  "친구에게 추천하고 싶은 나만의 야식 조합은?",
  "내가 게임에서 졌을 때 가장 자주 하는 말은?",
  "다 같이 놀러 갔을 때 요리를 맡긴다면 누구를 고를까요?",
  "엘리베이터에서 친구를 만났을 때 첫마디는?",
  "다음 모임에서 함께 배워 보고 싶은 취미는?",
  "친구와 노래방에 가면 첫 곡은 어떻게 정하나요?",
  "비 오는 날 약속이 취소되면 어떻게 보낼 건가요?",
  "오늘 하루만 동물이 된다면 무엇을 하고 싶나요?",
  "영화관에 도착하면 가장 먼저 하는 일은?",
  "우리끼리 단체 티셔츠를 만들면 어떤 문구를 넣을까요?",
  "이번 주에 소소하게 웃었던 순간은 언제였나요?",
  "어릴 때 가장 좋아했던 학교 행사는 무엇인가요?",
  "주말 아침에 갑자기 눈이 오면 어디로 가고 싶나요?",
  "편의점에서 간식 두 개만 고른다면 무엇인가요?",
  "선물 포장에 자신만의 특징이 있다면 무엇인가요?",
  "친구를 깜짝 놀라게 할 작은 이벤트를 기획한다면?",
  "모두 함께 일주일을 산다면 내가 맡을 집안일은?",
  "보드게임을 처음 배울 때 설명서부터 읽는 편인가요?",
  "하루만 다른 사람의 재능을 빌릴 수 있다면 무엇을 고르나요?",
  "우리 모임에 가장 잘 어울리는 별명은 무엇일까요?"
]);
const CHAT_MS=180_000;
const GUESS_MS=90_000;
const REVEAL_MS=10_000;
const own=(o,k)=>Object.prototype.hasOwnProperty.call(o,k);

function fail(reason) {
  throw new HttpsError("invalid-argument",reason);
}
function shuffle(input,random=randomInt){
  const items=[...input];
  for(let i=items.length-1;i>0;i--){
    const j=random(i+1);
    if(!Number.isInteger(j)||j<0||j>i)throw new Error("Invalid server RNG");
    [items[i],items[j]]=[items[j],items[i]];
  }
  return items;
}
function prepare({recent=[],participants},random=randomInt){
  if(!Array.isArray(participants)||participants.length<4||participants.length>10 ||
     new Set(participants).size!==participants.length){
    throw new HttpsError("failed-precondition","너 누구야?는 중복 없는 4~10명이 필요합니다.");
  }
  const assignedAliases=shuffle(ALIASES,random).slice(0,participants.length);
  const privateByUid=Object.fromEntries(participants.map((uid,i)=>
    [uid,{alias:assignedAliases[i]}]));
  // Public order is canonical and never based on the secret participant assignments.
  const publicOptions=ALIASES.filter(alias=>assignedAliases.includes(alias));
  const pool=freshPool(PROMPTS,recent);
  const prompt=pool[random(pool.length)];
  return {
    contentKeys:[contentKey(prompt)],
    phase:"playing",durationMs:CHAT_MS,
    publicState:{prompt,options:publicOptions},
    privateByUid
  };
}
function requirePersonal(alias,session,actorUid){
  const list=session.publicState?.options;
  if(typeof alias!=="string"||!Array.isArray(list)||
     !list.includes(alias)||!own(session.participants,actorUid)){
    throw new HttpsError("failed-precondition","익명 역할을 확인하지 못했습니다.");
  }
}
function validateSubmission({session,actorUid,choice,personalData}){
  if(session.phase!=="voting")fail("정체 추리 단계가 아닙니다.");
  const alias=personalData?.alias;
  requirePersonal(alias,session,actorUid);
  const allPlayers=Object.keys(session.participants);
  const allAliases=session.publicState.options;
  const expectedAliases=allAliases.filter(v=>v!==alias);
  const expectedTargets=allPlayers.filter(v=>v!==actorUid);
  if(!choice || typeof choice!=="object"||Array.isArray(choice)||
     Object.getPrototypeOf(choice)!==Object.prototype ||
     Object.keys(choice).length!==expectedAliases.length){
    fail("나를 제외한 모든 익명 별칭의 정체를 선택해 주세요.");
  }
  const matches={};
  for(const selectedAlias of expectedAliases){
    const target=choice[selectedAlias];
    if(!own(choice,selectedAlias) || typeof target!=="string"||
       !expectedTargets.includes(target))fail("선택한 정체가 잘못되었습니다.");
    matches[selectedAlias]=target;
  }
  if(new Set(Object.values(matches)).size!==expectedTargets.length) {
    fail("각 친구는 한 번만 선택할 수 있습니다.");
  }
  return {matches};
}
function requireAssignments(assignments,session){
  const ids=Object.keys(session.participants);
  const options=session.publicState.options;
  if(!assignments||Object.keys(assignments).length!==ids.length||
     ids.some(uid=>!assignments[uid]||!options.includes(assignments[uid].alias))||
     new Set(Object.values(assignments).map(v=>v.alias)).size!==ids.length){
    throw new HttpsError("failed-precondition","게임 비밀 역할의 무결성을 확인할 수 없습니다.");
  }
}
function computeScores(session,submissions,assignments){
  requireAssignments(assignments,session);
  const ids=Object.keys(session.participants);
  const byAlias=Object.fromEntries(ids.map(uid=>[assignments[uid].alias,uid]));
  const scoresByUid=Object.fromEntries(ids.map(uid=>[uid,0]));
  const fooled=Object.fromEntries(ids.map(uid=>[uid,0]));
  for(const voter of ids){
    const guessed=submissions[voter]?.matches;
    if(!guessed)continue;
    for(const [alias,target] of Object.entries(guessed)){
      const realUid=byAlias[alias];
      if(!realUid||realUid===voter||typeof target!=="string"||
         !ids.includes(target))continue;
      if(realUid===target)scoresByUid[voter]+=100;
      else fooled[realUid]+=10;
    }
  }
  for(const uid of ids){
    scoresByUid[uid]+=Math.min(fooled[uid],50);
  }
  return scoresByUid;
}
function publicReveal(session,assignments,memberNames,scores){
  requireAssignments(assignments,session);
  const byAlias=Object.entries(assignments)
    .map(([uid,v])=>({alias:v.alias,uid}))
    .sort((a,b)=>session.publicState.options.indexOf(a.alias)-session.publicState.options.indexOf(b.alias));
  const lines=byAlias.map(({alias,uid})=>{
    const raw=memberNames?.[uid];
    const safeName=typeof raw==="string"&&raw.trim()
      ?raw.trim().replace(/[\n\r]/g," ").slice(0,24):"멤버";
    return `${alias} = ${safeName} (${scores[uid]}점)`;
  });
  return lines.join("\n");
}
function advance({session,submissions={},assignments={},memberNames={}}){
  const pub=session.publicState;
  if(session.phase==="playing"){
    return {
      phase:"voting",durationMs:GUESS_MS,
      publicState:{prompt:pub.prompt,options:pub.options}
    };
  }
  if(session.phase==="voting"){
    const scores=computeScores(session,submissions,assignments);
    return {
      phase:"reveal",durationMs:REVEAL_MS,scoresByUid:scores,
      publicState:{
        prompt:pub.prompt,options:pub.options,
        publishedResult:publicReveal(session,assignments,memberNames,scores)
      }
    };
  }
  if(session.phase==="reveal"){
    const scores=computeScores(session,submissions,assignments);
    return {
      phase:"finished",
      publicState:pub,
      scoresByUid:scores
    };
  }
  throw new HttpsError("failed-precondition","진행할 수 없는 게임 단계입니다.");
}
function projectForPlayer({session,personalData}){
  if(session.phase==="finished"||session.phase==="cancelled")return {};
  if(!personalData)return null;
  const alias=personalData.alias;
  if(typeof alias!=="string"||!session.publicState.options?.includes(alias)){
    throw new HttpsError("failed-precondition","비밀 별칭 데이터가 올바르지 않습니다.");
  }
  return {alias};
}

module.exports={
  gameId:"identity",
  rulesVersion:1,
  prepare,
  validateSubmission,
  advance,
  projectForPlayer,
  shuffle,
  computeScores,
  publicReveal,
  CHAT_MS,GUESS_MS,REVEAL_MS,
  ALIASES,PROMPTS
};
