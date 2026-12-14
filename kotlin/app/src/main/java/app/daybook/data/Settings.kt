package app.daybook.data

import android.content.Context
import androidx.core.content.edit
import app.daybook.lib.Currencies
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Small user settings, read at startup (no wrong-theme flash). Real data
 * lives in SQLite, never here. Same keys and defaults as the React Native app.
 */
data class SettingsValues(
    /** "system" | "light" | "dark" */
    val themeMode: String = "system",
    /** Multiplies every font size: 0.9 / 1 / 1.15 / 1.3 */
    val textScale: Double = 1.0,
    val mainCurrency: String = Currencies.DEFAULT,
    /** Android folder (content:// uri) the last backup went to; null until one is picked. */
    val backupFolder: String? = null,
    /** "Not now" on Home's "Set up your accounts" card. */
    val accountsSetupDismissed: Boolean = false,
    /** The Google account Drive backups go to (its email); null when signed out. */
    val cloudAccount: String? = null,
)

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _values = MutableStateFlow(load())
    val values: StateFlow<SettingsValues> = _values.asStateFlow()

    private fun load() = SettingsValues(
        themeMode = prefs.getString("themeMode", null)?.takeIf { it in BackupFormat.THEME_MODES } ?: "system",
        textScale = prefs.getFloat("textScale", 1f).toDouble().let { s -> BackupFormat.TEXT_SCALES.minBy { Math.abs(it - s) } },
        mainCurrency = prefs.getString("mainCurrency", null) ?: Currencies.DEFAULT,
        backupFolder = prefs.getString("backupFolder", null),
        accountsSetupDismissed = prefs.getBoolean("accountsSetupDismissed", false),
        cloudAccount = prefs.getString("cloudAccount", null),
    )

    fun update(change: (SettingsValues) -> SettingsValues) {
        val v = change(_values.value)
        prefs.edit {
            putString("themeMode", v.themeMode)
            putFloat("textScale", v.textScale.toFloat())
            putString("mainCurrency", v.mainCurrency)
            putString("backupFolder", v.backupFolder)
            putBoolean("accountsSetupDismissed", v.accountsSetupDismissed)
            putString("cloudAccount", v.cloudAccount)
        }
        _values.value = v
    }

    /** What a backup carries. */
    fun forBackup(): BackupFormat.Settings = _values.value.let { BackupFormat.Settings(it.mainCurrency, it.themeMode, it.textScale) }

    /** Applies a restored backup's settings; ones it doesn't have stay as they are. */
    fun apply(s: BackupFormat.Settings) = update {
        it.copy(
            mainCurrency = s.mainCurrency ?: it.mainCurrency,
            themeMode = s.themeMode ?: it.themeMode,
            textScale = s.textScale ?: it.textScale,
        )
    }
}
