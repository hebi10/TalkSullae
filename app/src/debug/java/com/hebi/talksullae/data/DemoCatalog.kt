package com.hebi.talksullae.data

internal val localDemoData: DemoData = DemoCatalog

internal object DemoCatalog : DemoData {
    override val rooms = listOf(
        RoomPreview("friday", "금요일 게임방", 6, "오늘도 게임 한 판 할까?", 2, "고양이"),
        RoomPreview("friends", "동네 친구들", 5, "이번 주에 다들 시간 돼?", 0, "토끼")
    )

    override val games = listOf(
        GamePreview("identity", "너 누구야?", "익명으로 대화하고 친구의 정체를 추리해요.", 4, 10, "약 5~10분"),
        GamePreview("liar", "라이어 채팅", "주제를 모르는 라이어를 찾아보세요.", 4, 10, "약 10~20분"),
        GamePreview("forbidden", "금지어 채팅", "상대가 자신의 금지어를 말하도록 유도해요.", 3, 10, "약 5~10분"),
        GamePreview("balance", "밸런스 예측", "친구의 A/B 선택을 예측해 보세요.", 2, 10, "약 5~15분")
    )

    override val roomMessages = listOf(
        MessagePreview("민지", "다들 왔네! 오늘 뭐 할까?", timeLabel = "오후 8:14"),
        MessagePreview("지훈", "오랜만에 너 누구야? 하자.", timeLabel = "오후 8:15"),
        MessagePreview("수빈", "이번에는 정체 절대 안 들킬 거야.", timeLabel = "오후 8:16"),
        MessagePreview("나", "일단 준비 완료!", isOwn = true, timeLabel = "오후 8:17")
    )

    override val anonymousMessages = listOf(
        MessagePreview("고양이", "무조건 난 살아남을 자신 있음.", avatar = "🐱"),
        MessagePreview("토끼", "너 요리도 못 하잖아.", avatar = "🐰"),
        MessagePreview("나 · 부엉이", "일단 나무부터 구해야 하는 거 아냐?", isOwn = true, avatar = "🦉"),
        MessagePreview("강아지", "난 물부터 확보할 거야.", avatar = "🐶"),
        MessagePreview("여우", "도구부터 만들어야지.", avatar = "🦊")
    )

    override val ranking = listOf(
        RankingPreview(1, "민지", 1560),
        RankingPreview(2, "나", 1240),
        RankingPreview(3, "수빈", 1010),
        RankingPreview(4, "도윤", 850),
        RankingPreview(5, "지훈", 610)
    )

    override val invitedRoomId = "friends"
    override val rankingTitle = "금요일 게임방 · 시즌 3"
    override val seasonLabel = "2026년 11월 · 예시 시즌"
    override val inviteHostName = "민지"
    override val requesterName = "예진"
    override val identityRound = DemoIdentityRound(
        lobbyTitle = "너 누구야? · 준비 4/5명 (예시)",
        lobbyMembers = listOf("민지", "지훈", "수빈", "도윤", "나"),
        waitingFor = "도윤",
        timer = "02:35",
        prompt = "친구 중 무인도에서 가장 오래 살아남을 사람은?",
        ownAlias = "부엉이",
        guessAliases = listOf("고양이", "토끼", "강아지", "여우"),
        resultLines = listOf(
            "성공한 추리: 3 / 4",
            "정체 적중: 3 × 100점 = 300점",
            "위장 보너스: +20점",
            "내 획득 점수: +320점 (예시)"
        )
    )

    override fun initialMembers(roomId: String): List<MemberPreview> =
        DemoRoomMembers.initialMembers(roomId)

    override fun initialOwner(roomId: String): String = DemoRoomMembers.initialOwner(roomId)
}

internal object DemoRoomMembers {
    const val MY_ID = LOCAL_DEMO_MEMBER_ID

    fun initialMembers(roomId: String): List<MemberPreview> = when (roomId) {
        "friday" -> listOf(
            MemberPreview("me", "나"),
            MemberPreview("minji", "민지"),
            MemberPreview("jihun", "지훈"),
            MemberPreview("subin", "수빈"),
            MemberPreview("doyun", "도윤"),
            MemberPreview("hyunwoo", "현우")
        )
        "friends" -> listOf(
            MemberPreview("me", "나"),
            MemberPreview("minji", "민지"),
            MemberPreview("jihun", "지훈"),
            MemberPreview("subin", "수빈"),
            MemberPreview("doyun", "도윤")
        )
        else -> listOf(MemberPreview(MY_ID, "나"))
    }

    fun initialOwner(roomId: String): String =
        if (roomId == "friends") "minji" else MY_ID
}
