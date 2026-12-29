"use strict";

const {createHash} = require("node:crypto");
const {FieldValue,Timestamp} = require("firebase-admin/firestore");
const {HttpsError} = require("firebase-functions/v2/https");
const {authUid,roomIdValue} = require("../policy");
const {
  CATALOG_SCHEMA_VERSION,getGameDescriptor,validateActionEnvelope,GameContractError
} = require("./contracts");
const {
  SCHEMA_VERSION,TERMINAL_PHASES,LOBBY_PHASES,LOBBY_IDLE_MS,participantIds,
  requireParticipant,changeLobby,assertReadyToStart,assertTransition,
  validateTimer,validatePublicState,validatePhasePublicState,productionRules,publicSnapshot
} = require("./engine");

const SESSION_ID_PATTERN=/^[a-f0-9]{64}$/;
const REQUEST_ID_PATTERN=/^[a-zA-Z0-9_-]{16,80}$/;
const CREATE_KEYS=new Set(["roomId","gameId","mode","requestId"]);
const ACTION_KEYS=Object.freeze({
  join:new Set(["kind"]),
  set_ready:new Set(["kind","ready"]),
  set_game_count:new Set(["kind","gameCount"]),
  start:new Set(["kind"]),
  submit:new Set(["kind","choice"]),
  advance:new Set(["kind"]),
  cancel:new Set(["kind"])
});
const sha=value=>createHash("sha256").update(JSON.stringify(value)).digest("hex");
const {rememberContent}=require("./contentRotation");
const {prepareSettlement}=require("./recordService");
const nonemptyObject=value=>value!==null && typeof value==="object" &&
  !Array.isArray(value) && Object.getPrototypeOf(value)===Object.prototype;
const allowed=(obj,keys)=>nonemptyObject(obj)&&Object.keys(obj).every(k=>keys.has(k));

function parseCreate(value){
  if(!allowed(value,CREATE_KEYS) || Object.keys(value).length!==4){
    throw new HttpsError("invalid-argument","게임 생성 요청의 필드가 올바르지 않습니다.");
  }
  const roomId=roomIdValue(value.roomId);
  let game;
  try{game=getGameDescriptor(value.gameId);}catch(_){
    throw new HttpsError("invalid-argument","지원하지 않는 게임입니다.");
  }
  if(!game.modes.includes(value.mode) ||
    typeof value.requestId!=="string" ||
    !REQUEST_ID_PATTERN.test(value.requestId)){
    throw new HttpsError("invalid-argument","게임 모드 또는 요청 ID가 올바르지 않습니다.");
  }
  return {roomId,game,mode:value.mode,requestId:value.requestId};
}

function parseAction(value){
  let envelope;
  try{envelope=validateActionEnvelope(value);}catch(e){
    if(e instanceof GameContractError){
      throw new HttpsError("invalid-argument","게임 행동 요청의 필드가 올바르지 않습니다.");
    }
    throw e;
  }
  const payload=envelope.payload;
  if(typeof payload.kind!=="string" || !Object.hasOwn(ACTION_KEYS,payload.kind) ||
     !allowed(payload,ACTION_KEYS[payload.kind]) ||
     (payload.kind==="set_ready"&&typeof payload.ready!=="boolean") ||
     (payload.kind==="set_game_count" && (!Number.isSafeInteger(payload.gameCount) ||
       payload.gameCount<1 || payload.gameCount>5)) ||
     (payload.kind==="submit"&&!Object.hasOwn(payload,"choice"))){
    throw new HttpsError("invalid-argument","지원하지 않는 게임 행동 형식입니다.");
  }
  return envelope;
}

function validateSessionRef(value){
  if(!allowed(value,new Set(["roomId","sessionId"])) ||
     Object.keys(value).length!==2 ||
     typeof value.sessionId!=="string" || !SESSION_ID_PATTERN.test(value.sessionId)){
    throw new HttpsError("invalid-argument","게임 세션 참조가 올바르지 않습니다.");
  }
  return {roomId:roomIdValue(value.roomId),sessionId:value.sessionId};
}

function requireActive(room,member){
  if(!room.exists || room.get("status")!=="active" ||
     !member.exists || member.get("status")!=="active"){
    throw new HttpsError("permission-denied","활성화된 방 멤버만 게임을 이용할 수 있습니다.");
  }
}

function requireRoomOwner(room,uid){
  if(room.get("ownerId")!==uid){
    throw new HttpsError("permission-denied","방장만 게임을 시작하거나 취소할 수 있습니다.");
  }
}

function ensureValidSession(doc,env){
  if(!doc.exists)throw new HttpsError("not-found","게임 세션이 없습니다.");
  const session=doc.data();
  if(session.roomId!==env.roomId ||
     session.sessionId!==env.sessionId ||
     session.gameId!==env.gameId ||
     session.rulesVersion!==env.rulesVersion ||
     session.schemaVersion!==SCHEMA_VERSION){
    throw new HttpsError("failed-precondition","게임 규칙/데이터 버전이 일치하지 않습니다.");
  }
  return session;
}

