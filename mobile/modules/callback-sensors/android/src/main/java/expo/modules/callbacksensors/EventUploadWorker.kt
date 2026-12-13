package expo.modules.callbacksensors

import android.content.Context
import android.util.Log
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.json.JSONObject
import java.io.IOException

/**
 * Wysyła zdarzenia z bufora po kolei (najstarsze pierwsze). Zdarzenie jest usuwane z bufora dopiero
 * po odpowiedzi serwera; przy braku sieci, 429 albo błędzie serwera praca kończy się „retry” i
 * WorkManager wznawia ją z rosnącym odstępem.
 */
class EventUploadWorker(context: Context, params: WorkerParameters) : Worker(context, params) {

  private enum class Outcome { SENT, REJECTED, NO_SESSION, RETRY_LATER }

  override fun doWork(): Result {
    val context = applicationContext
    var sent = false
    while (!isStopped) {
      val event = EventOutbox.peek(context) ?: break
      val outcome = try {
        send(context, event)
      } catch (e: IOException) {
        Log.w(SensorEventStore.TAG, "Wysyłka nieudana, ponowię później", e)
        EventUploader.markError(context, "Brak połączenia z serwerem")
        return Result.retry()
      }
      when (outcome) {
        Outcome.SENT -> {
          EventOutbox.remove(context, event.getString("eventId"))
          LocalAlarm.resolve(context, event.getString("eventId"))
          sent = true
        }
        Outcome.REJECTED -> EventOutbox.remove(context, event.getString("eventId"))
        // Zdarzenia zostają w buforze; zalogowanie planuje wysyłkę od nowa.
        Outcome.NO_SESSION -> return Result.success()
        Outcome.RETRY_LATER -> return Result.retry()
      }
    }
    // P1-12: nowe zdarzenie mogło otworzyć, rozszerzyć albo zamknąć przypomnienie (oddzwonienie).
    if (sent) ReminderSync.schedule(context)
    return if (isStopped) Result.retry() else Result.success()
  }

  private fun send(context: Context, event: JSONObject): Outcome {
    val baseUrl = SessionStore.baseUrl(context)
    var token = SessionStore.accessToken(context)
    if (baseUrl == null || token == null) {
      EventUploader.markError(context, "Wylogowano – zdarzenia czekają na zalogowanie")
      return Outcome.NO_SESSION
    }
    val url = "$baseUrl/api/v1/ingestion/events"
    var response = ApiClient.postJson(url, event, token)
    if (response.code == 401) {
      // Token mógł wygasnąć mimo zapasu (uśpiony telefon) – jedno odświeżenie i ponowienie.
      token = SessionStore.accessToken(context, rejectedToken = token) ?: return Outcome.NO_SESSION
      response = ApiClient.postJson(url, event, token)
    }

    val type = event.optString("type")
    return when (response.code) {
      200 -> {
        val body = runCatching { JSONObject(response.body) }.getOrNull()
        val status = body?.optString("status").orEmpty()
        val priority = body?.optString("priority")?.takeIf { it.isNotEmpty() && it != "null" }
        Log.i(SensorEventStore.TAG, "Wysłano $type: $status ${priority ?: ""}")
        EventUploader.markSent(context, type, status, priority)
        // CRITICAL i HIGH pokazuje przypomnienie (jedno na osobę); MEDIUM i LOW – zwykłe powiadomienie.
        if (status == "PROCESSED" && (priority == "MEDIUM" || priority == "LOW")) {
          val sender = event.optString("sender").takeIf { it.isNotEmpty() && it != "null" }
          CallbackNotifications.showEvent(context, event.getString("eventId"), type, sender, priority)
        }
        Outcome.SENT
      }
      401, 403 -> Outcome.NO_SESSION
      // Błąd danych – ponowienie nic nie zmieni, a zablokowałoby kolejne zdarzenia.
      400, 404, 409, 413, 415, 422 -> {
        Log.w(SensorEventStore.TAG, "Serwer odrzucił $type (HTTP ${response.code}): ${response.body.take(300)}")
        EventUploader.markError(context, "Serwer odrzucił zdarzenie (HTTP ${response.code})")
        Outcome.REJECTED
      }
      else -> {
        EventUploader.markError(context, "Serwer chwilowo niedostępny (HTTP ${response.code})")
        Outcome.RETRY_LATER
      }
    }
  }
}
