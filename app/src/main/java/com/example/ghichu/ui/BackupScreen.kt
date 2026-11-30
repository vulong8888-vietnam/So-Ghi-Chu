package com.example.ghichu.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ghichu.NotesViewModel
import com.example.ghichu.R
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Hợp đồng tạo tệp có xin quyền truy cập lâu dài, để lần sau sao lưu lại đúng vị trí đó. */
private class CreateBackupDoc : ActivityResultContracts.CreateDocument("application/json") {
    override fun createIntent(context: Context, input: String): Intent =
        super.createIntent(context, input).addFlags(
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
        )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(vm: NotesViewModel) {
    val st by vm.backup.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val msg by vm.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var pendingRestore by remember { mutableStateOf<Uri?>(null) }
    var restoreEncrypted by remember { mutableStateOf(false) }
    var restorePw by remember { mutableStateOf("") }
    var showPw by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    BackHandler { vm.showBackup.value = false }
    LaunchedEffect(Unit) { vm.refreshBackup() }

    val createLauncher = rememberLauncherForActivityResult(CreateBackupDoc()) { uri -> if (uri != null) vm.backupTo(uri) }
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            restorePw = ""
            restoreEncrypted = vm.isBackupEncrypted(uri)
            pendingRestore = uri
        }
    }

    val msgText = msg?.let { stringResource(it) }
    LaunchedEffect(msgText) {
        if (msgText != null) { snackbar.showSnackbar(msgText); vm.message.value = null }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.backup_title), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton({ vm.showBackup.value = false }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                }
            )
        }
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(stringResource(R.string.backup_intro), style = MaterialTheme.typography.bodyMedium)
            Text(
                stringResource(R.string.backup_lock_note), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.backup_section), style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold)
                    val last = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                    Text(
                        when {
                            st.uri == null -> stringResource(R.string.backup_no_location)
                            st.lastAt == 0L -> stringResource(R.string.backup_never)
                            st.lastOk -> stringResource(R.string.last_backup, last.format(Date(st.lastAt)))
                            else -> stringResource(R.string.last_backup_failed, last.format(Date(st.lastAt)))
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (st.uri != null && st.lastAt != 0L && !st.lastOk) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            val day = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                            createLauncher.launch("ghichu-backup-$day.json")
                        },
                        enabled = !busy, modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(if (st.uri == null) R.string.choose_location else R.string.change_location)) }
                    if (st.uri != null) {
                        FilledTonalButton(vm::backupNow, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.backup_now))
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.auto_backup), Modifier.weight(1f))
                            Switch(st.auto, vm::setAutoBackup)
                        }
                    }
                }
            }

            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.encryption_title), style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.encrypt_backup), Modifier.weight(1f))
                        Switch(st.encrypt, { if (it) showPw = true else vm.disableEncryption() }, enabled = !busy)
                    }
                    if (st.encrypt) {
                        OutlinedButton({ showPw = true }, Modifier.fillMaxWidth(), enabled = !busy) {
                            Text(stringResource(R.string.change_password))
                        }
                    }
                    Text(stringResource(R.string.encryption_warning), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.restore_title), style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold)
                    OutlinedButton(
                        onClick = { openLauncher.launch(arrayOf("*/*")) },
                        enabled = !busy, modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.restore_btn)) }
                }
            }
        }
    }

    if (showPw) {
        PasswordDialog(onDismiss = { showPw = false }, onSave = { vm.setBackupPassword(it); showPw = false })
    }

    pendingRestore?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text(stringResource(R.string.restore_confirm_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.restore_confirm_msg))
                    if (restoreEncrypted) {
                        OutlinedTextField(
                            value = restorePw, onValueChange = { restorePw = it },
                            label = { Text(stringResource(R.string.restore_password)) },
                            singleLine = true, visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    { vm.restore(uri, if (restoreEncrypted) restorePw else null); pendingRestore = null },
                    enabled = !restoreEncrypted || restorePw.isNotEmpty()
                ) { Text(stringResource(R.string.restore_btn_short)) }
            },
            dismissButton = { TextButton({ pendingRestore = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

/** Đặt (hoặc đổi) mật khẩu mã hóa bản sao lưu: nhập hai lần, tối thiểu 8 ký tự. */
@Composable
private fun PasswordDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var pw by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    val tooShort = pw.isNotEmpty() && pw.length < 8
    val mismatch = again.isNotEmpty() && again != pw
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.encryption_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.encryption_warning), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = pw, onValueChange = { pw = it }, singleLine = true,
                    label = { Text(stringResource(R.string.password)) },
                    visualTransformation = PasswordVisualTransformation(),
                    isError = tooShort,
                    supportingText = { if (tooShort) Text(stringResource(R.string.password_short)) },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = again, onValueChange = { again = it }, singleLine = true,
                    label = { Text(stringResource(R.string.password_confirm)) },
                    visualTransformation = PasswordVisualTransformation(),
                    isError = mismatch,
                    supportingText = { if (mismatch) Text(stringResource(R.string.password_mismatch)) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton({ onSave(pw) }, enabled = pw.length >= 8 && pw == again) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
