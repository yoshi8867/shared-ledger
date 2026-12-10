package com.yoshi0311.sharedledger.ui.screens.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Process
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.yoshi0311.sharedledger.BuildConfig
import com.yoshi0311.sharedledger.MainActivity
import com.yoshi0311.sharedledger.data.update.Backup
import com.yoshi0311.sharedledger.data.update.Release
import com.yoshi0311.sharedledger.data.update.Updater
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class UpdateViewModel @Inject constructor(
    @ApplicationContext private val ctx: Context, private val updater: Updater, private val backup: Backup,
) : ViewModel() {
    /** 앱 업데이트·자료 옮기기 결과 한 줄 */
    val message = MutableStateFlow<String?>(null)
    val newRelease = MutableStateFlow<Release?>(null)
    val busy = MutableStateFlow(false)
    val hasBeforeUpdate get() = backup.beforeUpdate.isFile

    /** 누를 때만 묻는다. 새 판이 있으면 newRelease 에 실어 확인 창을 띄운다 */
    fun checkUpdate() = work { updater.check()?.also { newRelease.value = it } ?: run { message.value = "최신 판입니다 (${BuildConfig.VERSION_NAME})" } }
    fun installUpdate(r: Release) = work { newRelease.value = null; message.value = updater.install(r) }

    fun exportData(uri: Uri) = work {
        ctx.contentResolver.openOutputStream(uri)!!.use { backup.export(it) }
        message.value = "자료를 내보냈습니다. 거래 내역이 들어 있으니 둘 곳에 유의해 주세요"
    }

    /** 고른 zip(없으면 업데이트 직전 사본)으로 갈아 끼우고 앱을 다시 켠다(열려 있던 DB 를 버리려고) */
    fun importData(uri: Uri?) = work {
        val err = if (uri == null) backup.beforeUpdate.inputStream().use { backup.import(it) }
                  else ctx.contentResolver.openInputStream(uri)!!.use { backup.import(it) }
        if (err != null) { message.value = err; return@work }
        ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        Process.killProcess(Process.myPid())
    }

    private fun work(block: () -> Unit) {
        if (busy.value) return
        busy.value = true; message.value = null
        viewModelScope.launch(Dispatchers.IO) {
            runCatching(block).onFailure { message.value = "실패: ${it.message}" }
            busy.value = false
        }
    }
}

/** 앱 업데이트(누를 때만 GitHub 에서 찾는다) + 자료 내보내기/들여오기 */
@Composable
fun UpdateSection(vm: UpdateViewModel = hiltViewModel()) {
    val busy by vm.busy.collectAsStateWithLifecycle()
    val msg by vm.message.collectAsStateWithLifecycle()
    val newRelease by vm.newRelease.collectAsStateWithLifecycle()
    var confirmImport by remember { mutableStateOf<Uri?>(null) }
    var confirmRestore by remember { mutableStateOf(false) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { if (it != null) vm.exportData(it) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { confirmImport = it }
    val sub = MaterialTheme.colorScheme.onSurfaceVariant

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("앱 업데이트", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Text("지금 판 ${BuildConfig.VERSION_NAME}. 누를 때만 GitHub에서 새 판을 찾습니다. 덮어 까므로 내역·설정·로그인은 그대로 남고, 설치 직전에 자료 사본을 하나 만들어 둡니다.",
            style = MaterialTheme.typography.bodySmall, color = sub)
        OutlinedButton(onClick = { vm.checkUpdate() }, enabled = !busy) { Text(if (busy) "하는 중…" else "앱 업데이트") }

        Text("자료 옮기기", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 16.dp))
        Text("가계부 내역과 설정을 zip 하나로 내보내고 들여옵니다. 로그인 정보는 담지 않습니다. zip은 암호화되지 않으니 클라우드나 메신저에 올리지 말고 직접 옮겨 주세요.",
            style = MaterialTheme.typography.bodySmall, color = sub)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { save.launch("공유가계부-자료.zip") }, enabled = !busy) { Text("내보내기") }
            OutlinedButton(onClick = { open.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) }, enabled = !busy) { Text("들여오기") }
        }
        if (vm.hasBeforeUpdate) TextButton(onClick = { confirmRestore = true }, enabled = !busy) { Text("업데이트 전으로 되돌리기") }
        msg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = sub) }
    }

    newRelease?.let { r ->
        AlertDialog(
            onDismissRequest = { vm.newRelease.value = null },
            title = { Text("새 판 ${r.name}") },
            text = { Text(r.notes.ifBlank { "고친 것 설명이 없습니다." } + "\n\n받아서 서명을 확인한 뒤 설치 화면을 띄웁니다.") },
            confirmButton = { TextButton(onClick = { vm.installUpdate(r) }) { Text("받아서 설치") } },
            dismissButton = { TextButton(onClick = { vm.newRelease.value = null }) { Text("나중에") } },
        )
    }
    if (confirmImport != null || confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmImport = null; confirmRestore = false },
            title = { Text(if (confirmRestore) "업데이트 전으로 되돌릴까요?" else "자료를 들여올까요?") },
            text = { Text("지금 폰의 가계부 내역·설정을 " + (if (confirmRestore) "마지막 업데이트 직전 사본" else "zip의 것") + "으로 바꾸고 앱을 다시 켭니다. 서버에 아직 올리지 않은 내역은 사라집니다. 로그인은 그대로입니다.") },
            confirmButton = { TextButton(onClick = { val u = confirmImport; confirmImport = null; confirmRestore = false; vm.importData(u) }) { Text("바꾸기") } },
            dismissButton = { TextButton(onClick = { confirmImport = null; confirmRestore = false }) { Text("취소") } },
        )
    }
}
