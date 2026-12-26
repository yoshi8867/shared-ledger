package com.yoshi0311.sharedledger.ui.screens.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Path
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupPositionProvider
import androidx.hilt.navigation.compose.hiltViewModel
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewModelScope
import com.yoshi0311.sharedledger.data.update.Release
import com.yoshi0311.sharedledger.data.update.Updater
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** 홈 머리의 새 버전 알림: 홈을 열 때 한 번 조용히 묻고, 누르면 받아서 설치한다 */
@HiltViewModel
class UpdateNoticeViewModel @Inject constructor(private val updater: Updater) : ViewModel() {
    /** 새 버전이 있으면 그 내용. 못 물어봤으면 그냥 없는 것으로 둔다 */
    var newRelease by mutableStateOf<Release?>(null); private set
    var busy by mutableStateOf(false); private set
    /** 설치를 시도한 결과 한 줄. 화면이 보여 준 뒤 [resultShown] 으로 비운다 */
    var result by mutableStateOf<String?>(null); private set

    /** 마지막으로 답을 받은 때(elapsedRealtime). 못 물어봤으면 0 이라 다음에 바로 다시 묻는다 */
    private var checkedAt = 0L
    private var checking = false

    init { load() }

    /** 홈으로 돌아올 때마다. 켜 둔 채 며칠 써도 새 버전을 알 수 있게 다시 묻되, 방금 물었으면 건너뛴다 */
    fun onResume() {
        if (checkedAt == 0L || SystemClock.elapsedRealtime() - checkedAt >= RECHECK_MS) load()
    }

    private fun load() {
        if (checking) return
        checking = true
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { updater.check() } }
            checking = false
            r.onSuccess { newRelease = it; checkedAt = SystemClock.elapsedRealtime() }
        }
    }

    fun install() {
        val r = newRelease ?: return
        if (busy) return
        busy = true
        viewModelScope.launch {
            val msg = withContext(Dispatchers.IO) { runCatching { updater.install(r) }.getOrElse { "실패: ${it.message}" } }
            busy = false; result = msg ?: "설치 화면을 띄웁니다"
        }
    }
    fun resultShown() { result = null }

    private companion object { const val RECHECK_MS = 10 * 60_000L }
}

/**
 * 새 버전이 있을 때만 받기 단추와 말풍선이 보인다. 누르면 고친 것을 보여 주고 받아서 설치한다.
 * 말풍선은 Material 3 의 툴팁을 단추 아래에 계속 띄워 둔 것이고, 꼬리는 단추 그림을 가리키게 직접 그린다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateNotice(onResult: suspend (String) -> Unit, vm: UpdateNoticeViewModel = hiltViewModel()) {
    LaunchedEffect(vm.result) { vm.result?.let { vm.resultShown(); onResult(it) } }
    LifecycleResumeEffect(Unit) { vm.onResume(); onPauseOrDispose {} }
    val r = vm.newRelease ?: return
    var ask by remember { mutableStateOf(false) }
    val tip = rememberTooltipState(initialIsVisible = true, isPersistent = true)
    // 다른 곳을 눌러 닫혀도 다시 띄운다(show 는 닫힐 때까지 기다린다)
    LaunchedEffect(tip) { while (true) { tip.show(); delay(300) } }
    // 꼬리는 직접 그린다: 툴팁에 딸린 꼬리는 풍선이 단추 위에 있다고 보고 엉뚱한 쪽에 붙는다.
    // 풍선을 놓을 때 단추 가운데가 풍선의 어디쯤인지 받아 두었다가 그 자리에 위로 뾰족하게 그린다.
    val density = LocalDensity.current
    val tail = with(density) { 7.dp.roundToPx() }
    val place = remember(density) { BelowAnchor(overlap = with(density) { 8.dp.roundToPx() }) }
    val color = MaterialTheme.colorScheme.primary
    TooltipBox(
        positionProvider = place,
        tooltip = {
            Box(Modifier.drawBehind {
                val x = place.anchorX.toFloat().coerceIn(tail * 2f, size.width - tail * 2f)
                drawPath(Path().apply { moveTo(x, 0f); lineTo(x + tail, tail + 1f); lineTo(x - tail, tail + 1f); close() }, color)
            }.padding(top = 7.dp)) {
                PlainTooltip(
                    containerColor = color, contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.clickable(enabled = !vm.busy) { ask = true },
                ) { Text(r.message.ifBlank { UPDATE_MESSAGE }, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        },
        state = tip, focusable = false, enableUserInput = false,
    ) {
        IconButton(onClick = { ask = true }, enabled = !vm.busy) {
            Icon(Icons.Filled.Download, contentDescription = "새 버전 ${r.name} 업데이트", tint = MaterialTheme.colorScheme.primary)
        }
    }
    if (ask) AlertDialog(
        onDismissRequest = { ask = false },
        title = { Text("새 버전 ${r.name}") },
        text = { Text(r.notes.ifBlank { "고친 것 설명이 없습니다." } + "\n\n받아서 서명을 확인한 뒤 설치 화면을 띄웁니다. 내역·설정·로그인은 그대로 남습니다.") },
        confirmButton = { TextButton(onClick = { ask = false; vm.install() }) { Text("받아서 설치") } },
        dismissButton = { TextButton(onClick = { ask = false }) { Text("나중에") } },
    )
}

/** update.json 에 message 가 없을 때 쓰는 말 */
private const val UPDATE_MESSAGE = "새 버전으로 업데이트 하세요ㅇ3ㅇ"

/**
 * 말풍선을 단추 아래(단추의 빈 테두리만큼 [overlap] 겹쳐 그림 가까이), 가로는 단추 가운데에 맞추되 화면 밖으로 안 나가게 놓는다.
 * [anchorX] 는 풍선 왼쪽 끝에서 단추 가운데까지의 거리로, 꼬리를 그릴 자리다.
 */
private class BelowAnchor(private val overlap: Int) : PopupPositionProvider {
    var anchorX by mutableIntStateOf(0); private set
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val center = anchorBounds.left + anchorBounds.width / 2
        val x = (center - popupContentSize.width / 2).coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
        anchorX = center - x
        return IntOffset(x, anchorBounds.bottom - overlap)
    }
}
