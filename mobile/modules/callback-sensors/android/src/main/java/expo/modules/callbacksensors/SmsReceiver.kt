package expo.modules.callbacksensors

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony

/**
 * Źródło A: SMS odebrany bezpośrednio z broadcastu systemowego.
 * Wymaga uprawnienia RECEIVE_SMS; nie wymaga bycia domyślną aplikacją SMS.
 * Wiadomości wieloczęściowe są sklejane po numerze nadawcy.
 */
class SmsReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
    val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return

    messages
      .groupBy { it.originatingAddress ?: it.displayOriginatingAddress }
      .forEach { (sender, parts) ->
        val content = parts.joinToString("") { it.messageBody.orEmpty() }
        val eventId = SensorEventStore.record(
          context,
          kind = "SMS",
          source = "SMS_RECEIVED_BROADCAST",
          sender = sender,
          content = content,
          extras = mapOf(
            "parts" to parts.size,
            "serviceCenter" to parts.first().serviceCenterAddress
          )
        )
        // P1-10: pełna treść (dziennik czujników przechowuje skróconą) do wysyłki na serwer.
        EventUploader.submit(context, eventId, "SMS", sender, content, System.currentTimeMillis())
      }
  }
}
