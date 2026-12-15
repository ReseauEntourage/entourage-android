package social.entourage.android.home

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.Choreographer
import android.view.View
import kotlin.math.sin
import kotlin.random.Random

/**
 * Un confetti : tout est exprimé en fractions de l'écran et en secondes, pour rester testable sans Android.
 */
data class ConfettiParticle(
    val xFraction: Float,
    val delaySeconds: Float,
    /** Hauteurs d'écran parcourues par seconde. */
    val fallSpeed: Float,
    val swayFraction: Float,
    val swayFrequency: Float,
    val phase: Float,
    val widthDp: Float,
    val heightDp: Float,
    val spinDegreesPerSecond: Float,
    val color: Int,
)

/**
 * Pluie de confettis en [repeats] passages : chaque confetti retombe du haut dès qu'il est sorti par le bas,
 * puis la pluie s'arrête après le dernier passage pour laisser lire le texte.
 */
class ConfettiField(
    count: Int = 70,
    seed: Long = 7L,
    val colors: IntArray = DEFAULT_COLORS,
    val repeats: Int = DEFAULT_REPEATS,
) {

    val particles: List<ConfettiParticle>

    init {
        val random = Random(seed)
        particles = List(count) {
            ConfettiParticle(
                xFraction = random.nextFloat(),
                delaySeconds = random.nextFloat() * 1.2f,
                fallSpeed = 0.25f + random.nextFloat() * 0.2f,
                swayFraction = 0.01f + random.nextFloat() * 0.03f,
                swayFrequency = 1.5f + random.nextFloat() * 2.5f,
                phase = random.nextFloat() * 6.28f,
                widthDp = 6f + random.nextFloat() * 5f,
                heightDp = 10f + random.nextFloat() * 8f,
                spinDegreesPerSecond = (random.nextFloat() - 0.5f) * 540f,
                color = colors[random.nextInt(colors.size)],
            )
        }
    }

    /** Durée d'une chute complète d'un confetti, de l'entrée en haut à la sortie en bas. */
    fun periodSeconds(particle: ConfettiParticle): Float = (END_Y - START_Y) / particle.fallSpeed

    /** Durée totale de la pluie : le dernier confetti a terminé son dernier passage. */
    val totalSeconds: Float
        get() = particles.maxOf { it.delaySeconds + periodSeconds(it) * repeats }

    /**
     * Position verticale en fraction de la hauteur de l'écran : négative avant l'entrée du confetti (son retard),
     * puis la chute recommence en haut à chaque fois qu'il sort par le bas, [repeats] fois en tout.
     * Une fois les passages terminés, le confetti reste hors de l'écran (en bas).
     */
    fun yFraction(particle: ConfettiParticle, seconds: Float): Float {
        val elapsed = seconds - particle.delaySeconds
        if (elapsed < 0f) return START_Y
        val period = periodSeconds(particle)
        if (elapsed >= period * repeats) return END_Y
        return START_Y + particle.fallSpeed * (elapsed % period)
    }

    companion object {
        const val START_Y = -0.05f
        const val END_Y = 1.05f
        const val DEFAULT_REPEATS = 1
        val DEFAULT_COLORS = intArrayOf(
            0xFFFF9437.toInt(), // orange Entourage
            0xFFFFCC00.toInt(),
            0xFF34C759.toInt(),
            0xFFFF2D55.toInt(),
            0xFF007AFF.toInt(),
        )
    }
}

/**
 * Vue transparente qui dessine les confettis par-dessus l'écran, sans toucher aux clics.
 * L'animation est pilotée par l'horloge (pas par ValueAnimator) : c'est l'appelant qui décide
 * de ne pas la lancer quand l'utilisateur a réduit les animations.
 */
class ConfettiView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private val field = ConfettiField()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var startNanos = 0L
    private var running = false

    /** Redessin à chaque image tant que la vue est affichée (invalider depuis onDraw ne relance pas le dessin). */
    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!running) return
            invalidate()
            val seconds = (System.nanoTime() - startNanos) / 1_000_000_000f
            if (seconds >= field.totalSeconds) {
                // Pluie terminée : on s'arrête, la vue reste vide
                running = false
                return
            }
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun start() {
        startNanos = System.nanoTime()
        running = true
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    override fun onDetachedFromWindow() {
        running = false
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        if (!running) return
        val seconds = (System.nanoTime() - startNanos) / 1_000_000_000f
        val density = resources.displayMetrics.density
        val w = width.toFloat()
        val h = height.toFloat()
        for (p in field.particles) {
            if (seconds < p.delaySeconds) continue
            val y = field.yFraction(p, seconds) * h
            if (y < -p.heightDp * density || y > h + p.heightDp * density) continue
            val x = p.xFraction * w + sin(p.phase + seconds * p.swayFrequency) * p.swayFraction * w
            paint.color = p.color
            val halfW = p.widthDp * density / 2f
            val halfH = p.heightDp * density / 2f
            canvas.save()
            canvas.translate(x, y)
            canvas.rotate(p.spinDegreesPerSecond * (seconds - p.delaySeconds))
            rect.set(-halfW, -halfH, halfW, halfH)
            canvas.drawRoundRect(rect, 2f * density, 2f * density, paint)
            canvas.restore()
        }
    }
}
