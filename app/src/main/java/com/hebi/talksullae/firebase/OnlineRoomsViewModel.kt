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

data class OnlineRoomsState(
    val entries: List<CloudRoomIndex> = emptyList(),
    val selectedId: String? = null,
    val selectedRoom: CloudRoom? = null,
    val members: List<CloudMember> = emptyList(),
    val working: Boolean = false,
    val loading: Boolean = true,
    val invite: Invitation? = null,
    val joinPreview: InvitationPreview? = null,
    val pendingJoinCode: String? = null,
    val joinOutcome: JoinResult? = null,
    val createdRoomId: String? = null,
    val info: String? = null,
    val error: String? = null
) {
    val joinOutcomeEntry: CloudRoomIndex?
        get() = if (loading || error != null) null else entries.firstOrNull { it.id == joinOutcome?.roomId }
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

    fun start() {
        if (listListener != null) return
        val generation = ++listGeneration
        listListener = repository.watchMyRooms(uid,
            { result ->
                if (generation != listGeneration) return@watchMyRooms
                val selectedId = stateMutable.value.selectedId
                if (selectedId != null && result.none {
                    it.id == selectedId && it.status == "active"
                }) {
                    revokeSelectedRoom("이 방의 가입 상태가 변경되어 목록으로 돌아왔습니다.")
                    stateMutable.update { it.copy(entries = result, error = null, loading = false) }
                } else {
                    stateMutable.update { it.copy(entries = result, error = null, loading = false) }
                }
            },
            { message ->
                if (generation == listGeneration) {
                    revokeSelectedRoom(message)
                    stateMutable.update { it.copy(entries = emptyList(), loading = false, error = message) }
                }
            }
        )
    }

    fun retry() {
        listListener?.remove()
        listListener = null
        stateMutable.update { it.copy(loading = true, error = null) }
        start()
    }

    fun stop(preserveInvite: Boolean = false) {
        listGeneration++
        actionGeneration++
        actionJob?.cancel()
        actionJob = null
        listListener?.remove()
        listListener = null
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
        closeRoomListeners()
        stateMutable.update { it.copy(
            selectedId = roomId, selectedRoom = null, members = emptyList(), invite = null,
            joinOutcome = it.joinOutcome?.takeUnless { outcome -> outcome.roomId == roomId },
            error = null
        ) }
        val entry = stateMutable.value.entries.firstOrNull { it.id == roomId }
        if (entry?.status != "active") return
        val generation = roomGeneration
        val roomRegistration = repository.watchRoom(roomId,
            { value -> if (generation == roomGeneration && stateMutable.value.selectedId == roomId)
                stateMutable.update { it.copy(selectedRoom = value) } },
            { message -> if (generation == roomGeneration) revokeSelectedRoom(message) }
        )
        if (generation != roomGeneration) { roomRegistration.remove(); return }
        roomListener = roomRegistration
        val memberRegistration = repository.watchMembers(roomId,
            { value -> if (generation == roomGeneration && stateMutable.value.selectedId == roomId)
                stateMutable.update { it.copy(members = value) } },
            { message -> if (generation == roomGeneration) revokeSelectedRoom(message) }
        )
        if (generation == roomGeneration) membersListener = memberRegistration else memberRegistration.remove()
    }

    private fun revokeSelectedRoom(message: String) {
        actionGeneration++
        actionJob?.cancel()
        actionJob = null
        closeRoomListeners()
        stateMutable.update {
            it.copy(
                selectedId = null, selectedRoom = null,
                members = emptyList(), invite = null, working = false, info = message
            )
        }
    }

    fun closeRoom() {
        closeRoomListeners()
        stateMutable.update {
            it.copy(selectedId = null, selectedRoom = null, members = emptyList(), invite = null)
        }
    }

    fun clearNotice() = stateMutable.update { it.copy(info = null, error = null) }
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

    private fun action(successMessage: String, block: suspend () -> Unit) {
        if (stateMutable.value.working) return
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
                if (generation == actionGeneration)
                    stateMutable.update { it.copy(error = e.localizedMessage ?: "연결 오류가 발생했습니다.") }
            } finally {
                if (generation == actionGeneration) stateMutable.update { it.copy(working = false) }
            }
        }
    }

    fun createRoom(name: String, description: String, approval: Boolean) =
        action("새 온라인 방이 생성됐습니다.") {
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
        if (target.recipientUid != uid || current.loading || current.error != null || current.working) return false
        if (current.entries.none { it.id == target.roomId && it.status == "active" }) {
            stateMutable.update { it.copy(info = "현재 접근할 수 없는 방입니다.") }
            return true
        }
        if (current.selectedId != target.roomId) openRoom(target.roomId)
        return true
    }

    fun previewInvite(value: String): Boolean {
        if (stateMutable.value.working) return false
        val code = InviteLinkCodec.normalizeInput(value)
        if (code == null) {
            stateMutable.update { it.copy(error = "초대 코드 또는 링크 형식이 올바르지 않습니다.") }
            return true
        }
        stateMutable.update { it.copy(joinPreview = null, pendingJoinCode = null, joinOutcome = null) }
        action("") {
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
            stateMutable.update { it.copy(error = "초대 코드가 올바르지 않습니다.") }
            return
        }
        action("") {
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

    fun manage(roomId: String, memberId: String, operation: String) =
        action("멤버 관리 요청이 서버에서 처리됐습니다.") {
            repository.changeMember(roomId, memberId, operation)
        }

    fun leave(roomId: String) = action("방을 나갔습니다.") {
        repository.leaveRoom(roomId)
        closeRoom()
    }

    private fun closeRoomListeners() {
        roomGeneration++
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
