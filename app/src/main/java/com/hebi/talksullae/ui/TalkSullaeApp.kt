package com.hebi.talksullae.ui

import android.app.Activity
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import com.hebi.talksullae.design.LobbyActions
import com.hebi.talksullae.design.LobbyHeading
import com.hebi.talksullae.design.MaskAvatar
import com.hebi.talksullae.design.spotlightBlue
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hebi.talksullae.data.LOCAL_DEMO_MEMBER_ID
import com.hebi.talksullae.data.RoomDraft
import com.hebi.talksullae.data.RoomPreview
import com.hebi.talksullae.data.RoomPreviewMode
import com.hebi.talksullae.ui.entry.CreateRoomScreen
import com.hebi.talksullae.ui.entry.OnboardingScreen
import com.hebi.talksullae.ui.entry.WelcomeScreen
import com.hebi.talksullae.update.LocalPlayUpdates
import com.hebi.talksullae.update.PlayUpdateNotice
import com.hebi.talksullae.ui.entry.UserProfileEditorScreen
import com.hebi.talksullae.ui.entry.ServiceNoticeScreen
import com.hebi.talksullae.ui.rooms.InviteScreen
import com.hebi.talksullae.ui.rooms.MembersScreen
import com.hebi.talksullae.data.DemoData
import com.hebi.talksullae.data.DemoIdentityRound
import com.hebi.talksullae.data.localDemoData
import com.hebi.talksullae.data.GamePreview
import com.hebi.talksullae.data.MessagePreview
import com.hebi.talksullae.design.AppTopBar
import com.hebi.talksullae.design.CenteredInfo
import com.hebi.talksullae.design.ContentCard
import com.hebi.talksullae.design.GameCard
import com.hebi.talksullae.design.MessageBubble
import com.hebi.talksullae.design.PreviewNotice
import com.hebi.talksullae.design.PrimaryAction
import com.hebi.talksullae.design.RoomCard
import com.hebi.talksullae.design.SectionTitle
import com.hebi.talksullae.design.TalkSullaeTheme
import com.hebi.talksullae.BuildConfig
import com.hebi.talksullae.firebase.FirebaseBridge
import com.hebi.talksullae.firebase.PushDeviceRepository
import com.hebi.talksullae.firebase.RoomNotificationTarget
import com.hebi.talksullae.firebase.GoogleLogin
import com.hebi.talksullae.firebase.UserProfile
import com.hebi.talksullae.firebase.UserProfileRepository
import com.hebi.talksullae.firebase.ServiceNotice
import com.hebi.talksullae.firebase.ServiceNoticeRepository
import com.hebi.talksullae.ui.profile.MyCareerSection
import com.hebi.talksullae.ui.profile.PushNotificationSettings
import com.hebi.talksullae.firebase.ProfileResponseGuard
import com.hebi.talksullae.firebase.ProfileRequestVersions
import com.hebi.talksullae.firebase.googleUid
import com.hebi.talksullae.ui.rooms.OnlineRoomsHost
import com.hebi.talksullae.ui.safety.AccountDeletionScreen
import com.hebi.talksullae.ui.safety.SafetyReportScreen
import com.hebi.talksullae.ui.safety.SafetyReportViewModel
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val Welcome = "welcome"
private const val Onboarding = "onboarding"
private const val Members = "members"
private const val Online = "online"
private const val Main = "main"
private const val Room = "room"
private const val Game = "game"
private const val Create = "create"
private const val Invite = "invite"
private const val Settings = "settings"
private const val SafetyReport = "safety-report"
private const val AccountDeletion = "account-deletion"
private const val ProfileSetup = "profile-setup"
private const val ProfileEditor = "profile-editor"
private const val ProfileLoadError = "profile-load-error"
private const val ServiceNotices = "service-notices"

private val LocalDemoRoutes = setOf(Members, Room, Game, Create, Invite)

internal fun restoreTalkSullaeRoute(savedRoute: String, allowDemo: Boolean, configured: Boolean): String {
    if (allowDemo || savedRoute !in LocalDemoRoutes) return savedRoute
    return if (configured) Onboarding else Welcome
}

private data class NavItem(val id: String, val title: String, val icon: ImageVector)