function validatePrivateAssignments(map,ids){
  if(!nonemptyObject(map)||Object.keys(map).some(uid=>!ids.includes(uid))){
    throw new HttpsError("failed-precondition","역할 배정 대상이 올바르지 않습니다.");
  }
  for(const value of Object.values(map)){
    if(!nonemptyObject(value) || JSON.stringify(value).length>2000){
      throw new HttpsError("failed-precondition","비밀 역할 데이터가 올바르지 않습니다.");
    }
  }
  return map;
}

function requireServerState(d){
  if(!nonemptyObject(d)||JSON.stringify(d).length>2000){
    throw new HttpsError("failed-precondition","서버 전용 게임 상태가 올바르지 않습니다.");
  }
  return d;
}

function requireScoreResult(result,participants){
  if(!nonemptyObject(result)||!nonemptyObject(result.scoresByUid) ||
     Object.keys(result.scoresByUid).length!==participants.length ||
     Object.keys(result.scoresByUid).some(uid=>!participants.includes(uid))){
    throw new HttpsError("failed-precondition","점수 정산 대상이 올바르지 않습니다.");
  }
  for(const uid of participants){
    const score=result.scoresByUid[uid];
    if(!Number.isSafeInteger(score)||score<0||score>10000){
      throw new HttpsError("failed-precondition","서버 점수 계산값이 올바르지 않습니다.");
    }
  }
  return result.scoresByUid;
}

function submissionId(uid,round,phase){return sha([uid,round,phase]);}

// The game rule's round is a submission key (e.g. a liar revote). Each game
// in the series has its own private assignments, messages and settlement.
function freshLobby({roomId,sessionId,gameId,rulesVersion,mode,createdBy,createRequestId,
  ids,nowMillis,gameCount=1,gameNumber=1,seriesId=sessionId,previousSessionId=null}){
  return {
    schemaVersion:SCHEMA_VERSION,catalogSchemaVersion:CATALOG_SCHEMA_VERSION,
    roomId,sessionId,gameId,rulesVersion,mode,createdBy,createRequestId,
    gameCount,gameNumber,seriesId,previousSessionId,
    phase:"waiting",revision:0,round:1,
    phaseEndsAt:Timestamp.fromMillis(nowMillis+LOBBY_IDLE_MS),startedAt:null,settlementId:null,
    participants:Object.fromEntries(ids.map(id=>[id,{ready:false}])),submissionCount:0,
    publicState:{},createdAt:FieldValue.serverTimestamp(),updatedAt:FieldValue.serverTimestamp()
  };
}

async function seriesResult(tx,roomRef,session,scores){
  const gameNumber=session.gameNumber??1;
  const gameCount=session.gameCount??1;
  const seriesId=session.seriesId??session.sessionId;
  const info={seriesId,gameNumber,gameCount};
  if(gameNumber===1)return {...info,totalScores:scores};
  const priorRef=roomRef.collection("gameSessions").doc(session.previousSessionId);
  const previous=(await tx.get(priorRef.collection("results").doc("final"))).data();
  const ids=participantIds(session);
  const totals=previous?.totalScores;
  if(previous?.gameId!==session.gameId || previous.seriesId!==seriesId ||
      previous.gameNumber!==gameNumber-1 || previous.gameCount!==gameCount ||
      !nonemptyObject(totals) || Object.keys(totals).length!==ids.length ||
      ids.some(id=>!Number.isSafeInteger(totals[id]) || totals[id]<0 ||
        totals[id]>(gameNumber-1)*10000)){
    throw new HttpsError("failed-precondition","이전 판의 정산 정보를 확인할 수 없습니다.");
  }
  return {...info,totalScores:Object.fromEntries(ids.map(id=>[id,totals[id]+scores[id]]))};
}

function finishGame(tx,roomRef,session,ownerId,nowMillis){
  const number=session.gameNumber??1;
  const seriesId=session.seriesId??session.sessionId;
  let activeGameSessionId=null;
  if(number<(session.gameCount??1)){
    const next=sha(["series",seriesId,number+1]);
    const lobby=freshLobby({
      roomId:session.roomId,sessionId:next,gameId:session.gameId,
      rulesVersion:session.rulesVersion,mode:session.mode,createdBy:ownerId,
      createRequestId:next,ids:participantIds(session),nowMillis,seriesId,
      gameCount:session.gameCount,gameNumber:number+1,previousSessionId:session.sessionId
    });
    tx.create(roomRef.collection("gameSessions").doc(next),lobby);
    activeGameSessionId=next;
  }
  tx.update(roomRef,{activeGameSessionId});
  rememberCompletedSession(tx,roomRef,session,nowMillis);
}

function rememberCompletedSession(tx, roomRef, session, nowMillis) {
  if ((session.gameNumber??1) !== (session.gameCount??1)) return;
  const completedAt = Timestamp.fromMillis(nowMillis);
  for (const playerId of participantIds(session)) {
    tx.set(roomRef.collection("recentCompletedGameSessions").doc(playerId), {
      [session.gameId]: session.sessionId, completedAt
    }, {merge: true});
  }
}

