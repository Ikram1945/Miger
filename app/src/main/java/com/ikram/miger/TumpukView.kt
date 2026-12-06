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
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * TUMPUK BALOK v2 — susun balok dengan rasa modern: balok
 * gradasi warna-warni di bawah langit malam berbintang dan
 * siluet kota, jatuhan sempurna beruntun memicu streak
 * (balok emas + partikel + teks melayang), balok berjalan
 * MELAYANG lalu MELUNCUR JATUH dengan gravitasi saat
 * diketuk (bukan teleportasi), menara BERAYUN dengan
 * pegas teredam setiap pendaratan miring, debu pendaratan,
 * balok yang baru mendarat memantul halus, kamera
 * mengikuti tumpukan dengan easing, dan meter di sisi
 * kanan membandingkan tinggimu dengan rekor. Bagian yang
 * menggantung tetap terpotong.
 */
class TumpukView(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    companion object {
        private const val JEDA_MS = 33L
        // Pasangan warna (terang, gelap) per balok.
        private val WARNA = listOf(
            0xFFB18CFF.toInt() to 0xFF7C4DFF.toInt(),
            0xFF7FB5FF.toInt() to 0xFF2F6BFF.toInt(),
            0xFF6FE3B4.toInt() to 0xFF0E9F6E.toInt(),
            0xFFFFE066.toInt() to 0xFFF5A623.toInt(),
            0xFFFF9FB2.toInt() to 0xFFE83E6B.toInt(),
            0xFF7FE7F2.toInt() to 0xFF17A2B8.toInt()
        )
        private const val EMAS_TERANG = 0xFFFFF3B0.toInt()
        private const val EMAS_GELAP = 0xFFFFC93D.toInt()
    }

    private data class Balok(
        var kiri: Float,
        val lebar: Float,
        val emas: Boolean
    )

    private data class Partikel(
        var x: Float, var y: Float,
        var vx: Float, var vy: Float,
        var sisa: Int, val warna: Int, val ukuran: Float
    )

    private data class Popup(
        var x: Float, var y: Float,
        val teks: String, var sisa: Int
    )

    private val handler = Handler(Looper.getMainLooper())
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tumpukan = mutableListOf<Balok>()
    private val partikels = mutableListOf<Partikel>()
    private val popups = mutableListOf<Popup>()

    var jumlahBalok: Int = 0
        private set
    var sempurna: Int = 0
        private set
    var beruntun: Int = 0
        private set
    var berjalan: Boolean = false
        private set

    /** Rekor tumpukan (diisi activity) untuk meter sisi. */
    var rekor: Int = 0

    private var gerakKiri: Float = 0f
    private var gerakLebar: Float = 0f
    private var arah: Float = 1f
    private var kecepatan: Float = 0f
    private var geserKamera: Float = 0f
    private var tekanSisa: Int = 0

    // Animasi jatuh: balok yang diketuk MELUNCUR dulu
    // (gravitasi), tidak lagi berteleportasi ke tumpukan.
    private var jatuhAktif: Boolean = false
    private var jatuhKiri: Float = 0f
    private var jatuhY: Float = 0f
    private var jatuhV: Float = 0f

    // Goyangan menara: pegas teredam yang terpicu setiap
    // pendaratan tidak sempurna — menara berayun lalu diam.
    private var ayunan: Float = 0f
    private var ayunanV: Float = 0f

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
        partikels.clear()
        popups.clear()
        jumlahBalok = 0
        sempurna = 0
        beruntun = 0
        geserKamera = 0f
        tekanSisa = 0
        jatuhAktif = false
        ayunan = 0f
        ayunanV = 0f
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

    fun akhiri() {
        if (!berjalan) return
        jatuhAktif = false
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
        if (!jatuhAktif) {
            gerakKiri += arah * kecepatan
            val maksKanan = width - gerakLebar - dp(6f)
            if (gerakKiri >= maksKanan) {
                gerakKiri = maksKanan
                arah = -1f
            } else if (gerakKiri <= dp(6f)) {
                gerakKiri = dp(6f)
                arah = 1f
            }
        } else {
            // Balok meluncur: gravitasi menanjak sampai mendarat.
            jatuhV += dp(0.85f)
            jatuhY += jatuhV
            val ySasaran = yDasar() - (tumpukan.size + 1) * tinggiBalok() +
                geserKamera
            if (jatuhY >= ySasaran) {
                jatuhY = ySasaran
                jatuhAktif = false
                selesaikanJatuh()
            }
        }
        // Pegas goyangan menara (teredam).
        ayunanV += -ayunan * 0.055f - ayunanV * 0.085f
        ayunan += ayunanV
        // Kamera mengejar ketinggian tumpukan dengan halus.
        val h = tinggiBalok()
        val target = max(0f, (tumpukan.size + 1) * h - height * 0.62f)
        geserKamera += (target - geserKamera) * 0.22f
        if (tekanSisa > 0) tekanSisa--
        val ip = partikels.iterator()
        while (ip.hasNext()) {
            val p = ip.next()
            p.x += p.vx
            p.y += p.vy
            p.vy += dp(0.12f)
            p.sisa--
            if (p.sisa <= 0) ip.remove()
        }
        val iu = popups.iterator()
        while (iu.hasNext()) {
            val u = iu.next()
            u.y -= dp(0.8f)
            u.sisa--
            if (u.sisa <= 0) iu.remove()
        }
        invalidate()
    }

    /** Ketukan pemain: balok mulai MELUNCUR dari ketinggian hover. */
    private fun mulaiJatuh() {
        if (jatuhAktif) return
        jatuhKiri = gerakKiri
        jatuhY = yDasar() - (tumpukan.size + 1) * tinggiBalok() +
            geserKamera - dp(46f)
        jatuhV = dp(1.5f)
        jatuhAktif = true
    }

    /** Balok mencapai tumpukan: nilai tumpang-tindihnya. */
    private fun selesaikanJatuh() {
        // Balok pertama mendarat di landasan selebar arena.
        val bawah: Balok = tumpukan.lastOrNull()
            ?: Balok(dp(10f), width - dp(20f), false)
        val kiriBaru = max(jatuhKiri, bawah.kiri)
        val kananBaru = min(jatuhKiri + gerakLebar, bawah.kiri + bawah.lebar)
        val tumpang = kananBaru - kiriBaru
        if (tumpang <= dp(4f)) {
            akhiri()
            return
        }
        val h = tinggiBalok()
        val yAtas = yDasar() - (tumpukan.size + 1) * h + geserKamera
        val geserBertanda = jatuhKiri - bawah.kiri
        val geser = abs(geserBertanda)
        if (geser <= dp(5f)) {
            // Pas di tengah: lebar utuh, balok emas, streak naik.
            tumpukan.add(Balok(bawah.kiri, bawah.lebar, true))
            sempurna++
            beruntun++
            popups.add(
                Popup(
                    bawah.kiri + bawah.lebar / 2f, yAtas - dp(8f),
                    if (beruntun > 1) "⭐ SEMPURNA ×$beruntun!"
                    else "⭐ SEMPURNA!", 30
                )
            )
            ledakkan(
                bawah.kiri + bawah.lebar / 2f, yAtas, EMAS_GELAP, 14
            )
        } else {
            tumpukan.add(Balok(kiriBaru, tumpang, false))
            beruntun = 0
            ledakkan(kiriBaru + tumpang / 2f, yAtas, 0xFFCDBFF5.toInt(), 6)
            // Menara berayun searah kelebihan gantungan.
            ayunanV += (geserBertanda / dp(26f)).coerceIn(-2.2f, 2.2f)
        }
        // Debu pendaratan di kedua ujung balok.
        ledakkan(kiriBaru, yAtas + h, 0xFFB8AEDD.toInt(), 4)
        ledakkan(kananBaru, yAtas + h, 0xFFB8AEDD.toInt(), 4)
        jumlahBalok = tumpukan.size
        tekanSisa = 6
        onBerubah?.invoke()
        siapkanBalokBaru(tumpukan.last().lebar)
        invalidate()
    }

    private fun ledakkan(x: Float, y: Float, warna: Int, jumlah: Int) {
        repeat(jumlah) {
            partikels.add(
                Partikel(
                    x, y,
                    (Random.nextFloat() - 0.5f) * dp(3.6f),
                    -Random.nextFloat() * dp(2.6f),
                    14 + Random.nextInt(10),
                    warna,
                    dp(1.8f + Random.nextFloat() * 2.2f)
                )
            )
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (berjalan && event.action == MotionEvent.ACTION_DOWN) {
            mulaiJatuh()
            return true
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val h = tinggiBalok()
        val geser = geserKamera
        // Langit malam gradasi.
        paint.shader = LinearGradient(
            0f, 0f, 0f, height.toFloat(),
            0xFF1B1040.toInt(), 0xFF0D0722.toInt(), Shader.TileMode.CLAMP
        )
        paint.style = Paint.Style.FILL
        canvas.drawRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), paint)
        paint.shader = null
        // Bintang-bintang (pola tetap dari seed).
        paint.color = 0xFFFFFFFF.toInt()
        val rndBintang = Random(11)
        repeat(36) {
            val bx = rndBintang.nextFloat() * width
            val by = rndBintang.nextFloat() * height * 0.7f
            paint.alpha = 60 + rndBintang.nextInt(120)
            canvas.drawCircle(bx, by, dp(1.1f), paint)
        }
        paint.alpha = 255
        // Siluet kota di dasar.
        paint.color = 0xFF120A2A.toInt()
        val rndKota = Random(42)
        var gx = 0f
        while (gx < width) {
            val gw = dp(22f + rndKota.nextFloat() * 30f)
            val gh = dp(14f + rndKota.nextFloat() * 30f)
            canvas.drawRect(
                RectF(gx, height - gh, gx + gw - dp(2f), height.toFloat()),
                paint
            )
            gx += gw
        }
        // Landasan.
        paint.color = 0xFF3D2C73.toInt()
        val landas = RectF(
            dp(10f), yDasar() + geser, width - dp(10f), yDasar() + geser + h
        )
        canvas.drawRoundRect(landas, dp(8f), dp(8f), paint)
        // Balok tertumpuk (yang teratas memantul saat baru
        // mendarat; seluruh menara berayun oleh pegas ayunan,
        // makin besar di makin tinggi).
        val penyebutAyun = max(1, tumpukan.size)
        for ((i, b) in tumpukan.withIndex()) {
            val pasangan = WARNA[i % WARNA.size]
            val terang = if (b.emas) EMAS_TERANG else pasangan.first
            val gelap = if (b.emas) EMAS_GELAP else pasangan.second
            var hh = h - dp(2f)
            var y = yDasar() - (i + 1) * h + geser
            if (i == tumpukan.lastIndex && tekanSisa > 0) {
                val skala = 1f - 0.20f * (tekanSisa / 6f)
                val hBaru = hh * skala
                y += hh - hBaru
                hh = hBaru
            }
            val offAyun = ayunan * ((i + 1).toFloat() / penyebutAyun) * dp(7f)
            paint.shader = LinearGradient(
                0f, y, 0f, y + hh, terang, gelap, Shader.TileMode.CLAMP
            )
            val r = RectF(
                b.kiri + offAyun, y, b.kiri + b.lebar + offAyun, y + hh
            )
            canvas.drawRoundRect(r, dp(6f), dp(6f), paint)
            paint.shader = null
        }
        // Balok aktif: meluncur jatuh, atau berjalan MELAYANG
        // di atas tumpukan dengan bayangan di baris tujuannya.
        if (berjalan) {
            val pasangan = WARNA[tumpukan.size % WARNA.size]
            val yTujuan = yDasar() - (tumpukan.size + 1) * h + geser
            val offAyun = ayunan * dp(7f)
            if (jatuhAktif) {
                val regang = 1f + min(0.22f, jatuhV / dp(46f))
                val hh = (h - dp(2f)) * regang
                paint.shader = LinearGradient(
                    0f, jatuhY, 0f, jatuhY + hh,
                    pasangan.first, pasangan.second, Shader.TileMode.CLAMP
                )
                val r = RectF(
                    jatuhKiri + offAyun, jatuhY,
                    jatuhKiri + gerakLebar + offAyun, jatuhY + hh
                )
                canvas.drawRoundRect(r, dp(6f), dp(6f), paint)
                paint.shader = null
            } else {
                val y = yTujuan - dp(46f)
                paint.color = 0x55000000
                val bayang = RectF(
                    gerakKiri + offAyun, yTujuan + h + dp(1f),
                    gerakKiri + gerakLebar + offAyun, yTujuan + h + dp(5f)
                )
                canvas.drawRoundRect(bayang, dp(4f), dp(4f), paint)
                paint.shader = LinearGradient(
                    0f, y, 0f, y + h, pasangan.first, pasangan.second,
                    Shader.TileMode.CLAMP
                )
                val r = RectF(
                    gerakKiri + offAyun, y,
                    gerakKiri + gerakLebar + offAyun, y + h - dp(2f)
                )
                canvas.drawRoundRect(r, dp(6f), dp(6f), paint)
                paint.shader = null
            }
        }
        // Partikel.
        for (p in partikels) {
            paint.color = p.warna
            paint.alpha = (p.sisa * 10).coerceIn(0, 255)
            canvas.drawCircle(p.x, p.y, p.ukuran, paint)
        }
        paint.alpha = 255
        // Teks melayang.
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = dp(19f)
        paint.color = 0xFFFFC93D.toInt()
        for (u in popups) {
            paint.alpha = (u.sisa * 8).coerceIn(0, 255)
            canvas.drawText(u.teks, u.x, u.y, paint)
        }
        paint.alpha = 255
        gambarMeter(canvas)
    }

    /** Meter tinggi di sisi kanan: capaian vs rekor. */
    private fun gambarMeter(canvas: Canvas) {
        val x = width - dp(16f)
        val yAtas = height * 0.16f
        val yBawah = height * 0.78f
        val patokan = max(20, max(rekor, jumlahBalok))
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(3f)
        paint.color = 0xFF3D2C73.toInt()
        canvas.drawLine(x, yAtas, x, yBawah, paint)
        paint.style = Paint.Style.FILL
        val frac = jumlahBalok.toFloat() / patokan
        val yIsi = yBawah - (yBawah - yAtas) * frac
        paint.color = 0xFFFFC93D.toInt()
        canvas.drawLine(x, yIsi, x, yBawah, paint)
        canvas.drawCircle(x, yIsi, dp(4.5f), paint)
        if (rekor > 0) {
            val yRekor = yBawah - (yBawah - yAtas) * (rekor.toFloat() / patokan)
            paint.color = 0xFFFFFFFF.toInt()
            canvas.drawLine(x - dp(6f), yRekor, x + dp(6f), yRekor, paint)
        }
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = dp(10f)
        paint.color = 0xFFCDBFF5.toInt()
        canvas.drawText("🏆$rekor", x, yAtas - dp(8f), paint)
    }
}
