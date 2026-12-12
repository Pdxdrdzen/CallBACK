package expo.modules.callbacksensors

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CallLog
import android.util.Log
import androidx.core.content.ContextCompat

/**
 * P0-2: po zakończeniu połączenia (PHONE_STATE → IDLE) odczytuje ostatni wpis z rejestru połączeń.
 *
 * Test z 2026-11-30 pokazał, że broadcast PHONE_STATE na MIUI nie podaje numeru, a Call Screening
 * (źródło C) nie wie, jak połączenie się skończyło. Rejestr daje oba: numer, typ (nieodebrane,
 * odrzucone, odebrane, wychodzące), czas trwania – i przy okazji połączenia wychodzące, które
 * zamykają przypomnienie („oddzwoniłem”).
 *
 * System dopisuje wpis do rejestru chwilę po IDLE, dlatego odczyt jest opóźniony i ponawiany.
 * Każdy wpis jest zgłaszany raz (zapamiętane _ID), bo IDLE przychodzi zwykle dwa razy.
 */
object CallLogReader {

  /** Wpis starszy niż tyle ms od zakończenia połączenia to poprzednie połączenie, nie to. */
  private const val MAX_ENTRY_AGE_MS = 10 * 60 * 1000L
  private const val PREFS = "callback_call_log"
  private const val LAST_ID = "lastReportedId"

  private val lock = Any()

  /** @return true, gdy znaleziono nowy wpis (zgłoszony albo już zgłoszony wcześniej). */
  fun reportLatest(context: Context): Boolean {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG)
      != PackageManager.PERMISSION_GRANTED
    ) {
      Log.w(SensorEventStore.TAG, "Brak READ_CALL_LOG – rejestr połączeń pominięty")
      return true
    }

    val projection = arrayOf(
      CallLog.Calls._ID,
      CallLog.Calls.NUMBER,
      CallLog.Calls.TYPE,
      CallLog.Calls.DURATION,
      CallLog.Calls.DATE,
      CallLog.Calls.NUMBER_PRESENTATION
    )
    val cursor = try {
      context.contentResolver.query(
        CallLog.Calls.CONTENT_URI, projection, null, null, "${CallLog.Calls.DATE} DESC"
      )
    } catch (e: SecurityException) {
      Log.w(SensorEventStore.TAG, "Odmowa dostępu do rejestru połączeń", e)
      return true
    } ?: return false

    cursor.use { c ->
      if (!c.moveToFirst()) return false
      val id = c.getLong(0)
      val number = c.getString(1)
      val type = c.getInt(2)
      val duration = c.getLong(3)
      val date = c.getLong(4)
      val presentation = c.getInt(5)

      // Rozmowa trwała `duration` s, a wpis ma czas rozpoczęcia – porównujemy z końcem połączenia.
      if (System.currentTimeMillis() - (date + duration * 1000) > MAX_ENTRY_AGE_MS) return false

      synchronized(lock) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getLong(LAST_ID, -1) == id) return true
        prefs.edit().putLong(LAST_ID, id).apply()
      }

      val hidden = presentation != CallLog.Calls.PRESENTATION_ALLOWED || number.isNullOrBlank()
      val eventId = SensorEventStore.record(
        context,
        kind = "CALL_LOG",
        source = "CALL_LOG",
        sender = if (hidden) null else number,
        content = null,
        extras = mapOf(
          "callType" to typeName(type),
          "durationSec" to duration,
          "startedAt" to date.toDouble(),
          "presentation" to presentationName(presentation)
        )
      )
      apiType(type)?.let { apiType ->
        EventUploader.submit(context, eventId, apiType, if (hidden) null else number, null, date)
      }
      return true
    }
  }

  /**
   * Typ zdarzenia w API (P1-10). Odrzucone i poczta głosowa to dla użytkownika też połączenie, na które
   * nie odpowiedział. Zablokowane przez system celowo pomijamy – użytkownik sam zdecydował o blokadzie.
   */
  private fun apiType(type: Int): String? = when (type) {
    CallLog.Calls.MISSED_TYPE, CallLog.Calls.REJECTED_TYPE, CallLog.Calls.VOICEMAIL_TYPE -> "MISSED_CALL"
    CallLog.Calls.INCOMING_TYPE -> "ANSWERED_CALL"
    CallLog.Calls.OUTGOING_TYPE -> "OUTGOING_CALL"
    else -> null
  }

  fun typeName(type: Int): String = when (type) {
    CallLog.Calls.INCOMING_TYPE -> "INCOMING"
    CallLog.Calls.OUTGOING_TYPE -> "OUTGOING"
    CallLog.Calls.MISSED_TYPE -> "MISSED"
    CallLog.Calls.REJECTED_TYPE -> "REJECTED"
    CallLog.Calls.BLOCKED_TYPE -> "BLOCKED"
    CallLog.Calls.VOICEMAIL_TYPE -> "VOICEMAIL"
    else -> "OTHER_$type"
  }

  private fun presentationName(presentation: Int): String = when (presentation) {
    CallLog.Calls.PRESENTATION_ALLOWED -> "ALLOWED"
    CallLog.Calls.PRESENTATION_RESTRICTED -> "RESTRICTED"
    CallLog.Calls.PRESENTATION_UNKNOWN -> "UNKNOWN"
    CallLog.Calls.PRESENTATION_PAYPHONE -> "PAYPHONE"
    else -> "OTHER_$presentation"
  }
}
