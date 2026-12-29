package com.hebi.talksullae

import com.hebi.talksullae.game.online.GameReadError

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.ListenerRegistration
import com.hebi.talksullae.firebase.CloudMember
import com.hebi.talksullae.game.online.GameLobbyPlayer
import com.hebi.talksullae.game.core.GameMode
import com.hebi.talksullae.game.core.GamePhase
import com.hebi.talksullae.game.core.GameSessionView
import com.hebi.talksullae.game.online.IdentityChatMessage
import com.hebi.talksullae.game.online.IdentityChatPage
import com.hebi.talksullae.game.online.LiarChatMessage
import com.hebi.talksullae.game.online.LiarChatPage
import com.hebi.talksullae.game.online.OnlineGameSessionRepository
import com.hebi.talksullae.game.online.OnlineGameSnapshot

internal class CaptureGameRepository(
    private val roomId: String,
    private val people: List<CloudMember>,
    private val id: String,
    private val phase: GamePhase,
    private val role: String = "citizen",
    private val guess: Boolean = false,
    private val eliminated: Boolean = false,
    private val submitted: Boolean = false,
    private val gameNumber: Int = 1,
    private val gameCount: Int = 1,
    private val totals: List<Int>? = null,
    private val sessionId: String = "c".repeat(64)
):OnlineGameSessionRepository {
    private val deadline=System.currentTimeMillis()+180000L
    private fun snapshot():OnlineGameSnapshot {
        val terminal=phase==GamePhase.FINISHED||phase==GamePhase.REVEAL
        val public:Map<String,Any> = when(id){
            "identity"-> if(terminal)mapOf("publishedResult" to "고양이 = 민지 (300점)\n토끼 = 지훈 (100점)\n부엉이 = 수빈 (120점)\n여우 = 도윤 (120점)")
                else mapOf("prompt" to "우리 중 여행 계획을 가장 잘 세울 사람은?","options" to listOf("고양이","토끼","부엉이","여우"))
            "liar"-> if(terminal)mapOf("publishedResult" to "라이어: 도윤\n승리: 일반 참가자")
                else if(phase==GamePhase.VOTING)mapOf("notice" to if(guess)"guess" else "vote",
                    "prompt" to if(guess)"마지막 주제를 추리하세요." else "라이어를 지목해 주세요.",
                    "options" to if(guess)listOf("여행","영화","치킨","커피") else people.map{it.uid})
                else mapOf("prompt" to "서로 힌트를 주고받으세요.")
            "forbidden"->if(terminal)mapOf("publishedResult" to "생존: 민지, 수빈\n탈락: 지훈",
                "eliminatedUids" to listOf("friend1"))
                else mapOf("prompt" to "친구의 금지어를 유도하세요.","eliminatedUids" to if(eliminated)listOf("owner") else emptyList<String>())
            else-> if(terminal)mapOf("publishedResult" to "A: 평생 여름 (2명)\nB: 평생 겨울 (2명)")
                else mapOf("prompt" to "둘 중 하나를 선택하세요.","options" to listOf("평생 여름","평생 겨울"),
                    "notice" to if(phase==GamePhase.PLAYING)"choose" else "predict")
        }
        return OnlineGameSnapshot(
            session=GameSessionView(roomId,sessionId,id,1,phase,1L,1,if(terminal)null else deadline),
            mode=GameMode.REALTIME,
            participants=people.map{GameLobbyPlayer(it.uid,phase!=GamePhase.WAITING||it.uid=="owner")},
            publicState=public,fromCache=false,gameNumber=gameNumber,gameCount=gameCount)
    }
    override fun watchSession(roomId:String,sessionId:String,onResult:(OnlineGameSnapshot?)->Unit,onError: (GameReadError)->Unit):ListenerRegistration {
        onResult(snapshot());return ListenerRegistration {}
    }
    override fun watchIdentityMessages(roomId:String,sessionId:String,onPage:(IdentityChatPage)->Unit,onError: (GameReadError)->Unit):ListenerRegistration {
        val now=System.currentTimeMillis()
        onPage(IdentityChatPage(listOf(IdentityChatMessage("one","토끼","나는 즉흥 여행이 좋아.",now-90000),
            IdentityChatMessage("two","부엉이","계획이 있어야 편하지!",now-60000),
            IdentityChatMessage("three","여우","나는 둘 다 괜찮아.",now-30000),
            IdentityChatMessage("four","고양이","나는 미리 계획하는 게 좋아!",now-15000)),null,false))
        return ListenerRegistration {}
    }
    override fun watchLiarMessages(roomId:String,sessionId:String,onPage:(LiarChatPage)->Unit,onError: (GameReadError)->Unit):ListenerRegistration {
        val now=System.currentTimeMillis()
        onPage(LiarChatPage(listOf(LiarChatMessage("one","friend1","아침에 꼭 필요한 것 같아.",now-60000),
            LiarChatMessage("two","friend2","나는 따뜻한 게 더 좋아.",now-30000)),null,false))
        return ListenerRegistration {}
    }
    override suspend fun loadOlderIdentityMessages(roomId:String,sessionId:String,cursor:DocumentSnapshot)=IdentityChatPage(emptyList(),null,false)
    override suspend fun loadOlderLiarMessages(roomId:String,sessionId:String,cursor:DocumentSnapshot)=LiarChatPage(emptyList(),null,false)
    override suspend fun sendIdentityMessage(roomId:String,sessionId:String,requestId:String,text:String):String=error("capture only")
    override suspend fun findActiveSession(roomId:String):String?=sessionId
    override suspend fun createSession(roomId:String,gameId:String,mode:String,requestId:String)=sessionId
    override suspend fun submitAction(roomId:String,sessionId:String,gameId:String,rulesVersion:Int,revision:Long,requestId:String,action:Map<String,Any>)=revision+1
    override suspend fun restoreMySession(roomId:String,sessionId:String):Pair<OnlineGameSnapshot,Map<*,*>?> =
        snapshot() to if (totals != null && phase == GamePhase.FINISHED) {
            require(totals.size == people.size)
            val result = mapOf(
                "totalScores" to people.map { it.uid }.zip(totals).toMap(),
                "rawScore" to when (id) { "identity" -> 300; "forbidden" -> 100; else -> 120 },
                "seasonPoints" to if (id == "identity") 106 else 115
            )
            mapOf("result" to if (id == "identity") result + ("verdicts" to
                mapOf("토끼" to true, "부엉이" to true, "여우" to true)) else result)
        } else when(id){
            "identity"->if(phase==GamePhase.FINISHED || phase==GamePhase.REVEAL)
                mapOf("submitted" to true,"result" to mapOf(
                    "rawScore" to 300,"seasonPoints" to 106,
                    "verdicts" to mapOf("토끼" to true,"부엉이" to true,"여우" to true)))
                else mapOf("alias" to "고양이","submitted" to submitted)
            "liar"->if(role=="liar")mapOf("role" to role,"submitted" to submitted) else mapOf("role" to role,"topic" to "커피","submitted" to submitted)
            "forbidden"->mapOf("otherWords" to listOf(mapOf("uid" to "friend1","word" to "커피"),mapOf("uid" to "friend2","word" to "여행")),"eliminated" to eliminated)
            else->mapOf("submitted" to submitted,"ownChoice" to if(submitted)"A" else null)
        }
}
