package com.dodgerush.game

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import java.util.Collections
import java.util.Random
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Color-sort puzzle. Tap a tube, then tap another tube to pour the top color into it.
 * Fill every tube with a single color to finish the level.
 */
class GameView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    interface Listener {
        fun onLevelComplete(level: Int, moves: Int, colors: Int)
    }

    var listener: Listener? = null
    var sound: Sound? = null

    var level = 1
        private set
    var moves = 0
        private set
    var colorCount = 3
        private set

    val canAddTube: Boolean get() = !extraTubeUsed && !won && !pouring

    private companion object {
        const val CAP = 4
        const val POUR_TIME = 1.0f
        const val MAX_TUBES = 16
    }

    private class Bubble(var x: Float, var y: Float, val r: Float, val speed: Float, val alpha: Int)
    private class Piece(var x: Float, var y: Float, var vx: Float, var vy: Float, val color: Int, val size: Float)

    private val liquid = intArrayOf(
        Color.parseColor("#FF6B6B"), Color.parseColor("#FFA94D"), Color.parseColor("#FFE066"),
        Color.parseColor("#A9E34B"), Color.parseColor("#38D9A9"), Color.parseColor("#3BC9DB"),
        Color.parseColor("#4D96FF"), Color.parseColor("#9775FA"), Color.parseColor("#F783AC"),
        Color.parseColor("#C69C6D"), Color.parseColor("#E9ECEF"), Color.parseColor("#20A39E")
    )

    private val backgrounds = arrayOf(
        intArrayOf(Color.parseColor("#5B86E5"), Color.parseColor("#36D1DC")),
        intArrayOf(Color.parseColor("#8E2DE2"), Color.parseColor("#4A00E0")),
        intArrayOf(Color.parseColor("#11998E"), Color.parseColor("#2C7A5B")),
        intArrayOf(Color.parseColor("#2193B0"), Color.parseColor("#4A8FB5")),
        intArrayOf(Color.parseColor("#614385"), Color.parseColor("#516395")),
        intArrayOf(Color.parseColor("#DA4453"), Color.parseColor("#89216B")),
        intArrayOf(Color.parseColor("#0F2027"), Color.parseColor("#2C5364")),
        intArrayOf(Color.parseColor("#4568DC"), Color.parseColor("#B06AB3"))
    )

    // ---- game state ----
    private var tubes = ArrayList<ArrayList<Int>>()
    private val undoStack = ArrayList<List<ArrayList<Int>>>()
    private var selected = -1
    private val lift = FloatArray(MAX_TUBES)
    private var extraTubeUsed = false
    private var won = false
    private var winTimer = 0f

    private var pouring = false
    private var pFrom = 0
    private var pTo = 0
    private var pCount = 0
    private var pColor = 0
    private var pT = 0f

    private var running = false
    private var lastNanos = 0L

    // ---- layout ----
    private val cx = FloatArray(MAX_TUBES)
    private val cy = FloatArray(MAX_TUBES)
    private var tubeW = 0f
    private var tubeH = 0f
    private var segH = 0f
    private var pad = 0f
    private var liftPx = 0f
    private var cellW = 0f
    private var cellH = 0f

    // ---- drawing helpers ----
    private val rnd = Random()
    private val bubbles = ArrayList<Bubble>()
    private val confetti = ArrayList<Piece>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bgPaint = Paint()
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        color = Color.WHITE
        typeface = Typeface.DEFAULT_BOLD
    }
    private val bodyPath = Path()
    private val rect = RectF()
    private var bgKey = -1

    // =====================================================================
    // Level setup
    // =====================================================================

    fun startLevel(n: Int) {
        level = max(1, n)
        colorCount = min(3 + (level - 1) / 2, 11)
        val r = Random(level * 7919L + 17L)
        var attempt = 0
        do {
            val pool = ArrayList<Int>()
            for (c in 0 until colorCount) {
                for (k in 0 until CAP) pool.add(c)
            }
            Collections.shuffle(pool, r)
            tubes = ArrayList()
            for (i in 0 until colorCount) {
                tubes.add(ArrayList(pool.subList(i * CAP, (i + 1) * CAP)))
            }
            attempt++
        } while (tubes.any { isComplete(it) } && attempt < 50)
        tubes.add(ArrayList())
        tubes.add(ArrayList())

        undoStack.clear()
        moves = 0
        selected = -1
        extraTubeUsed = false
        won = false
        winTimer = 0f
        pouring = false
        confetti.clear()
        for (i in lift.indices) lift[i] = 0f
        layout()
        invalidate()
    }

    fun restart() = startLevel(level)

    fun addExtraTube() {
        if (!canAddTube) return
        tubes.add(ArrayList())
        extraTubeUsed = true
        layout()
    }

    fun undo() {
        if (pouring || won || undoStack.isEmpty()) return
        val snap = undoStack.removeAt(undoStack.size - 1)
        val restored = ArrayList(snap.map { ArrayList(it) })
        while (restored.size < tubes.size) restored.add(ArrayList())
        tubes = restored
        moves = max(0, moves - 1)
        selected = -1
        sound?.play(R.raw.sfx_select, 0.6f)
    }

    fun setRunning(r: Boolean) {
        running = r
        lastNanos = 0L
        if (r) invalidate()
    }

    private fun isComplete(t: List<Int>): Boolean {
        if (t.size != CAP) return false
        for (v in t) if (v != t[0]) return false
        return true
    }

    private fun pourCount(from: Int, to: Int): Int {
        if (from == to) return 0
        val f = tubes[from]
        val t = tubes[to]
        if (f.isEmpty() || t.size >= CAP || isComplete(f)) return 0
        val c = f[f.size - 1]
        if (t.isNotEmpty() && t[t.size - 1] != c) return 0
        var run = 0
        for (i in f.indices.reversed()) {
            if (f[i] == c) run++ else break
        }
        // pointless: moving a whole single-color tube into an empty tube
        if (t.isEmpty() && run == f.size) return 0
        return min(run, CAP - t.size)
    }

    // =====================================================================
    // Layout
    // =====================================================================

    private fun layout() {
        if (width == 0 || height == 0 || tubes.isEmpty()) return
        val total = tubes.size
        val rows = when {
            total <= 3 -> 1
            total <= 8 -> 2
            else -> 3
        }
        val cols = (total + rows - 1) / rows
        val topPad = height * 0.17f
        val areaH = height - topPad - height * 0.02f
        cellW = width.toFloat() / cols
        cellH = areaH / rows

        tubeW = min(cellW * 0.56f, cellH * 0.30f)
        segH = min(tubeW * 0.95f, cellH * 0.72f / CAP)
        pad = segH * 0.12f
        tubeH = CAP * segH + pad * 2f
        liftPx = max(0f, (cellH - tubeH) * 0.5f * 0.85f)

        for (i in 0 until total) {
            val row = i / cols
            val col = i % cols
            val inRow = min(cols, total - row * cols)
            val startX = (width - inRow * cellW) / 2f
            cx[i] = startX + (col + 0.5f) * cellW
            cy[i] = topPad + (row + 0.5f) * cellH
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        bubbles.clear()
        for (i in 0 until 16) {
            bubbles.add(
                Bubble(
                    rnd.nextFloat() * w, rnd.nextFloat() * h,
                    w * (0.01f + rnd.nextFloat() * 0.035f),
                    h * (0.02f + rnd.nextFloat() * 0.04f),
                    20 + rnd.nextInt(40)
                )
            )
        }
        bgKey = -1
        layout()
    }

    // =====================================================================
    // Input
    // =====================================================================

    private fun hit(x: Float, y: Float): Int {
        for (i in tubes.indices) {
            if (abs(x - cx[i]) <= cellW / 2f && abs(y - cy[i]) <= cellH / 2f) return i
        }
        return -1
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action != MotionEvent.ACTION_DOWN) return true
        if (pouring || won || tubes.isEmpty()) return true
        val i = hit(e.x, e.y)
        if (i < 0) {
            selected = -1
            return true
        }
        val tube = tubes[i]
        if (selected == -1) {
            if (tube.isNotEmpty() && !isComplete(tube)) {
                selected = i
                sound?.play(R.raw.sfx_select)
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            } else {
                sound?.play(R.raw.sfx_error, 0.5f)
            }
        } else if (selected == i) {
            selected = -1
            sound?.play(R.raw.sfx_select, 0.6f)
        } else {
            val n = pourCount(selected, i)
            if (n > 0) {
                startPour(selected, i, n)
            } else if (tube.isNotEmpty() && !isComplete(tube)) {
                selected = i
                sound?.play(R.raw.sfx_select)
            } else {
                selected = -1
                sound?.play(R.raw.sfx_error, 0.5f)
            }
        }
        return true
    }

    private fun startPour(from: Int, to: Int, n: Int) {
        undoStack.add(tubes.map { ArrayList(it) })
        if (undoStack.size > 60) undoStack.removeAt(0)
        pFrom = from
        pTo = to
        pCount = n
        pColor = tubes[from][tubes[from].size - 1]
        pT = 0f
        pouring = true
        sound?.play(R.raw.sfx_pour, 0.8f)
    }

    private fun finishPour() {
        for (k in 0 until pCount) {
            tubes[pFrom].removeAt(tubes[pFrom].size - 1)
            tubes[pTo].add(pColor)
        }
        pouring = false
        selected = -1
        moves++
        if (tubes.all { it.isEmpty() || isComplete(it) }) {
            won = true
            winTimer = 1.5f
            spawnConfetti()
            sound?.play(R.raw.sfx_win)
        } else if (isComplete(tubes[pTo])) {
            sound?.play(R.raw.sfx_done, 0.8f)
        }
    }

    private fun spawnConfetti() {
        confetti.clear()
        for (i in 0 until 90) {
            confetti.add(
                Piece(
                    rnd.nextFloat() * width, -rnd.nextFloat() * height * 0.3f,
                    (rnd.nextFloat() - 0.5f) * width * 0.2f,
                    height * (0.15f + rnd.nextFloat() * 0.25f),
                    liquid[rnd.nextInt(liquid.size)],
                    width * (0.012f + rnd.nextFloat() * 0.015f)
                )
            )
        }
    }

    // =====================================================================
    // Update + draw
    // =====================================================================

    private fun ease(x: Float): Float {
        val c = max(0f, min(1f, x))
        return c * c * (3f - 2f * c)
    }

    private fun update(dt: Float) {
        for (i in tubes.indices) {
            val target = if (i == selected) 1f else 0f
            lift[i] += (target - lift[i]) * min(1f, dt * 14f)
        }
        if (pouring) {
            pT += dt / POUR_TIME
            if (pT >= 1f) finishPour()
        }
        for (b in bubbles) {
            b.y -= b.speed * dt
            if (b.y < -b.r) {
                b.y = height + b.r
                b.x = rnd.nextFloat() * width
            }
        }
        for (c in confetti) {
            c.vy += height * 0.25f * dt
            c.x += c.vx * dt
            c.y += c.vy * dt
        }
        if (won && winTimer > 0f) {
            winTimer -= dt
            if (winTimer <= 0f) listener?.onLevelComplete(level, moves, colorCount)
        }
    }

    private fun ensureBackground() {
        val idx = (level - 1) % backgrounds.size
        val key = idx * 100000 + height
        if (key != bgKey) {
            bgKey = key
            val c = backgrounds[idx]
            bgPaint.shader = LinearGradient(0f, 0f, 0f, height.toFloat(), c[0], c[1], Shader.TileMode.CLAMP)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return

        val now = System.nanoTime()
        val dt = if (lastNanos == 0L) 0f else min((now - lastNanos) / 1_000_000_000f, 0.05f)
        lastNanos = now
        update(dt)

        ensureBackground()
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        paint.style = Paint.Style.FILL
        for (b in bubbles) {
            paint.color = Color.argb(b.alpha, 255, 255, 255)
            canvas.drawCircle(b.x, b.y, b.r, paint)
        }

        for (i in tubes.indices) {
            if (pouring && (i == pFrom || i == pTo)) continue
            val topY = cy[i] - tubeH / 2f - lift[i] * liftPx
            drawTube(canvas, cx[i], topY, segsOf(i), isComplete(tubes[i]))
        }
        if (pouring) drawPour(canvas)

        // confetti
        paint.style = Paint.Style.FILL
        for (c in confetti) {
            paint.color = c.color
            canvas.drawRect(c.x, c.y, c.x + c.size, c.y + c.size * 0.6f, paint)
        }

        // texts
        textPaint.setShadowLayer(6f, 0f, 2f, Color.argb(110, 0, 0, 0))
        textPaint.color = Color.WHITE
        textPaint.textSize = width * 0.085f
        canvas.drawText("Level $level", width / 2f, height * 0.075f, textPaint)
        textPaint.textSize = width * 0.04f
        textPaint.color = Color.argb(220, 255, 255, 255)
        canvas.drawText("Moves: $moves", width / 2f, height * 0.075f + width * 0.065f, textPaint)
        if (level == 1 && moves == 0 && !won) {
            textPaint.textSize = width * 0.04f
            canvas.drawText("Tap a tube, then tap another to pour", width / 2f, height * 0.14f, textPaint)
        }

        if (running) postInvalidateOnAnimation()
    }

    private fun segsOf(i: Int): ArrayList<Pair<Int, Float>> {
        val list = ArrayList<Pair<Int, Float>>()
        for (c in tubes[i]) list.add(Pair(c, 1f))
        return list
    }

    private fun drawPour(canvas: Canvas) {
        val t = pT
        val kIn = ease(t / 0.25f)
        val kOut = ease((t - 0.8f) / 0.2f)
        val k = kIn * (1f - kOut)
        val p = ease((t - 0.25f) / 0.55f)
        val dir = if (cx[pTo] >= cx[pFrom]) 1f else -1f
        val maxAngle = 16f
        val angle = dir * maxAngle * k
        val rad = Math.toRadians(angle.toDouble()).toFloat()
        val half = tubeW / 2f
        val maxRad = Math.toRadians(maxAngle.toDouble()).toFloat()

        val destTop = cy[pTo] - tubeH / 2f
        val lipX = cx[pTo] - dir * tubeW * 0.12f
        val lipY = destTop - segH * 0.45f
        val tgtX = lipX - dir * half * cos(maxRad)
        val tgtY = lipY - half * sin(maxRad)
        val startX = cx[pFrom]
        val startY = cy[pFrom] - tubeH / 2f - liftPx

        val pivotX = startX + (tgtX - startX) * k
        val pivotY = startY + (tgtY - startY) * k

        // destination tube gets filled
        val destSegs = segsOf(pTo)
        destSegs.add(Pair(pColor, pCount * p))
        // redraw destination on top of the earlier plain draw
        drawTube(canvas, cx[pTo], destTop, destSegs, false)

        // source tube
        val src = tubes[pFrom]
        val srcSegs = ArrayList<Pair<Int, Float>>()
        for (i in 0 until src.size - pCount) srcSegs.add(Pair(src[i], 1f))
        srcSegs.add(Pair(pColor, pCount * (1f - p)))

        canvas.save()
        canvas.rotate(angle, pivotX, pivotY)
        drawTube(canvas, pivotX, pivotY, srcSegs, false)
        canvas.restore()

        // stream of liquid
        if (t > 0.27f && t < 0.84f) {
            val lx = pivotX + dir * half * cos(rad)
            val ly = pivotY + half * sin(abs(rad))
            val destInnerBottom = destTop + tubeH - pad
            val surface = destInnerBottom - (tubes[pTo].size + pCount * p) * segH
            if (surface > ly) {
                paint.style = Paint.Style.STROKE
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeWidth = tubeW * 0.14f
                paint.color = liquid[pColor]
                canvas.drawLine(lx, ly, lx, surface, paint)
                paint.style = Paint.Style.FILL
                paint.strokeCap = Paint.Cap.BUTT
            }
        }
    }

    private fun drawTube(canvas: Canvas, cxx: Float, topY: Float, segs: List<Pair<Int, Float>>, complete: Boolean) {
        val w = tubeW
        val left = cxx - w / 2f
        val right = cxx + w / 2f
        val bottom = topY + tubeH

        // soft shadow
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(38, 0, 0, 0)
        rect.set(left, bottom - w * 0.08f, right, bottom + w * 0.16f)
        canvas.drawOval(rect, paint)

        rect.set(left, topY, right, bottom)
        bodyPath.reset()
        val rt = w * 0.08f
        val rb = w * 0.5f
        bodyPath.addRoundRect(rect, floatArrayOf(rt, rt, rt, rt, rb, rb, rb, rb), Path.Direction.CW)

        // glass fill
        paint.color = Color.argb(40, 255, 255, 255)
        canvas.drawPath(bodyPath, paint)

        // liquid
        canvas.save()
        canvas.clipPath(bodyPath)
        var y = bottom - pad
        for (s in segs) {
            val sh = s.second * segH
            if (sh <= 0.5f) continue
            paint.color = liquid[s.first]
            canvas.drawRect(left, y - sh, right, y, paint)
            y -= sh
        }
        if (y < bottom - pad - 1f) {
            // shading + highlights over the whole liquid column
            paint.color = Color.argb(45, 0, 0, 0)
            canvas.drawRect(right - w * 0.22f, y, right, bottom, paint)
            paint.color = Color.argb(80, 255, 255, 255)
            canvas.drawRect(left + w * 0.12f, y + 2f, left + w * 0.26f, bottom - w * 0.35f, paint)
            // surface line
            paint.color = Color.argb(110, 255, 255, 255)
            canvas.drawRect(left, y - 1.5f, right, y + 2.5f, paint)
        }
        canvas.restore()

        // glass outline
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = max(2f, w * 0.04f)
        paint.color = if (complete) Color.parseColor("#FFE066") else Color.argb(170, 255, 255, 255)
        canvas.drawPath(bodyPath, paint)
        paint.style = Paint.Style.FILL

        // glass shine
        paint.color = Color.argb(60, 255, 255, 255)
        rect.set(left + w * 0.1f, topY + tubeH * 0.08f, left + w * 0.18f, topY + tubeH * 0.55f)
        canvas.drawRoundRect(rect, w * 0.04f, w * 0.04f, paint)
    }
}
