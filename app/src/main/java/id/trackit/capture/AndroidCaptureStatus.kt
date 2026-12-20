package id.trackit.capture

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import id.trackit.domain.CaptureStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AndroidCaptureStatus(context: Context) : CaptureStatus {
    private val app = context.applicationContext
    private val listener = ComponentName(app, TransactionListenerService::class.java)
    override val isConnected = connected.asStateFlow()

    override fun isAccessGranted(): Boolean = try {
        if (Build.VERSION.SDK_INT >= 27) {
            app.getSystemService(NotificationManager::class.java)
                ?.isNotificationListenerAccessGranted(listener) == true
        } else {
            Settings.Secure.getString(app.contentResolver, "enabled_notification_listeners")
                ?.split(':')?.any { ComponentName.unflattenFromString(it) == listener } == true
        }
    } catch (_: SecurityException) {
        false
    }

    override fun requestReconnect() {
        captureScope.launch {
            if (!isAccessGranted()) return@launch
            try {
                NotificationListenerService.requestRebind(listener)
            } catch (_: SecurityException) {
                // The user can revoke access between the check and the binder call.
            }
        }
    }

    internal companion object {
        private val connected = MutableStateFlow(false)

        fun setConnected(value: Boolean) {
            connected.value = value
        }
    }
}
