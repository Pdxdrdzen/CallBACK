package expo.modules.callbacksensors

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Wspólny dziennik zdarzeń dla wszystkich źródeł (odbiorniki, usługi, moduł JS).
 *
 * Zdarzenia są zapisywane do pliku w katalogu prywatnym aplikacji, bo usługi systemowe
 * (odbiorniki SMS i stanu połączeń, CallScreening) działają także wtedy, gdy warstwa JS nie jest uruchomiona.
 * Po otwarciu aplikacji ekran testowy odczytuje historię przez getRecentEvents().
 */
object SensorEventStore {
  const val TAG = "CallbackSensors"
  private const val FILE_NAME = "callback_sensor_events.json"
  private const val MAX_EVENTS = 200
  private const val MAX_CONTENT_LENGTH = 500

  private val lock = Any()

  @Volatile
  private var listener: ((Map<String, Any?>) -> Unit)? = null

  fun setListener(newListener: ((Map<String, Any?>) -> Unit)?) {
    listener = newListener
  }

  /** Zapisuje zdarzenie i zwraca jego identyfikator (używany też jako `eventId` przy wysyłce, P1-10). */
  fun record(
    context: Context,
    kind: String,
    source: String,
    sender: String?,
    content: String?,
    extras: Map<String, Any?> = emptyMap()
  ): String {
    val id = UUID.randomUUID().toString()
    val event = mapOf(
      "id" to id,
      "timestamp" to System.currentTimeMillis().toDouble(),
      "kind" to kind,
      "source" to source,
      "sender" to sender,
      "content" to content?.take(MAX_CONTENT_LENGTH),
      "extras" to extras
    )
    Log.i(TAG, "kind=$kind source=$source sender=$sender extras=$extras")

    synchronized(lock) {
      val events = load(context)
      events.put(JSONObject(event))
      val trimmed = JSONArray()
      val start = maxOf(0, events.length() - MAX_EVENTS)
      for (i in start until events.length()) {
        trimmed.put(events.get(i))
      }
      file(context).writeText(trimmed.toString())
    }

    try {
      listener?.invoke(event)
    } catch (e: Exception) {
      Log.w(TAG, "Nie udało się przekazać zdarzenia do JS", e)
    }
    return id
  }

  fun readAll(context: Context): List<Map<String, Any?>> = synchronized(lock) {
    val events = load(context)
    (0 until events.length()).map { toMap(events.getJSONObject(it)) }.reversed()
  }

  fun clear(context: Context) = synchronized(lock) {
    file(context).delete()
    Unit
  }

  private fun file(context: Context) = File(context.applicationContext.filesDir, FILE_NAME)

  private fun load(context: Context): JSONArray {
    val f = file(context)
    if (!f.exists()) return JSONArray()
    return try {
      JSONArray(f.readText())
    } catch (e: Exception) {
      Log.w(TAG, "Uszkodzony plik zdarzeń, zaczynam od nowa", e)
      JSONArray()
    }
  }

  private fun toMap(json: JSONObject): Map<String, Any?> =
    json.keys().asSequence().associateWith { key -> unwrap(json.get(key)) }

  private fun unwrap(value: Any?): Any? = when (value) {
    JSONObject.NULL -> null
    is JSONObject -> toMap(value)
    is JSONArray -> (0 until value.length()).map { unwrap(value.get(it)) }
    else -> value
  }
}
