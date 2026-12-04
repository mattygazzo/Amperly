package com.amperly.app

import android.Manifest
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.amperly.app.data.Fmt
import com.amperly.app.data.Repository
import com.amperly.app.data.SessionExpiredException
import com.amperly.app.data.Snapshot
import java.util.concurrent.TimeUnit

class AmperlyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(Notifier.CH_CHARGE, "Charging", NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(Notifier.CH_BATTERY, "Low battery", NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(Notifier.CH_ACCOUNT, "Account", NotificationManager.IMPORTANCE_LOW))
        Sync.schedule(this)
    }
}

object Sync {
    private const val PERIODIC = "status-periodic"
    private const val NOW = "status-now"

    private val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun schedule(context: Context, replace: Boolean = false) {
        val repo = Repository.get(context)
        val wm = WorkManager.getInstance(context)
        if (!repo.session.value.loggedIn) { wm.cancelUniqueWork(PERIODIC); return }
        // 0 = "Off": no automatic background checks at all; only user-requested refreshes
        val setting = repo.settings.value.refreshMinutes
        if (setting <= 0) { wm.cancelUniqueWork(PERIODIC); return }
        val minutes = setting.coerceAtLeast(15).toLong()
        val req = PeriodicWorkRequestBuilder<StatusWorker>(minutes, TimeUnit.MINUTES).setConstraints(constraints).build()
        wm.enqueueUniquePeriodicWork(PERIODIC, if (replace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP, req)
    }

    fun now(context: Context) {
        val req = OneTimeWorkRequestBuilder<StatusWorker>().setConstraints(constraints).build()
        WorkManager.getInstance(context).enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, req)
    }

    fun cancel(context: Context) = WorkManager.getInstance(context).cancelAllWork()
}

class StatusWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val repo = Repository.get(applicationContext)
        if (!repo.session.value.loggedIn) return Result.success()
        BatteryWidget.updateAll(applicationContext, refreshing = true)
        return try {
            val before = repo.store.snapshot
            val snap = repo.refresh()
            Notifier.check(applicationContext, repo, before, snap)
            Result.success()
        } catch (e: SessionExpiredException) {
            Notifier.sessionExpired(applicationContext, e.message)
            Result.success()
        } catch (e: Exception) {
            if (runAttemptCount < 2) Result.retry() else Result.success()
        } finally {
            BatteryWidget.updateAll(applicationContext)
        }
    }
}

object Notifier {
    const val CH_CHARGE = "charge"
    const val CH_BATTERY = "battery"
    const val CH_ACCOUNT = "account"

