package com.hebi.talksullae.ui.rooms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

internal fun unreadGameMessages(ids: List<String>, seen: String?): Int {
    if (seen == null) return 0
    val position = ids.indexOf(seen)
    return if (position < 0) 0 else ids.lastIndex - position
}

@Composable
internal fun <T> GameChatTimeline(
    messages: List<T>,
    id: (T) -> String,
    tag: String,
    modifier: Modifier,
    canLoadOlder: Boolean,
    loadingOlder: Boolean,
    onLoadOlder: () -> Unit,
    emptyMessage: String,
    content: @Composable (T) -> Unit
) {
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val ids = remember(messages) { messages.map(id) }
    val latest = ids.lastOrNull()
    var seen by remember { mutableStateOf(latest) }
    val atBottom = !state.canScrollBackward
    // Keep the reader anchored to the same message as pages arrive.
    LaunchedEffect(latest) {
        if (atBottom && latest != null) state.scrollToItem(0)
    }
    LaunchedEffect(latest, atBottom) {
        if (atBottom) seen = latest
    }
    Column(modifier.fillMaxWidth()) {
        LazyColumn(
            modifier = Modifier.weight(1f, fill = false).fillMaxWidth().testTag(tag),
            state = state,
            reverseLayout = true,
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom)
        ) {
            if (messages.isEmpty()) item { Text(emptyMessage) }
            items(messages.asReversed(), key = { id(it) }) { message -> content(message) }
            if (canLoadOlder) item {
                TextButton(onClick = onLoadOlder, enabled = !loadingOlder) {
                    Text(if (loadingOlder) "이전 대화 조회 중…" else "이전 대화 보기")
                }
            }
        }
        if (!atBottom) {
            val count = unreadGameMessages(ids, seen)
            TextButton(onClick = { scope.launch { state.scrollToItem(0) } },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("$tag-latest")) {
                Text(if (count > 0) "새 메시지 ${count}개 · 최신으로" else "최신 메시지로 이동")
            }
        }
    }
}
