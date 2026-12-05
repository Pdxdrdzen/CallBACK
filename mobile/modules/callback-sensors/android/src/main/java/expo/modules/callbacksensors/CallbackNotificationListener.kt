package expo.modules.callbacksensors

import android.app.Notification
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Źródło D: odczyt powiadomień wyświetlanych przez inne aplikacje.
 * Użytkownik włącza dostęp ręcznie w ustawieniach systemu ("Dostęp do powiadomień").
 * To jedyna realna droga do treści alertów RCB – czytamy powiadomienie systemowej aplikacji CellBroadcast.
 */
class CallbackNotificationListener : NotificationListenerService() {

  override fun onNotificationPosted(sbn: StatusBarNotification) {
    if (sbn.packageName == packageName) return

    val notification = sbn.notification
    val category = notification.category
    val kind = classify(sbn.packageName, category)

    // Trwałe powiadomienia (muzyka, nawigacja) to szum – zostawiamy tylko te związane z połączeniami.
    if (sbn.isOngoing && kind != "CALL_NOTIFICATION") return

    val extras = notification.extras
    val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
    val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
      ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString()

    val details = mutableMapOf<String, Any?>(
      "package" to sbn.packageName,
      "category" to category,
      "ongoing" to sbn.isOngoing,
      "postTime" to sbn.postTime.toDouble()
    )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      details["channelId"] = notification.channelId
    }

    SensorEventStore.record(
      this,
      kind = kind,
      source = "NOTIFICATION_LISTENER",
      sender = title,
      content = text,
      extras = details
    )
  }

  private fun classify(pkg: String, category: String?): String {
    val lower = pkg.lowercase()
    return when {
      lower.contains("cellbroadcast") -> "EMERGENCY_ALERT"
      category == Notification.CATEGORY_CALL ||
        category == CATEGORY_MISSED_CALL -> "CALL_NOTIFICATION"
      category == Notification.CATEGORY_MESSAGE || pkg in MESSAGING_PACKAGES -> "SMS_NOTIFICATION"
      else -> "OTHER"
    }
  }

  companion object {
    // Notification.CATEGORY_MISSED_CALL istnieje od API 30; stała wpisana ręcznie, żeby działała na starszych.
    private const val CATEGORY_MISSED_CALL = "missed_call"

    private val MESSAGING_PACKAGES = setOf(
      "com.google.android.apps.messaging",
      "com.samsung.android.messaging",
      "com.android.mms",
      "com.android.messaging"
    )
  }
}
