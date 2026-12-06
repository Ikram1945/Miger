package com.ikram.miger

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/**
 * TANGKAP KOIN v2 — arkade tangkap ala MaGer dengan rasa
 * permainan modern: combo beruntun menaikkan pengganda,
 * power-up ⭐ (mode frenzy: skor ×2, keranjang lebar),
 * 🛡️ (perisai anti-bom) dan ⏰ (+3 detik), koin emas
 * bernilai 5, HUJAN KOIN sekali di tengah permainan, laju
 * lahir yang menanjak, keranjang yang miring mengikuti
 * geseran dan berdenyut saat menangkap, partikel dan teks
 * skor melayang, latar bintang parallax dua lapis, dan
 * layar berguncang saat kena bom. 30 detik, 3 nyawa.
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
        // 0 koin, 1 tiket, 2 bom, 3 bintang, 4 perisai, 5 jam (+waktu)
        val jenis: Int,
        val nilai: Int,
        val fase: Float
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

    private data class Bintang(
        val x: Float, val y: Float,
        val lapis: Int, val ukuran: Float
    )

    private val handler = Handler(Looper.getMainLooper())
    private val items = mutableListOf<Item>()
    private val partikels = mutableListOf<Partikel>()
    private val popups = mutableListOf<Popup>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }
    private var bintangLatar: List<Bintang> = emptyList()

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
    var combo: Int = 0
        private set
    var perisai: Boolean = false
        private set
    var frenzySisaMs: Long = 0L
        private set

    private var keranjangX: Float = -1f
    private var targetX: Float = -1f
    private var sejakSpawn: Long = 0L
    private var guncang: Int = 0
    private var waktuLatar: Float = 0f
    /** Kemiringan keranjang mengikuti kecepatan geser (derajat). */
    private var miring: Float = 0f
    /** Denyut membesar sesaat setiap tangkapan. */
    private var denyut: Int = 0
    /** Hujan koin di tengah permainan sudah terjadi? */
    private var badaiSudah: Boolean = false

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

    /** Pengganda skor dari combo: 15 combo = ×2, 30 = ×3. */
    fun pengganda(): Int = 1 + minOf(combo / 15, 2)

    fun mulai() {
        items.clear()
        partikels.clear()
        popups.clear()
        skor = 0
        nyawa = 3
        tiketTertangkap = 0
        combo = 0
        perisai = false
        frenzySisaMs = 0L
        sisaMs = DURASI_MS
        sejakSpawn = 0L
        guncang = 0
        miring = 0f
        denyut = 0
        badaiSudah = false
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
        waktuLatar += 1f
        if (frenzySisaMs > 0L) frenzySisaMs -= JEDA_MS
        // Laju lahir menanjak: 440 ms di awal → 300 ms di akhir.
        val interval = 440L - (DURASI_MS - sisaMs) * 140L / DURASI_MS
        if (sejakSpawn >= interval) {
            sejakSpawn = 0L
            lahirkan()
        }
        // Sekali di tengah permainan: HUJAN KOIN.
        if (!badaiSudah && sisaMs <= DURASI_MS / 2) {
            badaiSudah = true
            repeat(6) { i ->
                lahirkanTerjadwal(0, -dp(20f) - i * dp(26f))
            }
            popups.add(
                Popup(width / 2f, dp(70f), "🌧️ HUJAN KOIN!", 40,
                    0xFFFFC93D.toInt())
            )
        }
        if (targetX >= 0f && keranjangX >= 0f) {
            val geser = targetX - keranjangX
            keranjangX += geser * 0.4f
            // Keranjang miring mengikuti kecepatan gesernya.
            val targetMiring = (geser / dp(9f)).coerceIn(-15f, 15f)
            miring += (targetMiring - miring) * 0.25f
            // Jejak cahaya saat bergerak cepat.
            if (abs(geser) > dp(26f) && waktuLatar % 2f == 0f) {
                partikels.add(
                    Partikel(
                        keranjangX, height - dp(46f),
                        -geser * 0.02f, -dp(0.4f),
                        8, 0xFF7C4DFF.toInt(), dp(2.4f)
                    )
                )
            }
        }
        if (denyut > 0) denyut--
        val radius = if (frenzySisaMs > 0L) dp(84f) else dp(54f)
        val yKeranjang = height - dp(64f)
        val iter = items.iterator()
        while (iter.hasNext()) {
            val it = iter.next()
            it.y += it.kecepatan
            val tertangkap = it.y >= yKeranjang - dp(26f) &&
                it.y <= yKeranjang + dp(16f) &&
                abs(it.x - keranjangX) <= radius
            if (tertangkap) {
                tangkap(it)
                iter.remove()
            } else if (it.y > height + dp(30f)) {
                // Koin/tiket lolos ke lantai: combo putus.
                if (it.jenis == 0 || it.jenis == 1) combo = 0
                iter.remove()
            }
        }
        gerakkanPartikel()
        if (guncang > 0) guncang--
        invalidate()
        if (sisaMs <= 0L || nyawa <= 0) {
            berhenti()
            onSelesai?.invoke()
        }
    }

    private fun tangkap(it: Item) {
        denyut = 5
        when (it.jenis) {
            0, 1 -> {
                combo++
                var gain = it.nilai * pengganda()
                if (frenzySisaMs > 0L) gain *= 2
                skor += gain
                if (it.jenis == 1) tiketTertangkap++
                popups.add(
                    Popup(
                        it.x, it.y - dp(10f), "+$gain", 26,
                        if (it.nilai >= 5) 0xFFFFC93D.toInt()
                        else 0xFFFFFFFF.toInt()
                    )
                )
                ledakkan(it.x, it.y, 0xFFFFC93D.toInt(), 8)
            }
            2 -> {
                combo = 0
                if (perisai) {
                    perisai = false
                    popups.add(
                        Popup(it.x, it.y - dp(10f), "🛡️ Ditahan!", 30,
                            0xFF7FB5FF.toInt())
                    )
                    ledakkan(it.x, it.y, 0xFF7FB5FF.toInt(), 10)
                } else {
                    nyawa--
                    guncang = 7
                    popups.add(
                        Popup(it.x, it.y - dp(10f), "💣 BOOM!", 30,
                            0xFFFF6D6D.toInt())
                    )
                    ledakkan(it.x, it.y, 0xFFFF6D6D.toInt(), 14)
                }
            }
            3 -> {
                frenzySisaMs = 6_000L
                popups.add(
                    Popup(width / 2f, dp(70f), "⭐ FRENZY! Skor ×2", 40,
                        0xFFFFC93D.toInt())
                )
                ledakkan(it.x, it.y, 0xFFFFE066.toInt(), 12)
            }
            5 -> {
                // Jam pasir: +3 detik waktu bermain.
                sisaMs += 3_000L
                popups.add(
                    Popup(it.x, it.y - dp(10f), "⏰ +3 detik!", 30,
                        0xFF7FE7F2.toInt())
                )
                ledakkan(it.x, it.y, 0xFF7FE7F2.toInt(), 10)
                onBerubah?.invoke()
            }
            else -> {
                perisai = true
                popups.add(
                    Popup(it.x, it.y - dp(10f), "🛡️ Perisai aktif!", 30,
                        0xFF7FB5FF.toInt())
                )
                ledakkan(it.x, it.y, 0xFF7FB5FF.toInt(), 8)
            }
        }
        onBerubah?.invoke()
    }

    private fun ledakkan(x: Float, y: Float, warna: Int, jumlah: Int) {
        repeat(jumlah) {
            partikels.add(
                Partikel(
                    x, y,
                    (Random.nextFloat() - 0.5f) * dp(3.4f),
                    -Random.nextFloat() * dp(3.2f),
                    16 + Random.nextInt(12),
                    warna,
                    dp(2f + Random.nextFloat() * 2.5f)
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
            p.vy += dp(0.14f)
            p.sisa--
            if (p.sisa <= 0) ip.remove()
        }
        val iu = popups.iterator()
        while (iu.hasNext()) {
            val u = iu.next()
            u.y -= dp(0.9f)
            u.sisa--
            if (u.sisa <= 0) iu.remove()
        }
    }

    private fun lahirkan() {
        if (width <= 0) return
        val lempar = Random.nextFloat()
        val jenis = when {
            lempar < 0.03f -> 3
            lempar < 0.06f -> 4
            lempar < 0.09f -> 5
            lempar < 0.17f -> 1
            lempar < 0.37f -> 2
            else -> 0
        }
        lahirkanTerjadwal(jenis, -dp(20f))
    }

    /** Lahirkan satu item [jenis] pada ketinggian awal [y]. */
    private fun lahirkanTerjadwal(jenis: Int, y: Float) {
        if (width <= 0) return
        val faktor = 1f + (DURASI_MS - sisaMs).toFloat() / DURASI_MS * 0.7f
        val kecepatan = dp(2.1f + Random.nextFloat() * 1.4f) * faktor
        val x = dp(24f) + Random.nextFloat() * (width - dp(48f))
        val nilai = if (jenis == 0 && Random.nextFloat() < 0.12f) 5 else 1
        items.add(
            Item(x, y, kecepatan, jenis, nilai,
                Random.nextFloat() * 6.28f)
        )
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

    private fun siapkanBintang() {
        if (bintangLatar.isNotEmpty() || width <= 0) return
        val rnd = Random(7)
        bintangLatar = List(30) {
            Bintang(
                rnd.nextFloat() * width, rnd.nextFloat() * height,
                rnd.nextInt(2), 1f + rnd.nextFloat() * 1.8f
            )
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        siapkanBintang()
        if (keranjangX < 0f) keranjangX = width / 2f
        val ox = if (guncang > 0) {
            (Random.nextFloat() - 0.5f) * dp(6f)
        } else 0f
        val oy = if (guncang > 0) {
            (Random.nextFloat() - 0.5f) * dp(6f)
        } else 0f
        // Langit gradasi di dalam arena.
        paint.shader = LinearGradient(
            0f, 0f, 0f, height.toFloat(),
            0xFF5B21B6.toInt(), 0xFF241047.toInt(), Shader.TileMode.CLAMP
        )
        paint.style = Paint.Style.FILL
        canvas.drawRect(
            android.graphics.RectF(0f, 0f, width.toFloat(), height.toFloat()),
            paint
        )
        paint.shader = null
        // Bintang parallax dua lapis (bergerak turun perlahan).
        paint.color = 0xFFFFFFFF.toInt()
        for (b in bintangLatar) {
            val laju = if (b.lapis == 0) 0.25f else 0.6f
            val y = (b.y + waktuLatar * laju) % height
            paint.alpha = if (b.lapis == 0) 70 else 140
            canvas.drawCircle(b.x, y, dp(b.ukuran), paint)
        }
        paint.alpha = 255
        // Garis lantai.
        paint.style = Paint.Style.STROKE
        paint.color = 0xFF5B21B6.toInt()
        paint.strokeWidth = dp(2f)
        val yLantai = height - dp(28f)
        canvas.drawLine(dp(10f), yLantai, width - dp(10f), yLantai, paint)
        paint.style = Paint.Style.FILL
        // Item jatuh (bergoyang halus).
        paint.textAlign = Paint.Align.CENTER
        for (it in items) {
            val goyang = sin(it.y / dp(38f) + it.fase) * dp(3f)
            paint.textSize = when (it.jenis) {
                2 -> dp(25f)
                0 -> if (it.nilai >= 5) dp(32f) else dp(27f)
                else -> dp(27f)
            }
            val emoji = when (it.jenis) {
                0 -> "🪙"
                1 -> "🎟️"
                2 -> "💣"
                3 -> "⭐"
                5 -> "⏰"
                else -> "🛡️"
            }
            canvas.drawText(emoji, it.x + goyang + ox, it.y + oy, paint)
        }
        // Partikel.
        for (p in partikels) {
            paint.color = p.warna
            paint.alpha = (p.sisa * 10).coerceIn(0, 255)
            canvas.drawCircle(p.x + ox, p.y + oy, p.ukuran, paint)
        }
        paint.alpha = 255
        // Keranjang (membesar saat frenzy; berpendar saat
        // perisai; miring mengikuti geseran; berdenyut
        // sesaat setiap tangkapan).
        if (perisai) {
            paint.color = 0x667FB5FF
            canvas.drawCircle(
                keranjangX + ox, height - dp(52f) + oy, dp(38f), paint
            )
        }
        paint.textSize = if (frenzySisaMs > 0L) dp(62f) else dp(52f)
        canvas.save()
        canvas.translate(keranjangX + ox, height - dp(40f) + oy)
        canvas.rotate(miring)
        val skalaDenyut = 1f + denyut * 0.035f
        canvas.scale(skalaDenyut, skalaDenyut)
        canvas.drawText("🧺", 0f, dp(8f), paint)
        canvas.restore()
        // Teks skor melayang.
        paint.textSize = dp(17f)
        for (u in popups) {
            paint.color = u.warna
            paint.alpha = (u.sisa * 9).coerceIn(0, 255)
            canvas.drawText(u.teks, u.x + ox, u.y + oy, paint)
        }
        paint.alpha = 255
    }
}