@Composable
fun TalkSullaeApp(
    initialDarkTheme: Boolean = true,
    onDarkThemeChanged: (Boolean) -> Unit = {},
    incomingInviteCode: String? = null,
    incomingInviteDeliveryId: Long = 0L,
    onInviteCodeHandled: () -> Unit = {},
    incomingNotification: RoomNotificationTarget? = null,
    notificationDeliveryId: Long = 0L,
    onNotificationHandled: () -> Unit = {}
) {
    var isDark by rememberSaveable { mutableStateOf(initialDarkTheme) }
    SideEffect { onDarkThemeChanged(isDark) }
    val context = LocalContext.current
    val activity = context as? Activity
    val configured = remember(context) { FirebaseBridge.isReady(context) }
    val demo = if (BuildConfig.DEBUG && !configured && BuildConfig.DEMO_MODE_ENABLED) localDemoData else null
    val allowDemo = demo != null
    val auth = remember(configured) { if (configured) FirebaseAuth.getInstance() else null }
    var signedUser by remember { mutableStateOf<FirebaseUser?>(auth?.currentUser) }
    var loginBusy by remember { mutableStateOf(false) }
    var loginError by remember { mutableStateOf<String?>(null) }
    val profileRepository = remember(configured) { if (configured) UserProfileRepository() else null }
    val noticeRepository = remember(configured) { if(configured) ServiceNoticeRepository() else null }
    var notice by remember(signedUser?.uid) { mutableStateOf<ServiceNotice?>(null) }
    var onlineProfile by remember(signedUser?.uid) { mutableStateOf<UserProfile?>(null) }
    var profileLoading by remember(signedUser?.uid) { mutableStateOf(signedUser != null) }
    var profileSaving by remember { mutableStateOf(false) }
    var profileError by remember { mutableStateOf<String?>(null) }
    var profileRetry by remember { mutableStateOf(0) }
    val profileRequestVersions = remember { ProfileRequestVersions() }
    val scope = rememberCoroutineScope()
    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { signedUser = it.currentUser }
        auth?.addAuthStateListener(listener)
        onDispose { auth?.removeAuthStateListener(listener) }
    }
    val routeSaver = remember(allowDemo, configured) {
        Saver<String, String>(
            save = { it },
            restore = { restoreTalkSullaeRoute(it, allowDemo, configured) },
        )
    }
    var route by rememberSaveable(stateSaver = routeSaver) { mutableStateOf(Welcome) }
    val reportModel: SafetyReportViewModel? = if (route == SafetyReport) viewModel() else null
    val reportGoogleUid = signedUser.googleUid()
    LaunchedEffect(reportModel, reportGoogleUid) {
        reportModel?.accountChanged(reportGoogleUid)
    }
    var mainTab by rememberSaveable { mutableStateOf("rooms") }
    // Keep only the user's intent through login, notices and profile setup, never an invite code.
    var openCodeEntry by rememberSaveable { mutableStateOf(false) }
    var previewAvatar by rememberSaveable { mutableStateOf("부엉이") }
    LaunchedEffect(incomingInviteCode, incomingInviteDeliveryId,
        signedUser?.uid, onlineProfile?.nickname) {
        if (incomingInviteCode != null) {
            openCodeEntry = false
            if (signedUser == null && configured) {
                route = Onboarding
            } else if (signedUser != null && onlineProfile != null) {
                route = Main
                mainTab = "rooms"
            }
        }
    }
    LaunchedEffect(incomingNotification, notificationDeliveryId, signedUser?.uid, onlineProfile?.nickname, profileLoading) {
        val target = incomingNotification ?: return@LaunchedEffect
        val current = signedUser
        if (current == null && configured) route = Onboarding
        else if (current != null && current.uid != target.recipientUid) {
            onNotificationHandled()
        } else if (current != null && onlineProfile != null && !profileLoading) {
            openCodeEntry = false
            route = Main
            mainTab = "rooms"
        }
    }
    var onlineDepth by remember { mutableStateOf(false) }
    LaunchedEffect(mainTab, signedUser?.uid) { onlineDepth = false }
    LaunchedEffect(signedUser?.uid, profileRetry) {
        val user = signedUser
        val loadToken = profileRequestVersions.beginLoad()
        profileSaving = false
        if (user == null) {
            onlineProfile = null
            profileLoading = false
            profileError = null
            notice = null
            if (route == ProfileSetup || route == ProfileEditor || route == ProfileLoadError || route == ServiceNotices) {
                route = Welcome
            }
        } else {
            profileLoading = true
            profileError = null
            try {
                val requiredNotice = requireNotNull(noticeRepository).load()
                if(signedUser?.uid != user.uid || !profileRequestVersions.isLatestLoad(loadToken)) return@LaunchedEffect
                notice = requiredNotice
                if(requiredNotice != null) {
                    onlineProfile = null
                    route = ServiceNotices
                    return@LaunchedEffect
                }
                val saved = requireNotNull(profileRepository).load(user.uid)
                if (signedUser?.uid != user.uid || !profileRequestVersions.isLatestLoad(loadToken)) {
                    return@LaunchedEffect
                }
                onlineProfile = saved
                if (saved == null) {
                    route = ProfileSetup
                } else if (route == Welcome || route == Onboarding ||
                    route == ProfileSetup || route == ProfileLoadError || route == ServiceNotices
                ) {
                    route = Main
                    mainTab = "rooms"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (signedUser?.uid == user.uid && profileRequestVersions.isLatestLoad(loadToken)) {
                    profileError = e.localizedMessage ?: "프로필을 확인할 수 없습니다."
                    route = ProfileLoadError
                }
            } finally {
                if (signedUser?.uid == user.uid && profileRequestVersions.isLatestLoad(loadToken)) {
                    profileLoading = false
                }
            }
        }
    }
    LaunchedEffect(signedUser?.uid, onlineProfile?.nickname) {
        val current = signedUser
        if (current != null && onlineProfile != null) {
            try {
                PushDeviceRepository(context.applicationContext)
                    .reconcileCurrentToken(current.uid)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // A transient FCM failure is retried on the next authenticated app entry.
            }
        }
    }
    var roomTab by rememberSaveable { mutableStateOf("chat") }
    var gameId by rememberSaveable { mutableStateOf("identity") }
    var gamePhase by rememberSaveable { mutableStateOf("lobby") }
    var selectedRoom by rememberSaveable { mutableStateOf(demo?.rooms?.firstOrNull()?.id.orEmpty()) }
    var chatInput by rememberSaveable { mutableStateOf("") }
    var previewNickname by rememberSaveable { mutableStateOf("게스트") }
    var pendingInvitePreview by rememberSaveable { mutableStateOf(false) }
    val previewRooms = remember(demo) {
        mutableStateListOf<RoomPreview>().apply { addAll(demo?.rooms.orEmpty()) }
    }
    val kickedMembers = remember { mutableStateMapOf<String, Set<String>>() }
    val ownerOverrides = remember { mutableStateMapOf<String, String>() }
    val roomMembers = demo?.initialMembers(selectedRoom).orEmpty().filterNot {
        it.id in (kickedMembers[selectedRoom] ?: emptySet())
    }
    val ownerId = ownerOverrides[selectedRoom] ?: demo?.initialOwner(selectedRoom).orEmpty()
    val isRoomOwner = ownerId == LOCAL_DEMO_MEMBER_ID
    val localMessages = remember { mutableStateListOf<MessagePreview>() }

    val openRoom: (String) -> Unit = {
        selectedRoom = it
        roomTab = "chat"
        route = Room
    }
    val goBack: () -> Unit = {
        when (route) {
            Onboarding -> { openCodeEntry = false; route = Welcome }
            ProfileEditor -> {
                profileRequestVersions.invalidateSave()
                profileSaving = false
                route = Main
                mainTab = "profile"
            }
            ProfileLoadError -> profileRetry++
            ProfileSetup, ServiceNotices -> Unit
            Create, Settings -> route = Main
            SafetyReport -> if (reportModel?.close() == true) route = Settings
            AccountDeletion -> route = Settings
            Invite -> {
                route = if (pendingInvitePreview) Main else Room
                pendingInvitePreview = false
            }
            Members, Game -> route = Room
            Online -> route = Main
            else -> route = Main
        }
    }
    BackHandler(enabled = route != Main && route != Welcome && route != ProfileSetup &&
        route != ProfileLoadError && route != ServiceNotices) { goBack() }

    val currentRoom = previewRooms.firstOrNull { it.id == selectedRoom } ?: previewRooms.firstOrNull()
    val selectedGame = demo?.games?.let { games ->
        games.firstOrNull { it.id == gameId } ?: games.firstOrNull()
    }
    val editingRoomChat = route == Room && roomTab == "chat" &&
        WindowInsets.ime.getBottom(LocalDensity.current) > 0

    val previewUpdate = LocalPlayUpdates.current?.isPreview == true
    val canPreviewUpdate = {
        previewUpdate && route == Welcome && !loginBusy &&
            incomingInviteCode == null && incomingNotification == null
    }
    TalkSullaeTheme(darkTheme = isDark) {
        PlayUpdateNotice(canPreviewUpdate, installNotice = false)
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                if (route != Welcome && !(route == Main && (allowDemo ||
                    (signedUser != null && onlineProfile != null && !profileLoading)))) AppTopBar(
                    title = when (route) {
                        Welcome -> "톡술래"
                        Onboarding -> if (allowDemo) "닉네임 · 아바타" else "로그인"
                        Main -> if (allowDemo && mainTab == "rooms") "내 방" else "톡술래"
                        Room, Invite -> currentRoom?.name ?: "톡술래"
                        Members -> "멤버 관리"
                        Online -> "온라인 방"
                        Game -> selectedGame?.name ?: "톡술래"
                        Create -> "새 방 만들기"
                        Settings -> "설정"
                        SafetyReport -> "안전 신고"
                        AccountDeletion -> "계정 삭제"
                        ProfileSetup -> "닉네임 설정"
                        ProfileEditor -> "프로필 편집"
                        ProfileLoadError -> "프로필 확인"
                        ServiceNotices -> "이용약관 및 개인정보 안내"
                        else -> "톡술래"
                    },
                    subtitle = when (route) {
                        Room -> if (editingRoomChat) null else "데모 채팅"
                        Main -> if (allowDemo) {
                            if (mainTab == "rooms") "로컬 데모 · 온라인 방 관리 별도" else "채팅으로 즐기는 추리 게임 · 데모"
                        } else null
                        Game -> "게임 흐름 미리보기 · 실제 플레이 아님"
                        Online -> "초대 코드 · 멤버 관리"
                        Welcome, Onboarding, SafetyReport, AccountDeletion,
                        ProfileSetup, ProfileEditor, ProfileLoadError, ServiceNotices -> null
                        else -> if (allowDemo) "채팅으로 즐기는 추리 게임 · 데모" else null
                    },
                    onBack = if (route == Main || route == Welcome || route == ProfileSetup ||
                        route == ProfileLoadError || route == ServiceNotices) null else goBack
                )
            },
            bottomBar = {
                PlayUpdateNotice(canPreviewUpdate, installNotice = true)
                if (route == Main && !profileLoading && !onlineDepth) {
                    MainNavigation(current = mainTab, onSelect = { mainTab = it })
                }
            }
        ) { padding ->
            Box(
                modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)
                    .background(MaterialTheme.colorScheme.background)
            ) {
                if (profileLoading && signedUser != null) {
                    Column(
                        Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator()
                        Text("프로필 확인 중…")
                    }
                } else when (route) {
                    ProfileLoadError -> Column(
                        modifier = Modifier.fillMaxSize().padding(16.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(profileError ?: "프로필을 확인할 수 없습니다.")
                        PrimaryAction(
                            "다시 시도",
                            onClick = { profileRetry++ },
                            modifier = Modifier.fillMaxWidth().testTag("profile-retry")
                        )
                        OutlinedButton(onClick = {
                            profileRequestVersions.invalidateSave()
                            scope.launch {
                                try {
                                    if (activity != null) GoogleLogin(activity).signOut() else auth?.signOut()
                                } finally {
                                    auth?.signOut()
                                    route = Welcome
                                }
                            }
                        },modifier=Modifier.fillMaxWidth().testTag("profile-error-signout")) {
                            Text("로그아웃")
                        }
                    }
                    ServiceNotices -> {
                        val currentNotice = notice
                        val requestUid = signedUser?.uid
                        if(currentNotice == null || requestUid == null) {
                            PrimaryAction("정책 다시 불러오기",onClick={profileRetry++},modifier=Modifier.fillMaxWidth())
                        } else {
                            ServiceNoticeScreen(currentNotice,profileSaving,profileError,
                                onAccept={
                                    if(!profileSaving) {
                                        val token = profileRequestVersions.beginSave()
                                        profileSaving=true
                                        profileError=null
                                        scope.launch {
                                            try {
                                                requireNotNull(noticeRepository).accept(requestUid,currentNotice)
                                                if(ProfileResponseGuard.isCurrent(requestUid,signedUser?.uid,ServiceNotices,route,
                                                    token,profileRequestVersions.saveVersion)){
                                                    profileLoading=true
                                                    profileRetry++
                                                }
                                            } catch(e: CancellationException) {
                                                throw e
                                            } catch(e: Exception) {
                                                if(ProfileResponseGuard.isCurrent(requestUid,signedUser?.uid,ServiceNotices,route,
                                                    token,profileRequestVersions.saveVersion)){
                                                    profileError=e.localizedMessage?:"정책 확인 기록을 저장할 수 없습니다."
                                                }
                                            } finally {
                                                if(ProfileResponseGuard.isCurrent(requestUid,signedUser?.uid,ServiceNotices,route,
                                                    token,profileRequestVersions.saveVersion)) profileSaving=false
                                            }
                                        }
                                    }
                                },
                                onDecline={
                                    profileRequestVersions.invalidateSave()
                                    if(activity != null) scope.launch { GoogleLogin(activity).signOut(); route=Welcome }
                                    else { auth?.signOut(); route=Welcome }
                                },
                                onReload={profileRetry++},accountKey=requestUid)
                        }
                    }
                    ProfileSetup, ProfileEditor -> UserProfileEditorScreen(
                        current = if (route == ProfileEditor) onlineProfile else null,
                        firstSetup = route == ProfileSetup,
                        saving = profileSaving,
                        error = profileError,
                        onSave = { nickname, avatar ->
                            val savedRoute = route
                            val requestUid = signedUser?.uid
                            if (requestUid == null) {
                                profileError = "Google 로그인 후 프로필을 저장해 주세요."
                            } else {
                                val requestToken = profileRequestVersions.beginSave()
                                scope.launch {
                                    profileSaving = true
                                    profileError = null
                                    try {
                                        val updated = requireNotNull(profileRepository).save(nickname, avatar)
                                        if (ProfileResponseGuard.isCurrent(
                                                requestUid, signedUser?.uid,
                                                savedRoute, route,
                                                requestToken, profileRequestVersions.saveVersion
                                            )
                                        ) {
                                            onlineProfile = updated
                                            route = Main
                                            mainTab = if (savedRoute == ProfileSetup) "rooms" else "profile"
                                        }
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        if (ProfileResponseGuard.isCurrent(
                                                requestUid, signedUser?.uid,
                                                savedRoute, route,
                                                requestToken, profileRequestVersions.saveVersion
                                            )
                                        ) {
                                            profileError = e.localizedMessage ?: "프로필을 저장할 수 없습니다."
                                        }
                                    } finally {
                                        if (profileRequestVersions.isLatestSave(requestToken)) {
                                            profileSaving = false
                                        }
                                    }
                                }
                            }
                        }
                    )
                    Welcome -> WelcomeScreen(
                        onlineConfigured = configured && activity != null,
                        allowPreview = allowDemo,
                        onContinue = {
                            pendingInvitePreview = false
                            openCodeEntry = false
                            route = Onboarding
                        },
                        onInvitePreview = {
                            pendingInvitePreview = allowDemo
                            openCodeEntry = !allowDemo
                            route = Onboarding
                        }
                    )
                    Onboarding -> OnboardingScreen(
                        allowDemo = allowDemo,
                        joiningByCode = openCodeEntry,
                        onPreviewAvatar = { previewAvatar = it },
                        onContinueDemo = {
                            previewNickname = it
                            if (pendingInvitePreview && demo != null) {
                                selectedRoom = demo.invitedRoomId
                                route = Invite
                            } else {
                                route = Main
                            }
                        },
                        onGoogleSignIn = if (configured && activity != null) ({
                            scope.launch {
                                loginBusy = true
                                loginError = null
                                try {
                                    val user = GoogleLogin(activity).signIn()
                                    signedUser = user
                                    profileLoading = true
                                    profileRetry++
                                } catch (_: GetCredentialCancellationException) {
                                    loginError = "Google 로그인을 완료하지 못했습니다. 다시 시도해 주세요."
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    loginError = e.localizedMessage ?: "Google 로그인에 실패했습니다."
                                } finally {
                                    loginBusy = false
                                }
                            }
                        }) else null,
                        signInBusy = loginBusy,
                        authError = loginError
                    )
                    Main -> if (signedUser != null && onlineProfile != null) {
                        val signOut: () -> Unit = {
                            if (activity != null) {
                                scope.launch {
                                    GoogleLogin(activity).signOut()
                                    onlineDepth = false
                                    openCodeEntry = false
                                    route = Welcome
                                }
                            }
                        }
                        when (mainTab) {
                            "rooms", "records" -> OnlineRoomsHost(
                                uid = requireNotNull(signedUser).uid,
                                accountName = requireNotNull(onlineProfile).nickname,
                                accountAvatar = requireNotNull(onlineProfile).avatar,
                                openCodeEntry = openCodeEntry && mainTab == "rooms" &&
                                    incomingInviteCode == null && incomingNotification == null,
                                onCodeEntryOpened = { openCodeEntry = false },
                                onClose = { onlineDepth = false; mainTab = "rooms" },
                                onSignOut = signOut,
                                entryMode = if (mainTab == "records") "records" else "rooms",
                                onRoomDepthChanged = { onlineDepth = it },
                                incomingInviteCode = incomingInviteCode,
                                incomingInviteDeliveryId = incomingInviteDeliveryId,
                                onInviteCodeHandled = onInviteCodeHandled,
                                incomingNotification = incomingNotification,
                                notificationDeliveryId = notificationDeliveryId,
                                onNotificationHandled = onNotificationHandled,
                                showClose = false,
                                allowUpdate = {
                                    route == Main && mainTab == "rooms" && !loginBusy && !profileLoading &&
                                        !profileSaving && signedUser != null && onlineProfile != null &&
                                        incomingInviteCode == null && incomingNotification == null
                                },
                            )
                            else -> ProfileScreen(
                                darkTheme = isDark,
                                onThemeChange = { isDark = it },
                                onSettings = { route = Settings },
                                nickname = requireNotNull(onlineProfile).nickname,
                                actualProfile = onlineProfile,
                                actualUid = requireNotNull(signedUser).uid,
                                onSignOut = signOut,
                                onEditProfile = {
                                    profileRequestVersions.invalidateSave()
                                    profileError = null
                                    route = ProfileEditor
                                }
                            )
                        }
                    } else if (demo != null) {
                        when (mainTab) {
                            "rooms" -> RoomsScreen(
                                rooms = previewRooms,
                                avatar = previewAvatar,
                                openRoom = openRoom,
                                onCreate = { route = Create },
                                onOpenOnline = if (signedUser != null) ({ route = Online }) else null,
                                onInvitePreview = {
                                    selectedRoom = demo.invitedRoomId
                                    pendingInvitePreview = true
                                    route = Invite
                                }
                            )
                            "records" -> RankingsScreen(title = "내 기록", demo = demo)
                            else -> ProfileScreen(
                                darkTheme = isDark,
                                onThemeChange = { isDark = it },
                                onSettings = { route = Settings },
                                nickname = onlineProfile?.nickname ?: previewNickname,
                                previewAvatar = previewAvatar,
                                actualProfile = if (signedUser != null) onlineProfile else null,
                                onEditProfile = if (signedUser != null && onlineProfile != null) ({
                                    profileRequestVersions.invalidateSave()
                                    profileError = null
                                    route = ProfileEditor
                                }) else null
                            )
                    }
                    } else {
                        UnavailableScreen(
                            title = "Google 로그인 필요",
                            description = "로그인 후 방을 만들거나 초대 코드로 참여할 수 있습니다.",
                            onBack = { route = Onboarding }
                        )
                    }
                    Room -> if (demo != null) DemoRoomLayout(
                        currentTab = roomTab,
                        onSelectTab = { roomTab = it },
                        memberCount = roomMembers.size,
                        onMembers = { route = Members },
                        onInvite = if (isRoomOwner) ({ pendingInvitePreview = false; route = Invite }) else null,
                        editingChat = editingRoomChat
                    ) { scrollableActions ->
                        when (roomTab) {
                            "chat" -> RoomChatScreen(
                                messages = demo.roomMessages + localMessages,
                                featuredGame = demo.games.first { it.id == "identity" },
                                editingChat = editingRoomChat,
                                scrollableActions = scrollableActions,
                                input = chatInput,
                                onInput = { chatInput = it },
                                onSend = {
                                    if (chatInput.isNotBlank()) {
                                        val localTime = LocalTime.now()
                                            .format(DateTimeFormatter.ofPattern("a h:mm", Locale.KOREAN))
                                        localMessages.add(MessagePreview("나", chatInput.trim(), isOwn = true, timeLabel = localTime))
                                        chatInput = ""
                                    }
                                },
                                onGame = {
                                    gameId = "identity"
                                    gamePhase = "lobby"
                                    route = Game
                                }
                            )
                            "games" -> GamesScreen(demo.games) { game ->
                                gameId = game.id
                                gamePhase = "lobby"
                                route = Game
                            }
                            else -> RankingsScreen(title = demo.rankingTitle, demo = demo)
                        }
                    }
                    Game -> if (demo != null && selectedGame != null) GamePreviewScreen(
                        game = selectedGame,
                        demo = demo,
                        phase = gamePhase,
                        onNext = { gamePhase = it },
                        onRoom = {
                            roomTab = "chat"
                            route = Room
                        }
                    )
                    Online -> {
                        val user = signedUser
                        if (user != null) {
                            OnlineRoomsHost(
                                uid = user.uid,
                                accountName = onlineProfile?.nickname ?: "닉네임 설정 필요",
                                onClose = { route = Main },
                                onSignOut = {
                                    if (activity != null) {
                                        scope.launch {
                                            GoogleLogin(activity).signOut()
                                            route = Welcome
                                        }
                                    }
                                }
                            )
                        } else {
                            UnavailableScreen(
                                title = "로그인 필요",
                                description = "Google 계정으로 로그인 후 온라인 방을 이용할 수 있습니다.",
                                onBack = goBack
                            )
                        }
                    }
                    Create -> if (allowDemo) CreateRoomScreen(
                        onCreatePreview = { draft ->
                            val roomId = "local-${previewRooms.size + 1}"
                            previewRooms.add(
                                RoomPreview(
                                    id = roomId,
                                    name = draft.name,
                                    memberCount = 1,
                                    recentMessage = "이 기기 전용 미리보기 방",
                                    unreadCount = 0
                                )
                            )
                            selectedRoom = roomId
                            roomTab = "chat"
                            route = Room
                        },
                        onCancel = { route = Main }
                    )
                    Invite -> if (demo != null && currentRoom != null) InviteScreen(
                        roomName = currentRoom.name,
                        hostName = demo.inviteHostName,
                        requesterName = demo.requesterName,
                        isOwner = isRoomOwner,
                        guestOnly = pendingInvitePreview,
                        onViewMembers = { pendingInvitePreview = false; route = Members },
                        onBack = goBack
                    )
                    Members -> if (currentRoom != null) MembersScreen(
                        roomName = currentRoom.name,
                        members = roomMembers,
                        ownerId = ownerId,
                        onInvite = { pendingInvitePreview = false; route = Invite },
                        onKickPreview = { memberId ->
                            kickedMembers[selectedRoom] =
                                (kickedMembers[selectedRoom] ?: emptySet()) + memberId
                        },
                        onTransferPreview = { memberId ->
                            ownerOverrides[selectedRoom] = memberId
                        }
                    )
                    Settings -> SettingsScreen(
                        notificationUid = signedUser?.uid,
                        darkTheme = isDark,
                        onThemeChange = { isDark = it },
                        onSafetyReport = { route = SafetyReport },
                        onAccountDeletion = { route = AccountDeletion },
                        onBack = goBack
                    )
                    AccountDeletion -> AccountDeletionScreen(
                        onBack = goBack,
                        onSignedOut = { signedUser = null; route = Welcome }
                    )
                    SafetyReport -> reportModel?.let { model ->
                        SafetyReportScreen(
                            model = model,
                            googleUid = reportGoogleUid,
                            onSignIn = if (configured && activity != null) ({
                                model.signIn { signedUser = GoogleLogin(activity).signIn() }
                            }) else null,
                            onBack = goBack
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun MainNavigation(current: String, onSelect: (String) -> Unit) {
    val tabs = listOf(
        NavItem("rooms", "내 방", Icons.Default.Groups),
        NavItem("records", "기록", Icons.Default.EmojiEvents),
        NavItem("profile", "마이", Icons.Default.Person)
    )
    val colors = MaterialTheme.colorScheme
    NavigationBar(containerColor = colors.surface, tonalElevation = 0.dp) {
        tabs.forEach { tab ->
            NavigationBarItem(
                selected = current == tab.id,
                onClick = { onSelect(tab.id) },
                icon = { Icon(tab.icon, contentDescription = null) },
                label = { Text(tab.title, fontWeight = if (current == tab.id) FontWeight.Bold else FontWeight.Medium) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = Color.White, selectedTextColor = colors.onSurface,
                    indicatorColor = colors.spotlightBlue,
                    unselectedIconColor = colors.onSurfaceVariant, unselectedTextColor = colors.onSurfaceVariant
                ),
                alwaysShowLabel = true,
                modifier = Modifier.testTag("main-tab-${tab.id}")
            )
        }
    }
}

@Composable
private fun DemoRoomLayout(
    currentTab: String,
    onSelectTab: (String) -> Unit,
    memberCount: Int,
    onMembers: () -> Unit,
    onInvite: (() -> Unit)?,
    editingChat: Boolean,
    content: @Composable ((@Composable () -> Unit)?) -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxSize().imePadding().testTag("room-screen")) {
        if (maxWidth >= 600.dp) {
            Row(Modifier.fillMaxSize()) {
                Surface(
                    modifier = Modifier.width(180.dp).fillMaxHeight(),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                        RoomActions(memberCount, onMembers, onInvite, vertical = true)
                        RoomTabs(currentTab, onSelectTab, vertical = true)
                    }
                }
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.widthIn(max = 640.dp).fillMaxSize()) { content(null) }
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                RoomTabs(currentTab, onSelectTab)
                if (!editingChat) RoomActions(memberCount, onMembers, onInvite)
                content(if (editingChat) ({ RoomActions(memberCount, onMembers, onInvite) }) else null)
            }
        }
    }
}

@Composable
private fun RoomActions(
    memberCount: Int,
    onMembers: () -> Unit,
    onInvite: (() -> Unit)?,
    vertical: Boolean = false
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        horizontalArrangement = if (vertical) Arrangement.Start else Arrangement.End,
        maxItemsInEachRow = if (vertical) 1 else Int.MAX_VALUE
    ) {
        TextButton(
            onClick = onMembers,
            modifier = Modifier.heightIn(min = 48.dp).testTag("room-members-open")
        ) { Text("멤버 ${memberCount}명") }
        if (onInvite != null) {
            TextButton(
                onClick = onInvite,
                modifier = Modifier.heightIn(min = 48.dp).testTag("room-invite-open")
            ) { Text("친구 초대") }
        }
    }
}

@Composable
private fun RoomTabs(current: String, onSelect: (String) -> Unit, vertical: Boolean = false) {
    val tabs = listOf(
        NavItem("chat", "채팅", Icons.Default.ChatBubbleOutline),
        NavItem("games", "게임", Icons.Default.SportsEsports),
        NavItem("records", "기록", Icons.Default.BarChart)
    )
    val group = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).selectableGroup()
    if (vertical) {
        Column(group, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            tabs.forEach { tab -> RoomTab(tab, current, onSelect, Modifier.fillMaxWidth(), vertical = true) }
        }
    } else {
        Row(group) {
            tabs.forEach { tab -> RoomTab(tab, current, onSelect, Modifier.weight(1f), vertical = false) }
        }
    }
}

