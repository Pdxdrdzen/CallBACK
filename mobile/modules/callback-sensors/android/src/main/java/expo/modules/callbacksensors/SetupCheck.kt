package expo.modules.callbacksensors

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat

/**
 * P1-15: „Czy CallBACK będzie działać?” – ustawienia telefonu, bez których zdarzenia albo alarmy
 * mogą przepaść (test P0-1: bez Autostartu MIUI SMS przy zamkniętej aplikacji ginie bezpowrotnie).
 * Aplikacja niczego sama nie przełącza – pokazuje stan i otwiera właściwy ekran ustawień.
 */
object SetupCheck {
  private const val PREFS = "callback_setup"
  private const val KEY_AUTOSTART = "autostartConfirmed"

  fun status(context: Context): Map<String, Any?> {
    CallbackNotifications.ensureChannels(context)
    val notifications = NotificationManagerCompat.from(context)
    val manager = context.getSystemService(NotificationManager::class.java)
    val critical = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      manager.getNotificationChannel(CallbackNotifications.channelFor(context, "CRITICAL"))
    } else null
    val power = context.getSystemService(PowerManager::class.java)

    return mapOf(
      "notificationsEnabled" to notifications.areNotificationsEnabled(),
      // Użytkownik mógł wyciszyć sam kanał krytyczny, zostawiając resztę powiadomień.
      "criticalChannelEnabled" to (critical == null || critical.importance >= NotificationManager.IMPORTANCE_HIGH),
      "criticalBypassDnd" to (critical?.canBypassDnd() ?: true),
      "ignoringBatteryOptimizations" to power.isIgnoringBatteryOptimizations(context.packageName),
      "isMiui" to isMiui(),
      "autostartConfirmed" to prefs(context).getBoolean(KEY_AUTOSTART, false)
    )
  }

  fun setAutostartConfirmed(context: Context, confirmed: Boolean) {
    prefs(context).edit().putBoolean(KEY_AUTOSTART, confirmed).apply()
  }

  /** Intencja do ekranu ustawień; null, gdy na tym telefonie nie ma takiego ekranu. */
  fun settingsIntent(context: Context, kind: String): Intent? {
    val pkg = context.packageName
    val candidates = when (kind) {
      "notifications" -> listOf(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg)
      )
      "criticalChannel" -> listOf(
        Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
          .putExtra(Settings.EXTRA_APP_PACKAGE, pkg)
          .putExtra(Settings.EXTRA_CHANNEL_ID, CallbackNotifications.channelFor(context, "CRITICAL")),
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg)
      )
      // Systemowe okno „Zezwolić na działanie w tle?” – jedno kliknięcie zamiast szukania na liście.
      "battery" -> listOf(
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$pkg")),
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
      )
      // Ekran Autostartu MIUI (nazwa klasy zmieniała się między wersjami Centrum zabezpieczeń).
      "autostart" -> listOf(
        Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")),
        Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.powercenter.PowerSettings"))
      )
      else -> emptyList()
    } + Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))

    return candidates.firstOrNull { it.resolveActivity(context.packageManager) != null }
  }

  private fun isMiui(): Boolean {
    val maker = Build.MANUFACTURER.lowercase()
    return maker == "xiaomi" || maker == "redmi" || maker == "poco"
  }

  private fun prefs(context: Context) =
    context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
