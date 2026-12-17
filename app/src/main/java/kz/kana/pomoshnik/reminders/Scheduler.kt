package kz.kana.pomoshnik.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import kz.kana.pomoshnik.data.Reminder
import kz.kana.pomoshnik.data.ReminderStore
import kz.kana.pomoshnik.data.Repeat
import kz.kana.pomoshnik.data.toMillis

/**
 * Ставит системные "будильники" (AlarmManager) — не звонок, а сигнал
 * системе разбудить приложение в нужное время, чтобы показать уведомление.
 */
object Scheduler {
    const val KIND_MAIN = "main"
    const val KIND_ADVANCE = "advance"
    const val KIND_SNOOZE = "snooze"
    const val ACTION_FIRE = "kz.kana.pomoshnik.FIRE."
    const val EXTRA_ID = "id"

    private fun code(id: Long, kind: String): Int {
        val base = ((id % 50_000_000L).toInt()) * 4
        return base + when (kind) {
            KIND_MAIN -> 0
            KIND_ADVANCE -> 1
            else -> 2
        }
    }

    private fun pending(ctx: Context, id: Long, kind: String): PendingIntent {
        val intent = Intent(ctx, ReminderReceiver::class.java)
            .setAction(ACTION_FIRE + kind)
            .putExtra(EXTRA_ID, id)
        return PendingIntent.getBroadcast(
            ctx, code(id, kind), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun setAt(ctx: Context, at: Long, pi: PendingIntent) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    fun schedule(ctx: Context, r: Reminder) {
        cancel(ctx, r.id)
        if (r.done) return
        val now = System.currentTimeMillis()
        if (r.at > now) setAt(ctx, r.at, pending(ctx, r.id, KIND_MAIN))
        if (r.advanceMin > 0) {
            val early = r.at - r.advanceMin * 60_000L
            if (early > now) setAt(ctx, early, pending(ctx, r.id, KIND_ADVANCE))
        }
    }

    fun snooze(ctx: Context, id: Long, minutes: Int) {
        setAt(ctx, System.currentTimeMillis() + minutes * 60_000L, pending(ctx, id, KIND_SNOOZE))
    }

    fun cancel(ctx: Context, id: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        listOf(KIND_MAIN, KIND_ADVANCE, KIND_SNOOZE).forEach { am.cancel(pending(ctx, id, it)) }
    }

    /** После перезагрузки телефона или обновления приложения: всё заново. */
    fun rescheduleAll(ctx: Context) {
        val now = System.currentTimeMillis()
        ReminderStore.update(ctx) { list ->
            list.map { r ->
                if (!r.done && r.repeat != Repeat.NONE && r.at <= now) {
                    var t = r.dateTime
                    while (t.toMillis() <= now) t = r.repeat.next(t)
                    r.copy(at = t.toMillis())
                } else r
            }
        }
        ReminderStore.load(ctx).forEach { schedule(ctx, it) }
    }
}
