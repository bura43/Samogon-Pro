package ru.samogonpro.app.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import ru.samogonpro.app.MainActivity
import ru.samogonpro.app.R
import ru.samogonpro.app.domain.JournalRepository
import ru.samogonpro.app.domain.Project
import ru.samogonpro.app.domain.Status

class Reminders @Inject constructor(@ApplicationContext private val context: Context) {
    private val work get() = WorkManager.getInstance(context)

    fun update(project: Project, enabled: Boolean) {
        val date = project.reminder
        val delay = date?.minus(System.currentTimeMillis()) ?: 0
        if (!enabled || project.status == Status.ARCHIVED || delay <= 0 || date == null) {
            cancel(project.id)
            return
        }
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInputData(workDataOf("project" to project.id, "date" to date))
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .build()
        work.enqueueUniqueWork(name(project.id), ExistingWorkPolicy.REPLACE, request)
    }

    fun cancel(projectId: String) {
        work.cancelUniqueWork(name(projectId))
        context.getSystemService(NotificationManager::class.java).cancel(projectId, 1)
    }

    private fun name(projectId: String) = "project-reminder-$projectId"
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface ReminderDependencies {
    fun journal(): JournalRepository
    fun settings(): SettingsStore
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getString("project") ?: return Result.failure()
        val deps = EntryPointAccessors.fromApplication(applicationContext, ReminderDependencies::class.java)
        val project = deps.journal().get(id) as? Project ?: return Result.success()
        if (project.status == Status.ARCHIVED || project.reminder != inputData.getLong("date", 0) ||
            !deps.settings().settings.first().notifications) return Result.success()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return Result.success()
        }
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("journal", "События дневника", NotificationManager.IMPORTANCE_DEFAULT))
        val intent = Intent(applicationContext, MainActivity::class.java)
        val openApp = PendingIntent.getActivity(applicationContext, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(applicationContext, "journal")
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(project.title)
            .setContentText(project.reminderText.ifBlank { "Запланированное событие дневника" })
            .setAutoCancel(true)
            .setContentIntent(openApp)
            .build()
        manager.notify(id, 1, notification)
        return Result.success()
    }
}
