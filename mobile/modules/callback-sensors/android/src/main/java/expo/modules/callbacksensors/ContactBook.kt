package expo.modules.callbacksensors

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Kopia kontaktów z serwera na telefonie (P1-12): imię do treści powiadomienia i rola – potrzebna,
 * żeby telefon sam rozpoznał kontakt krytyczny bez internetu (P1-13). Aktualizowana przez JS po każdym
 * pobraniu kontaktów; usuwana przy wylogowaniu.
 */
object ContactBook {
  private const val PREFS = "callback_contacts"
  private const val KEY = "contacts"

  data class Contact(val name: String, val phoneNumber: String, val role: String)

  fun replace(context: Context, contacts: List<Map<String, Any?>>) {
    val array = JSONArray()
    contacts.forEach { c ->
      val number = c["phoneNumber"] as? String ?: return@forEach
      array.put(
        JSONObject()
          .put("name", c["name"] as? String ?: number)
          .put("phoneNumber", PhoneNumbers.normalize(number))
          .put("role", c["priorityRole"] as? String ?: "NONE")
      )
    }
    prefs(context).edit().putString(KEY, array.toString()).apply()
  }

  fun find(context: Context, number: String?): Contact? {
    val normalized = PhoneNumbers.normalize(number ?: return null)
    return all(context).firstOrNull { it.phoneNumber == normalized }
  }

  fun all(context: Context): List<Contact> {
    val array = runCatching { JSONArray(prefs(context).getString(KEY, "[]")) }.getOrDefault(JSONArray())
    return (0 until array.length()).map {
      val o = array.getJSONObject(it)
      Contact(o.getString("name"), o.getString("phoneNumber"), o.getString("role"))
    }
  }

  fun clear(context: Context) = prefs(context).edit().remove(KEY).apply()

  private fun prefs(context: Context) =
    context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

/**
 * Uproszczona normalizacja do E.164 na telefonie – wystarczy do porównania z numerami kontaktów,
 * które serwer zwraca już w E.164 (P0-5). Numer 9-cyfrowy traktowany jako polski.
 */
object PhoneNumbers {
  fun normalize(raw: String): String {
    val digits = raw.filter { it.isDigit() }
    return when {
      raw.trim().startsWith("+") -> "+$digits"
      digits.startsWith("00") -> "+" + digits.drop(2)
      digits.length == 9 -> "+48$digits"
      else -> digits
    }
  }
}
