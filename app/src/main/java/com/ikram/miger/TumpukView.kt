package com.ikram.miger

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * TUMPUK BALOK — permainan susun balok ala MaGer: balok
 * berjalan bolak-balik di atas tumpukan; ketuk layar untuk
 * menjatuhkannya. Bagian yang menggantung terpotong, jadi
 * tumpukan makin sempit. Jatuhan pas di tengah = SEMPURNA
 * (lebar utuh + bonus). Digambar manual di Canvas.
 */
class TumpukView(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    companion object {
        private const val JEDA_MS = 33L
        private val WARNA = listOf(
            0xFF9D6BFF.toInt(), 0xFF60A5FA.toInt(), 0xFF34D399.toInt(),
            0xFFFFC93D.toInt(), 0xFFFF7A9C.toInt(), 0xFF4DD0E1.toInt()
        )
    }

    private data class Balok(var kiri: Float, val lebar: Float)

    private val handler = Handler(Looper.getMainLooper())
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tumpukan = mutableListOf<Balok>()

    var jumlahBalok: Int = 0
        private set
    var sempurna: Int = 0
        private set
    var berjalan: Boolean = false
        private set

    private var gerakKiri: Float = 0f
    private var gerakLebar: Float = 0f
    private var arah: Float = 1f
    private var kecepatan: Float = 0f
    private var kilauSempurna: Int = 0

    var onBerubah: (() -> Unit)? = null
    var onSelesai: (() -> Unit)? = null

    private val putaran = object : Runnable {
        override fun run() {
            if (!berjalan) return
            langkah()
            handler.postDelayed(this, JEDA_MS)
        }
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density
    private fun tinggiBalok(): Float = dp(26f)
    private fun yDasar(): Float = height - dp(46f)

    fun mulai() {
        tumpukan.clear()
        jumlahBalok = 0
        sempurna = 0
        kilauSempurna = 0
        berjalan = true
        siapkanBalokBaru(lebarAwal())
        handler.removeCallbacks(putaran)
        handler.post(putaran)
        onBerubah?.invoke()
        invalidate()
    }

    fun berhenti() {
        berjalan = false
        handler.removeCallbacks(putaran)
    }

    /** Akhiri sekarang dan ambil hadiah sesuai tumpukan. */
    fun akhiri() {
        if (!berjalan) return
        berhenti()
        onSelesai?.invoke()
    }

    private fun lebarAwal(): Float = min(dp(190f), width * 0.6f)

    private fun siapkanBalokBaru(lebar: Float) {
        gerakLebar = lebar
        gerakKiri = dp(6f)
        arah = 1f
        kecepatan = dp(3.1f + jumlahBalok * 0.28f)
    }

    private fun langkah() {
        gerakKiri += arah * kecepatan
        val maksKanan = width - gerakLebar - dp(6f)
        if (gerakKiri >= maksKanan) {
            gerakKiri = maksKanan
            arah = -1f
        } else if (gerakKiri <= dp(6f)) {
            gerakKiri = dp(6f)
            arah = 1f
        }
        if (kilauSempurna > 0) kilauSempurna--
        invalidate()
    }

    private fun jatuhkan() {
        // Balok pertama mendarat di landasan selebar arena.
        val bawah: Balok = tumpukan.lastOrNull()
            ?: Balok(dp(10f), width - dp(20f))
        val kiriBaru = max(gerakKiri, bawah.kiri)
        val kananBaru = min(gerakKiri + gerakLebar, bawah.kiri + bawah.lebar)
        val tumpang = kananBaru - kiriBaru
        if (tumpang <= dp(4f)) {
            // Melenceng total: balok jatuh, permainan usai.
            akhiri()
            return
        }
        val geser = abs(gerakKiri - bawah.kiri)
        if (geser <= dp(5f)) {
            // Pas di tengah: lebar utuh + bonus sempurna.
            tumpukan.add(Balok(bawah.kiri, bawah.lebar))
            sempurna++
            kilauSempurna = 28
        } else {
            tumpukan.add(Balok(kiriBaru, tumpang))
        }
        jumlahBalok = tumpukan.size
        onBerubah?.invoke()
        val teratas = tumpukan.last()
        siapkanBalokBaru(teratas.lebar)
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (berjalan && event.action == MotionEvent.ACTION_DOWN) {
            jatuhkan()
            return true
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val h = tinggiBalok()
        // Kamera: tumpukan tinggi digeser ke bawah.
        val tinggiTumpuk = (tumpukan.size + 1) * h
        val geser = max(0f, tinggiTumpuk - height * 0.62f)
        // Landasan.
        paint.style = Paint.Style.FILL
        paint.color = 0xFF3D2C73.toInt()
        val landas = RectF(
            dp(10f), yDasar() + geser, width - dp(10f), yDasar() + geser + h
        )
        canvas.drawRoundRect(landas, dp(8f), dp(8f), paint)
        // Balok yang sudah tertumpuk.
        for ((i, b) in tumpukan.withIndex()) {
            paint.color = WARNA[i % WARNA.size]
            val y = yDasar() - (i + 1) * h + geser
            val r = RectF(b.kiri, y, b.kiri + b.lebar, y + h - dp(2f))
            canvas.drawRoundRect(r, dp(6f), dp(6f), paint)
        }
        // Balok yang sedang berjalan.
        if (berjalan) {
            paint.color = WARNA[tumpukan.size % WARNA.size]
            val y = yDasar() - (tumpukan.size + 1) * h + geser
            val r = RectF(
                gerakKiri, y, gerakKiri + gerakLebar, y + h - dp(2f)
            )
            canvas.drawRoundRect(r, dp(6f), dp(6f), paint)
        }
        // Kilau "SEMPURNA!".
        if (kilauSempurna > 0) {
            paint.color = 0xFFFFC93D.toInt()
            paint.textSize = dp(24f)
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText("⭐ SEMPURNA!", width / 2f, dp(44f), paint)
        }
    }
}
