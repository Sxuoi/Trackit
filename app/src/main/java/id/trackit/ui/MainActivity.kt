package id.trackit.ui

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.trackit.R
import id.trackit.capture.TransactionListenerService

class MainActivity : ComponentActivity() {
    private val access by viewModels<AccessViewModel>()
    private val ledger by viewModels<LedgerViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Otherwise three-button navigation gets a grey band across the ink and paper backgrounds.
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        setContent {
            TrackitTheme {
                Surface(Modifier.fillMaxSize()) {
                    if (access.granted) {
                        Home(ledger, access, ::openBatterySettings, ::openUpdates)
                    } else {
                        SetupScreen(::openAccessSettings, ::openAppInfo)
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        access.refresh()
    }

    private fun openAccessSettings() {
        if (Build.VERSION.SDK_INT >= 30) {
            val listener = ComponentName(this, TransactionListenerService::class.java)
            val detail = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, listener.flattenToString())
            if (tryOpen(detail)) return
        }
        if (!tryOpen(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))) openSettings()
    }

    private fun openAppInfo() {
        val uri = Uri.fromParts("package", packageName, null)
        if (!tryOpen(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))) openSettings()
    }

    private fun openBatterySettings() {
        if (!tryOpen(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))) openAppInfo()
    }

    private fun openUpdates() {
        val uri = Uri.parse("https://github.com/Sxuoi/Trackit/releases/latest")
        if (!tryOpen(Intent(Intent.ACTION_VIEW, uri))) {
            Toast.makeText(this, R.string.browser_unavailable, Toast.LENGTH_LONG).show()
        }
    }

    private fun openSettings() {
        if (!tryOpen(Intent(Settings.ACTION_SETTINGS))) {
            Toast.makeText(this, R.string.settings_unavailable, Toast.LENGTH_LONG).show()
        }
    }

    private fun tryOpen(intent: Intent): Boolean = try {
        startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}

@Composable
private fun Home(model: LedgerViewModel, access: AccessViewModel, onBattery: () -> Unit, onUpdates: () -> Unit) {
    val states = rememberSaveableStateHolder()
    var retry by remember { mutableIntStateOf(0) }
    val reviews = key(retry) {
        model.reviews.collectAsStateWithLifecycle(initialValue = Load.Loading).value
    }
    val count = (reviews as? Load.Ready)?.data?.size ?: 0
    BackHandler(enabled = model.editor == null && model.tab != Tab.Transactions) {
        model.tab = Tab.Transactions
    }
    val travel = with(LocalDensity.current) { 24.dp.roundToPx() }
    AnimatedContent(
        targetState = model.editor,
        modifier = Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        transitionSpec = {
            // Keep the tab stationary underneath the editor in both directions.
            if (targetState != null) {
                val enter = fadeIn(tween(180)) + slideInVertically(tween(180)) { travel }
                (enter togetherWith ExitTransition.KeepUntilTransitionsFinished) using null
            } else {
                val exit = fadeOut(tween(150)) + slideOutVertically(tween(150)) { travel }
                (EnterTransition.None togetherWith exit).apply { targetContentZIndex = -1f } using null
            }
        },
        label = "Editor",
    ) { editor ->
        if (editor != null) {
            Surface(Modifier.fillMaxSize()) {
                Box(Modifier.navigationBarsPadding()) {
                    EditorScreen(editor, model, access.zone)
                }
            }
        } else {
            Scaffold(
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = { TabBar(model.tab, count) { model.tab = it } },
            ) { padding ->
                Box(Modifier.padding(bottom = padding.calculateBottomPadding()).fillMaxSize()) {
                    states.SaveableStateProvider(model.tab.name) {
                        when (model.tab) {
                            Tab.Transactions -> TransactionsScreen(model, access.zone)
                            Tab.Review -> ReviewScreen(reviews, access.zone, { retry++ }, model::review)
                            Tab.Settings -> SettingsScreen(access, onBattery, onUpdates)
                        }
                    }
                }
            }
        }
    }
}

private val Tab.filledIcon: Int
    get() = when (this) {
        Tab.Transactions -> R.drawable.ic_transactions_filled
        Tab.Review -> R.drawable.ic_review_filled
        Tab.Settings -> R.drawable.ic_settings_filled
    }

@Composable
private fun TabBar(current: Tab, count: Int, onSelect: (Tab) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val labels = Tab.entries.map { stringResource(it.title) }
    val style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, lineHeight = 1.35.em)
    val measurer = rememberTextMeasurer()
    val widest = labels.maxOf { measurer.measure(it, style).size.width }
    BoxWithConstraints {
        // Allow for the 8dp gaps between items. Use one size even when the bold label changes.
        val labelSize = with(LocalDensity.current) {
            val available = ((maxWidth - 16.dp) / labels.size - 4.dp).toPx()
            (style.fontSize.toDp() * (available / widest).coerceIn(0.35f, 1f)).toSp()
        }
        NavigationBar(containerColor = colors.background, tonalElevation = 0.dp) {
            Tab.entries.forEachIndexed { index, tab ->
                val selected = current == tab
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelect(tab) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = colors.onSurface,
                        selectedTextColor = colors.onSurface,
                        indicatorColor = Color.Transparent,
                        unselectedIconColor = colors.onSurfaceVariant,
                        unselectedTextColor = colors.onSurfaceVariant,
                    ),
                    label = {
                        Text(
                            labels[index],
                            style = style,
                            fontSize = labelSize,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        )
                    },
                    icon = {
                        BadgedBox(badge = {
                            if (tab == Tab.Review && count > 0) ReviewBadge(count)
                        }) {
                            Icon(painterResource(if (selected) tab.filledIcon else tab.icon), contentDescription = null)
                        }
                    },
                )
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 20.dp), thickness = Dp.Hairline)
    }
}

@Composable
private fun ReviewBadge(count: Int) {
    val description = stringResource(R.string.pending_count, count)
    Badge(
        modifier = Modifier.clearAndSetSemantics { contentDescription = description },
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
    ) {
        Text(
            count.toString(),
            modifier = Modifier.widthIn(max = 40.dp),
            style = MaterialTheme.typography.labelSmall.tabular,
            autoSize = TextAutoSize.StepBased(minFontSize = 3.sp, maxFontSize = 11.sp),
            lineHeight = 1.25.em,
            maxLines = 1,
        )
    }
}
