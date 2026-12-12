"use strict";

const {createHash,randomInt}=require("node:crypto");

// Content keys never leave the server-only room subcollection. Key by value
// rather than index so editorial reordering does not invalidate room history.
function contentKey(value){
  return createHash("sha256").update(JSON.stringify(value)).digest("hex");
}

function freshPool(values,recent=[],needed=1){
  const used=new Set(recent);
  const fresh=values.filter(value=>!used.has(contentKey(value)));
  return fresh.length>=needed?fresh:values;
}

function rememberContent(gameId,recent,selected){
  return [...new Set([...selected,...recent])].slice(0,gameId==="forbidden"?30:8);
}

// Keep the original eight choices and randomize the position of the answer.
function guessOptions(topics,answer,random=randomInt){
  const others=topics.filter(item=>item!==answer);
  const choices=[];
  while(choices.length<7)choices.push(others.splice(random(others.length),1)[0]);
  choices.splice(random(8),0,answer);
  return choices;
}

module.exports={contentKey,freshPool,rememberContent,guessOptions};