@Composable
private fun RoomTab(
    tab: NavItem, current: String, onSelect: (String) -> Unit, modifier: Modifier, vertical: Boolean
) {
    val selected = current == tab.id
    Surface(
        modifier = modifier.heightIn(min = 48.dp)
            .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(tab.id) })
            .testTag("room-tab-${tab.id}"),
        color = if (vertical && selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
        contentColor = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        shape = RoundedCornerShape(6.dp)
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp).padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalArrangement = if (vertical) Arrangement.Start else Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (vertical) {
                    Icon(tab.icon, contentDescription = null, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(5.dp))
                }
                Text(
                    tab.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                )
            }
            if (!vertical) {
                HorizontalDivider(
                    thickness = 2.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                )
            }
        }
    }
}

@Composable
private fun RoomsScreen(
    rooms: List<RoomPreview>,
    avatar: String,
    openRoom: (String) -> Unit,
    onCreate: () -> Unit,
    onOpenOnline: (() -> Unit)? = null,
    onInvitePreview: () -> Unit
) {
    var mode by rememberSaveable { mutableStateOf(RoomPreviewMode.CONTENT) }
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("room-list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            LobbyHeading(avatar, Modifier.fillMaxWidth())
        }
        item { LobbyActions(onCreate, onInvitePreview, preview = true) }
        if (onOpenOnline != null) {
            item {
                PrimaryAction(
                    "내 온라인 방 관리 (Firebase)",
                    onClick = onOpenOnline,
                    modifier = Modifier.fillMaxWidth().testTag("rooms-open-online")
                )
            }
        }
        item { SectionTitle("열려 있는 아지트") }
        when (mode) {
            RoomPreviewMode.LOADING -> item {
                Column(
                    modifier = Modifier.fillMaxWidth().testTag("rooms-loading")
                        .padding(vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator()
                    Text("방 목록 불러오는 중 (시연)", modifier = Modifier.padding(top = 12.dp))
                }
            }
            RoomPreviewMode.EMPTY -> item {
                CenteredInfo("아직 참여한 방이 없습니다", "새 방을 만들거나 받은 초대를 확인해 보세요.")
            }
            RoomPreviewMode.OFFLINE, RoomPreviewMode.CONTENT -> {
                if (mode == RoomPreviewMode.OFFLINE) {
                    item {
                        PreviewNotice("오프라인 화면 시연 중 · 실제 서버 연결 상태는 확인하지 않습니다.")
                    }
                }
                items(rooms, key = { it.id }) { room ->
                    RoomCard(room, onOpen = { openRoom(room.id) }, myAvatar = avatar)
                }
            }
        }
        item {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Text("테스트용 미리보기", modifier = Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    RoomPreviewMode.CONTENT to "목록",
                    RoomPreviewMode.EMPTY to "빈 화면",
                    RoomPreviewMode.LOADING to "로딩",
                    RoomPreviewMode.OFFLINE to "오프라인",
                ).forEach { (value, label) ->
                    FilterChip(
                        selected = mode == value,
                        onClick = { mode = value },
                        label = { Text(label) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("rooms-state-${value.name}"),
                    )
                }
            }
        }
    }
}

