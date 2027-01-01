package com.jeiel85.doran.ui.scene

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlendMode
import android.graphics.BlendModeColorFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import com.jeiel85.doran.R
import java.lang.ref.SoftReference
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/** 장면에 쓰는 그림. 그림을 못 읽으면 [load]가 null을 돌려주고, 홈은 장면 없이 글과 게이지로 보여 줍니다. */
class SceneArt(
    val ring: Bitmap, val light: Bitmap, val nest: Bitmap, val moon: Bitmap, val gold: Bitmap, val flower: Bitmap,
    val birds: Map<Int, Bitmap>, val relief: FloatArray,
) {
    companion object {
        const val MASK = 200
        private val cache = HashMap<Int, SoftReference<Bitmap>>()
        private var relief: FloatArray? = null
        private val flowers = intArrayOf(
            R.drawable.scene_flower_01, R.drawable.scene_flower_02, R.drawable.scene_flower_03, R.drawable.scene_flower_04,
            R.drawable.scene_flower_05, R.drawable.scene_flower_06, R.drawable.scene_flower_07, R.drawable.scene_flower_08,
            R.drawable.scene_flower_09, R.drawable.scene_flower_10, R.drawable.scene_flower_11, R.drawable.scene_flower_12,
        )
        private val birdRes = intArrayOf(
            R.drawable.scene_bird_0, R.drawable.scene_bird_1, R.drawable.scene_bird_2,
            R.drawable.scene_bird_3, R.drawable.scene_bird_4, R.drawable.scene_bird_5,
        )
        fun species(color: Int) = ((color % 6) + 6) % 6
        fun birdRes(color: Int) = birdRes[species(color)]
        fun flowerRes(month: Int) = flowers[(month - 1).coerceIn(0, 11)]

        @Synchronized
        private fun bitmap(c: Context, id: Int): Bitmap {
            cache[id]?.get()?.let { return it }
            val o = BitmapFactory.Options().apply { inScaled = false }
            val b = BitmapFactory.decodeResource(c.resources, id, o) ?: throw IllegalStateException("그림을 읽지 못했어요: $id")
            // 위젯처럼 비트맵에 그릴 때, 표시 배율이 바뀐 뒤에도 그림끼리 크기가 어긋나지 않게 합니다.
            b.density = Bitmap.DENSITY_NONE
            cache[id] = SoftReference(b)
            return b
        }

        /** 시간이 걸리므로 화면 밖 스레드에서 부릅니다. */
        fun load(c: Context, m: SceneModel): SceneArt? = runCatching {
            val moon = bitmap(c, R.drawable.scene_moon)
            SceneArt(
                bitmap(c, R.drawable.scene_ring), bitmap(c, R.drawable.scene_ring_light), bitmap(c, R.drawable.scene_nest_front), moon,
                bitmap(c, R.drawable.scene_gold), bitmap(c, flowerRes(m.month)),
                m.birds.map { species(it.color) }.toSet().associateWith { bitmap(c, birdRes[it]) },
                relief ?: readRelief(moon).also { relief = it },
            )
        }.getOrNull()

        /** 달 표면의 밝기로 밝고 어두운 경계를 거칠게 만듭니다. */
        private fun readRelief(moon: Bitmap): FloatArray {
            val s = Bitmap.createScaledBitmap(moon, MASK, MASK, true)
            val px = IntArray(MASK * MASK)
            s.getPixels(px, 0, MASK, 0, 0, MASK, MASK)
            return FloatArray(px.size) { (px[it] shr 8 and 0xff) / 255f - 0.75f }
        }
    }
}

/** 밝은 테마는 이른 아침의 낮달, 어두운 테마는 밤. */
class SceneTone(
    val ring: Int, val flower: Int, val bird: Int, val gold: Int, val light: Float,
    val shade: Int, val shadeAlpha: Float, val mid: Int, val glow: Int, val glowAlpha: Float, val todayDot: Int,
) {
    companion object {
        val Night = SceneTone(0xFF6F8A92.toInt(), 0xFFDFE3EE.toInt(), 0xFFCFD6E2.toInt(), 0xFFE9E4DA.toInt(), 0.95f,
            0xFF0C2F36.toInt(), 1f, 0xFF6D8F92.toInt(), 0xFFE9B4, 0.46f, 0xFFFFF3CF.toInt())
        val Dawn = SceneTone(0xFFF4E6DC.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0.55f,
            0xFF7FB0B3.toInt(), 0.62f, 0xFFC9D2C4.toInt(), 0xFFF6DE, 0.75f, 0xFFFFFFFF.toInt())
        fun of(dark: Boolean) = if (dark) Night else Dawn
    }
}

