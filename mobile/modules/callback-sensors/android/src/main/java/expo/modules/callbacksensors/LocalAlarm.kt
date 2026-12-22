package expo.modules.callbacksensors

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import org.json.JSONArray
import org.json.JSONObject

/**
 * P1-13 (READAI §8.6): lokalny alarm bez internetu – wersja uproszczona.
 *
 * Gdy przyjdzie SMS albo nieodebrane połączenie od kontaktu z rolą CRITICAL (kopia kontaktów –
 * [ContactBook]), a serwer nie potwierdzi zdarzenia w ciągu [CONFIRM_TIMEOUT_MS], telefon sam pokazuje
 * alarm na kanale krytycznym i ponawia go co [REPEAT_MS], dopóki zdarzenie nie trafi na serwer.
 * Po wysłaniu (to samo `eventId`) lokalny alarm znika, a przypomnienia przejmuje serwer ([ReminderSync]).
 *
 * Świadome uproszczenie: tylko rola CRITICAL, bez słów kluczowych.
 * Terminy przez AlarmManager (działa w trybie uśpienia i bez sieci), a nie WorkManager.
 */
object LocalAlarm {
  const val CONFIRM_TIMEOUT_MS = 10_000L
  /** Rytm przypomnień CRITICAL – jak domyślne `callback.reminders.critical-interval` na serwerze. */
  const val REPEAT_MS = 5 * 60_000L

  private const val PREFS = "callback_local_alarms"
  private const val KEY = "alarms"
  private const val REQUEST_REPEAT = 8100

  /** Wywoływane po dodaniu zdarzenia do bufora wysyłki. */
  fun onEvent(context: Context, eventId: String, type: String, sender: String?) {
    if (type != "SMS" && type != "MISSED_CALL") return
    val contact = ContactBook.find(context, sender) ?: return
    if (contact.role != "CRITICAL") return
    val intent = Intent(context, LocalAlarmReceiver::class.java)
      .setAction(LocalAlarmReceiver.ACTION_CHECK)
      .putExtra("eventId", eventId)
      .putExtra("type", type)
      .putExtra("sender", sender)
    schedule(context, CONFIRM_TIMEOUT_MS, PendingIntent.getBroadcast(
      context, eventId.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    ))
  }

  /** Po [CONFIRM_TIMEOUT_MS]: zdarzenie nadal w buforze = serwer go nie potwierdził → alarm lokalny. */
  fun check(context: Context, eventId: String, type: String, sender: String) {
    if (!EventOutbox.contains(context, eventId)) return
    val alarms = load(context)
    val key = PhoneNumbers.normalize(sender)
    val entry = alarms.optJSONObject(key) ?: JSONObject()
      .put("sender", sender)
      .put("firstAt", System.currentTimeMillis())
      .put("events", JSONArray())
    entry.getJSONArray("events").put(JSONObject().put("eventId", eventId).put("type", type))
    alarms.put(key, entry)
    save(context, alarms)
    Log.i(SensorEventStore.TAG, "Alarm lokalny: serwer nie potwierdził $type w ${CONFIRM_TIMEOUT_MS / 1000} s")
    show(context, key, entry)
    scheduleRepeat(context)
  }

  /** Co [REPEAT_MS]: zdarzenia już wysłane zdejmują alarm, pozostałe dzwonią ponownie. */
  fun repeat(context: Context) {
    prune(context)
    val alarms = load(context)
    if (alarms.length() == 0) return
    alarms.keys().forEach { show(context, it, alarms.getJSONObject(it)) }
    scheduleRepeat(context)
  }

  /** Serwer przyjął zdarzenie – lokalny alarm nie jest już potrzebny. */
  fun resolve(context: Context, eventId: String) {
    if (prune(context, sentEventId = eventId)) ReminderSync.schedule(context)
  }

  /** „Zareagowałem” na lokalnym alarmie – koniec lokalnych przypomnień o tej osobie. */
  fun dismiss(context: Context, key: String) {
    val alarms = load(context)
    alarms.remove(key)
    save(context, alarms)
    NotificationManagerCompat.from(context).cancel(notificationId(key))
  }

  fun clear(context: Context) {
    load(context).keys().forEach { NotificationManagerCompat.from(context).cancel(notificationId(it)) }
    prefs(context).edit().remove(KEY).commit()
  }

  /** Usuwa zdarzenia, których nie ma już w buforze; zwraca true, gdy zniknął jakiś alarm. */
  private fun prune(context: Context, sentEventId: String? = null): Boolean {
    val alarms = load(context)
    var removedAny = false
    alarms.keys().asSequence().toList().forEach { key ->
      val entry = alarms.getJSONObject(key)
      val events = entry.getJSONArray("events")
      val left = JSONArray()
      for (i in 0 until events.length()) {
        val e = events.getJSONObject(i)
        val id = e.getString("eventId")
        if (id != sentEventId && EventOutbox.contains(context, id)) left.put(e)
      }
      if (left.length() == 0) {
        alarms.remove(key)
        NotificationManagerCompat.from(context).cancel(notificationId(key))
        removedAny = true
      } else {
        entry.put("events", left)
      }
    }
    save(context, alarms)
    return removedAny
  }

