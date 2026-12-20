package id.trackit.capture

import android.app.Notification
import android.content.res.Resources
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import id.trackit.BuildConfig
import id.trackit.TrackitApp
import id.trackit.core.RawNotification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

// Android can destroy and recreate the listener while a database transaction is suspended.
internal val captureScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
private val captures = CaptureQueue(captureScope) {
    // Exception messages can include the offending notification or a database value.
    Log.e("TrackitCapture", "Notification capture failed")
}

class TransactionListenerService : NotificationListenerService() {
    // A process that Android 15 or older started for a backup has no TrackitApp. Android ends it afterwards,
    // and connecting again reads the notifications that are still showing.
    private val app get() = applicationContext as? TrackitApp

    override fun onListenerConnected() {
        val app = app ?: return
        AndroidCaptureStatus.setConnected(true)
        captures.enqueueSnapshot(
            read = { activeNotifications.orEmpty().filterNotNull().sortedBy { it.postTime } },
            process = { capture(app, it) },
        )
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!acceptsPackage(sbn.packageName ?: return, BuildConfig.DEBUG)) return
        val app = app ?: return
        captures.enqueue { capture(app, sbn) }
    }

    override fun onListenerDisconnected() {
        AndroidCaptureStatus.setConnected(false)
        app?.captureStatus?.requestReconnect()
    }

    override fun onDestroy() {
        AndroidCaptureStatus.setConnected(false)
        super.onDestroy()
    }
}

private suspend fun capture(app: TrackitApp, sbn: StatusBarNotification) {
    val pkg = sbn.packageName ?: return
    val source = resolveSource(pkg, sbn.tag, app.sourceSettings.disabledPackages.value, BuildConfig.DEBUG) ?: return
    val notification = sbn.notification
    if (sbn.isOngoing || notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

    val extras = notification.extras ?: Bundle.EMPTY
    val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.takeUnless { it.isBlank() }
        ?: extras.getCharSequence(Notification.EXTRA_TITLE_BIG)
    val text = notificationText(
        big = extras.getCharSequence(Notification.EXTRA_BIG_TEXT),
        short = extras.getCharSequence(Notification.EXTRA_TEXT),
        lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES),
        newestMessage = extras.newestMessage(),
    )
    val raw = RawNotification(source, title?.toString().orEmpty(), text, sbn.postTime)
    CapturePipeline(app.parser, app.repository).process(sbn.key, raw, redactedMessage())
}

private fun redactedMessage(): String? {
    if (Build.VERSION.SDK_INT < 35) return null
    // Read the system translation for each post in case the phone language changed.
    val resources = Resources.getSystem()
    val id = resources.getIdentifier("redacted_notification_message", "string", "android")
    return if (id == 0) "Sensitive notification content hidden" else resources.getString(id)
}

@Suppress("DEPRECATION")
private fun Bundle.newestMessage(): CharSequence? {
    // MessagingStyle writes messages in chronological order, including previous messages.
    val newest = getParcelableArray(Notification.EXTRA_MESSAGES)?.lastOrNull() as? Bundle ?: return null
    if (Build.VERSION.SDK_INT >= 30) {
        Notification.MessagingStyle.Message.getMessagesFromBundleArray(arrayOf(newest))
            .lastOrNull()?.text?.let { return it }
    }
    return newest.getCharSequence("text")
}
