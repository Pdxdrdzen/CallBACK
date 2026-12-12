package expo.modules.callbacksensors

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.telephony.TelephonyManager

/**
 * Źródło B: zmiany stanu połączenia (RINGING / OFFHOOK / IDLE).
 *
 * Na MIUI broadcast nie podaje numeru (test 2026-11-30), więc po przejściu do IDLE odczytujemy
 * ostatni wpis z rejestru połączeń ({@link CallLogReader}) – P0-2. Odczyt jest opóźniony, bo system
 * dopisuje wpis chwilę po IDLE; goAsync() trzyma odbiornik przy życiu do końca odczytu (limit ~10 s).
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

    if (state == TelephonyManager.EXTRA_STATE_IDLE) {
      readCallLogLater(context.applicationContext, goAsync())
    }
  }

  private fun readCallLogLater(context: Context, pending: PendingResult) {
    val handler = Handler(Looper.getMainLooper())
    var attempt = 0
    val read = object : Runnable {
      override fun run() {
        attempt++
        val found = try {
          CallLogReader.reportLatest(context)
        } catch (e: Exception) {
          android.util.Log.w(SensorEventStore.TAG, "Błąd odczytu rejestru połączeń", e)
          true
        }
        if (!found && attempt < RETRY_DELAYS_MS.size) {
          handler.postDelayed(this, RETRY_DELAYS_MS[attempt])
        } else {
          pending.finish()
        }
      }
    }
    handler.postDelayed(read, RETRY_DELAYS_MS[0])
  }

  companion object {
    /** Odstępy kolejnych prób odczytu; łącznie < 10 s (limit goAsync). */
    private val RETRY_DELAYS_MS = longArrayOf(1500, 2000, 3000)
  }
}