@Composable
private fun RoomChatScreen(
    messages: List<MessagePreview>,
    featuredGame: GamePreview,
    editingChat: Boolean,
    scrollableActions: (@Composable () -> Unit)?,
    input: String,
    onInput: (String) -> Unit,
    onSend: () -> Unit,
    onGame: () -> Unit
) {
    val messagesState = rememberLazyListState()
    var previousMessageCount by remember { mutableStateOf(messages.size) }
    var wasEditingChat by remember { mutableStateOf(false) }
    LaunchedEffect(editingChat, messages.size) {
        if (editingChat || wasEditingChat || messages.size > previousMessageCount) {
            // Anchor the last message at the next measure, after the room header reflows.
            messagesState.requestScrollToItem(messages.size)
        }
        previousMessageCount = messages.size
        wasEditingChat = editingChat
    }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            state = messagesState,
            modifier = Modifier.weight(1f).fillMaxWidth().testTag("chat-messages"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
        ) {
            item(key = "game-banner") {
                Column(Modifier.padding(bottom = 8.dp)) {
                    scrollableActions?.invoke()
                    GamePreviewBanner(featuredGame, onGame)
                }
            }
            items(messages) { item ->
                MessageBubble(item)
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = onInput,
                modifier = Modifier.weight(1f).testTag("chat-input")
                    .semantics { contentDescription = "이 기기의 데모 메시지" },
                placeholder = { Text("메시지 입력하기 · 데모") },
                maxLines = 3,
                shape = RoundedCornerShape(8.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
            Spacer(Modifier.width(8.dp))
            FilledIconButton(
                onClick = onSend,
                enabled = input.isNotBlank(),
                modifier = Modifier.size(48.dp),
                shape = RoundedCornerShape(8.dp)
            ) {
                Icon(Icons.Default.Send, contentDescription = "데모 메시지 추가")
            }
        }
    }
}

@Composable
private fun GamePreviewBanner(game: GamePreview, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(38.dp).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Default.SportsEsports, contentDescription = null, modifier = Modifier.size(22.dp)) }
            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                Text(game.name, style = MaterialTheme.typography.titleSmall)
                Text(
                    "데모 게임 · ${game.duration}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            PrimaryAction(
                label = "시안 보기",
                onClick = onClick,
                modifier = Modifier.heightIn(min = 48.dp)
                    .semantics { contentDescription = "너 누구야? 게임 시안 보기" }
            )
        }
    }
}

