package com.jeiel85.doran.ui.scene

import com.jeiel85.doran.logic.Period
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 홈 장면의 값(DECISIONS.md D-49): 한 달이 달 하나, 가지 하나로 보입니다.
 * 가지의 마디 하나가 하루이고 꽃은 그날 쓴 만큼 큽니다. 달의 밝은 넓이가 더 쓸 수 있는 돈입니다.
 * 그리는 일은 [MoonScene]이 합니다. 웹의 web/src/scene/scene.ts와 같은 좌표·규칙이므로 한쪽을 고치면 다른 쪽도 고칩니다.
 */
data class SceneDay(val spent: Long, val income: Long, val planned: Boolean)

/** [color]는 구성원 색 번호이자 새의 종류, [sings]는 오늘 남긴 내역이 있는지. */
data class SceneBird(val color: Int, val sings: Boolean)

/**
 * [today]: 오늘이 몇 번째 날인지(0부터). 지난 달이면 days.size, 오지 않은 달이면 -1.
 * [free]·[reserved]: 달에서 밝은 몫과 고정지출 몫(0~1). 나머지가 쓴 몫입니다.
 */
data class SceneModel(
    val days: List<SceneDay>,
    val today: Int,
    val free: Float,
    val reserved: Float,
    val month: Int,
    val birds: List<SceneBird>,
    val eggs: List<Float>,
) {
    companion object {
        fun of(
            p: Period, today: LocalDate, byDay: Map<LocalDate, Pair<Long, Long>>, planned: Set<LocalDate>,
            budget: Long, spent: Long, reserved: Long, birds: List<SceneBird>, eggs: List<Float>,
        ): SceneModel {
            val n = ChronoUnit.DAYS.between(p.start, p.end).toInt().coerceAtLeast(1)
            val t = ChronoUnit.DAYS.between(p.start, today).toInt().coerceIn(-1, n)
            val days = List(n) { i ->
                val d = p.start.plusDays(i.toLong())
                val (out, inn) = byDay[d] ?: (0L to 0L)
                SceneDay(out.coerceAtLeast(0), inn.coerceAtLeast(0), d in planned)
            }
            // 예산이 없으면 달은 이 달의 남은 날만큼 밝습니다.
            val (f, r) = if (budget > 0) split(budget, spent, reserved) else ((n - (t + 1).coerceIn(0, n)).toFloat() / n to 0f)
            return SceneModel(days, t, f, r, p.label.monthValue, birds, eggs)
        }

        /** 예산의 세 몫을 달의 넓이로. 예산을 넘으면 밝은 몫이 없습니다. */
        fun split(budget: Long, spent: Long, reserved: Long): Pair<Float, Float> {
            val b = budget.coerceAtLeast(1).toFloat()
            val left = ((budget - spent) / b).coerceIn(0f, 1f)
            val res = (reserved / b).coerceIn(0f, left)
            return left - res to res
        }
    }
}

/** 장면 그림(scene_ring) 안의 좌표. 단위는 원본 픽셀입니다. */
object SceneGeo {
    const val W = 1244f
    const val H = 1024f
    const val CX = 507.5f
    const val CY = 518.7f
    const val R = 447.9f
    /** 첫날과 끝날의 각도. 6시에서 시계 방향으로 잽니다. */
    const val FROM = 47f
    const val TO = 308f
    const val MOON_X = 506f
    const val MOON_Y = 474f
    const val MOON_R = 322f
    const val NEST_X = 527f
    /** 화면 폭이 몇 단위인지, 장면의 위아래 끝. */
    const val FIT = 1165f
    const val TOP = -150f
    const val BOTTOM = 1000f

    fun angle(i: Int, n: Int): Float = if (n <= 1) FROM else FROM + (TO - FROM) * i / (n - 1)

    fun point(i: Int, n: Int): Pair<Float, Float> {
        val t = Math.toRadians(angle(i, n).toDouble())
        return (CX - sin(t) * R).toFloat() to (CY + cos(t) * R).toFloat()
    }

