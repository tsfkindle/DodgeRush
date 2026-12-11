package com.dodgerush.game

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** The whole game: drag left/right to dodge falling blocks. Score rises with time. */
class GameView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    interface Listener {
        fun onGameOver(score: Int)
    }

    var listener: Listener? = null

    private class Block(var x: Float, var y: Float, val size: Float, val speedMul: Float, val color: Int)

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val blocks = mutableListOf<Block>()
    private val colors = intArrayOf(
        Color.parseColor("#F43F5E"), Color.parseColor("#F59E0B"), Color.parseColor("#A78BFA")
    )
    private val rect = RectF()

    private var playerX = 0f
    private var spawnTimer = 0f
    private var elapsed = 0f
    private var score = 0f
    private var running = false
    private var lastNanos = 0L
    var best = 0

    val isRunning: Boolean get() = running

    val currentScore: Int get() = score.toInt()

    private val playerRadius: Float get() = width * 0.045f
    private val playerY: Float get() = height * 0.85f

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        playerX = w / 2f
    }

    fun startNew() {
        blocks.clear()
        spawnTimer = 0f
        elapsed = 0f
        score = 0f
        playerX = width / 2f
        resume()
    }

    /** Used after a rewarded ad: keep score, clear the screen, keep playing. */
    fun continueAfterReward() {
        blocks.clear()
        spawnTimer = 0f
        resume()
    }

    private fun resume() {
        running = true
        lastNanos = 0L
        postInvalidateOnAnimation()
    }

    fun pause() {
        running = false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (running) {
            playerX = event.x.coerceIn(playerRadius, width - playerRadius)
        }
        return true
    }

    private fun update(dt: Float) {
        elapsed += dt
        score += dt * 10f

        // Difficulty ramps up over time.
        val fallSpeed = height * (0.45f + min(elapsed, 90f) * 0.012f)
        val spawnEvery = max(0.28f, 0.8f - elapsed * 0.01f)

        spawnTimer -= dt
        if (spawnTimer <= 0f) {
            spawnTimer = spawnEvery
            val size = width * (0.08f + Random.nextFloat() * 0.10f)
            blocks.add(
                Block(
                    x = Random.nextFloat() * (width - size),
                    y = -size,
                    size = size,
                    speedMul = 0.8f + Random.nextFloat() * 0.6f,
                    color = colors[Random.nextInt(colors.size)]
                )
            )
        }

        val it = blocks.iterator()
        while (it.hasNext()) {
            val b = it.next()
            b.y += fallSpeed * b.speedMul * dt
            if (b.y > height + b.size) {
                it.remove()
                continue
            }
            if (hits(b)) {
                gameOver()
                return
            }
        }
    }

    private fun hits(b: Block): Boolean {
        // circle vs rectangle
        val cx = playerX.coerceIn(b.x, b.x + b.size)
        val cy = playerY.coerceIn(b.y, b.y + b.size)
        val dx = playerX - cx
        val dy = playerY - cy
        val r = playerRadius * 0.9f
        return dx * dx + dy * dy < r * r
    }

    private fun gameOver() {
        running = false
        val finalScore = score.toInt()
        if (finalScore > best) best = finalScore
        listener?.onGameOver(finalScore)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return

        if (running) {
            val now = System.nanoTime()
            val dt = if (lastNanos == 0L) 0f else min((now - lastNanos) / 1_000_000_000f, 0.05f)
            lastNanos = now
            update(dt)
        }

        canvas.drawColor(Color.parseColor("#0F172A"))

        for (b in blocks) {
            paint.color = b.color
            rect.set(b.x, b.y, b.x + b.size, b.y + b.size)
            canvas.drawRoundRect(rect, 10f, 10f, paint)
        }

        paint.color = Color.parseColor("#22D3EE")
        canvas.drawCircle(playerX, playerY, playerRadius, paint)

        paint.color = Color.WHITE
        paint.textSize = width * 0.06f
        canvas.drawText("Score ${score.toInt()}", 24f, paint.textSize + 16f, paint)
        paint.textSize = width * 0.04f
        paint.color = Color.parseColor("#94A3B8")
        canvas.drawText("Best $best", 24f, paint.textSize * 2.6f + 16f, paint)

        if (running) postInvalidateOnAnimation()
    }
}
