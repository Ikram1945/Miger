package com.ikram.miger

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.View
import kotlin.math.sin
import kotlin.random.Random

/**
 * BALAPAN KETUK v2 — duel 1 vs 1 dengan rasa permainan
 * modern: hitung mundur 3-2-1-GO, lintasan berlatar langit
 * dan awan parallax, penanda jarak 25/50/75, pelari yang
 * memantul dan berdebu, meter sprint (ketuk terus untuk
 * mengisi — penuh = BOOST 🔥 1,6 detik), bot yang bisa
 * tersandung 💫 atau tiba-tiba ngegas 💨, dan konfeti
 * saat kamu menang. Batas waktu 25 detik.
 */
class DuelRaceView(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    companion object {
        private const val JEDA_MS = 100L
        private const val BATAS_MS = 25_000L
        private val WARNA_KONFETI = listOf(
            0xFFFFC93D.toInt(), 0xFFFF7A9C.toInt(), 0xFF60A5FA.toInt(),
            0xFF34D399.toInt(), 0xFFB18CFF.toInt(), 0xFFFFFFFF.toInt()
        )
    }

    private data class Partikel(
        var x: Float, var y: Float,
        var vx: Float, var vy: Float,
        var sisa: Int, val warna: Int, val ukuran: Float
    )

    private data class Awan(
        var x: Float, val y: Float,
        val skala: Float, val laju: Float
    )

    private val handler = Handler(Looper.getMainLooper())
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val partikels = mutableListOf<Partikel>()
    private val awan = mutableListOf<Awan>()

    var progresKamu: Float = 0f
        private set
    var progresBot: Float = 0f
        private set
    var berjalan: Boolean = false
        private set

    /** Langkah bot per 100 ms (diatur tingkat kesulitan). */
    var kecepatanBot: Float = 0.008f

    /** Meter sprint pemain 0..1. */
    var meterSprint: Float = 0f
        private set
    var boostSisa: Int = 0
        private set

    private var sisaMs: Long = BATAS_MS
    private var hitungSisa: Int = 0
    private var goSisa: Int = 0
    private var botJeda: Int = 0
    private var botNgegas: Int = 0
    private var hasilAkhir: Int? = null
    private var jarakAnim: Float = 0f

    /** Hasil: 1 = kamu menang, 0 = seri, -1 = bot menang. */
    var onSelesai: ((Int) -> Unit)? = null
    var onBerubah: (() -> Unit)? = null

    private val putaran = object : Runnable {
        override fun run() {
            if (!berjalan && partikels.isEmpty()) return
            langkah()
            handler.postDelayed(this, JEDA_MS)
        }
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density

    fun siapkan(kecepatan: Float) {
        handler.removeCallbacks(putaran)
        berjalan = false
        kecepatanBot = kecepatan
        progresKamu = 0f
        progresBot = 0f
        meterSprint = 0f
        boostSisa = 0
        sisaMs = BATAS_MS
        hitungSisa = 0
        goSisa = 0
        botJeda = 0
        botNgegas = 0
        hasilAkhir = null
        partikels.clear()
        if (awan.isEmpty()) {
            repeat(4) {
                awan.add(
                    Awan(
                        Random.nextFloat() * 900f,
                        dp(8f + Random.nextFloat() * 26f),
                        0.7f + Random.nextFloat() * 0.7f,
                        0.5f + Random.nextFloat() * 0.8f
                    )
                )
            }
        }
        invalidate()
    }

    fun mulai() {
        hasilAkhir = null
        hitungSisa = 30 // 3 detik hitung mundur
        berjalan = true
        handler.removeCallbacks(putaran)
        handler.postDelayed(putaran, JEDA_MS)
    }

    fun berhenti() {
        berjalan = false
        handler.removeCallbacks(putaran)
    }

    /** Teks fase untuk HUD/teks besar: "3", "2", "1", "GO!". */
    fun teksFase(): String? = when {
        hitungSisa > 20 -> "3"
        hitungSisa > 10 -> "2"
        hitungSisa > 0 -> "1"
        goSisa > 0 -> "GO!"
        else -> null
    }

    /** Satu ketukan pemain: maju + isi meter sprint. */
    fun tapPemain() {
        if (!berjalan || hitungSisa > 0 || hasilAkhir != null) return
        var langkah = 0.011f + Random.nextFloat() * 0.007f
        if (boostSisa > 0) langkah *= 1.7f
        progresKamu += langkah
        meterSprint = minOf(1f, meterSprint + 0.085f)
        if (meterSprint >= 1f && boostSisa <= 0) {
            boostSisa = 16
            meterSprint = 0f
        }
        debu(xPelari(progresKamu), yKamu() + dp(6f), 2)
        onBerubah?.invoke()
        invalidate()
        if (progresKamu >= 1f) {
            progresKamu = 1f
            akhiri(1)
        }
    }

    private fun langkah() {
        // Awan selalu melayang (parallax).
        for (a in awan) {
            a.x -= a.laju * dp(0.7f)
            if (a.x < -dp(70f)) a.x = width + dp(20f)
        }
        gerakkanPartikel()
        if (!berjalan) {
            invalidate()
            return
        }
        jarakAnim += 1f
        if (hitungSisa > 0) {
            hitungSisa--
            if (hitungSisa == 0) goSisa = 6
            onBerubah?.invoke()
            invalidate()
            return
        }
        if (goSisa > 0) goSisa--
        sisaMs -= JEDA_MS
        if (boostSisa > 0) {
            boostSisa--
            api(xPelari(progresKamu), yKamu())
        }
        meterSprint = maxOf(0f, meterSprint - 0.012f)
        langkahBot()
        onBerubah?.invoke()
        invalidate()
    }

    private fun langkahBot() {
        if (botJeda > 0) {
            botJeda--
            return
        }
        var langkah = kecepatanBot * (0.8f + Random.nextFloat() * 0.5f)
        if (botNgegas > 0) {
            botNgegas--
            langkah *= 1.5f
        } else {
            when {
                Random.nextFloat() < 0.020f -> botJeda = 5 // tersandung
                Random.nextFloat() < 0.030f -> botNgegas = 8 // ngegas
            }
        }
        progresBot += langkah
        if (Random.nextFloat() < 0.3f) {
            debu(xPelari(progresBot), yBot() + dp(6f), 1)
        }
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
        berjalan = false
        hasilAkhir = hasil
        if (hasil == 1) {
            // Konfeti kemenangan dari garis finis.
            repeat(46) {
                partikels.add(
                    Partikel(
                        xAkhir(), yKamu() - dp(30f),
                        (Random.nextFloat() - 0.7f) * dp(3.6f),
                        -Random.nextFloat() * dp(4.2f),
                        24 + Random.nextInt(16),
                        WARNA_KONFETI.random(),
                        dp(2f + Random.nextFloat() * 2.6f)
                    )
                )
            }
            // Putaran yang sedang jalan meneruskan konfeti
            // sampai partikelnya habis, lalu berhenti sendiri.
        }
        onSelesai?.invoke(hasil)
    }

    private fun debu(x: Float, y: Float, jumlah: Int) {
        repeat(jumlah) {
            partikels.add(
                Partikel(
                    x - dp(14f), y,
                    -dp(0.6f + Random.nextFloat()),
                    -dp(0.3f + Random.nextFloat() * 0.5f),
                    8 + Random.nextInt(6),
                    0xFFB8AEDD.toInt(),
                    dp(1.6f + Random.nextFloat() * 1.8f)
                )
            )
        }
    }

    private fun api(x: Float, y: Float) {
        partikels.add(
            Partikel(
                x - dp(18f), y - dp(8f),
                -dp(1.2f + Random.nextFloat()),
                (Random.nextFloat() - 0.5f) * dp(0.8f),
                7 + Random.nextInt(5),
                if (Random.nextBoolean()) 0xFFFF8A3D.toInt()
                else 0xFFFFC93D.toInt(),
                dp(2.4f + Random.nextFloat() * 2.4f)
            )
        )
    }

    private fun gerakkanPartikel() {
        val ip = partikels.iterator()
        while (ip.hasNext()) {
            val p = ip.next()
            p.x += p.vx
            p.y += p.vy
            p.vy += dp(0.16f)
            p.sisa--
            if (p.sisa <= 0) ip.remove()
        }
    }

    private fun xAwal(): Float = dp(52f)
    private fun xAkhir(): Float = width - dp(44f)
    private fun xPelari(progres: Float): Float =
        xAwal() + (xAkhir() - xAwal()) * progres
    private fun yBot(): Float = height * 0.36f
    private fun yKamu(): Float = height * 0.76f

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        // Langit gradasi.
        paint.shader = LinearGradient(
            0f, 0f, 0f, height.toFloat(),
            0xFF33206E.toInt(), 0xFF1A0F38.toInt(), Shader.TileMode.CLAMP
        )
        paint.style = Paint.Style.FILL
        canvas.drawRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), paint)
        paint.shader = null
        // Awan parallax.
        paint.color = 0xFFFFFFFF.toInt()
        paint.alpha = 46
        for (a in awan) {
            val s = a.skala
            canvas.drawCircle(a.x, a.y, dp(13f) * s, paint)
            canvas.drawCircle(a.x + dp(14f) * s, a.y + dp(2f), dp(10f) * s, paint)
            canvas.drawCircle(a.x - dp(14f) * s, a.y + dp(3f), dp(9f) * s, paint)
        }
        paint.alpha = 255
        val xA = xAwal()
        val xZ = xAkhir()
        // Badan lintasan per jalur.
        for (y in listOf(yBot(), yKamu())) {
            paint.color = 0xFF241A47.toInt()
            val badan = RectF(xA - dp(8f), y - dp(4f), xZ + dp(10f), y + dp(10f))
            canvas.drawRoundRect(badan, dp(8f), dp(8f), paint)
            // Segmen garis lintasan.
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dp(2.4f)
            paint.color = 0xFF5B21B6.toInt()
            canvas.drawLine(xA, y + dp(8f), xZ, y + dp(8f), paint)
            paint.style = Paint.Style.FILL
            // Penanda jarak.
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = dp(9f)
            paint.color = 0xFF9C8BD8.toInt()
            for (f in listOf(0.25f, 0.5f, 0.75f)) {
                val xm = xA + (xZ - xA) * f
                canvas.drawLine(xm, y - dp(2f), xm, y + dp(8f), paint)
                canvas.drawText(
                    "${(f * 100).toInt()}", xm, y + dp(20f), paint
                )
            }
        }
        // Label + bendera.
        paint.textAlign = Paint.Align.LEFT
        paint.textSize = dp(12f)
        paint.color = 0xFFCDBFF5.toInt()
        canvas.drawText("BOT", dp(8f), yBot() - dp(14f), paint)
        canvas.drawText("KAMU", dp(8f), yKamu() - dp(14f), paint)
        paint.textSize = dp(24f)
        canvas.drawText("🏁", xZ - dp(2f), yBot() + dp(6f), paint)
        canvas.drawText("🏁", xZ - dp(2f), yKamu() + dp(6f), paint)
        // Meter sprint di bawah jalur pemain.
        val yMeter = yKamu() + dp(30f)
        paint.color = 0xFF3D2C73.toInt()
        canvas.drawRoundRect(
            RectF(xA, yMeter, xZ, yMeter + dp(7f)), dp(4f), dp(4f), paint
        )
        if (meterSprint > 0f || boostSisa > 0) {
            paint.color = if (boostSisa > 0) 0xFFFF8A3D.toInt()
            else 0xFFFFC93D.toInt()
            val frac = if (boostSisa > 0) boostSisa / 16f else meterSprint
            canvas.drawRoundRect(
                RectF(xA, yMeter, xA + (xZ - xA) * frac, yMeter + dp(7f)),
                dp(4f), dp(4f), paint
            )
        }
        paint.textAlign = Paint.Align.LEFT
        paint.textSize = dp(10f)
        paint.color = 0xFFCDBFF5.toInt()
        canvas.drawText(
            if (boostSisa > 0) "🔥 BOOST!" else "⚡ SPRINT",
            xA, yMeter + dp(19f), paint
        )
        // Pelari (memantul mengikuti jarak).
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = dp(38f)
        val pantulBot = if (berjalan && botJeda <= 0) {
            kotlin.math.abs(sin(progresBot * 60f)) * dp(3f)
        } else 0f
        val pantulKamu = if (berjalan) {
            kotlin.math.abs(sin(progresKamu * 60f)) * dp(3f)
        } else 0f
        canvas.drawText("🤖", xPelari(progresBot), yBot() - dp(10f) - pantulBot, paint)
        canvas.drawText("🏃", xPelari(progresKamu), yKamu() - dp(10f) - pantulKamu, paint)
        // Status khusus bot.
        paint.textSize = dp(18f)
        if (botJeda > 0) {
            canvas.drawText("💫", xPelari(progresBot), yBot() - dp(46f), paint)
        } else if (botNgegas > 0) {
            canvas.drawText("💨", xPelari(progresBot) - dp(24f), yBot() - dp(18f), paint)
        }
        if (boostSisa > 0) {
            canvas.drawText("🔥", xPelari(progresKamu) - dp(24f), yKamu() - dp(18f), paint)
        }
        // Partikel (debu, api, konfeti).
        for (p in partikels) {
            paint.color = p.warna
            paint.alpha = (p.sisa * 9).coerceIn(0, 255)
            canvas.drawCircle(p.x, p.y, p.ukuran, paint)
        }
        paint.alpha = 255
        // Teks hitung mundur / GO besar di tengah.
        val fase = teksFase()
        if (fase != null) {
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = dp(54f)
            paint.color = 0xFFFFC93D.toInt()
            canvas.drawText(fase, width / 2f, height * 0.58f, paint)
        }
    }
}
