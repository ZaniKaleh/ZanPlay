package com.zanplayer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import java.io.ByteArrayOutputStream
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Small, original theme illustrations used as media-session notification artwork. */
internal fun createThemeNotificationArtwork(themeName: String): ByteArray {
    val bitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    when (themeName) {
        "YELLOW" -> drawYellowTown(canvas)
        "BLUE" -> drawBlueOcean(canvas)
        else -> drawRedStar(canvas)
    }
    return ByteArrayOutputStream().use { output ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        bitmap.recycle()
        output.toByteArray()
    }
}

private fun paint(color: Int, style: Paint.Style = Paint.Style.FILL, strokeWidth: Float = 1f) =
    Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; this.style = style; this.strokeWidth = strokeWidth }

private fun drawRedStar(canvas: Canvas) {
    canvas.drawColor(0xFF08090D.toInt())
    val glow = paint(0xFF4D0D1A.toInt()).apply {
        shader = LinearGradient(0f, 0f, 512f, 512f, 0xFF30101A.toInt(), 0xFF07080C.toInt(), Shader.TileMode.CLAMP)
    }
    canvas.drawRect(0f, 0f, 512f, 512f, glow)
    canvas.drawCircle(256f, 256f, 219f, paint(0xFF180B10.toInt(), Paint.Style.STROKE, 2f))
    canvas.drawPath(starPath(269f, 267f, 196f, 91f, 10), paint(0xFF460D18.toInt()))
    canvas.drawPath(starPath(256f, 250f, 190f, 88f, 10), paint(0xFFE3263E.toInt()))
    canvas.drawPath(starPath(256f, 250f, 78f, 38f, 10), paint(0xFF111116.toInt()))
    canvas.drawPath(starPath(256f, 250f, 31f, 15f, 10), paint(0xFFFF5360.toInt()))
    canvas.drawPath(Path().apply {
        moveTo(40f, 390f); lineTo(121f, 350f); lineTo(93f, 398f); lineTo(51f, 427f); close()
    }, paint(0xFFB81730.toInt()))
    canvas.drawPath(Path().apply {
        moveTo(390f, 88f); lineTo(460f, 48f); lineTo(422f, 115f); lineTo(386f, 130f); close()
    }, paint(0xFF9F1429.toInt()))
    canvas.drawLine(64f, 448f, 172f, 421f, paint(0xFFE3263E.toInt(), Paint.Style.STROKE, 3f))
    canvas.drawLine(354f, 75f, 450f, 43f, paint(0xFFE3263E.toInt(), Paint.Style.STROKE, 3f))
}

