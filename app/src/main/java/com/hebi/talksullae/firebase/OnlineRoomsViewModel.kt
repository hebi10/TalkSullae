package com.hebi.talksullae.firebase

import com.hebi.talksullae.ui.entry.InviteLinkCodec
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

// Older servers return the same message for revoked, replaced and expired invitations.
private const val UNAVAILABLE_INVITE = "초대가 만료되었거나 취소되었습니다."
private const val REQUEST_NEW_INVITE = "$UNAVAILABLE_INVITE 방장에게 새 초대를 요청해 주세요."

data class OnlineRoomsState(
    val entries: List<CloudRoomIndex> = emptyList(),
    val selectedId: String? = null,
    val selectedRoom: CloudRoom? = null,
    val members: List<CloudMember> = emptyList(),
    val working: Boolean = false,
    val loading: Boolean = true,
    val reconnecting: Boolean = false,
    val roomListFailed: Boolean = false,
    val invite: Invitation? = null,
    val joinPreview: InvitationPreview? = null,
    val pendingJoinCode: String? = null,
    val joinOutcome: JoinResult? = null,
    val createdRoomId: String? = null,
    val info: String? = null,
    val error: String? = null
) {
    internal val canReplaceInvite: Boolean
        get() = !roomListFailed && (error == REQUEST_NEW_INVITE || error == InviteLinkCodec.INVALID_INPUT)

    internal fun withInviteFailure(message: String): OnlineRoomsState = when (message) {
        UNAVAILABLE_INVITE -> copy(joinPreview = null, pendingJoinCode = null, error = REQUEST_NEW_INVITE)
        InviteLinkCodec.INVALID_INPUT -> copy(joinPreview = null, pendingJoinCode = null, error = message)
        else -> copy(error = message)
    }

    fun canChangeMember(roomId: String, uid: String, target: String, operation: String): Boolean {
        val room = selectedRoom ?: return false
        if (selectedId != roomId || room.id != roomId || loading || reconnecting ||
            entries.none { it.id == roomId && it.status == "active" }) return false
        if (operation == "leave") return target == uid
        if (room.ownerId != uid || target == uid) return false
        val status = members.firstOrNull { it.uid == target }?.status
        return when (operation) {
            "approve", "reject" -> status == "pending"
            "remove", "transfer" -> status == "active"
            else -> false
        }
    }

    val joinOutcomeEntry: CloudRoomIndex?
        get() = if (loading || reconnecting || error != null) null else entries.firstOrNull { it.id == joinOutcome?.roomId }
}

