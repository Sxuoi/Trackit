package id.trackit.data

import id.trackit.core.RawNotification
import java.nio.ByteBuffer
import java.security.MessageDigest

internal fun notificationFingerprint(notificationKey: String, raw: RawNotification): String {
    val digest = MessageDigest.getInstance("SHA-256")
    fun add(value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        digest.update(ByteBuffer.allocate(Int.SIZE_BYTES).putInt(bytes.size).array())
        digest.update(bytes)
    }
    add(raw.packageName)
    add(notificationKey)
    digest.update(ByteBuffer.allocate(Long.SIZE_BYTES).putLong(raw.postedAtMillis).array())
    add(raw.title)
    add(raw.text)
    return digest.digest().toHexString()
}
