package app.aemu.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.aemu.core.GuestVm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface RecoveryImportState {
    data object Idle : RecoveryImportState
    data object Picking : RecoveryImportState
    data class Copying(val name: String) : RecoveryImportState
    data class Done(val name: String) : RecoveryImportState
    data class Error(val msg: String) : RecoveryImportState
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddCustomRecoveryDialog(vm: GuestVm, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<RecoveryImportState>(RecoveryImportState.Idle) }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) {
            state = RecoveryImportState.Idle
            return@rememberLauncherForActivityResult
        }
        val name = uri.lastPathSegment
            ?.substringAfterLast('/')
            ?.substringAfterLast(':')
            ?: "recovery.img"
        state = RecoveryImportState.Copying(name)
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val recoveryDir = File(vm.paths.root, "recovery").apply { mkdirs() }
                    val dest = File(recoveryDir, "recovery.img")
                    ctx.contentResolver.openInputStream(uri)?.use { input ->
                        dest.outputStream().use { output -> input.copyTo(output) }
                    } ?: error("Cannot open file")
                    dest.name
                }
            }
            state = result.fold(
                onSuccess = { RecoveryImportState.Done(it) },
                onFailure = { RecoveryImportState.Error(it.message ?: "Unknown error") }
            )
        }
    }

    AlertDialog(
        onDismissRequest = { if (state !is RecoveryImportState.Copying) onDismiss() },
        title = { Text("Add Custom Recovery") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "Import a custom recovery image (TWRP, OrangeFox, etc.) for this firmware.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                when (val s = state) {
                    RecoveryImportState.Idle, RecoveryImportState.Picking -> {
                        OutlinedButton(
                            onClick = {
                                state = RecoveryImportState.Picking
                                picker.launch(arrayOf(
                                    "application/octet-stream",
                                    "application/x-img",
                                    "*/*"
                                ))
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Choose .img file")
                        }
                    }

                    is RecoveryImportState.Copying -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                            Text(
                                "Copying: ${s.name}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }

                    is RecoveryImportState.Done -> {
                        Text(
                            "✓ Recovery installed: ${s.name}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            "Use \"Boot to Recovery\" to start it.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    is RecoveryImportState.Error -> {
                        Text(
                            "✖ Error: ${s.msg}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                        OutlinedButton(
                            onClick = { state = RecoveryImportState.Idle },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Try again")
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                enabled = state !is RecoveryImportState.Copying
            ) {
                Text(if (state is RecoveryImportState.Done) "Done" else "Cancel")
            }
        }
    )
}
