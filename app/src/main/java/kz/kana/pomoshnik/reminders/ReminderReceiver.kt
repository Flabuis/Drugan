package kz.kana.pomoshnik.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kz.kana.pomoshnik.MainActivity
import kz.kana.pomoshnik.data.Reminder
import kz.kana.pomoshnik.data.ReminderStore
import kz.kana.pomoshnik.data.Repeat
import kz.kana.pomoshnik.data.toMillis
import java.time.format.DateTimeFormatter

/** Срабатывание напоминалки и кнопки в уведомлении. */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(ctx: Context, intent: Intent) {
        val id = intent.getLongExtra(Scheduler.EXTRA_ID, -1L)
        if (id < 0) return
        val action = intent.action ?: return

        when (action) {
            Scheduler.ACTION_FIRE + Scheduler.KIND_MAIN -> {
                val r = find(ctx, id) ?: return
                if (r.done) return
                Notifier.show(ctx, r, early = false)
                if (r.repeat != Repeat.NONE) {
                    // ставим следующий раз
                    var t = r.dateTime
                    val now = System.currentTimeMillis()
                    while (t.toMillis() <= now) t = r.repeat.next(t)
                    val next = r.copy(at = t.toMillis())
                    ReminderStore.update(ctx) { list -> list.map { if (it.id == id) next else it } }
                    Scheduler.schedule(ctx, next)
                }
            }
            Scheduler.ACTION_FIRE + Scheduler.KIND_SNOOZE -> {
                val r = find(ctx, id) ?: return
                Notifier.show(ctx, r, early = false)
            }
            Scheduler.ACTION_FIRE + Scheduler.KIND_ADVANCE -> {
                val r = find(ctx, id) ?: return
                if (!r.done) Notifier.show(ctx, r, early = true)
            }
            ACTION_SNOOZE_10 -> { Notifier.cancel(ctx, id); Scheduler.snooze(ctx, id, 10) }
            ACTION_SNOOZE_60 -> { Notifier.cancel(ctx, id); Scheduler.snooze(ctx, id, 60) }
            ACTION_DONE -> {
                Notifier.cancel(ctx, id)
                ReminderStore.update(ctx) { list ->
                    list.map { if (it.id == id && it.repeat == Repeat.NONE) it.copy(done = true) else it }
                }
            }
        }
    }

    private fun find(ctx: Context, id: Long): Reminder? = ReminderStore.load(ctx).firstOrNull { it.id == id }

    companion object {
        const val ACTION_SNOOZE_10 = "kz.kana.pomoshnik.SNOOZE_10"
        const val ACTION_SNOOZE_60 = "kz.kana.pomoshnik.SNOOZE_60"
        const val ACTION_DONE = "kz.kana.pomoshnik.DONE"
    }
}

/** После перезагрузки телефона будильники сбрасываются — ставим заново. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Scheduler.rescheduleAll(ctx)
    }
}

object Notifier {
    private const val CHANNEL = "reminders"
    private val hm = DateTimeFormatter.ofPattern("HH:mm")

    fun notifId(id: Long) = (id % Int.MAX_VALUE).toInt()

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL, "Напоминалки", NotificationManager.IMPORTANCE_HIGH).apply {
                        description = "Уведомления о событиях"
                        enableVibration(true)
                    }
                )
            }
        }
    }

    // requestCode свой у каждой напоминалки, а действие различает кнопки
    private fun action(ctx: Context, id: Long, act: String, @Suppress("UNUSED_PARAMETER") offset: Int): PendingIntent =
        PendingIntent.getBroadcast(
            ctx,
            notifId(id),
            Intent(ctx, ReminderReceiver::class.java).setAction(act).putExtra(Scheduler.EXTRA_ID, id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun show(ctx: Context, r: Reminder, early: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        ensureChannel(ctx)

        val title = if (early) {
            when {
                r.advanceMin >= 1440 -> "Завтра: ${r.text}"
                else -> "Скоро: ${r.text}"
            }
        } else r.text
        val body = if (early) "в ${r.dateTime.format(hm)}" else "Сейчас, ${r.dateTime.format(hm)}"

        val open = PendingIntent.getActivity(
            ctx, 0,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val b = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setAutoCancel(true)
        if (!early) {
            b.addAction(0, "Через 10 мин", action(ctx, r.id, ReminderReceiver.ACTION_SNOOZE_10, 1))
            b.addAction(0, "Через час", action(ctx, r.id, ReminderReceiver.ACTION_SNOOZE_60, 2))
            b.addAction(0, "Готово", action(ctx, r.id, ReminderReceiver.ACTION_DONE, 3))
        }
        try {
            NotificationManagerCompat.from(ctx).notify(notifId(r.id), b.build())
        } catch (e: SecurityException) {
            // нет разрешения — молча пропускаем
        }
    }

    fun cancel(ctx: Context, id: Long) {
        NotificationManagerCompat.from(ctx).cancel(notifId(id))
    }
}
