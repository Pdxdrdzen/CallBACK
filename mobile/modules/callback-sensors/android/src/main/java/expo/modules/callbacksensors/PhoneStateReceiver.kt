package expo.modules.callbacksensors

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager

/**
 * Źródło B: zmiany stanu połączenia (RINGING / OFFHOOK / IDLE).
 * Wymaga READ_PHONE_STATE. Numer dzwoniącego (EXTRA_INCOMING_NUMBER, oznaczone jako deprecated)
 * system dołącza tylko przy READ_CALL_LOG; zwykle broadcast przychodzi dwa razy – bez numeru i z numerem.
 * Sekwencja RINGING -> IDLE bez OFFHOOK oznacza połączenie nieodebrane.
 */
class PhoneStateReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
    val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return

    @Suppress("DEPRECATION")
    val number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)

    SensorEventStore.record(
      context,
      kind = if (state == TelephonyManager.EXTRA_STATE_RINGING) "CALL" else "CALL_STATE",
      source = "PHONE_STATE_BROADCAST",
      sender = number,
      content = null,
      extras = mapOf("state" to state, "hasNumber" to (number != null))
    )
  }
}