/**
 * 장면을 안드로이드 캔버스에 그립니다. 홈 화면과 위젯이 같이 씁니다.
 * 셰이더 대신 그림과 섞기만 쓰고, 멈춰 있을 때는 다시 그리지 않습니다(부르는 쪽이 값이 바뀔 때만 부름).
 */
class MoonScene(private val art: SceneArt, private val tone: SceneTone) {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val src = Rect()
    private val dst = RectF()
    private val mask = Bitmap.createBitmap(SceneArt.MASK, SceneArt.MASK, Bitmap.Config.ARGB_8888)
    private val maskMid = Bitmap.createBitmap(SceneArt.MASK, SceneArt.MASK, Bitmap.Config.ARGB_8888)
    private val px = IntArray(SceneArt.MASK * SceneArt.MASK)
    private var maskAt = Float.NaN
    private var maskMidAt = Float.NaN
    private fun multiply(c: Int) = BlendModeColorFilter(c, BlendMode.MODULATE)
    private val ringTint = multiply(tone.ring)
    private val flowerTint = multiply(tone.flower)
    private val birdTint = multiply(tone.bird)
    private val goldTint = multiply(tone.gold)
    private val shadeTint = multiply(tone.shade)
    private val midTint = multiply(tone.mid)

    /** 왼쪽부터 [f]만큼의 넓이가 밝은 달의 가림판. */
    private fun phase(out: Bitmap, f: Float, soft: Float) {
        val n = SceneArt.MASK
        val k = 2 * f.coerceIn(0f, 1f) - 1
        var i = 0
        for (y in 0 until n) {
            val v = (y + 0.5f) / n * 2 - 1
            val half = sqrt(max(0f, 1 - v * v))
            for (x in 0 until n) {
                val u = (x + 0.5f) / n * 2 - 1
                val e = if (f >= 1f) 1f else if (f <= 0f) 0f else (k * half - u + art.relief[i] * 0.10f) / soft + 0.5f
                px[i++] = (255 * e.coerceIn(0f, 1f)).toInt() shl 24
            }
        }
        out.setPixels(px, 0, n, 0, 0, n, n)
    }

    private fun reset() {
        paint.colorFilter = null; paint.blendMode = null; paint.shader = null; paint.alpha = 255
    }

    private fun moonPart(c: Canvas, m: Bitmap?, tint: BlendModeColorFilter?, alpha: Float) {
        val g = SceneGeo
        dst.set(g.MOON_X - g.MOON_R, g.MOON_Y - g.MOON_R, g.MOON_X + g.MOON_R, g.MOON_Y + g.MOON_R)
        val saved = if (m != null) c.saveLayer(dst, null) else -1
        reset(); paint.colorFilter = tint; paint.alpha = (255 * alpha).toInt()
        c.drawBitmap(art.moon, null, dst, paint)
        if (m != null) {
            reset(); paint.blendMode = BlendMode.DST_IN
            c.drawBitmap(m, null, dst, paint)
            c.restoreToCount(saved)
        }
        reset()
    }

