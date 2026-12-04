package com.ikram.miger

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.random.Random

/**
 * TANGKAP KOIN — permainan arkade ala MaGer: koin, tiket,
 * dan bom jatuh dari atas; geser keranjang 🧺 dengan jari
 * untuk menangkap koin sebanyak-banyaknya dalam 30 detik.
 * Menangkap 🎟️ menambah skor besar, menangkap 💣
 * mengurangi nyawa (3 nyawa). Digambar manual di Canvas.
 */
class TangkapKoinView(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    companion object {
        const val DURASI_MS = 30_000L
        private const val JEDA_MS = 33L
    }

    private data class Item(
        var x: Float,
        var y: Float,
        var kecepatan: Float,
        val jenis: Int // 0 koin, 1 tiket, 2 bom
    )

    private val handler = Handler(Looper.getMainLooper())
    private val items = mutableListOf<Item>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }

    var skor: Int = 0
        private set
    var nyawa: Int = 3
        private set
    var tiketTertangkap: Int = 0
        private set
    var sisaMs: Long = DURASI_MS
        private set
    var berjalan: Boolean = false
        private set

    private var keranjangX: Float = -1f
    private var targetX: Float = -1f
    private var sejakSpawn: Long = 0L

    /** Dipanggil tiap skor/nyawa/waktu berubah (untuk HUD). */
    var onBerubah: (() -> Unit)? = null

    /** Dipanggil sekali saat permainan berakhir. */
    var onSelesai: (() -> Unit)? = null

    private val putaran = object : Runnable {
        override fun run() {
            if (!berjalan) return
            langkah()
            handler.postDelayed(this, JEDA_MS)
        }
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density

    fun mulai() {
        items.clear()
        skor = 0
        nyawa = 3
        tiketTertangkap = 0
        sisaMs = DURASI_MS
        sejakSpawn = 0L
        keranjangX = width / 2f
        targetX = keranjangX
        berjalan = true
        handler.removeCallbacks(putaran)
        handler.post(putaran)
        onBerubah?.invoke()
        invalidate()
    }

    fun berhenti() {
        berjalan = false
        handler.removeCallbacks(putaran)
    }

    private fun langkah() {
        sisaMs -= JEDA_MS
        sejakSpawn += JEDA_MS
        // Lahirkan item baru ± tiap 460 ms.
        if (sejakSpawn >= 460L) {
            sejakSpawn = 0L
            lahirkan()
        }
        // Keranjang mengejar jari dengan halus.
        if (targetX >= 0f && keranjangX >= 0f) {
            keranjangX += (targetX - keranjangX) * 0.4f
        }
        val yKeranjang = height - dp(64f)
        val iter = items.iterator()
        while (iter.hasNext()) {
            val it = iter.next()
            it.y += it.kecepatan
            val tertangkap = it.y >= yKeranjang - dp(26f) &&
                it.y <= yKeranjang + dp(16f) &&
                abs(it.x - keranjangX) <= dp(54f)
            if (tertangkap) {
                when (it.jenis) {
                    0 -> skor += 1
                    1 -> {
                        skor += 5
                        tiketTertangkap++
                    }
                    else -> nyawa--
                }
                iter.remove()
                onBerubah?.invoke()
            } else if (it.y > height + dp(30f)) {
                iter.remove()
            }
        }
        invalidate()
        if (sisaMs <= 0L || nyawa <= 0) {
            berhenti()
            onSelesai?.invoke()
        }
    }

    private fun lahirkan() {
        if (width <= 0) return
        val lempar = Random.nextFloat()
        val jenis = when {
            lempar < 0.08f -> 1
            lempar < 0.28f -> 2
            else -> 0
        }
        // Makin lama makin cepat.
        val faktor = 1f + (DURASI_MS - sisaMs).toFloat() / DURASI_MS * 0.7f
        val kecepatan = dp(2.1f + Random.nextFloat() * 1.4f) * faktor
        val x = dp(24f) + Random.nextFloat() * (width - dp(48f))
        items.add(Item(x, -dp(20f), kecepatan, jenis))
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN ||
            event.action == MotionEvent.ACTION_MOVE
        ) {
            targetX = event.x
            return true
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (keranjangX < 0f) keranjangX = width / 2f
        // Garis lantai.
        paint.style = Paint.Style.STROKE
        paint.color = 0xFF5B21B6.toInt()
        paint.strokeWidth = dp(2f)
        val yLantai = height - dp(28f)
        canvas.drawLine(dp(10f), yLantai, width - dp(10f), yLantai, paint)
        paint.style = Paint.Style.FILL
        // Item jatuh.
        paint.textSize = dp(27f)
        for (it in items) {
            val emoji = when (it.jenis) {
                0 -> "🪙"
                1 -> "🎟️"
                else -> "💣"
            }
            canvas.drawText(emoji, it.x, it.y, paint)
        }
        // Keranjang.
        paint.textSize = dp(52f)
        canvas.drawText("🧺", keranjangX, height - dp(34f), paint)
    }
}
