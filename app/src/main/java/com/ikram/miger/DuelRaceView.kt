package com.ikram.miger

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.View
import kotlin.random.Random

/**
 * BALAPAN KETUK — arena duel 1 vs 1 ala MaGer: kamu (🏃)
 * dan bot (🤖) berlomba ke garis finis 🏁 di lintasannya
 * masing-masing. Ketuk tombol secepat-cepatnya untuk
 * berlari; bot berlari dengan kecepatan sesuai tingkat.
 * Digambar manual di Canvas.
 */
class DuelRaceView(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    companion object {
        private const val JEDA_MS = 100L
        private const val BATAS_MS = 25_000L
    }

    private val handler = Handler(Looper.getMainLooper())
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    var progresKamu: Float = 0f
        private set
    var progresBot: Float = 0f
        private set
    var berjalan: Boolean = false
        private set

    /** Langkah bot per 100 ms (diatur tingkat kesulitan). */
    var kecepatanBot: Float = 0.008f

    private var sisaMs: Long = BATAS_MS

    /** Hasil: 1 = kamu menang, 0 = seri, -1 = bot menang. */
    var onSelesai: ((Int) -> Unit)? = null
    var onBerubah: (() -> Unit)? = null

    private val putaran = object : Runnable {
        override fun run() {
            if (!berjalan) return
            langkahBot()
            if (berjalan) handler.postDelayed(this, JEDA_MS)
        }
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density

    fun siapkan(kecepatan: Float) {
        berhenti()
        kecepatanBot = kecepatan
        progresKamu = 0f
        progresBot = 0f
        sisaMs = BATAS_MS
        invalidate()
    }

    fun mulai() {
        berjalan = true
        handler.removeCallbacks(putaran)
        handler.postDelayed(putaran, JEDA_MS)
    }

    fun berhenti() {
        berjalan = false
        handler.removeCallbacks(putaran)
    }

    /** Satu ketukan pemain: maju selangkah acak kecil. */
    fun tapPemain() {
        if (!berjalan) return
        progresKamu += 0.011f + Random.nextFloat() * 0.007f
        onBerubah?.invoke()
        invalidate()
        if (progresKamu >= 1f) {
            progresKamu = 1f
            akhiri(1)
        }
    }

    private fun langkahBot() {
        sisaMs -= JEDA_MS
        var langkah = kecepatanBot * (0.8f + Random.nextFloat() * 0.5f)
        if (Random.nextFloat() < 0.10f) langkah *= 1.8f // bot ngegas
        progresBot += langkah
        onBerubah?.invoke()
        invalidate()
        when {
            progresBot >= 1f -> {
                progresBot = 1f
                akhiri(-1)
            }
            sisaMs <= 0L -> {
                val selisih = progresKamu - progresBot
                akhiri(
                    when {
                        selisih > 0.005f -> 1
                        selisih < -0.005f -> -1
                        else -> 0
                    }
                )
            }
        }
    }

    private fun akhiri(hasil: Int) {
        if (!berjalan) return
        berhenti()
        onSelesai?.invoke(hasil)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val xAwal = dp(52f)
        val xAkhir = width - dp(44f)
        val yBot = height * 0.34f
        val yKamu = height * 0.74f
        // Garis lintasan.
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(3f)
        paint.color = 0xFF5B21B6.toInt()
        canvas.drawLine(xAwal, yBot, xAkhir, yBot, paint)
        canvas.drawLine(xAwal, yKamu, xAkhir, yKamu, paint)
        paint.style = Paint.Style.FILL
        // Label dan bendera finis.
        paint.textAlign = Paint.Align.LEFT
        paint.textSize = dp(13f)
        paint.color = 0xFFCDBFF5.toInt()
        canvas.drawText("BOT", dp(8f), yBot - dp(16f), paint)
        canvas.drawText("KAMU", dp(8f), yKamu - dp(16f), paint)
        paint.textSize = dp(26f)
        canvas.drawText("🏁", xAkhir - dp(4f), yBot + dp(8f), paint)
        canvas.drawText("🏁", xAkhir - dp(4f), yKamu + dp(8f), paint)
        // Pelari.
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = dp(38f)
        val xBot = xAwal + (xAkhir - xAwal) * progresBot
        val xKamu = xAwal + (xAkhir - xAwal) * progresKamu
        canvas.drawText("🤖", xBot, yBot - dp(8f), paint)
        canvas.drawText("🏃", xKamu, yKamu - dp(8f), paint)
    }
}
