package com.hebi.talksullae.ui.entry

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import com.hebi.talksullae.design.CardShape
import com.hebi.talksullae.design.MaskAvatar
import com.hebi.talksullae.design.SignalLabel
import com.hebi.talksullae.design.signalRed
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hebi.talksullae.data.RoomDraft
import com.hebi.talksullae.data.RoomInputRules
import com.hebi.talksullae.design.ContentCard
import com.hebi.talksullae.design.PreviewNotice
import com.hebi.talksullae.design.PrimaryAction

@Composable
fun WelcomeScreen(onlineConfigured: Boolean, onContinue: () -> Unit, onInvitePreview: () -> Unit, allowPreview: Boolean) {
    val colors = MaterialTheme.colorScheme
    val enabled = onlineConfigured || allowPreview
    BoxWithConstraints(
        Modifier.fillMaxSize().background(Brush.radialGradient(
            listOf(colors.primary.copy(alpha = 0.065f), Color.Transparent),
            center = androidx.compose.ui.geometry.Offset(0f, 0f)
        ))
    ) {
        val large = LocalDensity.current.fontScale >= 1.5f
        val compact = maxHeight < 700.dp || large
        val viewport = maxHeight
        Column(
            modifier = Modifier.align(Alignment.TopCenter).widthIn(max = 520.dp).fillMaxWidth()
                .verticalScroll(rememberScrollState()).heightIn(min = viewport)
                .padding(horizontal = 20.dp, vertical = if (compact) 16.dp else 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 16.dp else 26.dp, Alignment.CenterVertically)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.ChatBubbleOutline, contentDescription = null,
                        tint = colors.onBackground, modifier = Modifier.size(if (compact) 72.dp else 84.dp))
                    Icon(Icons.Default.Visibility, contentDescription = null, tint = colors.signalRed,
                        modifier = Modifier.padding(bottom = 12.dp).size(if (compact) 38.dp else 44.dp))
                }
                Spacer(Modifier.height(12.dp))
                Text("톡술래", style = MaterialTheme.typography.headlineLarge)
                Spacer(Modifier.height(6.dp))
                Text("채팅 속에 숨은 술래를 찾아라", style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
            }
            if (!large) DeductionConversation(largeText = false)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!enabled) Text("온라인 로그인에 연결할 수 없습니다. 앱을 업데이트한 뒤 다시 시도해 주세요.",
                    style = MaterialTheme.typography.bodyMedium, color = colors.error)
                PrimaryAction(
                    label = "게임 시작하기", onClick = onContinue, enabled = enabled,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("welcome-start")
                )
                OutlinedButton(
                    onClick = onInvitePreview, enabled = enabled, shape = CardShape,
                    border = BorderStroke(1.dp, colors.outlineVariant),
                    colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                        containerColor = colors.surface, contentColor = colors.onSurface
                    ),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                        .testTag(if (allowPreview) "welcome-invite-demo" else "welcome-invite")
                ) {
                    Text("초대 코드로 입장", style = MaterialTheme.typography.labelLarge)
                }
                if (allowPreview) Text("테스트용 미리보기", modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                    color = colors.onSurfaceVariant)
            }
            if (large) DeductionConversation(largeText = true)
        }
    }
}

@Composable
private fun DeductionConversation(largeText: Boolean) {
    val colors = MaterialTheme.colorScheme
    val pause = if (largeText) "\n" else " "
    ContentCard {
        SignalLabel("익명 추리 예시", colors.signalRed)
        SampleMessage("부엉이", "방금 질문 피한${pause}사람 수상한데?", false)
        SampleMessage("고양이", "난 진짜 아님.${pause}투표부터 보자", true)
        Spacer(Modifier.height(2.dp))
        Text("술래 지목까지 00:15", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        Box(Modifier.fillMaxWidth().height(4.dp).background(colors.surfaceVariant, CardShape)) {
            Box(Modifier.fillMaxWidth(0.75f).height(4.dp).background(colors.signalRed, CardShape))
        }
    }
}

@Composable
private fun SampleMessage(name: String, message: String, outgoing: Boolean) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!outgoing) MaskAvatar(name, 34.dp)
        Column(Modifier.weight(1f), horizontalAlignment = if (outgoing) Alignment.End else Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(name, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            Surface(
                color = colors.surfaceVariant, contentColor = colors.onSurface,
                shape = RoundedCornerShape(
                    topStart = if (outgoing) 16.dp else 4.dp, topEnd = if (outgoing) 4.dp else 16.dp,
                    bottomStart = 16.dp, bottomEnd = 16.dp
                )
            ) {
                Text(message, Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Heading))
            }
        }
        if (outgoing) MaskAvatar(name, 34.dp)
    }
}

