package expo.modules.callbacksensors

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

/**
 * P1-12: powiadomienia na telefonie. Kanał Androida na każdy poziom (te same identyfikatory, które
 * serwer podaje w danych pusha – `channelId`, P1-5), bo dźwięk, wibrację i omijanie „Nie przeszkadzać”
 * ustawia się na kanale, a nie na pojedynczym powiadomieniu.
 */
object CallbackNotifications {
  private val LONG_VIBRATION = longArrayOf(0, 800, 400, 800, 400, 800)
  private val SHORT_VIBRATION = longArrayOf(0, 300, 200, 300)

  /** Kanał dla poziomu – identyfikator zmienia się razem z regułą (P1-11, [NotificationRules]). */
  fun channelFor(context: Context, level: String?): String {
    val lvl = level?.takeIf { it in NotificationRules.LEVELS } ?: "LOW"
    ensureChannels(context)
    return NotificationRules.channelId(context, lvl)
  }

  /**
   * Tworzy kanały według reguł użytkownika (P1-11). Dźwięku, wibracji i „Nie przeszkadzać” nie da się
   * zmienić w istniejącym kanale, więc zmiana reguły = nowy kanał z nowym identyfikatorem, a stary
   * jest usuwany. Bez reguł z serwera obowiązują wartości domyślne (te same co na serwerze, P1-6).
   */
  fun ensureChannels(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(NotificationManager::class.java)
    val wanted = NotificationRules.LEVELS.associateWith { NotificationRules.rule(context, it) }
    val wantedIds = wanted.map { (level, rule) -> NotificationRules.channelId(level, rule) }.toSet()

    manager.notificationChannels
      .filter { it.id.startsWith("callback_") && it.id !in wantedIds }
      .forEach { manager.deleteNotificationChannel(it.id) }

    val channels = wanted.map { (level, rule) -> buildChannel(level, rule) }
    manager.createNotificationChannels(channels)
  }

  private fun buildChannel(level: String, rule: NotificationRules.Rule): NotificationChannel {
    val importance = when {
      rule.sound == "ALARM" || rule.sound == "LOUD" -> NotificationManager.IMPORTANCE_HIGH
      rule.sound == "SILENT" && rule.vibration == "NONE" -> NotificationManager.IMPORTANCE_LOW
      else -> NotificationManager.IMPORTANCE_DEFAULT
    }
    return NotificationChannel(NotificationRules.channelId(level, rule), LABELS.getValue(level), importance).apply {
      description = DESCRIPTIONS.getValue(level)
      when (rule.sound) {
        "ALARM" -> setSound(
          RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: defaultSound(),
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        )
        "SILENT" -> setSound(null, null)
        else -> setSound(
          defaultSound(),
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        )
      }
      when (rule.vibration) {
        "LONG" -> { enableVibration(true); vibrationPattern = LONG_VIBRATION }
        "SHORT" -> { enableVibration(true); vibrationPattern = SHORT_VIBRATION }
        "DEFAULT" -> enableVibration(true)
        else -> enableVibration(false)
      }
      // Działa, gdy system pozwala (ekran kontroli – P1-15 – pokazuje stan kanału krytycznego).
      setBypassDnd(rule.overrideDnd)
      lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
    }
  }

  const val CRITICAL_COLOR = 0xFFC62828.toInt()

  private val LABELS = mapOf("CRITICAL" to "Krytyczne", "HIGH" to "Wysokie", "MEDIUM" to "Średnie", "LOW" to "Niskie")
  private val DESCRIPTIONS = mapOf(
    "CRITICAL" to "Najpilniejsze sprawy.",
    "HIGH" to "Pilne wiadomości i połączenia.",
    "MEDIUM" to "Zwykłe wiadomości od Twoich kontaktów.",
    "LOW" to "Sprawy, które mogą poczekać."
  )

  /** Powiadomienie o nowym zdarzeniu MEDIUM/LOW (CRITICAL i HIGH idą jako przypomnienie – [showReminder]). */
  fun showEvent(context: Context, eventId: String, type: String, sender: String?, level: String) {
    ensureChannels(context)
    val who = ContactBook.find(context, sender)?.name ?: sender ?: "Numer zastrzeżony"
    val what = if (type == "SMS") "Nowa wiadomość" else "Nieodebrane połączenie"
    val builder = NotificationCompat.Builder(context, channelFor(context, level))
      .setSmallIcon(R.drawable.callback_notification_icon)
      .setContentTitle(who)
      .setContentText("$what · ${levelLabel(level)}")
      .setCategory(if (type == "SMS") NotificationCompat.CATEGORY_MESSAGE else NotificationCompat.CATEGORY_MISSED_CALL)
      .setContentIntent(openApp(context))
      .setAutoCancel(true)
    notify(context, eventId.hashCode(), builder)
  }

