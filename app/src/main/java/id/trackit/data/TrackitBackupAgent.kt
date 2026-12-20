package id.trackit.data

import android.app.backup.BackupAgent
import android.app.backup.BackupDataInput
import android.app.backup.BackupDataOutput
import android.app.backup.FullBackupDataOutput
import android.os.ParcelFileDescriptor
import id.trackit.TrackitApp
import kotlinx.coroutines.runBlocking

/**
 * Android copies the files named in the backup rules while the app keeps running, so writes wait until it is done.
 * Android also ignores `backupInForeground` in the manifest of an app without an agent.
 */
class TrackitBackupAgent : BackupAgent() {
    override fun onFullBackup(data: FullBackupDataOutput) {
        // Without TrackitApp, Android started this process for the backup only and nothing else writes.
        val app = applicationContext as? TrackitApp ?: return super.onFullBackup(data)
        runBlocking { app.repository.holdingWrites { super.onFullBackup(data) } }
    }

    // Only called for key/value backups, which Trackit does not use.
    override fun onBackup(oldState: ParcelFileDescriptor?, data: BackupDataOutput?, newState: ParcelFileDescriptor?) = Unit
    override fun onRestore(data: BackupDataInput?, appVersionCode: Int, newState: ParcelFileDescriptor?) = Unit
}