internal class OnlineRoomsViewModel(
    private val repository: OnlineRoomsRepository,
    private val uid: String
) : ViewModel() {
    private val stateMutable = MutableStateFlow(OnlineRoomsState())
    val state: StateFlow<OnlineRoomsState> = stateMutable
    private var listListener: ListenerRegistration? = null
    private var roomListener: ListenerRegistration? = null
    private var membersListener: ListenerRegistration? = null
    private var listGeneration = 0L
    private var roomGeneration = 0L
    private var actionGeneration = 0L
    private var actionJob: Job? = null
    private var listConfirmed = false
    private var roomConfirmed = false
    private var membersConfirmed = false
    private var recoveryInProgress = false
    private enum class ReadSource { LIST, ROOM, MEMBERS }

    private fun finishConnectionCheck() {
        if (!listConfirmed) return
        if (stateMutable.value.selectedId != null && (!roomConfirmed || !membersConfirmed)) return
        recoveryInProgress = false
        stateMutable.update { it.copy(reconnecting = false) }
    }

    private fun pauseForConnection(source: ReadSource) {
        when (source) {
            ReadSource.LIST -> listConfirmed = false
            ReadSource.ROOM -> roomConfirmed = false
            ReadSource.MEMBERS -> membersConfirmed = false
        }
        if (recoveryInProgress) return
        recoveryInProgress = true
        actionGeneration++
        actionJob?.cancel()
        actionJob = null
        stateMutable.update { it.copy(
            reconnecting = true, working = false, invite = null, error = null
        ) }
        val selectedId = stateMutable.value.selectedId
        if (selectedId == null) {
            stateMutable.update { it.copy(entries = emptyList()) }
            return
        }
        // Recheck all access sources once even when only one query loses its
        // server confirmation and the other queries do not emit again.
        listGeneration++
        listListener?.remove()
        listListener = null
        listConfirmed = false
        closeRoomListeners()
        start()
        if (stateMutable.value.selectedId == selectedId) observeRoom(selectedId)
    }

    fun start() {
        if (listListener != null) return
        val generation = ++listGeneration
        val registration = repository.watchMyRooms(uid,
            { result ->
                if (generation != listGeneration) return@watchMyRooms
                listConfirmed = true
                val selectedId = stateMutable.value.selectedId
                if (selectedId != null && result.none {
                    it.id == selectedId && it.status == "active"
                }) {
                    revokeSelectedRoom("이 방의 가입 상태가 변경되어 목록으로 돌아왔습니다.")
                }
                stateMutable.update { it.copy(entries = result, error = null, loading = false, roomListFailed = false) }
                finishConnectionCheck()
            },
            { error ->
                if (generation == listGeneration) {
                    if (error.waitingForServer) {
                        pauseForConnection(ReadSource.LIST)
                    } else {
                        listGeneration++
                        listListener?.remove()
                        listListener = null
                        listConfirmed = false
                        revokeSelectedRoom(error.message)
                        stateMutable.update { it.copy(
                            entries = emptyList(), loading = false,
                            reconnecting = false, roomListFailed = true, info = null, error = error.message
                        ) }
                    }
                }
            }
        )
        if (generation == listGeneration) listListener = registration else registration.remove()
    }

    fun retry() {
        if (stateMutable.value.selectedId != null) {
            pauseForConnection(ReadSource.LIST)
            return
        }
        listGeneration++
        listListener?.remove()
        listListener = null
        listConfirmed = false
        recoveryInProgress = false
        stateMutable.update { it.copy(loading = true, reconnecting = false, roomListFailed = false, error = null) }
        start()
    }

    fun stop(preserveInvite: Boolean = false) {
        listGeneration++
        actionGeneration++
        actionJob?.cancel()
        actionJob = null
        listListener?.remove()
        listListener = null
        listConfirmed = false
        recoveryInProgress = false
        closeRoomListeners()
        val old = stateMutable.value
        stateMutable.value = if (preserveInvite) {
            OnlineRoomsState(
                joinPreview = old.joinPreview,
                pendingJoinCode = old.pendingJoinCode,
                joinOutcome = old.joinOutcome
            )
        } else {
            OnlineRoomsState()
        }
    }

    fun openRoom(roomId: String) {
        val current = stateMutable.value
        if (current.reconnecting || current.entries.none {
            it.id == roomId && it.status == "active"
        }) return
        closeRoomListeners()
        stateMutable.update { it.copy(
            selectedId = roomId, selectedRoom = null, members = emptyList(), invite = null,
            joinOutcome = it.joinOutcome?.takeUnless { outcome -> outcome.roomId == roomId },
            reconnecting = true, error = null
        ) }
        observeRoom(roomId)
    }

    private fun observeRoom(roomId: String) {
        val generation = roomGeneration
        val roomRegistration = repository.watchRoom(roomId,
            { value ->
                if (generation == roomGeneration && stateMutable.value.selectedId == roomId) {
                    if (value == null) {
                        revokeSelectedRoom("현재 접근할 수 없는 방입니다.")
                    } else {
                        roomConfirmed = true
                        stateMutable.update { it.copy(selectedRoom = value) }
                        finishConnectionCheck()
                    }
                }
            },
            { error ->
                if (generation == roomGeneration && stateMutable.value.selectedId == roomId) {
                    if (error.waitingForServer) pauseForConnection(ReadSource.ROOM)
                    else revokeSelectedRoom(error.message)
                }
            }
        )
        if (generation != roomGeneration) { roomRegistration.remove(); return }
        roomListener = roomRegistration
        val memberRegistration = repository.watchMembers(roomId,
            { value ->
                if (generation == roomGeneration && stateMutable.value.selectedId == roomId) {
                    membersConfirmed = true
                    stateMutable.update { it.copy(members = value) }
                    finishConnectionCheck()
                }
            },
            { error ->
                if (generation == roomGeneration && stateMutable.value.selectedId == roomId) {
                    if (error.waitingForServer) pauseForConnection(ReadSource.MEMBERS)
                    else revokeSelectedRoom(error.message)
                }
            }
        )
        if (generation == roomGeneration) membersListener = memberRegistration else memberRegistration.remove()
    }

    private fun revokeSelectedRoom(message: String) {
        actionGeneration++
        actionJob?.cancel()
        actionJob = null
        recoveryInProgress = false
        closeRoomListeners()
        stateMutable.update {
            it.copy(
                selectedId = null, selectedRoom = null,
                entries = if (listConfirmed) it.entries else emptyList(),
                members = emptyList(), invite = null, working = false,
                reconnecting = false, info = message
            )
        }
    }

    fun closeRoom() {
        closeRoomListeners()
        recoveryInProgress = !listConfirmed
        stateMutable.update {
            it.copy(
                selectedId = null, selectedRoom = null, members = emptyList(), invite = null,
                entries = if (listConfirmed) it.entries else emptyList(),
                reconnecting = !listConfirmed
            )
        }
    }

    fun clearNotice() = stateMutable.update { it.copy(info = null, error = if (it.roomListFailed) it.error else null) }
    fun clearCreatedRoom() = stateMutable.update { it.copy(createdRoomId = null) }

    fun dismissJoinOutcome() = stateMutable.update { it.copy(joinOutcome = null) }

    fun openJoinedRoom() {
        val current = stateMutable.value
        if (current.selectedId != null || current.working) return
        val entry = current.joinOutcomeEntry ?: return
        if (entry.status == "active") openRoom(entry.id)
    }
    fun dismissJoinPreview() = stateMutable.update {
        it.copy(joinPreview = null, pendingJoinCode = null)
    }

    private fun action(successMessage: String, invitation: Boolean = false, block: suspend () -> Unit) {
        if (!listConfirmed || stateMutable.value.working || stateMutable.value.reconnecting) return
        stateMutable.update { it.copy(working = true, error = null, info = null) }
        val generation = actionGeneration
        actionJob = viewModelScope.launch {
            try {
                block()
                coroutineContext.ensureActive()
                if (generation != actionGeneration) return@launch
                if (successMessage.isNotEmpty()) {
                    stateMutable.update { if (it.info == null) it.copy(info = successMessage) else it }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation == actionGeneration) {
                    val message = e.localizedMessage ?: "연결 오류가 발생했습니다."
                    stateMutable.update { if (invitation) it.withInviteFailure(message) else it.copy(error = message) }
                }
            } finally {
                if (generation == actionGeneration) stateMutable.update { it.copy(working = false) }
            }
        }
    }

    fun createRoom(name: String, description: String, approval: Boolean) =
        action("방을 만들었습니다.") {
            val newRoomId = repository.createRoom(name, description, approval)
            stateMutable.update { it.copy(createdRoomId = newRoomId) }
        }

    fun updateRoom(roomId: String, name: String, description: String, approval: Boolean, expectedRevision: Long) {
        if (stateMutable.value.selectedId != roomId || stateMutable.value.selectedRoom?.ownerId != uid) return
        action("방 정보를 수정했습니다.") {
            repository.updateRoom(roomId, name, description, approval, expectedRevision)
        }
    }

    fun updateRoomIcon(roomId: String, icon: String?, expectedRevision: Long) {
        if (stateMutable.value.selectedId != roomId || stateMutable.value.selectedRoom?.ownerId != uid) return
        action("방 아이콘을 수정했습니다.") {
            repository.updateRoomIcon(roomId, icon, expectedRevision)
        }
    }

    fun archiveRoom(roomId: String) {
        if (stateMutable.value.selectedId != roomId || stateMutable.value.selectedRoom?.ownerId != uid) return
        action("방을 종료했습니다.") {
            repository.archiveRoom(roomId)
            if (stateMutable.value.selectedId == roomId) closeRoom()
        }
    }

    fun generateInvitation(roomId: String) =
        action("초대 코드가 생성됐습니다. 신뢰하는 친구에게만 공유해 주세요.") {
            val result = repository.createInvitation(roomId)
            stateMutable.update { state ->
                if (state.selectedId == roomId && state.selectedRoom?.ownerId == uid) state.copy(invite = result)
                else state
            }
        }

    fun revokeInvitation(roomId: String, expectedHash: String) {
        if (stateMutable.value.selectedId != roomId || stateMutable.value.selectedRoom?.ownerId != uid) return
        action("초대 코드를 취소했습니다.") {
            repository.revokeInvitation(roomId, expectedHash)
            stateMutable.update { if (it.selectedId == roomId) it.copy(invite = null) else it }
        }
    }

    fun openNotification(target: RoomNotificationTarget): Boolean {
        val current = stateMutable.value
        if (target.recipientUid != uid || current.loading || current.reconnecting || current.error != null || current.working) return false
        if (current.entries.none { it.id == target.roomId && it.status == "active" }) {
            stateMutable.update { it.copy(info = "현재 접근할 수 없는 방입니다.") }
            return true
        }
        if (current.selectedId != target.roomId) openRoom(target.roomId)
        return true
    }

    fun previewInvite(value: String): Boolean {
        if (!listConfirmed || stateMutable.value.working || stateMutable.value.reconnecting) return false
        val code = InviteLinkCodec.normalizeInput(value)
        if (code == null) {
            stateMutable.update { it.withInviteFailure(InviteLinkCodec.INVALID_INPUT) }
            return true
        }
        stateMutable.update { it.copy(joinPreview = null, pendingJoinCode = null, joinOutcome = null) }
        action("", invitation = true) {
            val result = repository.previewInvitation(code)
            stateMutable.update {
                it.copy(joinPreview = result, pendingJoinCode = code, info = null)
            }
        }
        return true
    }

    fun join(value: String) {
        val code = InviteLinkCodec.normalizeInput(value)
        if (code == null) {
            stateMutable.update { it.withInviteFailure(InviteLinkCodec.INVALID_INPUT) }
            return
        }
        action("", invitation = true) {
            val result = repository.requestJoin(code)
            stateMutable.update {
                it.copy(joinPreview = null, pendingJoinCode = null, joinOutcome = result)
            }
        }
    }

    fun confirmJoin() {
        val code = stateMutable.value.pendingJoinCode ?: return
        join(code)
    }

    fun manage(roomId: String, memberId: String, operation: String) {
        if (operation == "leave" ||
            !stateMutable.value.canChangeMember(roomId, uid, memberId, operation)) return
        action("멤버 정보를 변경했습니다.") {
            repository.changeMember(roomId, memberId, operation)
        }
    }

    fun leave(roomId: String) {
        if (!stateMutable.value.canChangeMember(roomId, uid, uid, "leave")) return
        action("방을 나갔습니다.") {
            repository.leaveRoom(roomId)
            if (stateMutable.value.selectedId == roomId) closeRoom()
        }
    }

    private fun closeRoomListeners() {
        roomGeneration++
        roomConfirmed = false
        membersConfirmed = false
        roomListener?.remove()
        roomListener = null
        membersListener?.remove()
        membersListener = null
    }

    override fun onCleared() {
        stop()
        super.onCleared()
    }
}