async function createGameSession(db,request){
  const uid=authUid(request);
  const {roomId,game,mode,requestId}=parseCreate(request.data);
  const roomRef=db.collection("rooms").doc(roomId);
  const memberRef=roomRef.collection("members").doc(uid);
  const deletionRef=db.collection("accountDeletionJobs").doc(uid);
  const sessionId=sha([roomId,uid,requestId]);
  const sessionRef=roomRef.collection("gameSessions").doc(sessionId);
  return db.runTransaction(async tx=>{
    const [room,member,existing,deletion]=await Promise.all([
      tx.get(roomRef),tx.get(memberRef),tx.get(sessionRef),tx.get(deletionRef)
    ]);
    if(deletion.exists)throw new HttpsError("permission-denied","계정 삭제 요청 중에는 새 게임에 참여할 수 없습니다.");
    requireActive(room,member);
    requireRoomOwner(room,uid);
    if(existing.exists){
      const old=existing.data();
      if(old.createdBy!==uid || old.gameId!==game.id ||
         old.mode!==mode || old.createRequestId!==requestId){
        throw new HttpsError("already-exists","다른 게임 요청 ID와 충돌했습니다.");
      }
      return {roomId,sessionId,phase:old.phase,revision:old.revision,deduplicated:true};
    }
    const active=room.get("activeGameSessionId");
    if(typeof active==="string"&&active.length>0){
      const other=await tx.get(roomRef.collection("gameSessions").doc(active));
      // Old waiting sessions did not have phaseEndsAt. A host opening a new
      // game after the idle period can also reclaim those rooms.
      if(other.exists && LOBBY_PHASES.has(other.get("phase")) &&
         (other.get("phaseEndsAt")?.toMillis() ??
           (other.get("updatedAt")?.toMillis()+LOBBY_IDLE_MS))<=Date.now()){
        tx.update(other.ref,{phase:"cancelled",phaseEndsAt:null,revision:other.get("revision")+1,
          updatedAt:FieldValue.serverTimestamp()});
      }else if(!other.exists || !TERMINAL_PHASES.has(other.get("phase"))){
        throw new HttpsError("failed-precondition","이 방에서 이미 진행 중인 게임이 있습니다.");
      }
    }
    const newSession=freshLobby({
      roomId,sessionId,gameId:game.id,rulesVersion:game.rulesVersion,mode,
      createdBy:uid,createRequestId:requestId,ids:[uid],nowMillis:Date.now()
    });
    tx.create(sessionRef,newSession);
    tx.update(roomRef,{activeGameSessionId:sessionId});
    return {roomId,sessionId,phase:"waiting",revision:0,deduplicated:false};
  });
}

// Only independent operations may use the same snapshot. A roster change
// invalidates old readiness, and every phase/round has a new submission floor.
function acceptsRevision(session,uid,env){
  const revision=env.expectedRevision;
  if(revision===session.revision)return true;
  if(revision>session.revision)return false;
  const kind=env.payload.kind;
  if(kind==="submit"){
    return ["playing","voting"].includes(session.phase) &&
      Number.isSafeInteger(session.phaseRevision) && revision>=session.phaseRevision;
  }
  if(!LOBBY_PHASES.has(session.phase))return false;
  if(kind==="join")return revision>=(session.joinFloor??0);
  if(kind==="set_ready" && Object.hasOwn(session.participants,uid)){
    return revision>=Math.max(session.rosterRevision??session.revision,
      session.readyRevisions?.[uid]??0);
  }
  return false;
}

