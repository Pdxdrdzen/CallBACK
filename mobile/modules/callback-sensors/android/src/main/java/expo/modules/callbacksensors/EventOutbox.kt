package expo.modules.callbacksensors

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * P1-10: lokalny bufor zdarzeń czekających na wysłanie (READAI §9: telefon bez internetu → bufor,
 * wysyłka po odzyskaniu sieci w kolejności zdarzeń). Plik w prywatnym katalogu aplikacji.
 * Zdarzenie znika z bufora dopiero po odpowiedzi serwera.
 */
object EventOutbox {
  private const val FILE_NAME = "callback_outbox.json"

  /** Górna granica – przy dłuższym braku sieci najstarsze zdarzenia są usuwane. */
  private const val MAX_EVENTS = 1000

  private val lock = Any()

  fun add(context: Context, event: JSONObject) = synchronized(lock) {
    val events = load(context)
    events.put(event)
    val start = maxOf(0, events.length() - MAX_EVENTS)
    if (start > 0) Log.w(SensorEventStore.TAG, "Bufor pełny – usuwam $start najstarszych zdarzeń")
    val trimmed = JSONArray()
    for (i in start until events.length()) trimmed.put(events.get(i))
    file(context).writeText(trimmed.toString())
  }

  /** Najstarsze zdarzenie albo null, gdy bufor jest pusty. */
  fun peek(context: Context): JSONObject? = synchronized(lock) {
    val events = load(context)
    if (events.length() == 0) null else events.getJSONObject(0)
  }

  fun remove(context: Context, eventId: String) = synchronized(lock) {
    val events = load(context)
    val kept = JSONArray()
    for (i in 0 until events.length()) {
      val event = events.getJSONObject(i)
      if (event.optString("eventId") != eventId) kept.put(event)
    }
    file(context).writeText(kept.toString())
  }

  /** P1-13: czy zdarzenie wciąż czeka na potwierdzenie serwera. */
  fun contains(context: Context, eventId: String): Boolean = synchronized(lock) {
    val events = load(context)
    (0 until events.length()).any { events.getJSONObject(it).optString("eventId") == eventId }
  }

  fun count(context: Context): Int = synchronized(lock) { load(context).length() }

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
      Log.w(SensorEventStore.TAG, "Uszkodzony bufor zdarzeń, zaczynam od nowa", e)
      JSONArray()
    }
  }
}
