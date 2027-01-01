package com.jeiel85.doran.ui.scene

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.jeiel85.doran.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** 장면 그림에서 한 칸만 떼어 쓸 크기로 줄인 것. 달력처럼 같은 그림이 여러 번 나오는 화면에서 다시 줄이지 않습니다. */
object Tiles {
    private val cache = object : LruCache<String, ImageBitmap>(6 shl 20) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    private fun key(res: Int, col: Int, row: Int, out: Int) = "$res.$col.$row.$out"
    fun peek(res: Int, col: Int, row: Int, out: Int): ImageBitmap? = cache.get(key(res, col, row, out))

    /** [cell]: 원본 칸의 크기, [out]: 쓸 크기(픽셀). 그림을 못 읽으면 null이고 부르는 쪽은 그 자리를 비워 둡니다. */
    fun load(c: Context, res: Int, cell: Int, col: Int, row: Int, out: Int): ImageBitmap? = peek(res, col, row, out) ?: runCatching {
        val sheet = BitmapFactory.decodeResource(c.resources, res, BitmapFactory.Options().apply { inScaled = false })!!
        var b = Bitmap.createBitmap(sheet, col * cell, row * cell, cell, cell)
        // 반씩 줄여 가는 가지와 깃털이 부서지지 않게 합니다.
        while (b.width > out * 2) b = Bitmap.createScaledBitmap(b, b.width / 2, b.height / 2, true)
        if (b.width != out) b = Bitmap.createScaledBitmap(b, out, out, true)
        b.asImageBitmap().also { cache.put(key(res, col, row, out), it) }
    }.getOrNull()
}

/** 떼어 낸 그림 한 칸. 장식이라 화면 읽기에서는 말하지 않습니다. */
@Composable
fun SceneTile(res: Int, cell: Int, col: Int, row: Int, size: Dp, modifier: Modifier = Modifier, zoom: Float = 1f, dx: Float = 0f, dy: Float = 0f) {
    val out = with(LocalDensity.current) { (size * zoom).roundToPx() }.coerceAtLeast(1)
    val context = LocalContext.current.applicationContext
    val img by produceState(Tiles.peek(res, col, row, out), res, col, row, out) {
        if (value == null || value !== Tiles.peek(res, col, row, out)) value = withContext(Dispatchers.Default) { Tiles.load(context, res, cell, col, row, out) }
    }
    Canvas(modifier.size(size)) {
        img?.let {
            val w = this.size.width
            drawImage(it, dstOffset = IntOffset(((w - out) / 2 + dx * w).roundToInt(), ((w - out) / 2 + dy * w).roundToInt()), dstSize = IntSize(out, out))
        }
    }
}

/** 식구의 새. 구성원 색 번호가 새의 종류입니다. */
@Composable
fun Bird(color: Int, size: Dp, modifier: Modifier = Modifier, sings: Boolean = false) =
    SceneTile(SceneArt.birdRes(color), 256, if (sings) 1 else 0, 0, size, modifier)

/** 동그라미 안의 새 얼굴. */
@Composable
fun BirdFace(color: Int, size: Dp, tint: Color, ring: Boolean = false) {
    Box(Modifier.size(size).clip(CircleShape).background(tint.copy(alpha = 0.22f)).then(if (ring) Modifier.border(Dp(2f), tint, CircleShape) else Modifier)) {
        SceneTile(SceneArt.birdRes(color), 256, 0, 0, size, zoom = 1.34f, dx = 0.02f, dy = 0.06f)
    }
}

/** 저축 목표의 알. 모은 만큼 금빛이 찹니다. 홈 둥지에 놓인 알과 같은 그림입니다. */
@Composable
fun GoalEgg(done: Float, size: Dp, modifier: Modifier = Modifier) =
    SceneTile(R.drawable.scene_gold, 200, if (done >= 1f) 2 else if (done >= 0.34f) 1 else 0, 0, size, modifier, zoom = 1.3f)

/** 달력 칸의 꽃. 홈의 가지와 같은 규칙으로 그날 쓴 만큼 큽니다. */
@Composable
fun DayBloom(month: Int, spent: Long, ref: Long, day: Int, max: Dp, modifier: Modifier = Modifier) {
    if (spent <= 0) return
    val (col, row, _) = SceneGeo.cell(SceneDay(spent, 0, false), true, ref, day)
    SceneTile(SceneArt.flowerRes(month), 212, col, row, max * (0.5f + 0.5f * (SceneGeo.bloom(spent, ref) / 1.2f)), modifier, zoom = 1.3f)
}

/** 아직 피지 않은 달의 봉오리. 그림 칸의 아래쪽 가운데에 작게 그려져 있어 그 자리만 키웁니다. */
@Composable
fun MonthBud(month: Int, size: Dp, modifier: Modifier = Modifier) {
    val (col, row, _) = SceneGeo.cell(SceneDay(0, 0, false), false, 1, month)
    SceneTile(SceneArt.flowerRes(month), 212, col, row, size, modifier, zoom = 3.6f, dy = -1.22f)
}
