package expo.modules.callbacksensors

import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService

/**
 * Źródło C: połączenia przychodzące przez CallScreeningService.
 * Działa po przyznaniu roli ROLE_CALL_SCREENING (Android 10+); nie wymaga uprawnień do rejestru połączeń
 * ani bycia domyślnym dialerem. Usługa zawsze przepuszcza połączenie – niczego nie blokuje.
 */
class CallbackScreeningService : CallScreeningService() {
  override fun onScreenCall(callDetails: Call.Details) {
    val incoming = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
      callDetails.callDirection == Call.Details.DIRECTION_INCOMING

    if (incoming) {
      val extras = mutableMapOf<String, Any?>(
        "scheme" to callDetails.handle?.scheme
      )
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        extras["verificationStatus"] = callDetails.callerNumberVerificationStatus
      }
      SensorEventStore.record(
        this,
        kind = "CALL",
        source = "CALL_SCREENING_SERVICE",
        sender = callDetails.handle?.schemeSpecificPart,
        content = null,
        extras = extras
      )
    }

    respondToCall(callDetails, CallResponse.Builder().build())
  }
}
