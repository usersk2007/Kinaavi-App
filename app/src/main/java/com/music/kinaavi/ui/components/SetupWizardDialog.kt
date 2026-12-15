package com.music.kinaavi.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.music.kinaavi.data.backup.UninstallProofBackup
import com.music.kinaavi.ui.setup.KinaaviSetupWizard
import java.io.File
import java.text.DateFormat
import java.util.Date

@Composable
fun SetupWizardDialog(
    onDismiss: () -> Unit,
    onComplete: (themeStyle: String, language: String, addonUrl: String) -> Unit,
) {
    val context = LocalContext.current
    val backupLabel = remember(context) { backupDateLabel(context) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxSize().padding(16.dp)) {
            KinaaviSetupWizard(
                backupDateLabel = backupLabel,
                onFinish = { config ->
                    onComplete(config.themeMode, config.languageTag, config.pluginUrl.orEmpty())
                },
                onDismiss = onDismiss,
                onOpenBatterySettings = {
                    runCatching {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS,
                                Uri.parse("package:${context.packageName}"),
                            ),
                        )
                    }
                },
            )
        }
    }
}

private fun backupDateLabel(context: Context): String? {
    val documents = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
    val file = File(File(documents, "Kinaavi"), UninstallProofBackup.SNAPSHOT_FILE_NAME)
    val snapshot = UninstallProofBackup.readFrom(file) ?: return null
    val stamp = snapshot.exportedEpochMs.takeIf { it > 0 } ?: snapshot.firstInstallEpochMs
    if (stamp <= 0L) return null
    return DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(stamp))
}