  /**
   * Przypomnienie o osobie (READAI §8): jedno powiadomienie na przypomnienie, aktualizowane przy
   * kolejnych zdarzeniach. [alert] = false aktualizuje treść bez ponownego dźwięku.
   */
  fun showReminder(context: Context, reminder: ReminderSync.Reminder, alert: Boolean) {
    ensureChannels(context)
    val who = reminder.contactName ?: ContactBook.find(context, reminder.sender)?.name
      ?: reminder.sender ?: "Numer zastrzeżony"
    val parts = listOfNotNull(
      reminder.missedCallCount.takeIf { it > 0 }?.let { plural(it, "nieodebrane połączenie", "nieodebrane połączenia", "nieodebranych połączeń") },
      reminder.messageCount.takeIf { it > 0 }?.let { plural(it, "wiadomość", "wiadomości", "wiadomości") }
    )
    val minutes = ((System.currentTimeMillis() - reminder.firstEventAt) / 60_000).coerceAtLeast(0)
    val since = when {
      minutes < 1 -> "przed chwilą"
      minutes < 60 -> "$minutes min temu"
      else -> "${minutes / 60} h ${minutes % 60} min temu"
    }
    val text = "${parts.joinToString(", ")} · $since"

    val builder = NotificationCompat.Builder(context, channelFor(context, reminder.level))
      .setSmallIcon(R.drawable.callback_notification_icon)
      .setContentTitle(if (reminder.level == "CRITICAL") "Pilne: $who" else who)
      .setContentText(text)
      .setStyle(NotificationCompat.BigTextStyle().bigText("$text\nCzy zareagowałeś?"))
      .setCategory(NotificationCompat.CATEGORY_REMINDER)
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setContentIntent(openApp(context))
      .setOnlyAlertOnce(!alert)
      .apply { if (reminder.level == "CRITICAL") setColor(CRITICAL_COLOR) }
      .setOngoing(reminder.level == "CRITICAL")
      .addAction(0, "Zareagowałem", answer(context, reminder.id, "YES"))
      .apply {
        if (reminder.sender != null) addAction(0, "Oddzwoń", dial(context, reminder.id, reminder.sender))
      }
      .addAction(0, "Nie", answer(context, reminder.id, "NO"))
    notify(context, reminder.id.hashCode(), builder)
  }

  /** P1-11: próba – jak zabrzmi powiadomienie danego poziomu. */
  fun showPreview(context: Context, level: String) {
    val builder = NotificationCompat.Builder(context, channelFor(context, level))
      .setSmallIcon(R.drawable.callback_notification_icon)
      .setContentTitle("Priorytet: ${levelLabel(level)}")
      .setContentText("Próbne powiadomienie CallBACK")
      .setTimeoutAfter(15_000)
      .setAutoCancel(true)
    notify(context, PREVIEW_ID, builder)
  }

  private const val PREVIEW_ID = 7001

  fun cancelReminder(context: Context, reminderId: String) {
    NotificationManagerCompat.from(context).cancel(reminderId.hashCode())
  }

  private fun notify(context: Context, id: Int, builder: NotificationCompat.Builder) {
    val manager = NotificationManagerCompat.from(context)
    if (!manager.areNotificationsEnabled()) return
    try {
      manager.notify(id, builder.build())
    } catch (e: SecurityException) {
      // Android 13+: brak zgody POST_NOTIFICATIONS – ekran kontroli (P1-15) to pokazuje.
      android.util.Log.w(SensorEventStore.TAG, "Brak zgody na powiadomienia", e)
    }
  }

  private fun openApp(context: Context): PendingIntent? {
    val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
    return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
  }

  private fun answer(context: Context, reminderId: String, answer: String): PendingIntent {
    val intent = Intent(context, ReminderActionReceiver::class.java)
      .setAction(ReminderActionReceiver.ACTION_ANSWER)
      .putExtra(ReminderActionReceiver.EXTRA_REMINDER_ID, reminderId)
      .putExtra(ReminderActionReceiver.EXTRA_ANSWER, answer)
    return PendingIntent.getBroadcast(
      context, (reminderId + answer).hashCode(), intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
  }

  /** „Oddzwoń” otwiera wybieranie numeru; samo połączenie wychodzące zamknie przypomnienie na serwerze. */
  private fun dial(context: Context, reminderId: String, number: String): PendingIntent {
    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return PendingIntent.getActivity(
      context, (reminderId + "DIAL").hashCode(), intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
  }

  private fun defaultSound() = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

  private fun levelLabel(level: String) = when (level) {
    "CRITICAL" -> "krytyczne"
    "HIGH" -> "wysokie"
    "MEDIUM" -> "średnie"
    else -> "niskie"
  }

  private fun plural(n: Int, one: String, few: String, many: String): String {
    val word = when {
      n == 1 -> one
      n % 10 in 2..4 && n % 100 !in 12..14 -> few
      else -> many
    }
    return "$n $word"
  }
}