async function gameSessionAction(db,request,rules=productionRules,now=Date.now){
  const uid=authUid(request);
  const env=parseAction(request.data);
  const roomRef=db.collection("rooms").doc(env.roomId);
  const memberRef=roomRef.collection("members").doc(uid);
  const deletionRef=db.collection("accountDeletionJobs").doc(uid);
  const sessionRef=roomRef.collection("gameSessions").doc(env.sessionId);
  const receiptRef=sessionRef.collection("processedActions").doc(sha([uid,env.requestId]));
  const fingerprint=sha(env);
  return db.runTransaction(async tx=>{
    const [room,member,doc,receipt,deletion]=await Promise.all([
      tx.get(roomRef),tx.get(memberRef),tx.get(sessionRef),
      tx.get(receiptRef),tx.get(deletionRef)
    ]);
    if(deletion.exists)throw new HttpsError("permission-denied","계정 삭제 요청이 처리 중입니다.");
    requireActive(room,member);
    const session=ensureValidSession(doc,env);
    if(receipt.exists){
      if(receipt.get("actorUid")!==uid || receipt.get("fingerprint")!==fingerprint){
        throw new HttpsError("already-exists","요청 ID가 이미 다른 게임 행동에 사용되었습니다.");
      }
      return {...receipt.get("result"),deduplicated:true};
    }
    const kind=env.payload.kind;
    if(TERMINAL_PHASES.has(session.phase)){
      throw new HttpsError("failed-precondition","이미 종료된 게임입니다.");
    }
    if(!acceptsRevision(session,uid,env)){
      throw new HttpsError("aborted","게임 상태가 변경됐습니다. 최신 상태를 다시 불러오세요.");
    }
    if(room.get("activeGameSessionId")!==env.sessionId){
      throw new HttpsError("failed-precondition","현재 활성 게임 세션이 아닙니다.");
    }

    const nextRevision=session.revision+1;
    let changes={};
    let phase=session.phase;
    let extraWrites=[];
    let unchanged=false;
    const participants=participantIds(session);
    const timestamp=now();

    // Membership can change before the deadline sweep sees this session.
    // Read the whole roster atomically with the action and any settlement.
    let hasRevokedParticipant = false;
    if (["submit", "advance"].includes(kind) && !LOBBY_PHASES.has(session.phase)) {
      requireParticipant(session, uid);
      const members = await Promise.all(participants.map(playerId =>
        tx.get(roomRef.collection("members").doc(playerId))));
      hasRevokedParticipant = members.some(member =>
        !member.exists || member.get("status") !== "active");
    }

    let lastGuess=null;
    if (hasRevokedParticipant) {
      phase = session.phase === "reveal" && session.settlementId ? "finished" : "cancelled";
      changes = {phase, phaseEndsAt: null};
      extraWrites.push(() => tx.update(roomRef, {activeGameSessionId: null}));
      if (phase === "finished") {
        extraWrites.push(() => rememberCompletedSession(tx, roomRef, session, timestamp));
      }
    } else if(kind==="set_game_count"){
      requireRoomOwner(room,uid);
      if(!LOBBY_PHASES.has(session.phase) || (session.gameNumber??1)!==1){
        throw new HttpsError("failed-precondition","첫 판 대기실에서만 판 수를 바꿀 수 있습니다.");
      }
      if((session.gameCount??1)===env.payload.gameCount)unchanged=true;
      else{
        phase="waiting";
        changes={phase,gameCount:env.payload.gameCount,
          participants:Object.fromEntries(participants.map(id=>[id,{ready:false}])),
          rosterRevision:nextRevision,readyRevisions:{},
          phaseEndsAt:Timestamp.fromMillis(timestamp+LOBBY_IDLE_MS)};
      }
    } else if(kind==="join" || kind==="set_ready"){
      if(kind==="join" && session.gameNumber>1 && !participants.includes(uid)){
        throw new HttpsError("failed-precondition","첫 판에 참가한 멤버만 다음 판에 참여할 수 있습니다.");
      }
      const update=changeLobby(session,uid,kind,env.payload.ready);
      if(!update.changed)unchanged=true;
      else{
        phase=update.phase;
        changes={participants:update.participants,phase,
          phaseEndsAt:Timestamp.fromMillis(timestamp+LOBBY_IDLE_MS)};
        if(kind==="join")changes.rosterRevision=nextRevision;
        else changes.readyRevisions={...session.readyRevisions,[uid]:nextRevision};
      }
    }else if(kind==="cancel"){
      requireRoomOwner(room,uid);
      if(session.phase==="reveal" || session.settlementId){
        throw new HttpsError("failed-precondition","결과를 공개한 게임은 취소할 수 없습니다.");
      }
      phase="cancelled";
      changes={phase,phaseEndsAt:null};
      extraWrites.push(()=>tx.update(roomRef,{activeGameSessionId:null}));
    }else if(kind==="start"){
      requireRoomOwner(room,uid);
      assertReadyToStart(session);
      const checks=await Promise.all(participants.map(id=>
        tx.get(roomRef.collection("members").doc(id))));
      if(checks.some(s=>!s.exists||s.get("status")!=="active")){
        throw new HttpsError("failed-precondition","활성 멤버가 아닌 참가자가 있습니다.");
      }
      const rule=rules.require(session.gameId,session.rulesVersion);
      const historyRef=roomRef.collection("gameContentHistory").doc(session.gameId);
      const history=await tx.get(historyRef);
      const recent=history.get("keys")||[];
      const setup=rule.prepare({session,participants:[...participants],recent,nowMillis:timestamp});
      if(!nonemptyObject(setup)||!["assigning","playing","voting"].includes(setup.phase)){
        throw new HttpsError("failed-precondition","게임 시작 상태가 올바르지 않습니다.");
      }
      assertTransition(session.phase,setup.phase);
      validateTimer(setup.durationMs);
      const privateByUid=validatePrivateAssignments(setup.privateByUid||{},participants);
      const descriptor=getGameDescriptor(session.gameId,session.rulesVersion);
      if(descriptor.hasSecretAssignments &&
         Object.keys(privateByUid).length!==participants.length){
        throw new HttpsError("failed-precondition","모든 참가자의 비밀 역할이 배정되지 않았습니다.");
      }
      if(setup.contentKeys){
        const keys=rememberContent(session.gameId,recent,setup.contentKeys);
        extraWrites.push(()=>tx.set(historyRef,{keys}));
      }
      phase=setup.phase;
      changes={
        phase,phaseRevision:nextRevision,phaseEndsAt:Timestamp.fromMillis(timestamp+setup.durationMs),
        publicState:validatePhasePublicState(setup.publicState,phase),
        startedAt:Timestamp.fromMillis(timestamp),submissionCount:0
      };
      for(const [playerId,data] of Object.entries(privateByUid)){
        const personalRef=sessionRef.collection("privateAssignments").doc(playerId);
        extraWrites.push(()=>tx.create(personalRef,{
          ...{data},updatedAt:FieldValue.serverTimestamp()
        }));
      }
    }else if(kind==="submit"){
      requireParticipant(session,uid);
      if(!["playing","voting"].includes(session.phase)){
        throw new HttpsError("failed-precondition","이 단계에서는 제출할 수 없습니다.");
      }
      if(!session.phaseEndsAt || session.phaseEndsAt.toMillis()<=timestamp){
        throw new HttpsError("deadline-exceeded","제출 시간이 종료되었습니다.");
      }
      const submissionRef=sessionRef.collection("privateSubmissions")
        .doc(submissionId(uid,session.round,session.phase));
      const existing=await tx.get(submissionRef);
      if(existing.exists){
        throw new HttpsError("already-exists","이미 이 단계에 제출했습니다.");
      }
      const rule=rules.require(session.gameId,session.rulesVersion);
      const privateDoc=await tx.get(sessionRef.collection("privateAssignments").doc(uid));
      const personalData=privateDoc.exists?privateDoc.get("data"):null;
      const clean=requireServerState(rule.validateSubmission({
        session,actorUid:uid,choice:env.payload.choice,personalData
      }));
      changes={submissionCount:(session.submissionCount||0)+1};
      extraWrites.push(()=>tx.create(submissionRef,{
        actorUid:uid,round:session.round,phase:session.phase,
        data:clean,submittedAt:FieldValue.serverTimestamp()
      }));
      if(session.gameId==="identity" && session.phase==="voting" &&
         changes.submissionCount===participants.length)lastGuess=clean;
    }
    if(!hasRevokedParticipant && (kind==="advance" || lastGuess)){
      requireParticipant(session,uid);
      if(!session.phaseEndsAt || !["assigning","playing","voting","reveal"].includes(session.phase)){
        throw new HttpsError("failed-precondition","마감 가능한 단계가 아닙니다.");
      }
      const submissions={};
      const submissionsByRound={};
      const submissionsByPhase={};
      const submissionPhase=session.phase==="reveal"?"voting":session.phase;
      if(session.gameId==="liar" && ["voting","reveal"].includes(session.phase)){
        const keys=[];
        for(let round=1;round<=session.round;round++){
          submissionsByRound[round]={};
          for(const playerId of participants)keys.push([round,playerId]);
        }
        const docs=await Promise.all(keys.map(([round,playerId])=>
          tx.get(sessionRef.collection("privateSubmissions")
            .doc(submissionId(playerId,round,"voting")))));
        docs.forEach((snap,index)=>{
          if(snap.exists){
            const [round,playerId]=keys[index];
            submissionsByRound[round][playerId]=snap.get("data");
          }
        });
        Object.assign(submissions,submissionsByRound[session.round]);
      }else if(session.gameId==="balance" &&
         ["playing","voting","reveal"].includes(session.phase)){
        const phases=session.phase==="playing"?["playing"]:["playing","voting"];
        for(const subPhase of phases){
          submissionsByPhase[subPhase]={};
          const docs=await Promise.all(participants.map(playerId=>
            tx.get(sessionRef.collection("privateSubmissions")
              .doc(submissionId(playerId,session.round,subPhase)))));
          docs.forEach((snap,index)=>{
            if(snap.exists)submissionsByPhase[subPhase][participants[index]]=snap.get("data");
          });
        }
        Object.assign(submissions,submissionsByPhase[submissionPhase]||{});
      }else if(["playing","voting"].includes(submissionPhase)){
        const docs=await Promise.all(participants.map(playerId=>
          tx.get(sessionRef.collection("privateSubmissions")
            .doc(submissionId(playerId,session.round,submissionPhase)))));
        docs.forEach((snap,index)=>{
          if(snap.exists)submissions[participants[index]]=snap.get("data");
        });
      }
      // Firestore reads precede writes. Include the validated final guess in
      // this same transaction, so no client or scheduler handoff is required.
      if(lastGuess)submissions[uid]=lastGuess;
      const guessSubmitted=session.gameId==="liar" && session.phase==="voting" &&
        session.publicState?.notice==="guess" &&
        Object.values(submissions).some(value=>typeof value?.topicChoice==="string");
      const allSubmitted=(["playing","voting"].includes(session.phase) &&
        participants.length>0 && Object.keys(submissions).length===participants.length) ||
        guessSubmitted;
      if(session.phaseEndsAt.toMillis()>timestamp && !allSubmitted){
        throw new HttpsError("failed-precondition","게임 단계의 제한 시간이 남아 있습니다.");
      }
      const assignments={};
      const memberNames={};
      if((["identity","liar","balance"].includes(session.gameId) &&
         ["voting","reveal"].includes(session.phase)) ||
         (session.gameId==="forbidden" &&
          ["playing","reveal"].includes(session.phase))){
        const [secrets,members]=await Promise.all([
          Promise.all(participants.map(playerId=>
            tx.get(sessionRef.collection("privateAssignments").doc(playerId)))),
          Promise.all(participants.map(playerId=>
            tx.get(roomRef.collection("members").doc(playerId))))
        ]);
        secrets.forEach((secret,index)=>{
          if(secret.exists)assignments[participants[index]]=secret.get("data");
        });
        members.forEach((member,index)=>{
          memberNames[participants[index]]=member.exists?member.get("displayName"):"멤버";
        });
      }
      const rule=rules.require(session.gameId,session.rulesVersion);
      const moved=rule.advance({
        session,submissions,submissionsByRound,submissionsByPhase,
        assignments,memberNames,nowMillis:timestamp
      });
      if(!nonemptyObject(moved)||typeof moved.phase!=="string"){
        throw new HttpsError("failed-precondition","게임 전이 응답이 잘못되었습니다.");
      }
      assertTransition(session.phase,moved.phase);
      const nextRound=moved.round===undefined?session.round:moved.round;
      if(!Number.isSafeInteger(nextRound)||nextRound<session.round||
         nextRound>99||nextRound>session.round+1||
         (moved.phase===session.phase && nextRound===session.round)){
        throw new HttpsError("failed-precondition","게임 라운드 전이가 올바르지 않습니다.");
      }
      phase=moved.phase;
      changes={phase,phaseRevision:nextRevision,round:nextRound,publicState:validatePhasePublicState(moved.publicState,phase),
        submissionCount:0};
      const settlementId=sha([env.roomId,env.sessionId,"final",session.rulesVersion]);
      // A session revealed before this rollout may still require settlement
      // on finish. Newly revealed games write the ledger before showing scores.
      if(phase==="reveal" || (phase==="finished" && !session.settlementId)){
        if(session.settlementId)throw new HttpsError("failed-precondition","이미 정산된 게임입니다.");
        const scores=requireScoreResult(moved,participants);
        const cumulative=await seriesResult(tx,roomRef,session,scores);
        const guessesByUid={};
        if(session.gameId==="identity"){
          const aliases=Object.fromEntries(participants.map(id=>[assignments[id].alias,id]));
          for(const id of participants){
            const matches=submissions[id]?.matches;
            if(matches)guessesByUid[id]=Object.fromEntries(Object.entries(matches)
              .map(([alias,target])=>[alias,aliases[alias]===target]));
          }
        }
        const settle=await prepareSettlement(tx,roomRef,{
          gameId:session.gameId,sessionId:env.sessionId,settlementId,
          scoreByUid:scores,guessesByUid,participants,nowMillis:timestamp
        });
        extraWrites.push(settle);
        changes.settlementId=settlementId;
        extraWrites.push(()=>tx.create(sessionRef.collection("results").doc("final"),{
          settlementId,gameId:session.gameId,rulesVersion:session.rulesVersion,
          scoresByUid:scores,...cumulative,createdAt:FieldValue.serverTimestamp()
        }));
      }
      if(phase==="finished"){
        if(session.settlementId && session.settlementId!==settlementId){
          throw new HttpsError("failed-precondition","정산 기록이 일치하지 않습니다.");
        }
        changes.phaseEndsAt=null;
        if(session.settlementId)changes.publicState=session.publicState;
        extraWrites.push(()=>finishGame(tx,roomRef,session,room.get("ownerId"),timestamp));
      }else{
        validateTimer(moved.durationMs);
        changes.phaseEndsAt=Timestamp.fromMillis(timestamp+moved.durationMs);
      }
    }
    if(!unchanged){
      changes.revision=nextRevision;
      changes.updatedAt=FieldValue.serverTimestamp();
      tx.update(sessionRef,changes);
    }
    for(const write of extraWrites)write();
    const response={roomId:env.roomId,sessionId:env.sessionId,
      phase,revision:unchanged?session.revision:nextRevision};
    tx.create(receiptRef,{
      actorUid:uid,fingerprint,kind,result:response,
      createdAt:FieldValue.serverTimestamp()
    });
    return {...response,deduplicated:false};
  });
}