private fun starPath(cx: Float, cy: Float, outer: Float, inner: Float, points: Int): Path = Path().apply {
    for (i in 0 until points * 2) {
        val radius = if (i % 2 == 0) outer else inner
        val angle = -PI / 2.0 + i * PI / points
        val x = cx + cos(angle).toFloat() * radius
        val y = cy + sin(angle).toFloat() * radius
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private fun drawYellowTown(canvas: Canvas) {
    canvas.drawRect(0f, 0f, 512f, 512f, paint(0xFF59BFFF.toInt()))
    canvas.drawCircle(418f, 78f, 39f, paint(0xFFFFF2A8.toInt()))
    canvas.drawRect(0f, 185f, 512f, 350f, paint(0xFFFFD84A.toInt()))
    canvas.drawRect(0f, 319f, 512f, 512f, paint(0xFFB88716.toInt()))

    // Distant buildings and layered golden houses.
    listOf(12f to 52f, 76f to 58f, 145f to 48f, 201f to 64f, 276f to 46f, 336f to 56f, 410f to 72f, 478f to 45f)
        .forEachIndexed { index, pair ->
            val (x, width) = pair
            val height = 68f + (index % 3) * 18f
            rect(canvas, x, 292f - height, x + width, 292f, if (index % 2 == 0) 0xFFE6B927.toInt() else 0xFFFFE17A.toInt())
            rect(canvas, x + 9f, 247f - height, x + 16f, 269f - height, 0xFFFFF0B2.toInt())
        }

    drawHouse(canvas, 30f, 241f, 112f, 94f, 0xFFFFE986.toInt(), 0xFFDCA714.toInt())
    drawHouse(canvas, 173f, 226f, 131f, 109f, 0xFFFFD84D.toInt(), 0xFFB97A06.toInt())
    drawHouse(canvas, 341f, 245f, 128f, 90f, 0xFFFFEF9D.toInt(), 0xFFD49A10.toInt())

    // Trees, grassy verge and distinct yellow-brown soil layers.
    drawTree(canvas, 9f, 315f, 0xFFA98D08.toInt())
    drawTree(canvas, 151f, 326f, 0xFFB6A10D.toInt())
    drawTree(canvas, 315f, 321f, 0xFF9E8506.toInt())
    drawTree(canvas, 486f, 318f, 0xFFB6A10D.toInt())
    rect(canvas, 0f, 342f, 512f, 374f, 0xFFD3B52C.toInt())
    rect(canvas, 0f, 376f, 512f, 512f, 0xFF9E7113.toInt())

    // Perspective road, curb and center marks.
    polygon(canvas, listOf(207f to 358f, 305f to 358f, 454f to 512f, 68f to 512f), 0xFFD5A72B.toInt())
    polygon(canvas, listOf(195f to 358f, 207f to 358f, 68f to 512f, 42f to 512f), 0xFFFFE98A.toInt())
    polygon(canvas, listOf(305f to 358f, 317f to 358f, 470f to 512f, 454f to 512f), 0xFFFFE98A.toInt())
    rect(canvas, 252f, 402f, 261f, 432f, 0xFFFFF0AD.toInt())
    rect(canvas, 251f, 454f, 262f, 490f, 0xFFFFF0AD.toInt())

    // A classic rural telephone pole with wires crossing the bright sky.
    rect(canvas, 438f, 103f, 449f, 325f, 0xFF6F5108.toInt())
    rect(canvas, 405f, 128f, 478f, 137f, 0xFF76580A.toInt())
    rect(canvas, 414f, 145f, 469f, 151f, 0xFF8C6B0B.toInt())
    line(canvas, 0f, 120f, 512f, 168f, 0xFF57450B.toInt(), 3f)
    line(canvas, 0f, 148f, 512f, 199f, 0xFF735A0A.toInt(), 2f)
    canvas.drawCircle(414f, 125f, 5f, paint(0xFFFFF4C0.toInt()))
    canvas.drawCircle(471f, 125f, 5f, paint(0xFFFFF4C0.toInt()))
}

private fun drawHouse(canvas: Canvas, x: Float, y: Float, width: Float, height: Float, wall: Int, roof: Int) {
    rect(canvas, x, y, x + width, y + height, wall)
    polygon(canvas, listOf(x - 8f to y + 8f, x + width / 2f to y - 42f, x + width + 8f to y + 8f), roof)
    rect(canvas, x + width * 0.42f, y + height * 0.53f, x + width * 0.61f, y + height, 0xFF9B6D0A.toInt())
    rect(canvas, x + 15f, y + 24f, x + 38f, y + 47f, 0xFFFFF6C5.toInt())
    rect(canvas, x + width - 39f, y + 24f, x + width - 16f, y + 47f, 0xFFFFF6C5.toInt())
    line(canvas, x + 26f, y + 24f, x + 26f, y + 47f, 0xFFB07A0A.toInt(), 2f)
    line(canvas, x + width - 39f, y + 35f, x + width - 16f, y + 35f, 0xFFB07A0A.toInt(), 2f)
}

private fun drawTree(canvas: Canvas, x: Float, y: Float, foliage: Int) {
    rect(canvas, x + 17f, y - 30f, x + 27f, y + 18f, 0xFF876109.toInt())
    canvas.drawCircle(x + 22f, y - 49f, 29f, paint(foliage))
    canvas.drawCircle(x + 5f, y - 35f, 18f, paint(0xFFD8B82A.toInt()))
    canvas.drawCircle(x + 39f, y - 34f, 19f, paint(0xFFF0D34C.toInt()))
}

private fun drawBlueOcean(canvas: Canvas) {
    val water = paint(0xFF062B50.toInt()).apply {
        shader = LinearGradient(0f, 0f, 512f, 512f, 0xFF1479A5.toInt(), 0xFF03142D.toInt(), Shader.TileMode.CLAMP)
    }
    canvas.drawRect(0f, 0f, 512f, 512f, water)
    val ray = paint(0xFF8EEBFF.toInt()).apply { alpha = 24 }
    for (i in 0..5) {
        polygon(canvas, listOf(207f to 0f, (227f + i * 8f) to 0f, (390f + i * 16f) to 342f, (274f + i * 12f) to 342f), ray.color)
    }
    polygon(canvas, listOf(0f to 390f, 105f to 365f, 205f to 388f, 312f to 357f, 512f to 391f, 512f to 512f, 0f to 512f), 0xFF07547A.toInt())
    polygon(canvas, listOf(0f to 436f, 126f to 410f, 239f to 441f, 365f to 404f, 512f to 433f, 512f to 512f, 0f to 512f), 0xFF04324F.toInt())
    polygon(canvas, listOf(0f to 480f, 116f to 456f, 251f to 479f, 382f to 447f, 512f to 474f, 512f to 512f, 0f to 512f), 0xFF021B36.toInt())

    // Sea grass silhouettes frame the rising bubbles.
    for (i in 0..6) {
        val x = 22f + i * 19f
        line(canvas, x, 500f, x + (i % 2) * 18f, 410f - (i % 3) * 13f, 0xFF1AA8B0.toInt(), 5f)
    }
    for (i in 0..6) {
        val x = 389f + i * 18f
        line(canvas, x, 500f, x - (i % 2) * 14f, 405f - (i % 3) * 15f, 0xFF168C9D.toInt(), 5f)
    }

    val bubbles = listOf(
        Triple(81f, 111f, 22f), Triple(164f, 260f, 13f), Triple(280f, 93f, 17f),
        Triple(398f, 211f, 26f), Triple(326f, 311f, 10f), Triple(225f, 177f, 11f),
        Triple(468f, 82f, 12f), Triple(121f, 347f, 9f), Triple(349f, 143f, 8f)
    )
    bubbles.forEach { (x, y, radius) ->
        canvas.drawCircle(x, y, radius, paint(0xFF8FEAFF.toInt(), Paint.Style.STROKE, 3f))
        canvas.drawCircle(x - radius * 0.32f, y - radius * 0.35f, radius * 0.22f, paint(0xFFD5FAFF.toInt()))
        canvas.drawArc(RectF(x - radius * 0.56f, y - radius * 0.56f, x + radius * 0.56f, y + radius * 0.56f), 205f, 92f, false, paint(0xFFCBF8FF.toInt(), Paint.Style.STROKE, 2f))
    }
}

private fun rect(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float, color: Int) {
    canvas.drawRect(left, top, right, bottom, paint(color))
}

private fun line(canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, color: Int, width: Float) {
    canvas.drawLine(x1, y1, x2, y2, paint(color, Paint.Style.STROKE, width))
}

private fun polygon(canvas: Canvas, points: List<Pair<Float, Float>>, color: Int) {
    if (points.isEmpty()) return
    val path = Path().apply {
        moveTo(points.first().first, points.first().second)
        points.drop(1).forEach { lineTo(it.first, it.second) }
        close()
    }
    canvas.drawPath(path, paint(color))
}
