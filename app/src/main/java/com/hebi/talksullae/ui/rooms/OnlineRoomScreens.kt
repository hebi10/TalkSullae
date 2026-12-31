package com.hebi.talksullae.ui.rooms

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.hebi.talksullae.update.PlayUpdateNotice
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hebi.talksullae.data.RoomInputRules
import com.hebi.talksullae.design.ContentCard
import com.hebi.talksullae.design.LobbyActions
import com.hebi.talksullae.design.LobbyHeading
import com.hebi.talksullae.design.LobbyRoomCard
import com.hebi.talksullae.design.PreviewNotice
import com.hebi.talksullae.design.PrimaryAction
import com.hebi.talksullae.design.SectionTitle
import com.hebi.talksullae.firebase.CloudMember
import com.hebi.talksullae.ui.entry.InviteLinkCodec
import com.hebi.talksullae.firebase.CloudRoomsRepository
import com.hebi.talksullae.firebase.RoomNotificationTarget
import com.hebi.talksullae.firebase.OnlineRoomsRepository
import com.hebi.talksullae.firebase.OnlineRoomsState
import com.hebi.talksullae.firebase.OnlineRoomsViewModel
import com.hebi.talksullae.firebase.RoomChatRepository
import com.hebi.talksullae.game.online.OnlineGameSessionRepository
import com.hebi.talksullae.design.MaskAvatar
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
internal fun OnlineRoomsHost(
    uid: String,
    accountName: String,
    onClose: () -> Unit,
    onSignOut: () -> Unit,
    repository: OnlineRoomsRepository? = null,
    chatRepository: RoomChatRepository? = null,
    entryMode: String = "rooms",
    onRoomDepthChanged: (Boolean) -> Unit = {},
    incomingInviteCode: String? = null,
    incomingInviteDeliveryId: Long = 0L,
    onInviteCodeHandled: () -> Unit = {},
    incomingNotification: RoomNotificationTarget? = null,
    notificationDeliveryId: Long = 0L,
    onNotificationHandled: () -> Unit = {},
    showClose: Boolean = true,
    allowUpdate: () -> Boolean = { false },
    gameRepository: OnlineGameSessionRepository? = null,
    accountAvatar: String? = null,
    openCodeEntry: Boolean = false,
    onCodeEntryOpened: () -> Unit = {},
) {
    val repo = remember(repository) { repository ?: CloudRoomsRepository() }
    val factory = remember(uid, repo) {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return OnlineRoomsViewModel(repo, uid) as T
            }
        }
    }
    val vm: OnlineRoomsViewModel = viewModel(key = "online-$uid", factory = factory)
    val contextForRotation = LocalActivity.current
    DisposableEffect(vm) {
        vm.start()
        onDispose { vm.stop(preserveInvite = (contextForRotation?.isChangingConfigurations == true)) }
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val depthCallback by rememberUpdatedState(onRoomDepthChanged)
    LaunchedEffect(state.selectedId) { depthCallback(state.selectedId != null) }
    DisposableEffect(Unit) { onDispose { depthCallback(false) } }

    var createVisible by rememberSaveable(uid) { mutableStateOf(false) }
    var joinVisible by rememberSaveable(uid) { mutableStateOf(openCodeEntry) }
    var roomName by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var approval by rememberSaveable { mutableStateOf(true) }
    var joinCode by remember(uid) { mutableStateOf("") }
    var joinCodeFocused by remember { mutableStateOf(false) }
    // Each external delivery is a separate attempt, even if the code repeats.
    // Do not automatically loop-retry the same failed request.
    var lastAttemptedDelivery by remember(uid) { mutableStateOf<Pair<String, Long>?>(null) }
    LaunchedEffect(incomingInviteCode, incomingInviteDeliveryId, uid,
        state.loading, state.roomListFailed, state.working, state.reconnecting, state.pendingJoinCode) {
        val incoming = incomingInviteCode
        val key = incoming?.let { it to incomingInviteDeliveryId }
        if (incoming != null && key != null && !state.loading && !state.roomListFailed &&
            !state.working && !state.reconnecting &&
            lastAttemptedDelivery != key && state.pendingJoinCode != incoming
        ) {
            if (state.selectedId != null) vm.closeRoom()
            createVisible = false
            joinVisible = true
            joinCode = incoming
            if (vm.previewInvite(incoming)) lastAttemptedDelivery = key
        }
    }
    LaunchedEffect(state.createdRoomId, state.selectedId, state.entries, state.reconnecting) {
        val created = state.createdRoomId
        if (created != null && state.selectedId == null && !state.reconnecting &&
            state.entries.any { it.id == created && it.status == "active" }
        ) {
            vm.clearCreatedRoom()
            createVisible = false
            roomName = ""
            description = ""
            vm.openRoom(created)
        }
    }
    var confirmation by remember(uid, state.selectedId, state.selectedRoom?.ownerId, state.reconnecting) {
        mutableStateOf<Pair<String, String>?>(null)
    }
    val listAvailable = !state.loading && !state.roomListFailed && !state.reconnecting
    val inLobby = state.selectedId == null && entryMode != "records"
    LaunchedEffect(openCodeEntry, inLobby, listAvailable) {
        if (openCodeEntry && inLobby && listAvailable) {
            createVisible = false
            joinVisible = true
            onCodeEntryOpened()
        }
    }
    fun closeForms() {
        createVisible = false
        joinVisible = false
        joinCode = ""
        joinCodeFocused = false
    }
    BackHandler(enabled = inLobby && listAvailable && !state.working &&
        state.joinPreview == null && (createVisible || joinVisible)) { closeForms() }
    val room = state.selectedRoom
    val selected = state.entries.firstOrNull { it.id == state.selectedId }
    val isOwner = room?.ownerId == uid
    var confirmInviteRoomId by remember { mutableStateOf<String?>(null) }
    var revokeInvite by remember { mutableStateOf<Pair<String, String>?>(null) }
    var editRoomId by remember { mutableStateOf<String?>(null) }
    var iconRoomId by remember { mutableStateOf<String?>(null) }
    var archiveRoomId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(state.selectedId, isOwner) {
        if (!isOwner || editRoomId != state.selectedId) editRoomId = null
        if (!isOwner || iconRoomId != state.selectedId) iconRoomId = null
        if (!isOwner || archiveRoomId != state.selectedId) archiveRoomId = null
    }
    LaunchedEffect(state.info) {
        if (state.info == "방 정보를 수정했습니다.") editRoomId = null
        if (state.info == "방 아이콘을 수정했습니다.") iconRoomId = null
    }
    var inviteNow by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.selectedId, state.invite) {
        while (true) {
            inviteNow = System.currentTimeMillis()
            delay(15_000L)
        }
    }
    var chatVisible by rememberSaveable { mutableStateOf(false) }
    var identityVisible by rememberSaveable { mutableStateOf(false) }
    var liarVisible by rememberSaveable { mutableStateOf(false) }
    var forbiddenVisible by rememberSaveable { mutableStateOf(false) }
    var balanceVisible by rememberSaveable { mutableStateOf(false) }
    var recordsVisible by rememberSaveable { mutableStateOf(false) }
    var roomSection by rememberSaveable(uid, entryMode) { mutableStateOf("chat") }
    val resumeGame: (String) -> Unit = { gameId ->
        roomSection = "games"
        identityVisible = gameId == "identity"
        liarVisible = gameId == "liar"
        forbiddenVisible = gameId == "forbidden"
        balanceVisible = gameId == "balance"
    }

    var notificationDestination by remember(uid) { mutableStateOf<RoomNotificationTarget?>(null) }
    LaunchedEffect(incomingNotification, notificationDeliveryId, uid, state.entries, state.loading, state.reconnecting, state.error, state.working) {
        val target = incomingNotification ?: return@LaunchedEffect
        if (target.recipientUid != uid) {
            onNotificationHandled()
            return@LaunchedEffect
        }
        if (state.loading || state.reconnecting || state.error != null || state.working) return@LaunchedEffect
        if (state.entries.any { it.id == target.roomId && it.status == "active" }) {
            notificationDestination = target
            chatVisible = false
            identityVisible = false
            liarVisible = false
            forbiddenVisible = false
            balanceVisible = false
            recordsVisible = false
            roomSection = target.section
        }
        if (vm.openNotification(target)) onNotificationHandled()
    }

    LaunchedEffect(state.selectedId, selected?.status) {
        if (state.selectedId == null || selected?.status != "active") {
            roomSection = "chat"
            chatVisible = false
            identityVisible = false
            liarVisible = false
            forbiddenVisible = false
            balanceVisible = false
            recordsVisible = false
        } else {
            val destination = notificationDestination?.takeIf { it.roomId == state.selectedId }
            roomSection = destination?.section ?: if (entryMode == "records") "records" else "chat"
            notificationDestination = null
        }
    }

    fun canShowUpdate(current: OnlineRoomsState): Boolean =
        allowUpdate() && !current.loading && !current.reconnecting && !current.working && current.error == null &&
            current.selectedId == null && current.pendingJoinCode == null && notificationDestination == null &&
            !createVisible && !joinVisible && !joinCodeFocused && joinCode.isBlank() && confirmation == null && confirmInviteRoomId == null &&
            revokeInvite == null && editRoomId == null && iconRoomId == null && archiveRoomId == null &&
            !chatVisible && !identityVisible && !liarVisible && !forbiddenVisible && !balanceVisible && !recordsVisible
    val canPresentUpdate = canShowUpdate(state)
    val canInterruptUpdate = { canShowUpdate(vm.state.value) }
    if (canPresentUpdate) PlayUpdateNotice(canInterruptUpdate)
    BackHandler(enabled = state.selectedId != null) {
        when {
            identityVisible -> identityVisible = false
            liarVisible -> liarVisible = false
            forbiddenVisible -> forbiddenVisible = false
            balanceVisible -> balanceVisible = false
            roomSection != "chat" -> roomSection = "chat"
            else -> vm.closeRoom()
        }
    }

    if (state.reconnecting &&
        !(room != null && selected?.status == "active" &&
            (identityVisible || liarVisible || forbiddenVisible || balanceVisible))) {
        if (state.selectedId != null) {
            RoomConnectionPending(onBack = vm::closeRoom, gameOpen = false)
        } else {
            RoomConnectionPending(onBack = vm::retry, gameOpen = false, onSignOut = onSignOut)
        }
        return
    }

    if (room != null && selected?.status == "active" &&
        roomSection != "members" &&
        !(identityVisible || liarVisible || forbiddenVisible || balanceVisible)) {
        OnlineRoomWorkspace(
            room = room, section = roomSection, onSection = { roomSection = it },
            onRoomList = vm::closeRoom
        ) {
            when (roomSection) {
                "records" -> OnlineRoomRecordsHost(
                    uid = uid, roomId = room.id, roomName = room.name,
                    members = state.members.filter { it.status == "active" },
                    onBack = { roomSection = "chat" }, showHeader = false
                )
                "games" -> OnlineGameCatalog(
                    room = room, onResume = resumeGame, onOpen = resumeGame,
                    repository = gameRepository
                )
                else -> Column(modifier = Modifier.fillMaxSize()) {
                    room.activeGameSessionId?.let { sessionId ->
                        ActiveRoomGameBanner(
                            roomId = room.id, sessionId = sessionId,
                            onResume = resumeGame, repository = gameRepository, compact = true
                        )
                    }
                    if (isOwner && room.memberCount == 1) {
                        PrimaryAction(
                            "친구 초대",
                            onClick = { roomSection = "members" },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                                .testTag("live-room-first-invite")
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        OnlineRoomChatHost(
                            uid = uid, roomId = room.id, roomName = room.name,
                            onBack = { roomSection = "members" },
                            repository = chatRepository,
                            showHeader = false
                        )
                    }
                }
            }
        }
        return
    }

    if (recordsVisible && room != null && selected?.status == "active") {
        OnlineRoomRecordsHost(
            uid = uid,roomId = room.id,roomName = room.name,
            members = state.members.filter { it.status == "active" },
            onBack = { recordsVisible = false }
        )
        return
    }

    if (balanceVisible && room != null && selected?.status == "active") {
        OnlineBalanceGameHost(
            uid = uid,roomId = room.id,roomName = room.name,ownerId = room.ownerId,
            members = state.members.filter { it.status == "active" },
            repository = gameRepository,
            roomAccessConfirmed = !state.reconnecting,
            roomActiveSessionId = room.activeGameSessionId,
            onResumeGame = resumeGame,
            onBack = { balanceVisible = false },
            onRecords = { balanceVisible = false; roomSection = "records" }
        )
        return
    }

    if (forbiddenVisible && room != null && selected?.status == "active") {
        OnlineForbiddenGameHost(
            uid = uid,roomId = room.id,roomName = room.name,ownerId = room.ownerId,
            members = state.members.filter { it.status == "active" },
            repository = gameRepository,
            roomAccessConfirmed = !state.reconnecting,
            roomActiveSessionId = room.activeGameSessionId,
            onResumeGame = resumeGame,
            onBack = { forbiddenVisible = false },
            onRecords = { forbiddenVisible = false; roomSection = "records" }
        )
        return
    }

    if (liarVisible && room != null && selected?.status == "active") {
        OnlineLiarGameHost(
            uid = uid,
            roomId = room.id,
            roomName = room.name,
            ownerId = room.ownerId,
            members = state.members.filter { it.status == "active" },
            repository = gameRepository,
            roomAccessConfirmed = !state.reconnecting,
            roomActiveSessionId = room.activeGameSessionId,
            onResumeGame = resumeGame,
            onBack = { liarVisible = false },
            onRecords = { liarVisible = false; roomSection = "records" }
        )
        return
    }

    if (identityVisible && room != null && selected?.status == "active") {
        OnlineIdentityGameHost(
            uid = uid,
            roomId = room.id,
            roomName = room.name,
            ownerId = room.ownerId,
            members = state.members.filter { it.status == "active" },
            repository = gameRepository,
            roomAccessConfirmed = !state.reconnecting,
            roomActiveSessionId = room.activeGameSessionId,
            onResumeGame = resumeGame,
            onBack = { identityVisible = false },
            onRecords = { identityVisible = false; roomSection = "records" }
        )
        return
    }

    if (chatVisible && room != null && selected?.status == "active") {
        OnlineRoomChatHost(
            uid = uid,
            roomId = room.id,
            roomName = room.name,
            onBack = { chatVisible = false }
        )
        return
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .imePadding().padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("online-rooms-host"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (inLobby) {
                LobbyHeading(accountAvatar, Modifier.weight(1f))
            } else {
                Text(if (state.selectedId == null) "내 기록" else "방 관리",
                    modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            }
            if (state.selectedId != null || showClose) {
                TextButton(onClick = { if (state.selectedId != null) vm.closeRoom() else onClose() }) {
                    Text(if (state.selectedId == null) "닫기" else "방 목록")
                }
            }
        }
        if (inLobby && listAvailable) {
            LobbyActions(
                onCreate = {
                    val opening = !createVisible
                    closeForms()
                    createVisible = opening
                },
                onJoin = {
                    val opening = !joinVisible
                    closeForms()
                    joinVisible = opening
                },
                creating = createVisible, joining = joinVisible,
                enabled = !state.working && state.createdRoomId == null
            )
        }
        if (state.selectedId == null && showClose) Text(accountName, style = MaterialTheme.typography.bodySmall)
        if (state.working) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.width(24.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
                Text("처리 중…")
            }
        }
        state.error?.let {
            ContentCard {
                Text("오류: $it", color = MaterialTheme.colorScheme.error)
                if (inLobby && listAvailable && state.canReplaceInvite) {
                    TextButton(
                        enabled = !state.working,
                        modifier = Modifier.testTag("live-invite-replace"),
                        onClick = {
                            vm.clearNotice()
                            closeForms()
                            joinVisible = true
                            onInviteCodeHandled()
                        }
                    ) { Text("새 초대 입력") }
                }
                if (!state.roomListFailed) TextButton(onClick = vm::clearNotice) { Text("닫기") }
            }
        }
        state.info?.let {
            ContentCard {
                Text(it)
                TextButton(onClick = vm::clearNotice) { Text("확인") }
            }
        }
        if (state.selectedId == null) {
            state.joinOutcome?.takeIf { listAvailable }?.let { outcome ->
                val status = state.joinOutcomeEntry?.status
                ContentCard {
                    Text(when {
                        status != null && status != "active" && status != "pending" -> membershipDetail(status)
                        outcome.status == "pending" && status == "active" -> "방장이 가입을 승인했습니다."
                        outcome.status == "pending" -> "가입 요청이 접수됐습니다. 방장의 승인을 기다립니다."
                        else -> "가입이 완료됐습니다."
                    })
                    if (status == "active") {
                        PrimaryAction(
                            "방에 들어가기",
                            onClick = { closeForms(); vm.openJoinedRoom() },
                            modifier = Modifier.fillMaxWidth().testTag("live-invite-enter-room"),
                            enabled = !state.working
                        )
                    } else if (outcome.status == "active" && (status == null || status == "pending") && state.error == null) {
                        Text("방 목록과 동기화하는 중입니다.", style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = vm::dismissJoinOutcome) { Text("확인") }
                }
            }
            if (entryMode != "records" && listAvailable) {
                if (createVisible) {
                    SectionTitle("새 방 만들기")
                    ContentCard {
                        Text("친구들과 사용할 공간을 만들어 보세요.", style = MaterialTheme.typography.bodyMedium)
                        val valid = RoomInputRules.valid(roomName, description)
                        OutlinedTextField(
                            value = roomName,
                            enabled = !state.working && state.createdRoomId == null,
                            onValueChange = { roomName = it },
                            modifier = Modifier.fillMaxWidth().testTag("online-room-name"),
                            label = { Text("방 이름") },
                            isError = roomName.isNotEmpty() && RoomInputRules.nameError(roomName) != null,
                            supportingText = { Text(RoomInputRules.nameError(roomName) ?: "${roomName.length}/24자") },
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = description,
                            enabled = !state.working && state.createdRoomId == null,
                            onValueChange = { description = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("설명 (선택)") },
                            supportingText = { Text(RoomInputRules.descriptionError(description) ?: "${description.length}/120자") },
                            isError = RoomInputRules.descriptionError(description) != null,
                            maxLines = 4
                        )
                        HorizontalDivider()
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text("방장 가입 승인", style = MaterialTheme.typography.titleSmall)
                                Text(if (approval) "방장이 확인한 친구만 입장할 수 있습니다." else "유효한 초대 코드로 바로 가입할 수 있습니다.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = approval, onCheckedChange = { approval = it },
                                enabled = !state.working && state.createdRoomId == null)
                        }
                        PrimaryAction(
                            "방 만들기",
                            modifier = Modifier.fillMaxWidth().testTag("online-create-submit"),
                            enabled = valid && !state.working && state.createdRoomId == null,
                            onClick = {
                                vm.createRoom(roomName, description, approval)
                            }
                        )
                    }
                }
            }
            if (inLobby && listAvailable && joinVisible) {
                SectionTitle("초대 링크 또는 코드로 가입")
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val stacked = maxWidth < 320.dp || LocalDensity.current.fontScale > 1.3f
                    val input: @Composable (Modifier) -> Unit = { modifier ->
                        OutlinedTextField(
                            value = joinCode,
                            onValueChange = { joinCode = it },
                            modifier = modifier
                                .onFocusChanged { joinCodeFocused = it.isFocused }
                                .testTag("online-join-code"),
                            label = { Text("초대 링크 또는 코드") },
                            minLines = 1,
                            maxLines = 4,
                            shape = RoundedCornerShape(8.dp)
                        )
                    }
                    val submit: @Composable (Modifier) -> Unit = { modifier ->
                        PrimaryAction("초대 확인", onClick = { vm.previewInvite(joinCode) },
                            modifier = modifier.testTag("online-join-submit"),
                            enabled = joinCode.trim().isNotBlank() && !state.working)
                    }
                    if (stacked) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            input(Modifier.fillMaxWidth())
                            submit(Modifier.fillMaxWidth())
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            input(Modifier.weight(1f))
                            submit(Modifier)
                        }
                    }
                }
                Text("방 링크가 열리지 않으면 ‘내 방’의 이 칸에 받은 초대 메시지 전체를 붙여 넣으세요. 참여 전 방 이름을 확인해 주세요.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (entryMode == "records") {
                SectionTitle("방별 게임 기록")
            } else if (state.entries.any { it.status == "active" }) {
                SectionTitle("열려 있는 아지트")
            }
            if (state.loading) {
                CircularProgressIndicator(modifier = Modifier.testTag("live-rooms-loading"))
            } else if (state.entries.isEmpty() && state.error == null) {
                Text(if (entryMode == "records") "아직 기록이 없습니다. 방을 만든 뒤 게임을 시작해 보세요."
                    else "참여한 방이 없습니다. 방을 만들거나 초대 코드를 입력해 주세요.")
            }
            if (state.roomListFailed) {
                OutlinedButton(onClick = vm::retry, modifier = Modifier.fillMaxWidth()) {
                    Text("방 목록 다시 시도")
                }
            }
            val orderedEntries = state.entries.sortedBy {
                when (it.status) { "active" -> 0; "pending" -> 1; else -> 2 }
            }
            orderedEntries.forEachIndexed { index, entry ->
                val previous = orderedEntries.getOrNull(index - 1)
                if (entry.status == "pending" && previous?.status != "pending")
                    SectionTitle("가입 승인 대기 " + orderedEntries.count { it.status == "pending" })
                if (entry.status !in listOf("active", "pending") &&
                    (previous == null || previous.status in listOf("active", "pending")))
                    SectionTitle("기타 가입 상태")
                val card = Modifier.testTag("online-room-" + entry.id)
                if (entry.status == "active" && inLobby) {
                    LobbyRoomCard(
                        name = entry.name, icon = entry.roomIcon, myAvatar = accountAvatar,
                        roomId = entry.id, memberCount = entry.memberCount, gameInProgress = entry.gameInProgress,
                        detail = entry.lastChatAtMillis?.let { last ->
                            "최근 대화 " + SimpleDateFormat("M.d HH:mm", Locale.KOREA).format(Date(last))
                        },
                        unread = entry.visibleUnread(inviteNow), modifier = card,
                        onOpen = { closeForms(); vm.openRoom(entry.id) }
                    )
                } else {
                    ContentCard(modifier = card) {
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            RoomListAvatar(entry.name, entry.roomIcon)
                            Column(Modifier.weight(1f)) {
                                Text(entry.name, style = MaterialTheme.typography.titleMedium)
                                Text(membershipLabel(entry.status), style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (entry.status == "active") {
                                TextButton(onClick = { vm.openRoom(entry.id) },
                                    modifier = Modifier.heightIn(min = 48.dp)) {
                                    Text("기록 보기")
                                    Icon(Icons.Default.ChevronRight, contentDescription = null,
                                        modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        if (entry.status != "active") {
                            Text(membershipDetail(entry.status),
                                modifier = Modifier.testTag("room-membership-detail-" + entry.id),
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            if (inLobby && listAvailable && state.createdRoomId != null) {
                PreviewNotice("방 생성은 완료됐습니다. 방 목록과 동기화하는 중입니다.")
            }
            // The main tabs use My for account actions. Standalone and failed lists still need sign-out.
            if (showClose || !listAvailable) {
                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = RoundedCornerShape(8.dp)
                ) { Text("Google 계정 로그아웃") }
            }
        } else if (selected?.status != "active") {
            SectionTitle(selected?.name ?: "방 가입 상태")
            ContentCard {
                Text("현재 상태: ${membershipLabel(selected?.status.orEmpty())}",
                    style = MaterialTheme.typography.titleMedium)
                Text(membershipDetail(selected?.status.orEmpty()))
            }
        } else if (room == null) {
            CircularProgressIndicator()
            Text("방 정보 확인 중…")
        } else {
            LiveRoomSectionTabs(current = roomSection, onSelect = { roomSection = it })
            SectionTitle(room.name)
            Text(room.description.ifBlank { "설명이 없습니다." })
            Text("참가 ${room.memberCount}명 · 승인 대기 ${room.pendingCount}명")
            Text(if (isOwner) "내 역할: 방장" else "내 역할: 멤버")
            if (isOwner) {
                OutlinedButton(onClick = { vm.clearNotice(); editRoomId = room.id },
                    enabled = !state.working, modifier = Modifier.fillMaxWidth().testTag("room-edit-open")) {
                    Text("방 정보 수정")
                }
                OutlinedButton(onClick = { vm.clearNotice(); iconRoomId = room.id },
                    enabled = !state.working, modifier = Modifier.fillMaxWidth().testTag("room-icon-open")) {
                    Text("방 아이콘 변경")
                }
                val hasCurrentCode = room.activeInviteHash != null &&
                    (room.activeInviteExpiresAtMillis == null || room.activeInviteExpiresAtMillis > inviteNow)
                val currentInvite = state.invite?.takeIf { it.isCurrent(room, inviteNow) }
                if (hasCurrentCode && currentInvite == null) {
                    Text("이전에 발급한 코드가 있습니다. 새로 발급하면 기존 코드는 사용할 수 없습니다.",
                        style = MaterialTheme.typography.bodySmall)
                }
                PrimaryAction(
                    if (hasCurrentCode) "초대 코드 재발급" else "친구 초대 코드 발급",
                    onClick = {
                        if (hasCurrentCode) confirmInviteRoomId = room.id
                        else vm.generateInvitation(room.id)
                    },
                    modifier = Modifier.fillMaxWidth().testTag("live-invite-generate"),
                    enabled = !state.working
                )
                if (hasCurrentCode) {
                    OutlinedButton(onClick = {
                        room.activeInviteHash?.let { revokeInvite = room.id to it }
                    }, enabled = !state.working,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("live-invite-revoke")) {
                        Text("기존 초대 코드 취소")
                    }
                }
                currentInvite?.let { invite ->
                    ContentCard {
                        var revealCode by remember(room.id, invite.code) { mutableStateOf(false) }
                        Text("사용 가능한 초대 코드", style = MaterialTheme.typography.titleMedium)
                        Text("만료: " + SimpleDateFormat("M월 d일 HH:mm", Locale.KOREA).format(Date(invite.expiresAtMillis)),
                            style = MaterialTheme.typography.bodyMedium)
                        Text("신뢰하는 친구에게만 공유해 주세요.", style = MaterialTheme.typography.bodySmall)
                        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(8.dp)) {
                            Column(Modifier.fillMaxWidth().padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (revealCode) {
                                    SelectionContainer {
                                        Text(invite.code, style = MaterialTheme.typography.bodySmall)
                                    }
                                } else {
                                    Text("초대 코드 숨김", style = MaterialTheme.typography.bodyMedium)
                                }
                                TextButton(
                                    onClick = {
                                        if (invite.isCurrent(room, System.currentTimeMillis())) revealCode = !revealCode
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("live-invite-reveal")
                                ) { Text(if (revealCode) "코드 숨기기" else "코드 보기") }
                            }
                        }
                        val link = InviteLinkCodec.encode(invite.code)
                        Text("새 코드를 발급하면 이전 코드는 무효가 됩니다.", style = MaterialTheme.typography.bodySmall)
                        Text("친구가 링크를 열지 못하면 ‘내 방’에 초대 메시지 전체를 붙여 넣도록 알려 주세요.",
                            style = MaterialTheme.typography.bodySmall)
                        if (link != null) {
                            OutlinedButton(
                                onClick = {
                                    if (!invite.isCurrent(room, System.currentTimeMillis())) return@OutlinedButton
                                    val message = InviteLinkCodec.shareMessage(room.name, invite.code)
                                        ?: return@OutlinedButton
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, message)
                                    }
                                    context.startActivity(Intent.createChooser(send, "친구에게 초대 공유"))
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    .testTag("live-invite-share")
                            ) { Text("카카오톡 등으로 초대 공유") }
                            OutlinedButton(
                                onClick = {
                                    if (!invite.isCurrent(room, System.currentTimeMillis())) return@OutlinedButton
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("톡술래 초대 링크", link))
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) { Text("링크 복사") }
                        }
                        OutlinedButton(
                            onClick = {
                                if (!invite.isCurrent(room, System.currentTimeMillis())) return@OutlinedButton
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("톡술래 초대 코드", invite.code))
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            shape = RoundedCornerShape(8.dp)
                        ) { Text("코드 복사") }
                    }
                }
            }
            SectionTitle("멤버")
            val memberGroups = listOf(
                "가입 요청" to state.members.filter { it.status == "pending" },
                "멤버 목록" to state.members.filter { it.status == "active" },
                "기타 상태" to state.members.filter { it.status !in listOf("pending", "active") }
            )
            memberGroups.forEach { (groupTitle, members) ->
                if (members.isNotEmpty()) {
                    SectionTitle("$groupTitle ${members.size}명")
                }
                members.forEach { member ->
                    ContentCard {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MaskAvatar(member.avatar, 36.dp)
                                Text(
                                    member.name,
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                Text(
                                    if (member.uid == room.ownerId) "방장"
                                    else membershipLabel(member.status),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            if (isOwner && member.uid != uid) {
                                val actions = if (member.status == "pending") {
                                    listOf("approve" to "승인", "reject" to "거절")
                                } else if (member.status == "active") {
                                    listOf("remove" to "강퇴", "transfer" to "방장 위임")
                                } else emptyList()
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    actions.forEach { (action, title) ->
                                        TextButton(
                                            onClick = { confirmation = member.uid to action },
                                            enabled = !state.working,
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) { Text(title) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            OutlinedButton(
                onClick = { confirmation = uid to "leave" },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = RoundedCornerShape(8.dp)
            ) { Text("이 방 나가기") }
            if (isOwner) {
                OutlinedButton(onClick = { archiveRoomId = room.id },
                    enabled = !state.working && room.activeGameSessionId == null,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("room-archive-open")) {
                    Text("방 종료", color = MaterialTheme.colorScheme.error)
                }
                if (room.activeGameSessionId != null) Text("진행 중인 게임을 종료한 뒤 방을 종료할 수 있습니다.",
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    if (room != null && isOwner && editRoomId == room.id) {
        OnlineRoomEditDialog(room, state.working, state.error,
            onDismiss = { if (!state.working) { editRoomId = null; vm.clearNotice() } },
            onSave = { name, description, approval, revision ->
                vm.updateRoom(room.id, name, description, approval, revision)
            })
    }
    if (room != null && isOwner && iconRoomId == room.id) {
        RoomIconDialog(room,state.working,state.error,
            onDismiss={if(!state.working){iconRoomId=null;vm.clearNotice()}},
            onSave={icon,revision->vm.updateRoomIcon(room.id,icon,revision)})
    }
    if (room != null && isOwner && archiveRoomId == room.id) {
        AlertDialog(onDismissRequest = { archiveRoomId = null },
            title = { Text("방을 종료하시겠습니까?") },
            text = { Text("모든 멤버와 가입 대기자의 방 접근 권한 및 초대 코드가 종료됩니다. 채팅과 게임 기록은 보존 정책에 따라 관리되며 즉시 영구 삭제되지는 않습니다. 앱에서 되돌릴 수 없습니다.") },
            confirmButton = {
                TextButton(onClick = { archiveRoomId = null; vm.archiveRoom(room.id) },
                    enabled = !state.working && room.activeGameSessionId == null,
                    modifier = Modifier.testTag("room-archive-confirm")) {
                    Text("방 종료", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { archiveRoomId = null }) { Text("취소") } })
    }

    revokeInvite?.let { (roomId, hash) ->
        if (room?.id == roomId && isOwner) {
            AlertDialog(
                onDismissRequest = { revokeInvite = null },
                title = { Text("초대 코드 취소") },
                text = { Text("현재 공유된 초대 코드를 사용할 수 없게 합니다. 기존 멤버와 가입 대기 요청은 유지됩니다.") },
                shape = RoundedCornerShape(8.dp),
                confirmButton = {
                    TextButton(onClick = {
                        revokeInvite = null
                        vm.revokeInvitation(roomId, hash)
                    }, enabled = !state.working) { Text("초대 취소") }
                },
                dismissButton = { TextButton(onClick = { revokeInvite = null }) { Text("닫기") } }
            )
        }
    }

    confirmInviteRoomId?.let { roomId ->
        if (room?.id == roomId && isOwner) {
            AlertDialog(
                onDismissRequest = { confirmInviteRoomId = null },
                title = { Text("초대 코드 재발급") },
                text = { Text("이전 초대 코드는 즉시 무효가 됩니다. 새 코드를 발급할까요?") },
                shape = RoundedCornerShape(8.dp),
                confirmButton = {
                    TextButton(onClick = {
                        confirmInviteRoomId = null
                        vm.generateInvitation(roomId)
                    }, enabled = !state.working) { Text("재발급") }
                },
                dismissButton = { TextButton(onClick = { confirmInviteRoomId = null }) { Text("취소") } }
            )
        }
    }

    state.joinPreview?.takeIf { listAvailable }?.let { preview ->
        AlertDialog(
            onDismissRequest = {
                if (!state.working) {
                    vm.dismissJoinPreview()
                    closeForms()
                    onInviteCodeHandled()
                }
            },
            title = { Text("초대 확인") },
            shape = RoundedCornerShape(8.dp),
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ContentCard {
                        Text(preview.roomName, style = MaterialTheme.typography.titleMedium)
                        if (preview.description.isNotBlank()) Text(preview.description)
                        Text("현재 참가 ${preview.memberCount}명", style = MaterialTheme.typography.bodyMedium)
                    }
                    Text(if (preview.requiresApproval) "가입 승인 필요" else "바로 가입 가능",
                        style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (preview.requiresApproval) "가입 신청 후 방장의 승인이 필요합니다."
                        else "가입하면 바로 방에 참여할 수 있습니다."
                    )
                    if (preview.requiresApproval) Text("승인 전에는 방의 채팅·멤버 정보·게임 기록을 볼 수 없습니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                PrimaryAction(
                    label = if (preview.requiresApproval) "가입 신청" else "방 참여하기",
                    onClick = {
                        vm.confirmJoin()
                        closeForms()
                        onInviteCodeHandled()
                    },
                    enabled = !state.working,
                    modifier = Modifier.testTag("live-invite-confirm")
                )
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        vm.dismissJoinPreview()
                        closeForms()
                        onInviteCodeHandled()
                    },
                    enabled = !state.working
                ) { Text("취소") }
            }
        )
    }

    confirmation?.let { (targetUid, action) ->
        if (room == null || !state.canChangeMember(room.id, uid, targetUid, action)) {
            LaunchedEffect(confirmation) { confirmation = null }
            return@let
        }
        val member = state.members.firstOrNull { it.uid == targetUid }
        val title = when (action) {
            "approve" -> "가입 승인"
            "reject" -> "가입 거절"
            "remove" -> "강퇴"
            "transfer" -> "방장 위임"
            else -> "방 나가기"
        }
        val name = member?.name ?: "멤버"
        val prompt = when (action) {
            "approve" -> "${name}님의 가입을 승인할까요?"
            "reject" -> "${name}님의 가입 요청을 거절할까요?"
            "remove" -> "${name}님을 이 방에서 내보낼까요?"
            "transfer" -> "${name}님에게 방장을 넘길까요? 이제 이 멤버가 방을 관리하게 됩니다."
            else -> "방에서 나가시겠습니까? 방장은 다른 멤버에게 먼저 방장을 위임해 주세요."
        }
        AlertDialog(
            onDismissRequest = { confirmation = null },
            title = { Text(title) },
            text = { Text(prompt) },
            confirmButton = {
                TextButton(onClick = {
                    if (action == "leave") vm.leave(room.id)
                    else vm.manage(room.id, targetUid, action)
                    confirmation = null
                }, enabled = !state.working) { Text("확인") }
            },
            dismissButton = { TextButton(onClick = { confirmation = null }) { Text("취소") } }
        )
    }
}

private fun membershipLabel(status: String) = when (status) {
    "active" -> "가입 완료"
    "pending" -> "방장 승인 대기"
    "rejected" -> "가입 거절"
    "removed" -> "강퇴됨"
    "left" -> "탈퇴"
    "archived" -> "종료된 방"
    else -> "정보 확인 중"
}

private fun membershipDetail(status: String): String = when (status) {
    "pending" -> "방장 승인 전에는 방 내용에 접근할 수 없습니다."
    "rejected" -> "가입 요청이 거절되었습니다. 필요한 경우 방장에게 문의해 주세요."
    "removed" -> "현재 이 방에 참여할 수 없습니다."
    "left" -> "탈퇴한 방입니다. 다시 참여하려면 유효한 초대 코드가 필요합니다."
    "archived" -> "종료된 방입니다. 더 이상 입장할 수 없습니다."
    else -> "방 접근 권한을 확인할 수 없습니다."
}

@Composable
internal fun RoomConnectionPending(
    onBack: () -> Unit,
    gameOpen: Boolean = true,
    onSignOut: (() -> Unit)? = null
) {
    Column(
        Modifier.fillMaxSize().padding(16.dp).testTag("room-connection-waiting"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(if (gameOpen) "게임 연결을 복구하고 있습니다." else "방 정보를 확인하고 있습니다.")
        Text(if (gameOpen) "연결되면 진행 중인 게임이 다시 표시됩니다." else "잠시 후에도 연결되지 않으면 인터넷 연결을 확인해 주세요.")
        TextButton(onClick = onBack) { Text(if (onSignOut != null) "방 목록 다시 시도" else "돌아가기") }
        if (onSignOut != null) {
            OutlinedButton(onClick = onSignOut) { Text("Google 계정 로그아웃") }
        }
    }
}
