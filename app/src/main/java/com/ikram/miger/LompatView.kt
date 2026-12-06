package com.ikram.miger

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * LOMPAT RINTANGAN — pelari senja tak berujung: ketuk
 * untuk melompat (ketuk lagi di udara = LOMPAT GANDA),
 * hindari 🪨 batu dan 🌵 kaktus di tanah serta 🦅 elang
 * yang terbang setinggi lompatanmu (lewati dari BAWAH),
 * kumpulkan 🪙 di busur-busur udara. Kecepatan menanjak
 * terus; 3 nyawa; tabrakan memicu HIT-STOP (dunia membeku
 * ±100 ms), guncangan trauma², dan kebal berkedip.
 *
 * Animasi: parallax 3 lapis (awan, bukit jauh + pohon,
 * bukit dekat + tanah bertekstur), matahari berdenyut,
 * squash & stretch rubah pelari, kemiringan mengikuti
 * kecepatan jatuh, debu lari dan pendaratan, kilau koin.
 */
class LompatView(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    companion object {
        private const val JEDA_MS = 33L
    }

    private data class Rintangan(
        var x: Float,
        val jenis: Int, // 0 batu, 1 kaktus, 2 elang
        var lolos: Boolean = false,
        val fase: Float = Random.nextFloat() * 6.28f
    )

    private data class Koin(
        var x: Float,
        val yAtas: Float, // tinggi pusat koin dari tanah
        var diambil: Boolean = false
    )

    private data class Partikel(
        var x: Float, var y: Float,
        var vx: Float, var vy: Float,
        var sisa: Int, val warna: Int, val ukuran: Float
    )

    private data class Popup(
        var x: Float, var y: Float,
        val teks: String, var sisa: Int, val warna: Int
    )

    private val handler = Handler(Looper.getMainLooper())
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }
    private val rintangan = mutableListOf<Rintangan>()
    private val koinList = mutableListOf<Koin>()
    private val partikels = mutableListOf<Partikel>()
    private val popups = mutableListOf<Popup>()

    var nyawa: Int = 3
        private set
    var rintanganLolos: Int = 0
        private set
    var koinTertangkap: Int = 0
        private set
    var jarakM: Int = 0
        private set
    var berjalan: Boolean = false
        private set

    private var tinggi: Float = 0f
    private var vy: Float = 0f
    private var lompatan: Int = 0
    private var regang: Int = 0
    private var kecepatan: Float = 0f
    private var jarakPx: Float = 0f
    private var tick: Long = 0L
    private var spawnRintanganPx: Float = 0f
    private var spawnKoinPx: Float = 0f
    private var kebalSisa: Int = 0
    private var bekukan: Int = 0
    private var trauma: Float = 0f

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
    private fun yTanah(): Float = height - dp(38f)
    private fun xPemain(): Float = width * 0.22f

    fun mulai() {
        rintangan.clear()
        koinList.clear()
        partikels.clear()
        popups.clear()
        nyawa = 3
        rintanganLolos = 0
        koinTertangkap = 0
        jarakM = 0
        tinggi = 0f
        vy = 0f
        lompatan = 0
        regang = 0
        jarakPx = 0f
        tick = 0L
        kecepatan = dp(4.2f)
        spawnRintanganPx = dp(320f)
        spawnKoinPx = dp(240f)
        kebalSisa = 0
        bekukan = 0
        trauma = 0f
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

    fun akhiri() {
        if (!berjalan) return
        berhenti()
        onSelesai?.invoke()
    }

    /** Ketukan: lompat — di udara boleh sekali lagi. */
    fun lompat() {
        if (!berjalan || bekukan > 0) return
        if (tinggi <= 0f) {
            vy = -dp(11.8f)
            lompatan = 1
            regang = 6
            debu(xPemain(), yTanah(), 5)
        } else if (lompatan < 2) {
            vy = -dp(10.4f)
            lompatan = 2
            regang = 6
            // Cincin udara penanda lompat ganda.
            popups.add(
                Popup(xPemain(), yTanah() - tinggi - dp(52f),
                    "💨 LOMPAT GANDA!", 16, 0xFF7FE7F2.toInt())
            )
            debu(xPemain(), yTanah() - tinggi, 4)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN) {
            lompat()
            return true
        }
        return super.onTouchEvent(event)
    }

    private fun langkah() {
        if (bekukan > 0) {
            // HIT-STOP: dunia membeku, partikel tetap jalan.
            bekukan--
            gerakkanPartikel()
            invalidate()
            return
        }
        tick++
        val detik = (tick / 30L).toInt()
        kecepatan = min(dp(8.6f), dp(4.2f) + detik * dp(0.11f))
        jarakPx += kecepatan
        jarakM = (jarakPx / dp(38f)).toInt()
        // Fisika lompat.
        if (tinggi > 0f || vy < 0f) {
            vy += dp(0.55f)
            tinggi -= vy
            if (tinggi <= 0f) {
                tinggi = 0f
                vy = 0f
                lompatan = 0
                regang = -6
                debu(xPemain(), yTanah(), 8)
            }
        }
        if (regang > 0) regang-- else if (regang < 0) regang++
        if (kebalSisa > 0) kebalSisa--
        if (trauma > 0f) trauma = maxOf(0f, trauma - 0.045f)
        // Lahirkan rintangan & koin.
        spawnRintanganPx -= kecepatan
        if (spawnRintanganPx <= 0f) {
            lahirkanRintangan()
            spawnRintanganPx =
                kecepatan * (34f + Random.nextFloat() * 16f)
        }
        spawnKoinPx -= kecepatan
        if (spawnKoinPx <= 0f) {
            lahirkanKoinBebas()
            spawnKoinPx = kecepatan * (95f + Random.nextFloat() * 60f)
        }
        gerakkanDunia()
        gerakkanPartikel()
        // Debu lari saat di tanah.
        if (tinggi <= 0f && tick % 4L == 0L) {
            debu(xPemain() - dp(14f), yTanah(), 1)
        }
        onBerubah?.invoke()
        invalidate()
    }

    private fun lahirkanRintangan() {
        val detik = (tick / 30L).toInt()
        val jenis = when {
            detik >= 10 && Random.nextFloat() < 0.22f -> 2
            Random.nextFloat() < 0.45f -> 1
            else -> 0
        }
        val r = Rintangan(width + dp(40f), jenis)
        rintangan.add(r)
        // 45%: busur koin di atas rintangan darat — ganjaran
        // untuk yang berani melompatinya.
        if (jenis != 2 && Random.nextFloat() < 0.45f) {
            val puncak = tinggiRintangan(jenis) + dp(30f)
            for (i in -2..2) {
                koinList.add(
                    Koin(
                        r.x + i * dp(27f),
                        puncak + (2 - abs(i)) * dp(13f)
                    )
                )
            }
        }
    }

    private fun lahirkanKoinBebas() {
        val busur = Random.nextBoolean()
        val x0 = width + dp(40f)
        if (busur) {
            for (i in 0..4) {
                koinList.add(
                    Koin(
                        x0 + i * dp(27f),
                        dp(34f) + sin(i / 4f * 3.14f) * dp(64f)
                    )
                )
            }
        } else {
            for (i in 0..3) {
                koinList.add(Koin(x0 + i * dp(27f), dp(30f)))
            }
        }
    }

    private fun tinggiRintangan(jenis: Int): Float =
        if (jenis == 1) dp(46f) else dp(32f)

    private fun gerakkanDunia() {
        val px = xPemain()
        val ir = rintangan.iterator()
        while (ir.hasNext()) {
            val r = ir.next()
            r.x -= kecepatan
            if (r.x < -dp(50f)) {
                ir.remove()
                continue
            }
            if (!r.lolos && r.x < px - dp(30f)) {
                r.lolos = true
                rintanganLolos++
            }
            if (kebalSisa <= 0 && tabrakan(r, px)) {
                kena(r)
                ir.remove()
                if (!berjalan) return
            }
        }
        val ik = koinList.iterator()
        while (ik.hasNext()) {
            val k = ik.next()
            k.x -= kecepatan
            if (k.x < -dp(30f)) {
                ik.remove()
                continue
            }
            val dx = abs(k.x - px)
            val dy = abs((tinggi + dp(24f)) - k.yAtas)
            if (dx < dp(30f) && dy < dp(36f)) {
                ik.remove()
                koinTertangkap++
                popups.add(
                    Popup(k.x, yTanah() - k.yAtas - dp(18f),
                        "+1 🪙", 14, 0xFFFFC93D.toInt())
                )
                ledakkan(k.x, yTanah() - k.yAtas,
                    0xFFFFC93D.toInt(), 6)
                onBerubah?.invoke()
            }
        }
    }

    private fun tabrakan(r: Rintangan, px: Float): Boolean {
        if (abs(r.x - px) > dp(27f)) return false
        return if (r.jenis == 2) {
            // Elang terbang setinggi kepala pelari yang
            // MELOMPAT — di tanah kamu aman di bawahnya.
            val yElang = dp(96f) + sin(r.x / dp(38f) + r.fase) * dp(5f)
            abs((tinggi + dp(22f)) - yElang) < dp(30f)
        } else {
            tinggi < tinggiRintangan(r.jenis) - dp(6f)
        }
    }

    private fun kena(r: Rintangan) {
        nyawa--
        trauma = 0.75f
        bekukan = 3
        kebalSisa = 60
        ledakkan(xPemain(), yTanah() - tinggi - dp(20f),
            0xFFFF6D6D.toInt(), 12)
        popups.add(
            Popup(xPemain(), yTanah() - tinggi - dp(58f),
                "💥 TABRAK!", 24, 0xFFFF6D6D.toInt())
        )
        onBerubah?.invoke()
        if (nyawa <= 0) {
            berhenti()
            onSelesai?.invoke()
        }
    }

    private fun debu(x: Float, y: Float, jumlah: Int) {
        repeat(jumlah) {
            partikels.add(
                Partikel(
                    x, y - dp(2f),
                    -kecepatan * (0.2f + Random.nextFloat() * 0.3f),
                    -Random.nextFloat() * dp(0.9f),
                    10 + Random.nextInt(8),
                    0xFFD8B4A0.toInt(),
                    dp(1.8f + Random.nextFloat() * 2f)
                )
            )
        }
    }

    private fun ledakkan(x: Float, y: Float, warna: Int, jumlah: Int) {
        repeat(jumlah) {
            partikels.add(
                Partikel(
                    x, y,
                    (Random.nextFloat() - 0.5f) * dp(3.6f),
                    -Random.nextFloat() * dp(3f),
                    14 + Random.nextInt(10),
                    warna,
                    dp(2f + Random.nextFloat() * 2.4f)
                )
            )
        }
    }

    private fun gerakkanPartikel() {
        val ip = partikels.iterator()
        while (ip.hasNext()) {
            val p = ip.next()
            p.x += p.vx
            p.y += p.vy
            p.vy += dp(0.1f)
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
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val guncang = trauma * trauma
        val ox = (Random.nextFloat() - 0.5f) * 2f * guncang * dp(10f)
        val oy = (Random.nextFloat() - 0.5f) * 2f * guncang * dp(7f)
        // Langit senja.
        paint.shader = LinearGradient(
            0f, 0f, 0f, height.toFloat(),
            0xFF3B1D5E.toInt(), 0xFF8A3B2E.toInt(), Shader.TileMode.CLAMP
        )
        paint.style = Paint.Style.FILL
        canvas.drawRect(
            RectF(0f, 0f, width.toFloat(), height.toFloat()), paint
        )
        paint.shader = null
        // Matahari berdenyut + lingkaran cahayanya.
        val sunX = width * 0.78f
        val sunY = height * 0.30f
        val denyut = 1f + sin(tick * 0.05f) * 0.04f
        paint.color = 0xFFFFD93D.toInt()
        paint.alpha = 46
        canvas.drawCircle(sunX, sunY, dp(54f) * denyut, paint)
        paint.alpha = 215
        canvas.drawCircle(sunX, sunY, dp(33f) * denyut, paint)
        paint.alpha = 255
        // Awan senja melayang perlahan.
        paint.color = 0xFFFFB3C1.toInt()
        paint.alpha = 44
        for (i in 0..2) {
            val cx = width - ((jarakPx * 0.08f + i * dp(210f)) %
                (width + dp(160f))) + dp(60f)
            val cy = dp(26f) + i * dp(30f)
            canvas.drawCircle(cx, cy, dp(13f), paint)
            canvas.drawCircle(cx + dp(15f), cy + dp(2f), dp(10f), paint)
            canvas.drawCircle(cx - dp(15f), cy + dp(3f), dp(9f), paint)
        }
        paint.alpha = 255
        canvas.save()
        canvas.translate(ox, oy)
        // Bukit jauh (parallax 0,3×) + siluet pohon.
        gambarBukit(canvas, 0.3f, dp(48f), dp(11f), 0xFF7A3B5D.toInt())
        paint.textSize = dp(30f)
        paint.alpha = 110
        val polaPohon = dp(340f)
        var pxPohon = -(jarakPx * 0.3f % polaPohon)
        while (pxPohon < width) {
            canvas.drawText("🌴", pxPohon + dp(120f),
                yTanah() - dp(40f), paint)
            pxPohon += polaPohon
        }
        paint.alpha = 255
        // Bukit dekat (parallax 0,55×).
        gambarBukit(canvas, 0.55f, dp(26f), dp(8f), 0xFF55265A.toInt())
        // Tanah + garis tepi + tekstur bergeser.
        paint.color = 0xFF2A1245.toInt()
        canvas.drawRect(
            RectF(0f, yTanah(), width.toFloat(), height.toFloat()), paint
        )
        paint.color = 0xFFFFC93D.toInt()
        paint.alpha = 130
        canvas.drawRect(
            RectF(0f, yTanah(), width.toFloat(), yTanah() + dp(2.4f)),
            paint
        )
        paint.alpha = 90
        paint.color = 0xFFFFFFFF.toInt()
        val polaTanah = dp(46f)
        var gx = -(jarakPx % polaTanah)
        while (gx < width) {
            canvas.drawRect(
                RectF(gx, yTanah() + dp(14f), gx + dp(18f),
                    yTanah() + dp(17f)), paint
            )
            gx += polaTanah
        }
        paint.alpha = 255
        // Koin-koin (berkilau bergantian).
        paint.textSize = dp(22f)
        for (k in koinList) {
            val kilau = 0.85f + 0.15f * sin(tick * 0.2f + k.x * 0.05f)
            paint.textSize = dp(22f) * kilau
            canvas.drawText("🪙", k.x, yTanah() - k.yAtas + dp(8f), paint)
        }
        paint.textSize = dp(22f)
        // Rintangan.
        for (r in rintangan) {
            when (r.jenis) {
                0 -> {
                    paint.textSize = dp(30f)
                    canvas.drawText("🪨", r.x, yTanah() + dp(2f), paint)
                }
                1 -> {
                    paint.textSize = dp(40f)
                    canvas.drawText("🌵", r.x, yTanah() + dp(2f), paint)
                }
                else -> {
                    val yElang = dp(96f) +
                        sin(r.x / dp(38f) + r.fase) * dp(5f)
                    paint.textSize = dp(30f)
                    canvas.drawText(
                        "🦅", r.x, yTanah() - yElang + dp(26f), paint
                    )
                }
            }
        }
        gambarPemain(canvas)
        // Partikel.
        for (p in partikels) {
            paint.color = p.warna
            paint.alpha = (p.sisa * 12).coerceIn(0, 255)
            canvas.drawCircle(p.x, p.y, p.ukuran, paint)
        }
        paint.alpha = 255
        // Teks melayang.
        paint.textSize = dp(16f)
        for (u in popups) {
            paint.color = u.warna
            paint.alpha = (u.sisa * 10).coerceIn(0, 255)
            canvas.drawText(u.teks, u.x, u.y, paint)
        }
        paint.alpha = 255
        canvas.restore()
    }

    /** Bukit gelombang sinus yang bergeser pada faktor parallax. */
    private fun gambarBukit(
        canvas: Canvas, faktor: Float, dasar: Float,
        amplitudo: Float, warna: Int
    ) {
        val path = Path()
        val yDasar = yTanah()
        path.moveTo(0f, yDasar)
        var x = 0f
        val langkahX = dp(14f)
        while (x <= width) {
            val y = yDasar - dasar -
                sin((x + jarakPx * faktor) / dp(90f)) * amplitudo
            path.lineTo(x, y)
            x += langkahX
        }
        path.lineTo(width.toFloat(), yDasar)
        path.close()
        paint.color = warna
        paint.style = Paint.Style.FILL
        canvas.drawPath(path, paint)
    }

    private fun gambarPemain(canvas: Canvas) {
        val px = xPemain()
        val diTanah = tinggi <= 0f
        val bob = if (diTanah) {
            abs(sin(jarakPx / dp(9f))) * dp(2.2f)
        } else 0f
        val cy = yTanah() - tinggi - dp(22f) - bob
        canvas.save()
        canvas.translate(px, cy)
        // Miring mengikuti kecepatan vertikal; di tanah
        // condong ke depan sedikit.
        val miring = if (diTanah) 6f
        else (vy / dp(1f) * 1.9f).coerceIn(-24f, 30f)
        canvas.rotate(miring)
        // Squash & stretch dari timer regang.
        val sy = 1f + regang * 0.028f
        val sx = 1f - regang * 0.02f
        canvas.scale(sx, sy)
        if (kebalSisa > 0 && (kebalSisa / 4) % 2 == 0) {
            paint.alpha = 110 // berkedip saat kebal
        }
        paint.textSize = dp(40f)
        canvas.drawText("🦊", 0f, dp(13f), paint)
        paint.alpha = 255
        canvas.restore()
    }
}