// All public/private game reads use a single authorization snapshot.
async function readAuthorizedGame(db,roomRef,uid,read){
  return db.runTransaction(async tx=>{
    const [room,member,deletion]=await Promise.all([
      tx.get(roomRef),tx.get(roomRef.collection("members").doc(uid)),
      tx.get(db.collection("accountDeletionJobs").doc(uid))
    ]);
    if(deletion.exists)throw new HttpsError("permission-denied","계정 삭제 요청 중에는 게임에 접근할 수 없습니다.");
    requireActive(room,member);
    return read(tx,room);
  },{readOnly:true});
}

async function getMyGameSession(db,request,rules=productionRules){
  const uid=authUid(request);
  const {roomId,sessionId}=validateSessionRef(request.data);
  const roomRef=db.collection("rooms").doc(roomId);
  const sessionRef=roomRef.collection("gameSessions").doc(sessionId);
  return readAuthorizedGame(db,roomRef,uid,async tx=>{
  const snapshot=await tx.get(sessionRef);
  if(!snapshot.exists)throw new HttpsError("not-found","게임 세션이 없습니다.");
  const session=snapshot.data();
  if(session.schemaVersion!==SCHEMA_VERSION){
    throw new HttpsError("failed-precondition","업데이트가 필요한 세션 데이터입니다.");
  }
  requireParticipant(session,uid);
  let personal=null;
  if(rules.supported(session.gameId,session.rulesVersion)){
    const rule=rules.require(session.gameId,session.rulesVersion);
    const doc=await tx.get(sessionRef.collection("privateAssignments").doc(uid));
    const personalData=doc.exists?doc.get("data"):null;
    if(session.gameId==="forbidden" && !LOBBY_PHASES.has(session.phase) &&
       !TERMINAL_PHASES.has(session.phase)){
      const ids=participantIds(session);
      const snaps=await Promise.all(ids.map(playerId=>
        tx.get(sessionRef.collection("privateAssignments").doc(playerId))));
      const assignments=Object.fromEntries(ids.map((playerId,index)=>
        [playerId,snaps[index].exists?snaps[index].get("data"):null]));
      personal=rule.projectForPlayer({session,actorUid:uid,personalData,assignments});
    }else{
      personal=rule.projectForPlayer({session,actorUid:uid,personalData});
    }
    if(personal!==null&&!nonemptyObject(personal)){
      throw new HttpsError("internal","게임 개인 상태가 잘못되었습니다.");
    }
    if(session.settlementId && ["reveal","finished"].includes(session.phase)){
      // Only the participant's own score and per-alias verdicts. Neither guesses
      // nor the identities they selected are included in the shared snapshot.
      const stats=await tx.get(roomRef.collection("playerStats").doc(uid).collection("games").doc(sessionId));
      if(stats.exists && stats.get("gameId")===session.gameId){
        const result={rawScore:stats.get("rawScore"),seasonPoints:stats.get("seasonPoints")};
        if(session.gameId==="identity"){
          result.verdicts=stats.get("verdicts")??null;
          personal={...personal,submitted:result.verdicts!==null};
        }
        // Cumulative scores become visible with the finished result only.
        if(session.phase==="finished"){
          const final=await tx.get(sessionRef.collection("results").doc("final"));
          if(final.exists && final.get("settlementId")===session.settlementId){
            const totals=final.get("totalScores") ??
              ((session.gameNumber??1)===1 ? final.get("scoresByUid") : null);
            if(totals)result.totalScores=totals;
          }
        }
        personal={...personal,result};
      }
    }
    if(personal!==null && (session.phase==="voting" ||
       (session.gameId==="balance"&&session.phase==="playing"))){
      const vote=await tx.get(sessionRef.collection("privateSubmissions")
        .doc(submissionId(uid,session.round,session.phase)));
      personal={...personal,submitted:vote.exists};
      if(session.gameId==="balance"){
        const own=await tx.get(sessionRef.collection("privateSubmissions")
          .doc(submissionId(uid,session.round,"playing")));
        personal={...personal,ownChoice:own.exists?own.get("data.ownChoice"):null};
      }
    }
  }
  return {public:publicSnapshot(session),personal};
  });
}

