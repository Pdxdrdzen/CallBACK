package expo.modules.callbacksensors

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkManager
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * P1-10: zdarzenie z czujnika → bufor → WorkManager → POST /api/v1/ingestion/events.
 *
 * WorkManager uruchamia wysyłkę po pojawieniu się sieci, także gdy aplikacja jest zamknięta,
 * i ponawia ją po błędzie. eventId to identyfikator zdarzenia z dziennika czujników, więc ponowienie
 * nie tworzy duplikatu na serwerze (P0-6).
 */
object EventUploader {
  private const val WORK_NAME = "callback-event-upload"
  private const val PREFS = "callback_upload"

  /**
   * Dodaje zdarzenie do bufora. Bez zalogowanego konta zdarzenie nie jest zapisywane do wysyłki –
   * nie ma do kogo go przypisać, a treść SMS-a nie powinna czekać na telefonie bez potrzeby.
   */
  fun submit(
    context: Context,
    eventId: String,
    type: String,
    sender: String?,
    content: String?,
    occurredAtMillis: Long
  ) {
    if (!SessionStore.hasSession(context)) {
      Log.i(SensorEventStore.TAG, "Brak sesji – zdarzenie $type nie trafi na serwer")
      return
    }
    EventOutbox.add(
      context,
      JSONObject()
        .put("eventId", eventId)
        .put("type", type)
        .put("sender", sender ?: JSONObject.NULL)
        .put("content", content ?: JSONObject.NULL)
        .put("occurredAt", iso(occurredAtMillis))
    )
    schedule(context)
    // P1-13: kontakt krytyczny – jeśli serwer nie potwierdzi w 10 s, telefon sam podniesie alarm.
    LocalAlarm.onEvent(context, eventId, type, sender)
  }

  /**
   * Planuje wysyłkę. [restart] = true kasuje zaległe odczekiwanie po błędach (np. po otwarciu
   * aplikacji lub zalogowaniu), zamiast czekać na kolejną próbę według odstępu.
   */
  fun schedule(context: Context, restart: Boolean = false) {
    val request = OneTimeWorkRequest.Builder(EventUploadWorker::class.java)
      .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
      .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS)
      .build()
    WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
      WORK_NAME,
      if (restart) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.APPEND_OR_REPLACE,
      request
    )
  }

  // --- stan wysyłki dla ekranu diagnostyki ------------------------------------------------------

  fun markSent(context: Context, type: String, status: String, priority: String?) {
    prefs(context).edit()
      .putLong("lastSentAt", System.currentTimeMillis())
      .putString("lastSent", listOfNotNull(type, status, priority).joinToString(" · "))
      .remove("lastError")
      .apply()
  }

  fun markError(context: Context, message: String) {
    prefs(context).edit()
      .putLong("lastErrorAt", System.currentTimeMillis())
      .putString("lastError", message)
      .apply()
  }

  fun status(context: Context): Map<String, Any?> {
    val p = prefs(context)
    return mapOf(
      "pending" to EventOutbox.count(context),
      "loggedIn" to SessionStore.hasSession(context),
      "lastSentAt" to p.getLong("lastSentAt", 0).takeIf { it > 0 }?.toDouble(),
      "lastSent" to p.getString("lastSent", null),
      "lastErrorAt" to p.getLong("lastErrorAt", 0).takeIf { it > 0 }?.toDouble(),
      "lastError" to p.getString("lastError", null)
    )
  }

  fun clearStatus(context: Context) = prefs(context).edit().clear().apply()

  private fun prefs(context: Context) =
    context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

  private fun iso(millis: Long): String =
    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", Locale.ROOT)
      .apply { timeZone = TimeZone.getTimeZone("UTC") }
      .format(Date(millis))
}
