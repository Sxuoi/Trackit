package id.trackit.capture

import android.content.Context
import id.trackit.domain.SourceSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class PrefsSourceSettings(context: Context) : SourceSettings {
    private val prefs = context.getSharedPreferences("capture_sources", Context.MODE_PRIVATE)
    private val disabled = MutableStateFlow(prefs.getStringSet(DISABLED, null).orEmpty().toSet())
    override val disabledPackages = disabled.asStateFlow()

    @Synchronized
    override fun setEnabled(packageName: String, enabled: Boolean) {
        val previous = disabled.value
        val next = if (enabled) previous - packageName else previous + packageName
        if (previous == next) return
        prefs.edit().putStringSet(DISABLED, next).apply()
        disabled.value = next
    }

    private companion object {
        const val DISABLED = "disabled_packages"
    }
}