@Composable
fun OnboardingScreen(
    onContinueDemo: (String) -> Unit,
    onGoogleSignIn: (() -> Unit)? = null,
    signInBusy: Boolean = false,
    authError: String? = null,
    allowDemo: Boolean,
    joiningByCode: Boolean = false,
    onPreviewAvatar: (String) -> Unit = {}
) {
    val context = LocalContext.current
    var policyLinkError by rememberSaveable { mutableStateOf(false) }
    var nickname by rememberSaveable { mutableStateOf("게스트") }
    var avatar by rememberSaveable { mutableStateOf("부엉이") }
    val validNickname = nickname.trim().length in 2..16 && !nickname.contains("\n")

    Column(
        modifier = Modifier.fillMaxSize().imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = if (allowDemo) Arrangement.Top else Arrangement.Center
    ) {
        Column(
            modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth()
                .verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = if (allowDemo) Alignment.Start else Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (!allowDemo) {
                Row(horizontalArrangement = Arrangement.spacedBy((-6).dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    MaskAvatar("토끼", 48.dp)
                    MaskAvatar("부엉이", 64.dp)
                    MaskAvatar("고양이", 48.dp)
                }
            }
            Text(if (joiningByCode) "초대받은 방에 들어가기" else "친구와 한 판 시작할까요?",
                style = MaterialTheme.typography.headlineMedium.copy(lineBreak = LineBreak.Heading),
                textAlign = if (allowDemo) TextAlign.Start else TextAlign.Center)
            if (allowDemo) {
                Text("닉네임과 아바타를 선택해 UI를 체험해 보세요.", style = MaterialTheme.typography.bodyMedium)
                PreviewNotice("아래 닉네임과 아바타는 기기 내 데모에서 사용합니다.")
            } else {
                Text(if (joiningByCode) "로그인 후 초대 코드나 메시지를 붙여 넣을 수 있어요."
                    else "처음이라면 로그인 후 닉네임과 아바타를 정해 주세요.",
                    style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Heading),
                    textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (allowDemo) OutlinedTextField(
                value = nickname,
                onValueChange = { nickname = it },
                modifier = Modifier.fillMaxWidth().testTag("onboarding-nickname"),
                label = { Text("닉네임") },
                supportingText = { Text("2~16자, 이 기기 화면에서만 사용") },
                isError = !validNickname,
                singleLine = true
            )
            if (allowDemo) Text("기본 아바타", style = MaterialTheme.typography.titleMedium)
            if (allowDemo) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("부엉이", "토끼", "고양이").forEach { choice ->
                    FilterChip(
                        selected = avatar == choice,
                        onClick = { avatar = choice },
                        label = { Text(choice) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .testTag("avatar-${choice}")
                    )
                }
            }
            ContentCard {
                if (onGoogleSignIn == null && !allowDemo) {
                    Text("온라인 로그인에 연결할 수 없습니다.", color = MaterialTheme.colorScheme.error)
                }
                val googleLabel = if (signInBusy) "Google 로그인 진행 중…" else "Google 계정으로 로그인"
                if (allowDemo) {
                    OutlinedButton(
                        onClick = { onGoogleSignIn?.invoke() },
                        enabled = onGoogleSignIn != null && !signInBusy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .testTag("onboarding-google-signin")
                    ) {
                        Text(googleLabel)
                    }
                } else {
                    PrimaryAction(
                        label = googleLabel,
                        onClick = { onGoogleSignIn?.invoke() },
                        enabled = onGoogleSignIn != null && !signInBusy,
                        modifier = Modifier.fillMaxWidth().testTag("onboarding-google-signin")
                    )
                }
                if (!allowDemo) {
                    TextButton(onClick = {
                        policyLinkError = try {
                            context.startActivity(Intent(Intent.ACTION_VIEW,
                                Uri.parse("https://github.com/hebi10/TalkSullae/blob/main/docs/privacy-policy.md")))
                            false
                        } catch (_: Exception) { true }
                    }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("onboarding-privacy-policy")) {
                        Text("개인정보처리방침 보기")
                    }
                    if (policyLinkError) Text("정책 문서를 열지 못했습니다. 잠시 후 다시 시도해 주세요.",
                        color = MaterialTheme.colorScheme.error)
                }
                if (authError != null) {
                    Text(authError, color = MaterialTheme.colorScheme.error)
                }
            }
            Spacer(Modifier.height(4.dp))
            if (allowDemo) PrimaryAction(
                label = "데모로 시작",
                onClick = { onPreviewAvatar(avatar); onContinueDemo(nickname.trim()) },
                modifier = Modifier.fillMaxWidth().testTag("onboarding-continue"),
                enabled = validNickname
            )
        }
    }
}

@Composable
fun CreateRoomScreen(onCreatePreview: (RoomDraft) -> Unit, onCancel: () -> Unit) {
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var name by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var requiresApproval by rememberSaveable { mutableStateOf(true) }
    var touched by rememberSaveable { mutableStateOf(false) }
    val nameError = RoomInputRules.nameError(name)
    val descriptionError = RoomInputRules.descriptionError(description)
    val valid = nameError == null && descriptionError == null

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .imePadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("새 방", style = MaterialTheme.typography.headlineMedium)
        PreviewNotice("만든 방은 이 실행 중에만 보이는 로컬 데모입니다. 서버 저장이나 카카오톡 초대가 진행되지 않습니다.")
        OutlinedTextField(
            value = name,
            onValueChange = { name = it; touched = true },
            modifier = Modifier.fillMaxWidth().testTag("create-room-name"),
            label = { Text("방 이름 *") },
            supportingText = {
                Text(if (touched && nameError != null) nameError else "${name.length}/24자")
            },
            isError = touched && nameError != null,
            singleLine = true
        )
        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            modifier = Modifier.fillMaxWidth().testTag("create-room-description"),
            label = { Text("설명 (선택)") },
            supportingText = { Text(descriptionError ?: "${description.length}/120자") },
            isError = descriptionError != null,
            minLines = 2,
            maxLines = 4
        )
        ContentCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("가입 시 방장 승인", style = MaterialTheme.typography.titleSmall)
                    Text("초대받은 사용자의 가입 요청을 방장이 승인", style = MaterialTheme.typography.bodySmall)
                }
                Switch(
                    checked = requiresApproval,
                    onCheckedChange = { requiresApproval = it },
                    modifier = Modifier.testTag("create-room-approval")
                )
            }
        }
        Text("방은 비공개로 설정됩니다. 실제 참여 권한은 서버 연동 후 검증합니다.", style = MaterialTheme.typography.bodySmall)
        PrimaryAction(
            label = "방 미리보기 생성",
            modifier = Modifier.fillMaxWidth().testTag("create-room-submit"),
            enabled = valid,
            onClick = {
                if (RoomInputRules.valid(name, description)) {
                    keyboard?.hide()
                    focus.clearFocus()
                    onCreatePreview(RoomDraft(name.trim(), description.trim(), requiresApproval))
                }
            }
        )
        OutlinedButton(
            onClick = onCancel,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            shape = RoundedCornerShape(8.dp)
        ) {
            Text("취소")
        }
    }
}