@Composable
private fun GamesScreen(games: List<GamePreview>, onGame: (GamePreview) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("game-list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            PreviewNotice()
            SectionTitle("어떤 게임을 할까요?")
        }
        items(games, key = { it.id }) { game ->
            GameCard(game, onOpen = { onGame(game) })
        }
    }
}

@Composable
private fun RankingsScreen(title: String, demo: DemoData) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("ranking-screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            PreviewNotice("시즌 점수는 예시이며 실제 경기 결과가 아닙니다.")
            SectionTitle(title)
            Text(demo.seasonLabel, style = MaterialTheme.typography.bodySmall)
        }
        items(demo.ranking) { player ->
            ContentCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${player.place}위", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.width(12.dp))
                    Text(player.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text("${player.points}점", style = MaterialTheme.typography.titleSmall)
                }
            }
        }
    }
}

@Composable
internal fun ProfileScreen(
    darkTheme: Boolean,
    onThemeChange: (Boolean) -> Unit,
    onSettings: () -> Unit,
    nickname: String,
    actualProfile: UserProfile? = null,
    actualUid: String? = null,
    onEditProfile: (() -> Unit)? = null,
    careerRepository: com.hebi.talksullae.firebase.CareerRepository? = null,
    previewAvatar: String? = null,
    onSignOut: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("마이", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
            TextButton(onClick = onSettings, modifier = Modifier.testTag("profile-settings-open")) { Text("설정") }
        }
        ContentCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                MaskAvatar(actualProfile?.avatar ?: previewAvatar, 60.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(nickname, style = MaterialTheme.typography.titleLarge)
                    val avatar = actualProfile?.avatar ?: previewAvatar
                    if (avatar != null) Text(avatar, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall)
                    if (onEditProfile != null) {
                        TextButton(onClick = onEditProfile, modifier = Modifier.heightIn(min = 48.dp)
                            .testTag("profile-edit-open")) { Text("프로필 편집") }
                    } else if (actualProfile == null) {
                        Text("테스트용 미리보기", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        if (actualUid != null && actualProfile != null) {
            MyCareerSection(uid = actualUid, repository = careerRepository)
        }
        ContentCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("다크 모드", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Switch(
                    checked = darkTheme,
                    onCheckedChange = onThemeChange,
                    modifier = Modifier.semantics { contentDescription = "프로필 다크 모드 전환" }
                )
            }
            if (onSignOut != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                TextButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()
                    .heightIn(min = 48.dp).testTag("profile-sign-out")) {
                    Text("Google 계정 로그아웃", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    notificationUid: String? = null,
    darkTheme: Boolean,
    onThemeChange: (Boolean) -> Unit,
    onSafetyReport: () -> Unit,
    onAccountDeletion: () -> Unit,
    onBack: () -> Unit
) {
    val uriHandler = LocalUriHandler.current
    val privacyPolicyUrl = "https://github.com/hebi10/TalkSullae/blob/main/docs/privacy-policy.md"
    var privacyLinkFailed by remember { mutableStateOf(false) }
    val openPolicyLink: (String) -> Unit = { url ->
        privacyLinkFailed = try {
            uriHandler.openUri(url)
            false
        } catch (_: IllegalArgumentException) {
            true
        }
    }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SectionTitle("알림")
            if (notificationUid != null) {
                PushNotificationSettings(uid = notificationUid)
            } else {
                PreviewNotice("로그인 후 온라인 알림을 설정할 수 있습니다.")
            }
            SectionTitle("화면")
            ContentCard {
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("다크 모드", style = MaterialTheme.typography.titleSmall)
                        Text(if (darkTheme) "다크 테마 사용 중" else "라이트 테마 사용 중",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = darkTheme, onCheckedChange = onThemeChange,
                        modifier = Modifier.testTag("settings-theme-switch"))
                }
            }
            SectionTitle("안전 및 지원")
            ContentCard {
                Text("사용자 차단과 채팅 신고는 로그인 후 온라인 방에서 이용할 수 있습니다.",
                    style = MaterialTheme.typography.bodySmall)
                OutlinedButton(
                    onClick = onSafetyReport,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("safety-report-open"),
                    shape = RoundedCornerShape(8.dp)
                ) { Text("안전 신고") }
                HorizontalDivider()
                TextButton(
                    onClick = { openPolicyLink(privacyPolicyUrl) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("privacy-policy-open")
                ) { Text("개인정보처리방침 보기") }
            }
            if (privacyLinkFailed) {
                Text("개인정보처리방침을 열 수 없습니다.", color = MaterialTheme.colorScheme.error)
            }
            SectionTitle("계정")
            ContentCard {
                Text("계정 및 데이터 삭제", style = MaterialTheme.typography.titleMedium)
                Text("온라인 계정은 최근 Google 로그인 후 삭제를 요청할 수 있습니다. 방장 위임과 진행 중 게임 종료가 필요합니다.",
                    style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(
                    onClick = onAccountDeletion,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("account-deletion-in-app"),
                    shape = RoundedCornerShape(8.dp)
                ) { Text("앱에서 계정 삭제 요청") }
                TextButton(
                    onClick = { openPolicyLink("$privacyPolicyUrl#account-deletion") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("account-deletion-request-open")
                ) { Text("계정 및 데이터 삭제 안내") }
            }
            PrimaryAction("내 방으로 돌아가기", onClick = onBack, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun UnavailableScreen(title: String, description: String, onBack: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        CenteredInfo(title, description)
        PrimaryAction("돌아가기", onClick = onBack, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun GamePreviewScreen(
    game: GamePreview,
    demo: DemoData,
    phase: String,
    onNext: (String) -> Unit,
    onRoom: () -> Unit
) {
    if (game.id != "identity") {
        UnavailableScreen(
            title = "${game.name} 디자인 준비",
            description = "이 게임의 온라인 판정·대기실·채팅은 후속 단계에서 구현합니다.",
            onBack = onRoom
        )
        return
    }
    when (phase) {
        "lobby" -> LobbyPreview(demo.identityRound, onNext = { onNext("chat") })
        "chat" -> AnonymousChatPreview(demo, onNext = { onNext("guess") })
        "guess" -> GuessPreview(demo.identityRound.guessAliases, onNext = { onNext("result") })
        else -> ResultPreview(demo.identityRound.resultLines, onRoom = onRoom)
    }
}

@Composable
private fun LobbyPreview(round: DemoIdentityRound, onNext: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PreviewNotice("대기실은 시연용입니다. 실제 참가·준비·시작 권한은 연결되지 않았습니다.")
            SectionTitle("게임 대기실")
            ContentCard {
                Text(round.lobbyTitle, style = MaterialTheme.typography.titleMedium)
                round.lobbyMembers.forEach { name ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 40.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(20.dp))
                        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            if (name == round.waitingFor) "준비 대기" else "준비 완료",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        PrimaryAction(
            "익명 채팅 시안 보기", onClick = onNext,
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        )
    }
}

@Composable
private fun AnonymousChatPreview(demo: DemoData, onNext: () -> Unit) {
    val round = demo.identityRound
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().testTag("anonymous-chat-preview"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            item(key = "round-preview") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    PreviewNotice("정적 익명 채팅 시안 · 타이머 ${round.timer}는 실제 카운트다운이 아닙니다.")
                    ContentCard {
                        Text("너 누구야? · ROUND 1 · ${round.timer} (예시)", style = MaterialTheme.typography.bodySmall)
                        Text(round.prompt, style = MaterialTheme.typography.titleMedium)
                        Text("내 익명 정체: ${round.ownAlias}", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            items(demo.anonymousMessages) { message -> MessageBubble(message) }
        }
        PrimaryAction(
            "정체 추리 시안 보기",
            onClick = onNext,
            modifier = Modifier.fillMaxWidth().padding(12.dp)
        )
    }
}

@Composable
private fun GuessPreview(aliases: List<String>, onNext: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PreviewNotice("정체 선택 화면 예시 · 실제 투표 제출이나 서버 검증은 수행하지 않습니다.")
        SectionTitle("정체 추리")
        Text("익명 참가자를 실제 친구와 연결해 보세요.", style = MaterialTheme.typography.bodyMedium)
        aliases.forEach { alias ->
            ContentCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(alias, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    Text("선택 전 · 예시", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        PrimaryAction("결과 디자인 보기", onClick = onNext, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun ResultPreview(resultLines: List<String>, onRoom: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        PreviewNotice("정적 결과 예시 · 실제 기록·점수·정체는 저장하지 않습니다.")
        SectionTitle("정체 공개!")
        ContentCard {
            resultLines.forEachIndexed { index, line ->
                val style = when (index) {
                    0 -> MaterialTheme.typography.titleMedium
                    resultLines.lastIndex -> MaterialTheme.typography.titleSmall
                    else -> MaterialTheme.typography.bodyMedium
                }
                Text(line, style = style)
            }
        }
        PrimaryAction("방 채팅으로 돌아가기", onClick = onRoom, modifier = Modifier.fillMaxWidth())
    }
}

@Preview(name = "톡술래 다크", showBackground = true, widthDp = 393, heightDp = 852,
    uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DarkPreview() {
    TalkSullaeApp(initialDarkTheme = true)
}

@Preview(name = "톡술래 라이트", showBackground = true, widthDp = 393, heightDp = 852,
    uiMode = Configuration.UI_MODE_NIGHT_NO)
@Composable
private fun LightPreview() {
    TalkSullaeApp(initialDarkTheme = false)
}