async function findActiveGameSession(db,request){
  const uid=authUid(request);
  if(!allowed(request.data,new Set(["roomId"])) ||
     Object.keys(request.data).length!==1){
    throw new HttpsError("invalid-argument","방 ID만 전달해야 합니다.");
  }
  const roomId=roomIdValue(request.data.roomId);
  const roomRef=db.collection("rooms").doc(roomId);
  return readAuthorizedGame(db,roomRef,uid,async(tx,room)=>{
  const sessionId=room.get("activeGameSessionId");
  if(typeof sessionId!=="string" || !SESSION_ID_PATTERN.test(sessionId)){
    return {sessionId:null};
  }
  const doc=await tx.get(roomRef.collection("gameSessions").doc(sessionId));
  if(!doc.exists){
    throw new HttpsError("failed-precondition","활성 게임 정보를 확인할 수 없습니다.");
  }
  const session=doc.data();
  if(session.roomId!==roomId || TERMINAL_PHASES.has(session.phase)){
    return {sessionId:null};
  }
  if(session.schemaVersion!==SCHEMA_VERSION){
    throw new HttpsError("failed-precondition","게임 데이터 버전을 갱신해 주세요.");
  }
  return {sessionId,gameId:session.gameId,phase:session.phase,
    revision:session.revision,joined:Object.hasOwn(session.participants||{},uid)};
  });
}

