package com.hebi.talksullae.data

/**
 * Local, disposable preview content. There is no network room or saved game result in 2-A.
 */
data class RoomPreview(
    val id: String,
    val name: String,
    val memberCount: Int,
    val recentMessage: String,
    val unreadCount: Int,
    val icon: String? = null
)

data class GamePreview(
    val id: String,
    val name: String,
    val description: String,
    val minimumPlayers: Int,
    val maximumPlayers: Int,
    val duration: String
)

data class MessagePreview(
    val sender: String,
    val text: String,
    val isOwn: Boolean = false,
    val avatar: String? = null,
    val timeLabel: String? = null,
)

data class RankingPreview(
    val place: Int,
    val name: String,
    val points: Int
)

internal const val LOCAL_DEMO_MEMBER_ID = "me"

internal interface DemoData {
    val rooms: List<RoomPreview>
    val games: List<GamePreview>
    val roomMessages: List<MessagePreview>
    val anonymousMessages: List<MessagePreview>
    val ranking: List<RankingPreview>
    val invitedRoomId: String
    val rankingTitle: String
    val seasonLabel: String
    val inviteHostName: String
    val requesterName: String
    val identityRound: DemoIdentityRound

    fun initialMembers(roomId: String): List<MemberPreview>
    fun initialOwner(roomId: String): String
}

internal data class DemoIdentityRound(
    val lobbyTitle: String,
    val lobbyMembers: List<String>,
    val waitingFor: String,
    val timer: String,
    val prompt: String,
    val ownAlias: String,
    val guessAliases: List<String>,
    val resultLines: List<String>
)
