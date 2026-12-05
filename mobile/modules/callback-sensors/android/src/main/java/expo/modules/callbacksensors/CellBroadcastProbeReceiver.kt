package expo.modules.callbacksensors

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Próba negatywna: bezpośredni odbiór alertów Cell Broadcast (RCB / EU-Alert).
 * Broadcast SMS_EMERGENCY_CB_RECEIVED jest chroniony uprawnieniem systemowym, więc oczekiwany wynik
 * to brak jakichkolwiek wpisów z tego źródła. Jeśli wpis się pojawi – urządzenie zachowuje się nietypowo.
 */
class CellBroadcastProbeReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    SensorEventStore.record(
      context,
      kind = "EMERGENCY_ALERT",
      source = "CELL_BROADCAST_BROADCAST",
      sender = null,
      content = null,
      extras = mapOf(
        "action" to intent.action,
        "extraKeys" to (intent.extras?.keySet()?.toList() ?: emptyList<String>())
      )
    )
  }
}