  private fun show(context: Context, key: String, entry: JSONObject) {
    val sender = entry.getString("sender")
    val who = ContactBook.find(context, sender)?.name ?: sender
    val events = entry.getJSONArray("events")
    var sms = 0
    var calls = 0
    for (i in 0 until events.length()) if (events.getJSONObject(i).getString("type") == "SMS") sms++ else calls++
    val what = listOfNotNull(
      calls.takeIf { it > 0 }?.let { if (it == 1) "nieodebrane połączenie" else "nieodebrane połączenia: $it" },
      sms.takeIf { it > 0 }?.let { if (it == 1) "wiadomość" else "wiadomości: $it" }
    ).joinToString(", ")
    val minutes = ((System.currentTimeMillis() - entry.getLong("firstAt")) / 60_000).coerceAtLeast(0)
    val text = "$what · ${if (minutes < 1) "przed chwilą" else "$minutes min temu"}"

    val dial = PendingIntent.getActivity(
      context, (key + "DIAL").hashCode(),
      Intent(Intent.ACTION_DIAL, Uri.parse("tel:$sender")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    val ack = PendingIntent.getBroadcast(
      context, (key + "ACK").hashCode(),
      Intent(context, LocalAlarmReceiver::class.java).setAction(LocalAlarmReceiver.ACTION_DISMISS).putExtra("key", key),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    val builder = NotificationCompat.Builder(context, CallbackNotifications.channelFor(context, "CRITICAL"))
      .setSmallIcon(R.drawable.callback_notification_icon)
      .setContentTitle("Pilne: $who")
      .setContentText(text)
      .setStyle(NotificationCompat.BigTextStyle().bigText("$text\nBez internetu – CallBACK przypomni ponownie za ${REPEAT_MS / 60_000} min."))
      .setCategory(NotificationCompat.CATEGORY_REMINDER)
      .setPriority(NotificationCompat.PRIORITY_MAX)
      .setColor(CallbackNotifications.CRITICAL_COLOR)
      .setOngoing(true)
      .addAction(0, "Oddzwoń", dial)
      .addAction(0, "Zareagowałem", ack)
    context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
      builder.setContentIntent(PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
    }
    try {
      NotificationManagerCompat.from(context).notify(notificationId(key), builder.build())
    } catch (e: SecurityException) {
      Log.w(SensorEventStore.TAG, "Brak zgody na powiadomienia", e)
    }
  }

  private fun scheduleRepeat(context: Context) {
    val intent = Intent(context, LocalAlarmReceiver::class.java).setAction(LocalAlarmReceiver.ACTION_REPEAT)
    schedule(context, REPEAT_MS, PendingIntent.getBroadcast(
      context, REQUEST_REPEAT, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    ))
  }

  /** Dokładny termin także w trybie uśpienia; bez zgody na dokładne alarmy (Android 12+) – przybliżony. */
  private fun schedule(context: Context, delayMs: Long, pending: PendingIntent) {
    val manager = context.getSystemService(AlarmManager::class.java)
    val at = SystemClock.elapsedRealtime() + delayMs
    val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()
    if (exact) {
      manager.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pending)
    } else {
      manager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pending)
    }
  }

  private fun notificationId(key: String) = ("local-alarm-$key").hashCode()

  private fun prefs(context: Context) =
    context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

  private fun load(context: Context): JSONObject =
    runCatching { JSONObject(prefs(context).getString(KEY, "{}")) }.getOrDefault(JSONObject())

  private fun save(context: Context, alarms: JSONObject) {
    prefs(context).edit().putString(KEY, alarms.toString()).commit()
  }
}

class LocalAlarmReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    when (intent.action) {
      ACTION_CHECK -> {
        val eventId = intent.getStringExtra("eventId") ?: return
        val type = intent.getStringExtra("type") ?: return
        val sender = intent.getStringExtra("sender") ?: return
        LocalAlarm.check(context, eventId, type, sender)
      }
      ACTION_REPEAT -> LocalAlarm.repeat(context)
      ACTION_DISMISS -> LocalAlarm.dismiss(context, intent.getStringExtra("key") ?: return)
    }
  }

  companion object {
    const val ACTION_CHECK = "expo.modules.callbacksensors.LOCAL_ALARM_CHECK"
    const val ACTION_REPEAT = "expo.modules.callbacksensors.LOCAL_ALARM_REPEAT"
    const val ACTION_DISMISS = "expo.modules.callbacksensors.LOCAL_ALARM_DISMISS"
  }
}