async function findRecentCompletedGameSession(db,request){
  const uid=authUid(request);
  if(!allowed(request.data,new Set(["roomId","gameId"]))||
     Object.keys(request.data).length!==2||
     !["identity","liar","forbidden","balance"].includes(request.data.gameId)){
    throw new HttpsError("invalid-argument","지원하지 않는 완료 게임 조회입니다.");
  }
  const roomId=roomIdValue(request.data.roomId);
  const roomRef=db.collection("rooms").doc(roomId);
  return readAuthorizedGame(db,roomRef,uid,async tx=>{
  const pointer=await tx.get(roomRef.collection("recentCompletedGameSessions").doc(uid));
  const id=pointer.exists?pointer.get(request.data.gameId):null;
  if(typeof id!=="string"||!SESSION_ID_PATTERN.test(id))return {sessionId:null};
  const doc=await tx.get(roomRef.collection("gameSessions").doc(id));
  if(!doc.exists||doc.get("gameId")!==request.data.gameId||
     doc.get("phase")!=="finished"||
     !Object.hasOwn(doc.get("participants")||{},uid)){
    return {sessionId:null};
  }
  return {sessionId:id};
  });
}

async function cancelRevokedDueSession(db,roomRef,sessionRef,nowMillis){
  return db.runTransaction(async tx=>{
    const [room,doc]=await Promise.all([tx.get(roomRef),tx.get(sessionRef)]);
    if(!doc.exists || TERMINAL_PHASES.has(doc.get("phase")) ||
       !doc.get("phaseEndsAt") || doc.get("phaseEndsAt").toMillis()>nowMillis){
      return {status:"skipped"};
    }
    const currentActiveRoom=room.exists && room.get("status")==="active" &&
      room.get("activeGameSessionId")===sessionRef.id;
    if(currentActiveRoom && !LOBBY_PHASES.has(doc.get("phase"))){
      const ids=participantIds(doc.data());
      const members=await Promise.all(ids.map(uid=>
        tx.get(roomRef.collection("members").doc(uid))));
      if(ids.length>0 && members.every(member=>
        member.exists && member.get("status")==="active")){
        return {status:"still-active"};
      }
    }
    const settled=doc.get("phase")==="reveal" && !!doc.get("settlementId");
    tx.update(sessionRef,{
      phase:settled?"finished":"cancelled",phaseEndsAt:null,revision:doc.get("revision")+1,
      updatedAt:FieldValue.serverTimestamp()
    });
    if(room.exists && room.get("activeGameSessionId")===sessionRef.id){
      tx.update(roomRef,{activeGameSessionId:null});
    }
    if (settled) {
      rememberCompletedSession(tx, roomRef, doc.data(), nowMillis);
    }
    return {status:settled?"advanced":"cancelled"};
  });
}

