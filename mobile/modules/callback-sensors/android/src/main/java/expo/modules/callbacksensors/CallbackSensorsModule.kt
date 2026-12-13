package expo.modules.callbacksensors

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Telephony
import androidx.core.content.ContextCompat
import expo.modules.kotlin.exception.Exceptions
import expo.modules.kotlin.modules.Module
import expo.modules.kotlin.modules.ModuleDefinition

class CallbackSensorsModule : Module() {

  private val context: Context
    get() = appContext.reactContext ?: throw Exceptions.ReactContextLost()

  override fun definition() = ModuleDefinition {
    Name("CallbackSensors")

    Events(EVENT_NAME)

    OnCreate {
      SensorEventStore.setListener { event -> this@CallbackSensorsModule.sendEvent(EVENT_NAME, event) }
    }

    OnDestroy {
      SensorEventStore.setListener(null)
    }

    Function("getStatus") {
      val ctx = context
      mapOf(
        "sdkInt" to Build.VERSION.SDK_INT,
        "manufacturer" to Build.MANUFACTURER,
        "model" to Build.MODEL,
        "defaultSmsPackage" to Telephony.Sms.getDefaultSmsPackage(ctx),
        "receiveSms" to isGranted(ctx, Manifest.permission.RECEIVE_SMS),
        "readPhoneState" to isGranted(ctx, Manifest.permission.READ_PHONE_STATE),
        "readCallLog" to isGranted(ctx, Manifest.permission.READ_CALL_LOG),
        "callScreeningRoleAvailable" to callScreeningRole(ctx)?.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING),
        "callScreeningRoleHeld" to callScreeningRole(ctx)?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)
      ) + SetupCheck.status(ctx)
    }

    // --- P1-15: ekran „Czy CallBACK będzie działać?” ---------------------------------------------

    Function("openSettings") { kind: String ->
      val intent = SetupCheck.settingsIntent(context, kind) ?: return@Function false
      context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
      true
    }

    Function("setAutostartConfirmed") { confirmed: Boolean ->
      SetupCheck.setAutostartConfirmed(context, confirmed)
    }

    // --- P1-11: reguły powiadomień -> kanały Androida ---------------------------------------------

    Function("setNotificationRules") { rules: List<Map<String, Any?>> ->
      NotificationRules.replace(context, rules)
    }

    /** Krótki dźwięk/wibracja próbna z kanału danego poziomu. */
    Function("previewNotification") { level: String ->
      CallbackNotifications.showPreview(context, level)
    }

    AsyncFunction("getRecentEvents") {
      SensorEventStore.readAll(context)
    }

    AsyncFunction("clearEvents") {
      SensorEventStore.clear(context)
    }

    // --- P1-10: sesja i wysyłka zdarzeń ------------------------------------------------------------

    AsyncFunction("setSession") { baseUrl: String, accessToken: String, refreshToken: String, expiresIn: Double ->
      SessionStore.save(context, baseUrl, accessToken, refreshToken, expiresIn.toLong())
      EventUploader.clearStatus(context)
      EventUploader.schedule(context, restart = true)
    }

    AsyncFunction("getAccessToken") { rejectedToken: String? ->
      SessionStore.accessToken(context, rejectedToken)
    }

    AsyncFunction("clearSession") {
      val refreshToken = SessionStore.clear(context)
      EventOutbox.clear(context)
      EventUploader.clearStatus(context)
      ContactBook.clear(context)
      ReminderSync.cancel(context)
      NotificationRules.clear(context)
      LocalAlarm.clear(context)
      refreshToken
    }

    // --- P1-12: kontakty na telefonie i przypomnienia -------------------------------------------

    Function("setContacts") { contacts: List<Map<String, Any?>> ->
      ContactBook.replace(context, contacts)
    }

    Function("syncReminders") {
      CallbackNotifications.ensureChannels(context)
      if (SessionStore.hasSession(context)) ReminderSync.schedule(context)
    }

    Function("hasSession") {
      SessionStore.hasSession(context)
    }

    Function("getUploadStatus") {
      EventUploader.status(context)
    }

    Function("flushUploads") {
      if (SessionStore.hasSession(context)) EventUploader.schedule(context, restart = true)
    }

    Function("requestCallScreeningRole") {
      val roleManager = callScreeningRole(context) ?: return@Function false
      if (!roleManager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) return@Function false
      launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
      true
    }
  }

  private fun isGranted(ctx: Context, permission: String) =
    ContextCompat.checkSelfPermission(ctx, permission) == PackageManager.PERMISSION_GRANTED

  private fun callScreeningRole(ctx: Context): RoleManager? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ctx.getSystemService(RoleManager::class.java) else null

  private fun launch(intent: Intent) {
    val activity = appContext.currentActivity
    if (activity != null) {
      activity.startActivityForResult(intent, REQUEST_CODE)
    } else {
      context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
  }

  companion object {
    const val EVENT_NAME = "onSensorEvent"
    private const val REQUEST_CODE = 4711
  }
}
