package id.trackit

import android.app.Application
import id.trackit.capture.AndroidCaptureStatus
import id.trackit.capture.PrefsSourceSettings
import id.trackit.core.parse.IndonesianNotificationParser
import id.trackit.core.NotificationParser
import id.trackit.data.createTransactionRepository
import id.trackit.domain.CaptureStatus
import id.trackit.domain.SourceSettings
import id.trackit.domain.TransactionRepository

class TrackitApp : Application() {
    val parser: NotificationParser = IndonesianNotificationParser()
    val repository: TransactionRepository by lazy { createTransactionRepository(this) }
    val sourceSettings: SourceSettings by lazy { PrefsSourceSettings(this) }
    val captureStatus: CaptureStatus by lazy { AndroidCaptureStatus(this) }
}