    private fun allowed(c: Context) = android.os.Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun openApp(c: Context) = PendingIntent.getActivity(
        c, 0, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    @android.annotation.SuppressLint("MissingPermission")
    private fun post(c: Context, id: Int, channel: String, title: String, text: String) {
        if (!allowed(c)) return
        val n = NotificationCompat.Builder(c, channel)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(title).setContentText(text)
            .setContentIntent(openApp(c)).setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(c).notify(id, n)
    }

    fun check(c: Context, repo: Repository, before: Snapshot?, now: Snapshot) {
        val settings = repo.settings.value
        val b = now.battery ?: return
        val level = b.batteryLevel ?: return
        var st = repo.store.notifyState
        val name = repo.session.value.vehicle?.displayName ?: "Your car"

        val wasCharging = st.wasCharging || before?.battery?.charging == true
        if (b.charging && !wasCharging && settings.notifyChargeStarted) {
            post(c, 1, CH_CHARGE, "Charging started", "$name · $level% · ${Fmt.chargeLine(b)}")
        }
        if (!b.charging && wasCharging && settings.notifyChargeDone) {
            val title = if (b.plugged) "Charging finished" else "Charging stopped"
            post(c, 1, CH_CHARGE, title, "$name · $level% · ${Fmt.km(b.batteryAutonomy)} range")
        }
        st = st.copy(wasCharging = b.charging)

        if (settings.notifyLowBattery) {
            if (level <= settings.lowBatteryThreshold && !b.charging && !st.lowNotified) {
                post(c, 2, CH_BATTERY, "Battery low: $level%", "$name · ${Fmt.km(b.batteryAutonomy)} range left")
                st = st.copy(lowNotified = true)
            } else if (level > settings.lowBatteryThreshold + 5 || b.charging) {
                st = st.copy(lowNotified = false)
            }
        }
        repo.store.notifyState = st
    }

    fun sessionExpired(c: Context, msg: String?) =
        post(c, 3, CH_ACCOUNT, "Sign in to Amperly again", msg ?: "Your Renault session expired")
}

class BatteryWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        render(context, manager, ids, refreshing = false)
    }

    override fun onEnabled(context: Context) {
        // fill a freshly added widget only when automatic updates are allowed
        if (Repository.get(context).settings.value.refreshMinutes > 0) Sync.now(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            updateAll(context, refreshing = true)
            Sync.now(context)
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.amperly.app.WIDGET_REFRESH"

        fun updateAll(context: Context, refreshing: Boolean = false) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, BatteryWidget::class.java))
            if (ids.isNotEmpty()) render(context, manager, ids, refreshing)
        }

        private fun render(context: Context, manager: AppWidgetManager, ids: IntArray, refreshing: Boolean) {
            val repo = Repository.get(context)
            val session = repo.session.value
            val snap = repo.snapshot.value
            val b = snap?.battery
            val v = RemoteViews(context.packageName, R.layout.widget_battery)

            v.setTextViewText(R.id.w_name, (session.vehicle?.displayName ?: "Amperly").uppercase())
            if (!session.loggedIn) {
                v.setTextViewText(R.id.w_level, "--%")
                v.setTextViewText(R.id.w_range, "")
                v.setProgressBar(R.id.w_bar, 100, 0, false)
                v.setTextViewText(R.id.w_status, "Tap to sign in")
                v.setTextViewText(R.id.w_time, "")
                v.setTextViewText(R.id.w_extra, "")
            } else {
                v.setTextViewText(R.id.w_extra, listOfNotNull(
                    snap?.soc?.socTarget?.let { "Limit $it%" },
                    snap?.hvac?.let { h -> if (h.on) "Climate on" else null },
                    snap?.hvac?.externalTemperature?.let { "%.0f °C outside".format(it) },
                ).joinToString(" · "))
                v.setTextViewText(R.id.w_level, b?.batteryLevel?.let { "$it%" } ?: "--%")
                v.setTextViewText(R.id.w_range, Fmt.km(b?.batteryAutonomy))
                v.setProgressBar(R.id.w_bar, 100, b?.batteryLevel ?: 0, false)
                v.setTextViewText(R.id.w_status, Fmt.chargeLine(b))
                v.setTextColor(R.id.w_status, if (b?.charging == true) 0xFF3DDC97.toInt() else 0xFFC9CDD4.toInt())
                val carTime = Fmt.instant(b?.timestamp)?.let { "Car data ${Fmt.ago(it.toEpochMilli())}" }
                v.setTextViewText(R.id.w_time, if (refreshing) "Refreshing…" else carTime ?: snap?.fetchedAt?.takeIf { it > 0 }?.let { "Updated ${Fmt.ago(it)}" } ?: "")
            }
            v.setViewVisibility(R.id.w_refresh, if (session.loggedIn) View.VISIBLE else View.GONE)

            val open = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val refresh = PendingIntent.getBroadcast(
                context, 1, Intent(context, BatteryWidget::class.java).setAction(ACTION_REFRESH),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            v.setOnClickPendingIntent(R.id.w_root, open)
            v.setOnClickPendingIntent(R.id.w_refresh, refresh)
            manager.updateAppWidget(ids, v)
        }
    }
}
