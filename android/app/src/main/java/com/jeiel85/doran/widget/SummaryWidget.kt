package com.jeiel85.doran.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import com.jeiel85.doran.R
import com.jeiel85.doran.core.Fmt
import com.jeiel85.doran.core.Hub
import com.jeiel85.doran.logic.Stats
import com.jeiel85.doran.ui.MainActivity
import com.jeiel85.doran.ui.budgetLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** 홈 화면 위젯: 홈의 초록 판과 같은 셈과 모습으로 이번 달 쓴 돈, 막대, 더 쓸 수 있는 돈 (RemoteViews, DECISIONS.md D-13·D-51). */
class SummaryWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = later(context)
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = later(context)

    /** 장부를 읽고 셈하는 데 시간이 걸릴 수 있어 방송 스레드를 막지 않게 뒤에서 합니다. */
    private fun later(context: Context) {
        Hub.init(context)
        val done = goAsync()
        Hub.scope.launch(Dispatchers.Default) {
            try { refresh(context) } finally { done?.finish() }
        }
    }

    /** 위젯에 적을 글과 막대. 홈의 첫 화면과 같은 셈입니다. [split]의 예산이 0이면 예산을 정하지 않은 장부입니다. */
    private class Now(val title: String, val amount: String, val line: String, val split: Stats.BudgetSplit, val daysLeft: Int)

    companion object {
        @Synchronized
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, SummaryWidget::class.java))
            if (ids.isEmpty()) return
            val now = now()
            for (id in ids) {
                val v = if (Build.VERSION.SDK_INT >= 31) RemoteViews(mapOf(
                    SizeF(180f, 80f) to views(context, R.layout.widget_summary, now),
                    SizeF(250f, 80f) to views(context, R.layout.widget_wide, now),
                    SizeF(180f, 180f) to views(context, R.layout.widget_tall, now),
                    // 안드로이드는 들어가는 것 가운데 크기가 가장 가까운 모양을 고릅니다. 이 줄이 없으면 4x2의 높은 칸에 낮은 모양이 나옵니다.
                    SizeF(300f, 180f) to views(context, R.layout.widget_tall, now),
                )) else {
                    val o = manager.getAppWidgetOptions(id)
                    val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
                    val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
                    views(context, when {
                        h >= 180 -> R.layout.widget_tall
                        w >= 250 -> R.layout.widget_wide
                        else -> R.layout.widget_summary
                    }, now)
                }
                manager.updateAppWidget(id, v)
            }
        }

        private fun now(): Now {
            val s = Hub.ledger.value
            val set = Hub.settings.value
            val me = Hub.identity.value.myMemberId
            val today = LocalDate.now(Fmt.zone)
            val p = Stats.current(s, today, Stats.viewStart(s, set.monthStartDay))
            val e = Stats.entries(s, p, me, set.showSenders)
            val spent = Stats.expense(e)
            val budget = Stats.budgets(s, e, Stats.carryIn(s, p, me, set.showSenders)).first?.budget ?: 0
            val reserved = Stats.ahead(s, today, p.end.minusDays(1), set.showSenders).sumOf { it.first.amount }
            val daysLeft = ChronoUnit.DAYS.between(today, p.end).toInt().coerceAtLeast(1)
            val split = Stats.BudgetSplit(budget, spent, reserved)
            return Now("${Fmt.month(p.label)}에 쓴 돈", Fmt.won(spent),
                if (budget > 0) budgetLine(budget, split, daysLeft) else "들어온 돈 ${Fmt.won(Stats.income(e))}", split, daysLeft)
        }

        private fun views(context: Context, layout: Int, now: Now) = RemoteViews(context.packageName, layout).apply {
            val b = now.split
            setTextViewText(R.id.w_title, now.title)
            setTextViewText(R.id.w_amount, now.amount)
            setViewVisibility(R.id.w_progress, if (b.budget > 0) View.VISIBLE else View.GONE)
            val (out, planned) = b.shares()
            setProgressBar(R.id.w_progress, 1000, (out * 1000).toInt(), false)
            setInt(R.id.w_progress, "setSecondaryProgress", ((out + planned) * 1000).toInt())
            // 긴 칸은 홈처럼 두 숫자를 나눠 적습니다. 예산이 없거나 넘었으면 한 줄로 말합니다.
            val numbers = layout == R.layout.widget_tall && b.budget > 0 && b.free >= 0
            if (layout == R.layout.widget_tall) {
                setViewVisibility(R.id.w_numbers, if (numbers) View.VISIBLE else View.GONE)
                setTextViewText(R.id.w_left, Fmt.won(b.free))
                setTextViewText(R.id.w_day, Fmt.won(b.perDay(now.daysLeft)))
            }
            setViewVisibility(R.id.w_sub, if (numbers) View.GONE else View.VISIBLE)
            setTextViewText(R.id.w_sub, when (layout) {
                R.layout.widget_wide -> now.line.replace(" · ", "\n")
                R.layout.widget_summary -> now.line.substringBefore(" · ")
                else -> now.line
            })
            setOnClickPendingIntent(R.id.w_root, PendingIntent.getActivity(context, 7001,
                Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
        }
    }
}
