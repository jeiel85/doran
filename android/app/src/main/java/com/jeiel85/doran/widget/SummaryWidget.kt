package com.jeiel85.doran.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.widget.RemoteViews
import com.jeiel85.doran.R
import com.jeiel85.doran.core.Fmt
import com.jeiel85.doran.core.Hub
import com.jeiel85.doran.logic.Stats
import com.jeiel85.doran.ui.MainActivity
import com.jeiel85.doran.ui.budgetLine
import com.jeiel85.doran.ui.scene.MoonScene
import com.jeiel85.doran.ui.scene.SceneArt
import com.jeiel85.doran.ui.scene.SceneBird
import com.jeiel85.doran.ui.scene.SceneGeo
import com.jeiel85.doran.ui.scene.SceneModel
import com.jeiel85.doran.ui.scene.SceneTone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** 홈 화면 위젯: 이번 달 쓴 돈과 더 쓸 수 있는 돈, 그리고 홈과 같은 달과 가지 (RemoteViews, DECISIONS.md D-13·D-49). */
class SummaryWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = later(context)
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = later(context)

    /** 그림을 읽고 그리는 데 시간이 걸려 방송 스레드를 막지 않게 뒤에서 합니다. */
    private fun later(context: Context) {
        Hub.init(context)
        val done = goAsync()
        Hub.scope.launch(Dispatchers.Default) {
            try { refresh(context) } finally { done?.finish() }
        }
    }

    /** 위젯에 적을 글과 그릴 장면. 홈의 첫 화면과 같은 셈입니다. */
    private class Now(val title: String, val amount: String, val line: String, val used: Int, val scene: SceneModel)

    companion object {
        private const val WIDTH = 620

        /** 그림에 담는 범위(장면 좌표). 왼쪽 꽃이 잘리지 않게 넉넉히, 오른쪽 굵은 가지는 일찍 끊습니다. */
        private const val LEFT = -78f
        private const val RIGHT = 1112f
        private const val TOP = -172f
        private var drawn: Triple<SceneModel, Bitmap, Bitmap>? = null

        @Synchronized
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, SummaryWidget::class.java))
            if (ids.isEmpty()) return
            val now = now()
            val art = pictures(context, now.scene)
            for (id in ids) {
                val v = if (art == null) slim(context, now)
                else if (Build.VERSION.SDK_INT >= 31) RemoteViews(mapOf(
                    SizeF(180f, 80f) to slim(context, now),
                    SizeF(250f, 80f) to withScene(context, R.layout.widget_wide, now, art),
                    SizeF(180f, 190f) to withScene(context, R.layout.widget_tall, now, art),
                )) else {
                    val o = manager.getAppWidgetOptions(id)
                    val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
                    val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
                    when {
                        h >= 190 -> withScene(context, R.layout.widget_tall, now, art)
                        w >= 250 -> withScene(context, R.layout.widget_wide, now, art)
                        else -> slim(context, now)
                    }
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
            val ahead = Stats.ahead(s, today, p.end.minusDays(1), set.showSenders)
            val reserved = ahead.sumOf { it.first.amount }
            val daysLeft = ChronoUnit.DAYS.between(today, p.end).toInt().coerceAtLeast(1)
            val goals = s.goals.values.filter { !it.done }.sortedBy { it.order }.take(3)
            val scene = SceneModel.of(p, today, Stats.byDay(e), ahead.map { it.second }.toSet(), budget, spent, reserved,
                s.activeMembers.filter { !it.isSender || set.showSenders }.take(6).map { m -> SceneBird(m.color, e.any { it.txn.memberId == m.id && Fmt.date(it.txn.at) == today }) },
                goals.map { g -> if (g.target > 0) Stats.goalSaved(s, g).toFloat() / g.target else 0f })
            return Now("${Fmt.month(p.label)}에 쓴 돈", Fmt.won(spent),
                if (budget > 0) budgetLine(budget, Stats.BudgetSplit(budget, spent, reserved), daysLeft) else "들어온 돈 ${Fmt.won(Stats.income(e))}",
                if (budget > 0) (spent * 1000 / budget).toInt().coerceIn(0, 1000) else 0, scene)
        }

        /** 밝은 그림과 어두운 그림. 장부가 바뀌어도 장면이 그대로면 다시 그리지 않습니다. 그림을 못 읽으면 null. */
        private fun pictures(context: Context, m: SceneModel): Pair<Bitmap, Bitmap>? {
            drawn?.let { (k, a, b) -> if (k == m) return a to b }
            val art = SceneArt.load(context, m) ?: return null
            val a = picture(art, m, SceneTone.Dawn)
            val b = picture(art, m, SceneTone.Night)
            drawn = Triple(m, a, b)
            return a to b
        }

        private fun picture(art: SceneArt, m: SceneModel, tone: SceneTone): Bitmap {
            val s = WIDTH / (RIGHT - LEFT)
            val out = Bitmap.createBitmap(WIDTH, ((SceneGeo.BOTTOM - TOP) * s).toInt(), Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            c.scale(s, s); c.translate(-LEFT, -TOP)
            MoonScene(art, tone).draw(c, m)
            // 오른쪽 끝의 가지를 옅게 풀어 둥근 모서리와 부딪치지 않게 합니다.
            val fade = Paint().apply {
                blendMode = BlendMode.DST_OUT
                shader = LinearGradient(RIGHT - 150, 0f, RIGHT - 10, 0f, 0x00000000, 0xFF000000.toInt(), Shader.TileMode.CLAMP)
            }
            c.drawRect(RIGHT - 150, TOP, RIGHT, SceneGeo.BOTTOM, fade)
            return out
        }

        private fun base(context: Context, layout: Int, now: Now) = RemoteViews(context.packageName, layout).apply {
            setTextViewText(R.id.w_title, now.title)
            setTextViewText(R.id.w_amount, now.amount)
            setTextViewText(R.id.w_sub, now.line)
            setOnClickPendingIntent(R.id.w_root, PendingIntent.getActivity(context, 7001,
                Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
        }

        private fun slim(context: Context, now: Now) = base(context, R.layout.widget_summary, now).apply {
            setProgressBar(R.id.w_progress, 1000, now.used, false)
        }

        private fun withScene(context: Context, layout: Int, now: Now, art: Pair<Bitmap, Bitmap>) = base(context, layout, now).apply {
            if (layout == R.layout.widget_wide) setTextViewText(R.id.w_sub, now.line.replace(" · ", "\n"))
            // 시스템이 어두운 테마로 바뀌면 위젯을 다시 그리지 않아도 그림이 따라 바뀝니다(안드로이드 12부터).
            if (Build.VERSION.SDK_INT >= 31) setIcon(R.id.w_scene, "setImageIcon", Icon.createWithBitmap(art.first), Icon.createWithBitmap(art.second))
            else {
                val dark = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
                setImageViewBitmap(R.id.w_scene, if (dark) art.second else art.first)
            }
        }
    }
}
