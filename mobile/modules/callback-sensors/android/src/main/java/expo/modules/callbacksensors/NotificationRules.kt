package expo.modules.callbacksensors

import android.content.Context
import org.json.JSONObject

/**
 * P1-11: reguły powiadomień per poziom (dźwięk, wibracja, „Nie przeszkadzać”) – kopia reguł z serwera
 * (`GET /api/v1/notification-rules`, P1-6), żeby kanały dało się zbudować także bez sieci.
 */
object NotificationRules {
  val LEVELS = listOf("CRITICAL", "HIGH", "MEDIUM", "LOW")

  private const val PREFS = "callback_notification_rules"

  data class Rule(val sound: String, val vibration: String, val overrideDnd: Boolean) {
    /** Krótki podpis do identyfikatora kanału, np. `alarm_long_dnd`. */
    val signature: String
      get() = "${sound.lowercase()}_${vibration.lowercase()}" + if (overrideDnd) "_dnd" else ""
  }

  /** Wartości domyślne – takie same jak na serwerze (`NotificationRule` w P1-6). */
  private val DEFAULTS = mapOf(
    "CRITICAL" to Rule("ALARM", "LONG", true),
    "HIGH" to Rule("LOUD", "SHORT", false),
    "MEDIUM" to Rule("DEFAULT", "DEFAULT", false),
    "LOW" to Rule("SILENT", "NONE", false)
  )

  private val SOUNDS = setOf("ALARM", "LOUD", "DEFAULT", "SILENT")
  private val VIBRATIONS = setOf("LONG", "SHORT", "DEFAULT", "NONE")

  fun rule(context: Context, level: String): Rule {
    val json = prefs(context).getString(level, null) ?: return DEFAULTS.getValue(level)
    return runCatching {
      val o = JSONObject(json)
      Rule(o.getString("sound"), o.getString("vibration"), o.getBoolean("overrideDnd"))
    }.getOrDefault(DEFAULTS.getValue(level))
  }

  /**
   * Identyfikator kanału. Domyślna reguła ma ten sam identyfikator co w danych pusha z serwera
   * (`callback_critical` itd.); zmieniona – dopisany podpis reguły, bo Android nie pozwala zmienić
   * dźwięku istniejącego kanału, a ponowne utworzenie kanału o tym samym id przywraca stare ustawienia.
   */
  fun channelId(level: String, rule: Rule): String {
    val base = "callback_${level.lowercase()}"
    return if (rule == DEFAULTS[level]) base else "${base}_${rule.signature}"
  }

  fun channelId(context: Context, level: String): String = channelId(level, rule(context, level))

  /** Zapisuje reguły z serwera i przebudowuje kanały. Nieznane wartości są pomijane. */
  fun replace(context: Context, rules: List<Map<String, Any?>>) {
    val editor = prefs(context).edit()
    rules.forEach { r ->
      val level = r["level"] as? String ?: return@forEach
      val sound = r["sound"] as? String ?: return@forEach
      val vibration = r["vibration"] as? String ?: return@forEach
      if (level !in LEVELS || sound !in SOUNDS || vibration !in VIBRATIONS) return@forEach
      val overrideDnd = (r["overrideDnd"] as? Boolean ?: false) && (level == "CRITICAL" || level == "HIGH")
      editor.putString(
        level,
        JSONObject().put("sound", sound).put("vibration", vibration).put("overrideDnd", overrideDnd).toString()
      )
    }
    editor.commit()
    CallbackNotifications.ensureChannels(context)
  }

  fun clear(context: Context) {
    prefs(context).edit().clear().commit()
    CallbackNotifications.ensureChannels(context)
  }

  private fun prefs(context: Context) =
    context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
