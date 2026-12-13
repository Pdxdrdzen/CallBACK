package expo.modules.callbacksensors

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkManager

/** Przyciski powiadomienia z przypomnieniem (P1-12). Nie wymaga otwierania aplikacji. */
class ReminderActionReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != ACTION_ANSWER) return
    val id = intent.getStringExtra(EXTRA_REMINDER_ID) ?: return
    val answer = intent.getStringExtra(EXTRA_ANSWER) ?: return

    // „Zareagowałem” – powiadomienie znika od razu, odpowiedź idzie na serwer, gdy będzie sieć.
    if (answer == "YES") CallbackNotifications.cancelReminder(context, id)

    val request = OneTimeWorkRequest.Builder(ReminderAnswerWorker::class.java)
      .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
      .setInputData(Data.Builder().putString(EXTRA_REMINDER_ID, id).putString(EXTRA_ANSWER, answer).build())
      .build()
    WorkManager.getInstance(context.applicationContext).enqueue(request)
  }

  companion object {
    const val ACTION_ANSWER = "expo.modules.callbacksensors.REMINDER_ANSWER"
    const val EXTRA_REMINDER_ID = "reminderId"
    const val EXTRA_ANSWER = "answer"
  }
}
