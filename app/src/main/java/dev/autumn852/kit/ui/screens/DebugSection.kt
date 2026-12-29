package dev.autumn852.kit.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.autumn852.kit.KitViewModel
import dev.autumn852.kit.core.RecapCard
import kotlinx.coroutines.launch

/** Tools for testing builds. Hidden until the version number is tapped seven times. */
@Composable
fun DebugSection(vm: KitViewModel, onExport: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val warmth by vm.warmth.collectAsStateWithLifecycle()
    var claudeResult by remember { mutableStateOf<String?>(null) }
    var dayCheck by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var recap by remember { mutableStateOf<List<RecapCard>?>(null) }
    var permissions by remember { mutableStateOf(false) }
    var resetting by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Debug tools", style = MaterialTheme.typography.titleMedium)
            OutlinedButton(onClick = {
                testing = true
                claudeResult = null
                scope.launch { claudeResult = vm.testClaude(); testing = false }
            }, enabled = !testing, modifier = Modifier.fillMaxWidth()) { Text(if (testing) "Testing..." else "Test Claude connection") }
            claudeResult?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            OutlinedButton(onClick = { scope.launch { dayCheck = vm.dayCheck() } }, modifier = Modifier.fillMaxWidth()) { Text("Day check") }
            dayCheck?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            OutlinedButton(onClick = { scope.launch { recap = vm.weeklyRecap() } }, modifier = Modifier.fillMaxWidth()) { Text("Show this week's recap") }
            OutlinedButton(onClick = { permissions = true }, modifier = Modifier.fillMaxWidth()) { Text("Check phone permissions") }
            OutlinedButton(onClick = { vm.forceReinstall() }, modifier = Modifier.fillMaxWidth()) { Text("Reinstall the latest version") }
            Text("Watch the Updates section above for download progress.", style = MaterialTheme.typography.labelMedium)
            OutlinedButton(
                onClick = { resetting = true },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Reset app data") }
        }
    }

    recap?.let { cards ->
        val visible = warmth.unlocked.filterNot { it in (settings?.hiddenAccessories ?: emptySet()) }.toSet()
        RecapStory(cards, visible, onClose = { recap = null })
    }

    if (permissions) PermissionsDialog(context, onDismiss = { permissions = false })

    if (resetting) {
        var typed by remember { mutableStateOf("") }
        var removeKey by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { resetting = false },
            title = { Text("Erase everything?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This deletes all logs, weights, photos and settings, and starts the welcome questions again. It can't be undone.")
                    TextButton(onClick = onExport) { Text("Export my data first") }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = removeKey, onCheckedChange = { removeKey = it })
                        Text("Also remove the Claude key")
                    }
                    OutlinedTextField(typed, { typed = it }, label = { Text("Type ERASE to confirm") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { resetting = false; vm.resetAll(removeKey) },
                    enabled = typed.trim().equals("ERASE", ignoreCase = true),
                ) { Text("Erase", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { resetting = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun PermissionsDialog(context: Context, onDismiss: () -> Unit) {
    // Re-read when she comes back from a settings screen.
    var refresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { }
    val notificationsAllowed = remember(refresh) {
        val granted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
    val canInstall = remember(refresh) { context.packageManager.canRequestPackageInstalls() }
    val unrestricted = remember(refresh) {
        (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(context.packageName)
    }
    val app = Uri.parse("package:${context.packageName}")

    fun open(intent: Intent) {
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Phone permissions") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PermissionRow("Notifications (nudges)", notificationsAllowed) {
                    open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                }
                PermissionRow("Install updates", canInstall) {
                    open(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, app))
                }
                PermissionRow("Camera", true, note = "Kit asks the camera app to take the photo, so it needs no camera permission.") { }
                PermissionRow("Battery: unrestricted", unrestricted, note = "Optional. Nudges can arrive late when Android saves battery.") {
                    open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app))
                }
                TextButton(onClick = { refresh++ }) { Text("Check again") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
private fun PermissionRow(label: String, ok: Boolean, note: String? = null, onOpen: () -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text((if (ok) "Allowed: " else "Off: ") + label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f),
                color = if (ok) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error)
            if (!ok) TextButton(onClick = onOpen) { Text("Open") }
        }
        if (note != null) Text(note, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