    /** 누른 자리에서 가장 가까운 날(0부터). 가지에서 멀거나 둥지 쪽이면 -1. */
    fun dayAt(x: Float, y: Float, n: Int): Int {
        val dx = x - CX
        val dy = y - CY
        val d = hypot(dx, dy)
        if (d < R - 110 || d > R + 150) return -1
        val a = (Math.toDegrees(atan2(-dx, dy).toDouble()) + 360) % 360
        val step = (TO - FROM) / (n - 1).coerceAtLeast(1)
        val i = Math.round((a - FROM) / step).toInt()
        return if (i in 0 until n) i else -1
    }

    fun onMoon(x: Float, y: Float): Boolean = hypot(x - MOON_X, y - MOON_Y) < MOON_R * 0.96f

    /** 꽃 크기의 기준 금액. 월세 한 번에 나머지가 다 작아지지 않게 가장 큰 날 대신 위쪽(80%) 날을 씁니다. */
    fun sizeRef(days: List<SceneDay>): Long {
        val v = days.map { it.spent }.filter { it > 0 }.sorted()
        return if (v.isEmpty()) 1 else v[min(v.size - 1, floor(v.size * 0.8).toInt())].coerceAtLeast(1)
    }

    /** 0~1.2. 꽃의 넓이가 금액에 비례하도록 제곱근을 씁니다. */
    fun bloom(spent: Long, ref: Long): Float = min(1.2, sqrt(spent.toDouble() / ref)).toFloat()

    /** 같은 날이면 늘 같은 값이 나오는 흩뜨리기(-1~1). */
    fun jitter(i: Int, salt: Int): Float {
        val s = sin(i * 12.9898 + salt * 78.233) * 43758.5453
        return ((s - floor(s)) * 2 - 1).toFloat()
    }

    /** 새가 앉는 자리(발이 닿는 점). 둥지 안은 둘(다섯부터는 셋)까지, 나머지는 굵은 가지 위. */
    data class Perch(val x: Float, val y: Float, val nest: Boolean, val flip: Boolean)

    fun perches(n: Int): List<Perch> {
        val nest = when {
            n <= 1 -> listOf(500f to true)
            n <= 4 -> listOf(434f to true, 624f to false)
            else -> listOf(430f to true, 528f to true, 626f to false)
        }.map { (x, f) -> Perch(x, 836f, true, f) }
        val limb = listOf(Perch(800f, 872f, false, false), Perch(912f, 850f, false, false), Perch(1010f, 838f, false, false))
        return (nest + limb).take(n.coerceAtLeast(0))
    }

    /** 꽃이 자라는 방향: 바깥을 보되 위로 조금 더 뻗습니다. */
    fun growth(i: Int, n: Int): Pair<Float, Float> {
        val th = Math.toRadians(angle(i, n).toDouble())
        val ux = -sin(th)
        val uy = cos(th) - if (abs(ux) > 0.6) 0.95 else 0.6
        val l = hypot(ux, uy).takeIf { it > 1e-6 } ?: 1.0
        return (ux / l).toFloat() to (uy / l).toFloat()
    }

    /** 연간 결산에서 그 달 꽃대의 높이(dp). 가장 많이 쓴 달이 78입니다. */
    fun stem(spent: Long, max: Long): Float = 16f + 62f * (spent.toFloat() / max.coerceAtLeast(1)).coerceIn(0f, 1f)

    /** 꽃대 끝에 얹힌 꽃의 아래 여백(dp). 조금 쓴 달은 꽃대가 꽃보다 짧으므로 음수가 되지 않게 바닥에 둡니다. */
    fun lift(spent: Long, max: Long): Float = (stem(spent, max) - 24f).coerceAtLeast(0f)

    /** 꽃 시트에서 고를 칸(열, 줄)과 크기 배율. */
    fun cell(day: SceneDay, past: Boolean, ref: Long, i: Int): Triple<Int, Int, Float> = when {
        !past -> if (day.planned) Triple(2, 1, 0.74f) else Triple(2, 2, 0.9f)
        day.spent <= 0 -> Triple(if (jitter(i, 3) > 0) 0 else 1, 2, 0.82f)
        else -> bloom(day.spent, ref).let { b ->
            when {
                b > 0.72f -> Triple(floor((jitter(i, 2) + 1) * 1.4999f).toInt().coerceIn(0, 2), 0, 0.62f + 0.42f * b)
                b > 0.42f -> Triple(0, 1, 0.72f + 0.5f * b)
                else -> Triple(1, 1, 0.7f + 0.5f * b)
            }
        }
    }
}
