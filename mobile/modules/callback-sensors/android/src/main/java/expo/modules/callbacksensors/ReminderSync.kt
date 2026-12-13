package expo.modules.callbacksensors

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.time.OffsetDateTime
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * P1-12: przypomnienia na telefonie bez pusha FCM.
 *
 * Źródłem prawdy jest serwer (READAI §8: monitor przypomnień, `nextReminderAt`). Telefon pobiera listę
 * otwartych przypomnień (`GET /api/v1/reminders`), pokazuje dla każdego jedno powiadomienie i planuje
 * kolejne pobranie tuż po najbliższym `nextReminderAt`. Gdy serwer w tym czasie wyśle przypomnienie
 * (`remindersSent` rośnie) albo dojdzie nowe zdarzenie (`lastEventAt`), powiadomienie odzywa się
 * ponownie; zamknięte przypomnienia znikają. Push FCM (gdy zostanie skonfigurowany) tylko przyspieszy
 * ten sam mechanizm – po pushu wystarczy wywołać [schedule].
 */
object ReminderSync {
  private const val WORK_NAME = "callback-reminder-sync"
  private const val PREFS = "callback_reminders"
  private const val KEY_SHOWN = "shown"

  /** Zapas po `nextReminderAt`, żeby serwer zdążył przetworzyć przypomnienie. */
  private const val AFTER_SERVER_MS = 10_000L

  /** Gdy serwer spóźnia się z przypomnieniem, nie pytamy go częściej niż co tyle. */
  private const val MIN_DELAY_MS = 30_000L

  data class Reminder(
    val id: String,
    val level: String,
    val contactName: String?,
    val sender: String?,
    val messageCount: Int,
    val missedCallCount: Int,
    val firstEventAt: Long,
    val lastEventAt: Long,
    val remindersSent: Int,
    val nextReminderAt: Long?
  )

  fun schedule(context: Context, delayMs: Long = 0) {
    val request = OneTimeWorkRequest.Builder(ReminderSyncWorker::class.java)
      .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
      .setInitialDelay(delayMs.coerceAtLeast(0), TimeUnit.MILLISECONDS)
      .build()
    WorkManager.getInstance(context.applicationContext)
      .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
  }

  fun cancel(context: Context) {
    WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME)
    val shown = loadShown(context)
    shown.keys.forEach { CallbackNotifications.cancelReminder(context, it) }
    prefs(context).edit().remove(KEY_SHOWN).apply()
  }

  /** @throws IOException brak sieci lub błąd serwera – WorkManager ponowi. */
  fun sync(context: Context) {
    val response = ApiClient.authorized(context, "GET", "/api/v1/reminders")
    if (response == null) {
      cancel(context)
      return
    }
    if (response.code != 200) throw IOException("Przypomnienia: HTTP ${response.code}")

    val open = parse(response.body).filter { it.second == "OPEN" }.map { it.first }
    val shown = loadShown(context)
    val next = mutableMapOf<String, String>()
    for (reminder in open) {
      val key = "${reminder.remindersSent}|${reminder.lastEventAt}"
      CallbackNotifications.showReminder(context, reminder, alert = shown[reminder.id] != key)
      next[reminder.id] = key
    }
    (shown.keys - next.keys).forEach { CallbackNotifications.cancelReminder(context, it) }
    saveShown(context, next)

    val soonest = open.mapNotNull { it.nextReminderAt }.minOrNull()
    if (soonest != null) {
      schedule(context, maxOf(soonest - System.currentTimeMillis() + AFTER_SERVER_MS, MIN_DELAY_MS))
    }
    Log.i(SensorEventStore.TAG, "Przypomnienia: otwarte ${open.size}, następne sprawdzenie: $soonest")
  }

  private fun parse(body: String): List<Pair<Reminder, String>> {
    val array = JSONArray(body)
    return (0 until array.length()).map { i ->
      val o = array.getJSONObject(i)
      Reminder(
        id = o.getString("id"),
        level = o.optString("level", "HIGH"),
        contactName = o.optStringOrNull("contactName"),
        sender = o.optStringOrNull("sender"),
        messageCount = o.optInt("messageCount"),
        missedCallCount = o.optInt("missedCallCount"),
        firstEventAt = parseTime(o.optStringOrNull("firstEventAt")) ?: System.currentTimeMillis(),
        lastEventAt = parseTime(o.optStringOrNull("lastEventAt")) ?: 0,
        remindersSent = o.optInt("remindersSent"),
        nextReminderAt = parseTime(o.optStringOrNull("nextReminderAt"))
      ) to o.optString("status")
    }
  }

  private fun JSONObject.optStringOrNull(key: String): String? =
    if (isNull(key)) null else optString(key).takeIf { it.isNotEmpty() }

  /** Czas z serwera w ISO-8601 (`2026-12-12T10:37:03.757Z` albo z przesunięciem strefy). */
  internal fun parseTime(value: String?): Long? {
    if (value == null) return null
    return try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        OffsetDateTime.parse(value).toInstant().toEpochMilli()
      } else {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.ROOT)
          .apply { timeZone = TimeZone.getTimeZone("UTC") }
          .parse(value.take(19))?.time
      }
    } catch (e: Exception) {
      null
    }
  }

  private fun prefs(context: Context) =
    context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

  private fun loadShown(context: Context): Map<String, String> {
    val json = runCatching { JSONObject(prefs(context).getString(KEY_SHOWN, "{}")) }.getOrDefault(JSONObject())
    return json.keys().asSequence().associateWith { json.getString(it) }
  }

  private fun saveShown(context: Context, shown: Map<String, String>) {
    prefs(context).edit().putString(KEY_SHOWN, JSONObject(shown as Map<*, *>).toString()).apply()
  }
}

class ReminderSyncWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
  override fun doWork(): Result = try {
    ReminderSync.sync(applicationContext)
    Result.success()
  } catch (e: IOException) {
    Log.w(SensorEventStore.TAG, "Pobranie przypomnień nieudane, ponowię", e)
    Result.retry()
  } catch (e: Exception) {
    Log.w(SensorEventStore.TAG, "Błąd przypomnień", e)
    Result.failure()
  }
}

/** Odpowiedź z przycisku na powiadomieniu („Zareagowałem” / „Nie”) – wysyłka w tle przez WorkManager. */
class ReminderAnswerWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
  override fun doWork(): Result {
    val id = inputData.getString(ReminderActionReceiver.EXTRA_REMINDER_ID) ?: return Result.failure()
    val answer = inputData.getString(ReminderActionReceiver.EXTRA_ANSWER) ?: return Result.failure()
    return try {
      val response = ApiClient.authorized(
        applicationContext, "POST", "/api/v1/reminders/$id/answer", JSONObject().put("answer", answer)
      ) ?: return Result.success()
      when {
        response.code == 200 || response.code == 404 -> {
          ReminderSync.sync(applicationContext)
          Result.success()
        }
        response.code >= 500 || response.code == 429 -> Result.retry()
        else -> Result.failure()
      }
    } catch (e: IOException) {
      Result.retry()
    }
  }
}
