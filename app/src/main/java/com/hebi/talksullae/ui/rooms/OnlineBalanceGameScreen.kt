package com.hebi.talksullae.ui.rooms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hebi.talksullae.design.ContentCard
import com.hebi.talksullae.design.PrimaryAction
import com.hebi.talksullae.firebase.CloudMember
import com.hebi.talksullae.game.core.GamePhase
import com.hebi.talksullae.game.online.BalanceGameViewModel
import com.hebi.talksullae.game.online.FirestoreOnlineGameSessionRepository
import com.hebi.talksullae.game.online.OnlineGameSessionRepository
import kotlinx.coroutines.delay
import kotlin.math.max

@Composable
internal fun OnlineBalanceGameHost(
    uid:String,roomId:String,roomName:String,ownerId:String,
    members:List<CloudMember>,onBack:()->Unit,
    repository:OnlineGameSessionRepository?=null,
    onRecords: (() -> Unit)? = null,
    roomAccessConfirmed: Boolean = true,
    roomActiveSessionId: String? = null,
    onResumeGame: ((String) -> Unit)? = null
){
    val repo=remember(repository){repository?:FirestoreOnlineGameSessionRepository()}
    val factory=remember(repo){
        object:ViewModelProvider.Factory{
            @Suppress("UNCHECKED_CAST")
            override fun <T:ViewModel> create(modelClass:Class<T>):T =
                BalanceGameViewModel(repo) as T
        }
    }
    val vm:BalanceGameViewModel=viewModel(key="balance-$uid-$roomId",factory=factory)
    DisposableEffect(vm,uid,roomId){
        vm.start(roomId,uid)
        onDispose{vm.stop()}
    }
    DisposableEffect(vm, roomAccessConfirmed) {
        vm.setRoomAccessConfirmed(roomAccessConfirmed)
        onDispose {}
    }
    if (!roomAccessConfirmed) {
        RoomConnectionPending(onBack)
        return
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val session=state.session
    val phase=session?.session?.phase
    val member=session?.participants?.any{it.uid==uid}?:false
    val names=members.associate{it.uid to it.name}
    val options=(session?.publicState?.get("options") as? List<*>)
        ?.mapNotNull{it as? String}.orEmpty()
    val mode=session?.mode?.wireValue
    var asyncMode by remember(session?.session?.sessionId) {
        mutableStateOf(mode == "async")
    }
    var choice by remember(session?.session?.sessionId,phase){mutableStateOf("")}
    var target by remember(session?.session?.sessionId,phase){mutableStateOf("")}
    var prediction by remember(session?.session?.sessionId,phase){mutableStateOf("")}
    var now by remember {mutableLongStateOf(System.currentTimeMillis())}
    val deadline=session?.session?.deadlineEpochMillis
        ?.takeUnless { phase == GamePhase.WAITING || phase == GamePhase.READY }
    LaunchedEffect(deadline){
        while(deadline!=null){
            now=System.currentTimeMillis()
            delay(1000)
        }
    }
    val remaining=deadline?.let{max(0L,(it-now+999L)/1000L)}
    RequestDueGameAdvance(repo, state.session, uid, remaining)
    val pageScroll = rememberScrollState()
    LaunchedEffect(session?.session?.sessionId, phase) {
        if (phase == GamePhase.FINISHED || phase == GamePhase.WAITING) pageScroll.scrollTo(0)
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(pageScroll).imePadding()
            .padding(horizontal=16.dp,vertical=12.dp).testTag("balance-game-host"),
        verticalArrangement=Arrangement.spacedBy(12.dp)
    ){
        Row(Modifier.fillMaxWidth()){
            Text("밸런스 예측 · $roomName",Modifier.weight(1f),
                style=MaterialTheme.typography.titleLarge)
            TextButton(onClick=onBack){Text("게임 목록")}
        }
        if (phase == null) Text("내 A/B 선택을 제출한 뒤 다른 친구의 선택을 예측합니다.")
        if(state.loading)CircularProgressIndicator()
        state.error?.let{Text(it,color=MaterialTheme.colorScheme.error)}
        if (phase != GamePhase.FINISHED) state.personalError?.let{
            Text(it,color=MaterialTheme.colorScheme.error)
            TextButton(onClick=vm::refreshPersonal,
                modifier=Modifier.testTag("balance-personal-retry")){
                Text("나의 선택 다시 확인")
            }
        }
        state.info?.let{Text(it)}
        if (state.pending != null && !state.busy && !state.reconnecting){
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                TextButton(onClick=vm::retryAction){Text("같은 요청 재시도")}
                TextButton(onClick=vm::discardFailedAction){Text("서버 상태 다시 확인")}
            }
        }
        @Composable fun ModeChoice() {
            Text("게임 방식")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { asyncMode = false },
                    enabled = !state.busy,
                    modifier = Modifier.testTag("balance-mode-realtime")
                ) {
                    Text("실시간" + if (!asyncMode) " · 선택됨" else "")
                }
                OutlinedButton(
                    onClick = { asyncMode = true },
                    enabled = !state.busy,
                    modifier = Modifier.testTag("balance-mode-async")
                ) {
                    Text("비동기" + if (asyncMode) " · 선택됨" else "")
                }
            }
        }
        if (uid == ownerId && !state.loading && !state.otherGameActive && !state.reconnecting &&
            (session == null || phase == GamePhase.CANCELLED)) ModeChoice()
        RoomGameUpdates(
            roomId, roomActiveSessionId, session,
            waiting = session == null && !state.loading && !state.reconnecting && !state.busy,
            otherGameActive = state.otherGameActive && !state.reconnecting,
            repository = repo, refresh = vm::refresh, onResume = onResumeGame
        )
        if (state.reconnecting) {
            Text("게임 연결을 복구하고 있습니다. 연결되면 진행 중인 게임이 다시 표시됩니다.")
        } else if (state.otherGameActive) {
            Text("다른 게임이 진행 중입니다. 해당 게임 종료 후 시작해 주세요.")
            OutlinedButton(onClick=vm::refresh){Text("게임 다시 확인")}
        }else if(!state.loading&&session==null){
            Text("진행 중인 밸런스 게임이 없습니다.")
            if(uid==ownerId){
                PrimaryAction("새 밸런스 게임 만들기",onClick={vm.create(asyncMode)},
                    enabled=!state.busy,modifier=Modifier.fillMaxWidth()
                        .testTag("balance-create"))
            }else Text("방장이 게임을 만들면 참여할 수 있습니다.")
            OutlinedButton(onClick=vm::refresh,modifier=Modifier.fillMaxWidth()
                .testTag("balance-refresh")){Text("게임 다시 확인")}
        }
        if(session!=null){
            if (phase != GamePhase.FINISHED) GamePhasePanel(
                "${gamePhaseLabel(phase)} · ${session.gameProgress} · ${if(mode=="async")"비동기" else "실시간"}",
                remaining,
                if (session.fromCache) "캐시 상태입니다. 서버 연결을 확인해 주세요." else null
            )
            if(phase==GamePhase.WAITING||phase==GamePhase.READY){
                GameCountPicker(session, owner = uid == ownerId, enabled = !state.busy && state.pending == null) {
                    vm.action("set_game_count", mapOf("gameCount" to it))
                }
                Text("참가 ${session.participants.size}명 · 최소 2명, 최대 10명")
                Text("참가·준비 변경 없이 24시간이 지나면 대기실이 닫힙니다.", style = MaterialTheme.typography.bodySmall)
                Text(lobbyReadinessLabel(session.participants.size, session.participants.count { it.ready }, 2, phase, session.fromCache),
                    style = MaterialTheme.typography.bodySmall)
                session.participants.forEach{player->
                    Row(Modifier.fillMaxWidth()){
                        Text(names[player.uid]?:"친구",Modifier.weight(1f))
                        Text(if(player.ready)"준비 완료" else "준비 중")
                    }
                }
                if (!member && session.gameNumber > 1) {
                    Text("첫 판에 참가한 멤버만 이어서 플레이할 수 있어요.")
                } else if (!member) {
                    PrimaryAction("게임 참가",onClick={vm.action("join")},
                        enabled=!state.busy&&state.pending==null,
                        modifier=Modifier.fillMaxWidth().testTag("balance-join"))
                }else{
                    val ready=session.participants.first{it.uid==uid}.ready
                    PrimaryAction(if(ready)"준비 취소" else "준비 완료",
                        onClick={vm.action("set_ready",mapOf("ready" to !ready))},
                        enabled=!state.busy&&state.pending==null,
                        modifier=Modifier.fillMaxWidth().testTag("balance-ready"))
                }
                if(uid==ownerId){
                    PrimaryAction("밸런스 게임 시작",onClick={vm.action("start")},
                        enabled = phase == GamePhase.READY && !session.fromCache && !state.busy&&state.pending==null,
                        modifier=Modifier.fillMaxWidth().testTag("balance-start"))
                }
            }
            if(member&&phase==GamePhase.PLAYING){
                Text("나의 선택",style=MaterialTheme.typography.titleMedium)
                if(state.submitted){
                    ContentCard {
                        Text("선택을 제출했습니다. 결과 공개 전까지 다른 사람의 선택은 비공개입니다.")
                        state.ownChoice?.let { own ->
                            val option = when (own) { "A" -> options.getOrNull(0); "B" -> options.getOrNull(1); else -> null }
                            Text("내 선택: " + if (option == null) own else "$own · $option",
                                style=MaterialTheme.typography.titleSmall)
                        }
                    }
                }else if(options.size==2){
                    ContentCard {
                        Text("이번 질문", style=MaterialTheme.typography.labelMedium,
                            color=MaterialTheme.colorScheme.onSurfaceVariant)
                        Text((session.publicState["prompt"] as? String)?.takeIf { it.isNotBlank() }
                            ?: "A와 B 중 하나를 선택해 주세요.", style=MaterialTheme.typography.titleMedium,
                            modifier=Modifier.testTag("balance-question"))
                    }
                    options.forEachIndexed{index,item->
                        val key=if(index==0)"A" else "B"
                        GameChoiceAction(
                            label = "$key · $item"+if(choice==key)" · 선택됨" else "",
                            selected = choice==key,
                            onClick = {choice=key},
                            enabled = !state.busy && state.pending == null,
                            modifier = Modifier.fillMaxWidth().testTag("balance-choice-$key")
                        )
                    }
                    PrimaryAction("나의 선택 제출",
                        onClick={vm.action("submit",mapOf("choice" to choice))},
                        enabled=choice.isNotEmpty()&&!state.busy&&state.pending==null,
                        modifier=Modifier.fillMaxWidth().testTag("balance-own-submit"))
                }else Text("질문을 불러오는 중입니다.")
            }
            if(member&&phase==GamePhase.VOTING){
                Text("친구의 선택 예측",style=MaterialTheme.typography.titleMedium)
                if(state.submitted){
                    ContentCard {
                        Text("예측을 제출했습니다.", style=MaterialTheme.typography.titleSmall)
                        Text("다른 참가자의 제출을 기다립니다.", style=MaterialTheme.typography.bodySmall)
                    }
                }else{
                    Text("1. 예측할 친구", style=MaterialTheme.typography.titleSmall)
                    session.participants.filter{it.uid!=uid}.forEach{player->
                        GameChoiceAction(
                            label = (names[player.uid]?:"친구")+
                                if(target==player.uid)" · 선택됨" else "",
                            selected = target==player.uid,
                            onClick = {target=player.uid},
                            enabled = !state.busy && state.pending == null,
                            modifier = Modifier.fillMaxWidth().testTag("balance-predict-target-"+player.uid)
                        )
                    }
                    if(options.size==2){
                        Text("2. 친구의 선택 예측", style=MaterialTheme.typography.titleSmall)
                        Text(if(target.isBlank()) "먼저 예측할 친구를 선택해 주세요."
                            else (names[target] ?: "친구") + "님은 어떤 선택을 했을까요?",
                            style=MaterialTheme.typography.bodyMedium,
                            modifier=Modifier.testTag("balance-prediction-target-label"))
                        options.forEachIndexed{index,item->
                            val key=if(index==0)"A" else "B"
                            GameChoiceAction(
                                label = "$key · $item"+if(prediction==key)" · 선택됨" else "",
                                selected = prediction==key,
                                onClick = {prediction=key},
                                enabled = target.isNotEmpty() && !state.busy && state.pending == null,
                                modifier = Modifier.fillMaxWidth().testTag("balance-predict-choice-$key")
                            )
                        }
                    }
                    PrimaryAction("예측 제출",onClick={
                        vm.action("submit",mapOf("choice" to mapOf(
                            "targetUid" to target,"prediction" to prediction)))
                    },enabled=target.isNotEmpty()&&prediction.isNotEmpty()&&
                        !state.busy&&state.pending==null,
                        modifier=Modifier.fillMaxWidth().testTag("balance-predict-submit"))
                }
            }
            if(phase==GamePhase.REVEAL||phase==GamePhase.FINISHED){
                MatchStandings(session, state.personal, uid, members, state.personalLoading, vm::refreshPersonal)
                MyRoundResult(state.personal, onRecords)
                ContentCard {
                    Text("전체 선택·예측 결과",style=MaterialTheme.typography.titleMedium)
                    androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(session.publicState["publishedResult"] as? String ?: "결과를 불러오는 중입니다.",
                        style=MaterialTheme.typography.bodyLarge,
                        modifier=Modifier.testTag("balance-result"))
                }
                if(phase==GamePhase.FINISHED){
                    OutlinedButton(onClick=onBack,modifier=Modifier.fillMaxWidth()){Text("게임 목록으로 돌아가기")}
                    if (roomActiveSessionId == null) OutlinedButton(
                        onClick=vm::refresh,enabled=!state.busy,
                        modifier=Modifier.fillMaxWidth().testTag("balance-next-refresh")
                    ){Text("다음 게임 다시 확인")}
                    if(uid == ownerId && roomActiveSessionId == null){
                        ModeChoice()
                        PrimaryAction("다음 밸런스 게임 만들기",
                            onClick={vm.create(asyncMode)},enabled=!state.busy,
                            modifier=Modifier.fillMaxWidth().testTag("balance-create-next"))
                    }
                }
            }
            if(phase==GamePhase.CANCELLED){
                Text("게임이 취소됐습니다. 방으로 돌아가 다른 게임을 열 수 있습니다.")
                OutlinedButton(onClick=vm::refresh,enabled=!state.busy,
                    modifier=Modifier.fillMaxWidth().testTag("balance-cancelled-refresh")){
                    Text("새 게임 다시 확인")
                }
                if(uid==ownerId){
                    PrimaryAction("새 밸런스 게임 만들기",onClick={vm.create(asyncMode)},
                        enabled=!state.busy&&state.pending==null,
                        modifier=Modifier.fillMaxWidth().testTag("balance-cancelled-create"))
                }
            }
            if(uid==ownerId&&phase!=GamePhase.REVEAL&&phase!=GamePhase.FINISHED&&phase!=GamePhase.CANCELLED){
                OutlinedButton(onClick={vm.action("cancel")},
                    enabled=!state.busy&&state.pending==null,
                    modifier=Modifier.fillMaxWidth()){Text("게임 취소")}
            }
        }
    }
}
