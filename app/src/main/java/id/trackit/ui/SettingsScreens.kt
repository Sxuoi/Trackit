package id.trackit.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.trackit.BuildConfig
import id.trackit.R
import id.trackit.core.SourceApps

private const val SENSITIVE_COMMAND = "adb shell cmd appops set id.trackit RECEIVE_SENSITIVE_NOTIFICATIONS allow"

@Composable
internal fun SetupScreen(onAccess: () -> Unit, onAppInfo: () -> Unit) {
    val window = LocalActivity.current?.window
    val view = LocalView.current
    DisposableEffect(window, view) {
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        val lightStatus = bars?.isAppearanceLightStatusBars ?: false
        val lightNavigation = bars?.isAppearanceLightNavigationBars ?: false
        bars?.isAppearanceLightStatusBars = false
        bars?.isAppearanceLightNavigationBars = false
        onDispose {
            bars?.isAppearanceLightStatusBars = lightStatus
            bars?.isAppearanceLightNavigationBars = lightNavigation
        }
    }

    val palette = MaterialTheme.trackit
    val type = MaterialTheme.typography
    Column(
        Modifier.fillMaxSize().background(palette.ink).safeDrawingPadding()
            .verticalScroll(rememberScrollState()).padding(top = 24.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier.fillMaxWidth().securityPrint(palette.inkLine.copy(alpha = 0.52f))
                .padding(horizontal = 20.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            NoteFan()
        }
        Column(Modifier.padding(horizontal = 20.dp)) {
            Text(
                stringResource(R.string.setup_title),
                Modifier.padding(top = 16.dp).semantics { heading() },
                color = palette.onInk,
                style = type.headlineLarge,
            )
            Text(
                stringResource(R.string.access_intro),
                Modifier.padding(top = 12.dp),
                color = palette.onInk,
                style = type.bodyLarge,
            )
            Text(
                stringResource(R.string.private_note),
                Modifier.padding(top = 8.dp),
                color = palette.onInkMuted,
                style = type.bodyMedium,
            )
            Button(
                onClick = onAccess,
                modifier = Modifier.padding(top = 24.dp).fillMaxWidth().heightIn(min = 52.dp),
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(containerColor = palette.onInk, contentColor = palette.ink),
                elevation = null,
            ) {
                Text(stringResource(R.string.open_notification_access), textAlign = TextAlign.Center)
            }
            if (Build.VERSION.SDK_INT >= 33) {
                HorizontalDivider(
                    Modifier.padding(top = 32.dp, bottom = 20.dp),
                    thickness = Dp.Hairline,
                    color = palette.inkLine,
                )
                Text(
                    stringResource(R.string.restricted_title),
                    Modifier.semantics { heading() },
                    color = palette.onInk,
                    style = type.titleMedium,
                )
                Text(
                    stringResource(R.string.restricted_help),
                    Modifier.padding(top = 8.dp),
                    color = palette.onInkMuted,
                    style = type.bodyMedium,
                )
                OutlinedButton(
                    onClick = onAppInfo,
                    modifier = Modifier.padding(top = 16.dp).heightIn(min = 48.dp),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.onInk),
                    border = BorderStroke(1.dp, palette.onInkMuted),
                ) {
                    Text(stringResource(R.string.app_info), textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
internal fun SettingsScreen(access: AccessViewModel, onBattery: () -> Unit, onUpdates: () -> Unit) {
    val connected by access.connected.collectAsStateWithLifecycle()
    val disabled by access.disabledPackages.collectAsStateWithLifecycle()
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(top = 16.dp, bottom = 20.dp),
    ) {
        Text(
            stringResource(R.string.settings),
            Modifier.padding(horizontal = 20.dp).semantics { heading() },
            style = MaterialTheme.typography.headlineLarge,
        )
        CaptureStatus(connected, access::reconnect)
        SectionDivider()
        SettingsAction(stringResource(R.string.battery_settings), stringResource(R.string.battery_help), onBattery)
        if (access.showSensitiveHelp) {
            SectionDivider()
            SensitiveNotificationHelp()
        }
        SectionDivider()
        SettingsHeading(
            stringResource(R.string.sources),
            Modifier.padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 8.dp),
        )
        SourceApps.all.forEach { app ->
            val enabled = app.packageName !in disabled
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp)
                    .toggleable(enabled, role = Role.Switch) { access.setEnabled(app.packageName, it) }
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(app.displayName, Modifier.weight(1f).padding(end = 12.dp), style = MaterialTheme.typography.bodyLarge)
                Switch(checked = enabled, onCheckedChange = null)
            }
        }
        SectionDivider()
        Column(Modifier.padding(horizontal = 20.dp, vertical = 20.dp)) {
            SettingsHeading(stringResource(R.string.backup))
            SettingsHelp(stringResource(R.string.backup_help))
        }
        SectionDivider()
        SettingsAction(
            stringResource(R.string.version, BuildConfig.VERSION_NAME),
            stringResource(R.string.updates_help),
            onUpdates,
        )
    }
}

@Composable
private fun SettingsAction(heading: String, help: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            SettingsHeading(heading)
            SettingsHelp(help)
        }
        Icon(
            painterResource(R.drawable.ic_next),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CaptureStatus(connected: Boolean, onReconnect: () -> Unit) {
    val color = MaterialTheme.colorScheme.onSurface
    Column(Modifier.padding(start = 20.dp, top = 28.dp, end = 20.dp, bottom = 20.dp)) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            SettingsHeading(stringResource(R.string.capture), Modifier.padding(end = 12.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Canvas(Modifier.size(10.dp)) {
                    if (connected) {
                        drawCircle(color)
                    } else {
                        val stroke = 1.5.dp.toPx()
                        drawCircle(color, radius = (size.minDimension - stroke) / 2, style = Stroke(stroke))
                    }
                }
                Text(
                    stringResource(if (connected) R.string.connected else R.string.disconnected),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        if (!connected) {
            Button(
                onClick = onReconnect,
                modifier = Modifier.padding(top = 16.dp).heightIn(min = 48.dp),
                shape = MaterialTheme.shapes.medium,
                elevation = null,
            ) {
                Text(stringResource(R.string.reconnect), textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun SensitiveNotificationHelp() {
    val context = LocalContext.current
    Column(Modifier.padding(20.dp)) {
        SettingsHeading(stringResource(R.string.sensitive_title))
        SettingsHelp(stringResource(R.string.sensitive_help))
        Column(
            Modifier.padding(top = 12.dp).fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.small),
        ) {
            SelectionContainer {
                Text(
                    SENSITIVE_COMMAND,
                    Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp),
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            TextButton(
                onClick = {
                    context.getSystemService(ClipboardManager::class.java)
                        ?.setPrimaryClip(ClipData.newPlainText(null, SENSITIVE_COMMAND))
                },
                modifier = Modifier.align(Alignment.End).heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.copy))
            }
        }
    }
}

@Composable
private fun SectionDivider() {
    HorizontalDivider(Modifier.padding(horizontal = 20.dp), thickness = Dp.Hairline)
}

@Composable
private fun SettingsHeading(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun SettingsHelp(text: String) {
    Text(
        text,
        Modifier.padding(top = 6.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium,
    )
}