/**
 * Server-only scheduled sweep. A synthetic authenticated action is constructed
 * exclusively from Firestore-verified active participants, never from client input.
 * One stage is advanced per due session. Firestore transactions protect duplicate runs.
 */
async function expireDueGameSessions(db,rules=productionRules,now=Date.now){
  const timestamp=now();
  const due=await db.collectionGroup("gameSessions")
    .where("phaseEndsAt","<=",Timestamp.fromMillis(timestamp))
    .orderBy("phaseEndsAt")
    .limit(40).get();
  const counts={advanced:0,cancelled:0,skipped:0};
  for(const document of due.docs){
    const session=document.data();
    const path=document.ref.path.split("/");
    if(path.length!==4 || path[0]!=="rooms" || path[2]!=="gameSessions" ||
       !SESSION_ID_PATTERN.test(path[3]) || session.sessionId!==path[3] ||
       session.roomId!==path[1] || TERMINAL_PHASES.has(session.phase)){
      counts.skipped++;
      continue;
    }
    const roomRef=db.collection("rooms").doc(path[1]);
    const ids=participantIds(session);
    const room=await roomRef.get();
    if(LOBBY_PHASES.has(session.phase) || !room.exists || room.get("status")!=="active" ||
       room.get("activeGameSessionId")!==path[3] || !ids.length){
      const outcome=await cancelRevokedDueSession(db,roomRef,document.ref,timestamp);
      counts[["cancelled","advanced"].includes(outcome.status)?outcome.status:"skipped"]++;
      continue;
    }
    const members=await Promise.all(ids.map(uid=>
      roomRef.collection("members").doc(uid).get()));
    if(members.some(member=>!member.exists||member.get("status")!=="active")){
      const outcome=await cancelRevokedDueSession(db,roomRef,document.ref,timestamp);
      counts[["cancelled","advanced"].includes(outcome.status)?outcome.status:"skipped"]++;
      continue;
    }
    const actorUid=ids[0];
    const requestId=sha(["deadline-sweep",path[3],session.revision,session.phase]);
    try{
      const moved=await gameSessionAction(db,{auth:{uid:actorUid},data:{
        roomId:path[1],sessionId:path[3],gameId:session.gameId,
        rulesVersion:session.rulesVersion,expectedRevision:session.revision,
        requestId,payload:{kind:"advance"}
      }},rules,now);
      if (moved.deduplicated) counts.skipped++;
      else if (moved.phase === "cancelled") counts.cancelled++;
      else counts.advanced++;
    }catch(error){
      if(["aborted","failed-precondition","permission-denied"].includes(error?.code)){
        counts.skipped++;
      }else{
        throw error;
      }
    }
  }
  return counts;
}

module.exports={
  parseCreate,parseAction,validateSessionRef,submissionId,
  createGameSession,gameSessionAction,getMyGameSession,findActiveGameSession,
  expireDueGameSessions,cancelRevokedDueSession,findRecentCompletedGameSession
};