    /**
     * 원점은 그림 좌표입니다. 부르기 전에 옮기고 키웁니다.
     * [p]: 피어나는 정도(0~1), [pick]: 손가락이 닿은 날(-1이면 없음).
     */
    fun draw(c: Canvas, m: SceneModel, p: Float = 1f, pick: Int = -1) {
        val g = SceneGeo
        val n = m.days.size
        val open = ease(p / 0.8f)
        val free = 1 - (1 - m.free) * open
        val res = m.reserved * open

        // 달무리
        val lit = 0.45f + 0.55f * free
        val hx = g.MOON_X - (1 - free) * g.MOON_R * 0.35f
        val hr = g.MOON_R * 2.1f
        fun glow(a: Float) = ((255 * (tone.glowAlpha * lit * a)).toInt().coerceIn(0, 255) shl 24) or (tone.glow and 0xffffff)
        reset()
        paint.shader = RadialGradient(hx, g.MOON_Y, hr, intArrayOf(glow(1f), glow(1f), glow(0.5f), glow(0.14f), glow(0f)),
            floatArrayOf(0f, 0.33f, 0.5f, 0.70f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(hx, g.MOON_Y, hr, paint)
        reset()

        // 달: 어두운 바탕(쓴 몫) 위에 고정지출 몫, 그 위에 밝은 몫
        moonPart(c, null, shadeTint, tone.shadeAlpha)
        if (res > 0.004f) {
            if (maskMidAt != free + res) { phase(maskMid, free + res, 0.035f); maskMidAt = free + res }
            moonPart(c, maskMid, midTint, 0.9f)
        }
        if (maskAt != free) { phase(mask, free, 0.05f); maskAt = free }
        moonPart(c, mask, null, 1f)

        // 가지와 달빛
        paint.colorFilter = ringTint
        c.drawBitmap(art.ring, 0f, 0f, paint)
        reset(); paint.blendMode = BlendMode.PLUS; paint.alpha = (255 * tone.light * lit).toInt()
        c.drawBitmap(art.light, 0f, 0f, paint)
        reset()

        // 둥지 안의 새와 알, 그 앞을 가리는 둥지
        val spots = g.perches(m.birds.size)
        spots.forEachIndexed { i, q -> if (q.nest) bird(c, m.birds[i], q) }
        val eggs = m.eggs.take(3)
        eggs.forEachIndexed { i, e ->
            val x = g.NEST_X + (i - (eggs.size - 1) / 2f) * 62
            val k = if (e >= 1f) 2 else if (e >= 0.34f) 1 else 0
            val y = 752f - if (i == 1 && eggs.size == 3) 6 else 0
            cell(c, art.gold, 200, k, 0, x - 58, y, 116f, goldTint)
        }
        paint.colorFilter = ringTint
        dst.set(290f, 700f, 720f, 1000f)
        c.drawBitmap(art.nest, null, dst, paint)
        reset()

        // 하루하루. 작은 것부터 그려 큰 꽃이 앞에 옵니다.
        val ref = g.sizeRef(m.days)
        for (i in m.days.indices.sortedBy { m.days[it].spent }) {
            val day = m.days[i]
            val (x, y) = g.point(i, n)
            val (ux, uy) = g.growth(i, n)
            val past = i <= m.today
            val grow = if (past) back((p * 1.35f - i.toFloat() / n * 0.75f) / 0.6f) else 1f
            val (col, row, k0) = g.cell(day, past, ref, i)
            val size = 212 * k0 * grow * if (i == pick) 1.16f else 1f
            if (size > 1) {
                val rot = atan2(ux, -uy) + g.jitter(i, 1) * 0.28f
                val s = c.save()
                c.translate(x, y); c.rotate((rot * 180 / PI).toFloat())
                cell(c, art.flower, 212, col, row, -size / 2, -size * 208 / 212, size, flowerTint)
                c.restoreToCount(s)
            }
            // 들어온 돈은 가지에 매달린 금빛 열매
            if (past && day.income > 0 && grow > 0) {
                val f = 150 * grow
                cell(c, art.gold, 200, 2, 1, x - ux * 8 - f / 2, y + 2 - f * 0.02f, f, goldTint)
            }
        }
        spots.forEachIndexed { i, q -> if (!q.nest) bird(c, m.birds[i], q) }

        // 오늘
        if (m.today in 0 until n && p > 0.6f) {
            val (x, y) = g.point(m.today, n)
            val q = ((p - 0.6f) / 0.4f).coerceIn(0f, 1f)
            fun sun(a: Float, rgb: Int) = ((255 * a * q).toInt() shl 24) or rgb
            paint.shader = RadialGradient(x, y, 66f, intArrayOf(sun(0.9f, 0xFFD678), sun(0.42f, 0xFFC45C), sun(0f, 0xFFBE50)), floatArrayOf(0f, 0.3f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(x, y, 66f, paint)
            reset()
            paint.color = tone.todayDot; c.drawCircle(x, y, 13 * q, paint)
            paint.color = 0xFFE59A12.toInt(); c.drawCircle(x, y, 8 * q, paint)
            paint.color = -0x1000000
        }
        reset()
    }

    private fun bird(c: Canvas, b: SceneBird, q: SceneGeo.Perch) {
        val img = art.birds[SceneArt.species(b.color)] ?: return
        val size = 240f
        // 노래하는 그림은 원래 오른쪽을 봅니다.
        val flip = if (b.sings) !q.flip else q.flip
        val s = c.save()
        c.translate(q.x, q.y + 4)
        if (flip) c.scale(-1f, 1f)
        cell(c, img, 256, if (b.sings) 1 else 0, 0, -size / 2, -size, size, birdTint)
        c.restoreToCount(s)
    }

    private fun cell(c: Canvas, img: Bitmap, px: Int, col: Int, row: Int, x: Float, y: Float, size: Float, tint: BlendModeColorFilter) {
        src.set(col * px, row * px, (col + 1) * px, (row + 1) * px)
        dst.set(x, y, x + size, y + size)
        paint.colorFilter = tint
        c.drawBitmap(img, src, dst, paint)
        paint.colorFilter = null
    }

    private fun ease(t: Float) = 1 - (1 - t.coerceIn(0f, 1f)).pow(3)
    private fun back(t: Float): Float { val u = min(1f, max(0f, t)) - 1; return (1 + 2.2f * u * u * u + 1.2f * u * u).coerceAtLeast(0f) }
}
