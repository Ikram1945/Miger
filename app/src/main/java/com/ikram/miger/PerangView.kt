package com.ikram.miger

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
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
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * PERANG PASUKAN (PERANG-V9.1) — pertempuran massal ala
 * Rise of Kingdoms versi Canvas 2D (perintah pengguna
 * 2026-12-06: pasang di Miger sebagai menu baru, TANPA
 * libGDX). V9.1: jarak tempur dirapatkan (badan nyaris
 * bersentuhan) dan barisan belakang MAJU mengisi baris
 * depan yang gugur — formasi tak pernah bolong.
 *
 * Triknya sama seperti game aslinya: yang disimulasikan
 * adalah ANGKA pasukan (puluhan ribu per pihak, disimpan
 * sebagai kolam/Long), sedangkan yang DIGAMBAR hanya sampel
 * ±110 prajurit per pihak. Angka kolam menentukan berapa
 * prajurit gambar yang masih berdiri: kolam menyusut →
 * prajurit berjatuhan sebanding, sampai satu pihak musnah
 * atau KABUR (rout) dan pertempuran selesai.
 *
 * Kendali: SERET jarimu — pasukanmu (biru, bawah) berbaris
 * ke titik tujuan. Berbaris menyerbu membangun MOMENTUM:
 * tabrakan pertama dengan momentum penuh memberi bonus
 * kerusakan 3 detik. Mundur memutus pertempuran (musuh
 * mengejar lebih lambat, jadi mengatur ulang serangan
 * adalah strategi yang sah).
 *
 * Animasi benturan: baris depan menusuk bergelombang (fase
 * acak per prajurit), kilat kena, debu di garis kontak,
 * popup angka korban, mayat roboh berputar lalu memudar,
 * barisan belakang maju mengisi celah, dan pihak yang
 * runtuh berbalik kabur dari medan.
 */
class PerangView(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    companion object {
        private const val JEDA_MS = 33L
        private const val PER_SISI = 110
        private const val KOLOM = 11
        private const val TICK_DAMAGE = 5
        const val HIDUP = 0
        const val JATUH = 1
        const val KABUR = 2
        const val HILANG = 3
    }

    private data class Prajurit(
        val kolom: Int,
        val baris: Int,
        val jx: Float,
        val jy: Float,
        val fase: Float,
        /** Baris tampil saat ini (dianimasikan) dan sasarannya:
         *  saat baris depan gugur, prajurit di belakangnya
         *  MAJU mengisi (rapikanBarisan) — formasi tak pernah
         *  bolong di depan. */
        var posBaris: Float = baris.toFloat(),
        var barisTarget: Int = baris,
        var keadaan: Int = HIDUP,
        var jatuhProg: Float = 0f,
        var matiSisa: Int = 0,
        var lari: Float = 0f,
        var kilat: Int = 0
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
    private val formatAngka =
        NumberFormat.getIntegerInstance(Locale("in", "ID"))

    private val prajuritKamu = mutableListOf<Prajurit>()
    private val prajuritMusuh = mutableListOf<Prajurit>()
    private val partikels = mutableListOf<Partikel>()
    private val popups = mutableListOf<Popup>()
    private val dekor = mutableListOf<FloatArray>()

    /** Kolam pasukan — angka "ribuan" yang sebenarnya disimulasikan. */
    var pasukanKamu: Long = 0L
        private set
    var pasukanMusuh: Long = 0L
        private set
    var pasukanAwalKamu: Long = 0L
        private set
    var pasukanAwalMusuh: Long = 0L
        private set

    var berjalan: Boolean = false
        private set
    var bertarung: Boolean = false
        private set

    /** Momentum serbuan 0..1 — penuh saat berbaris menyerbu. */
    var momentum: Float = 0f
        private set

    /** Sisa tick bonus kerusakan dari tabrakan bermomentum. */
    var bonusSisa: Int = 0
        private set
    private var bonusAwal: Float = 0f

    var musuhKabur: Boolean = false
        private set
    var kamuKabur: Boolean = false
        private set

    val musuhHancur: Boolean
        get() = pasukanMusuh <= 0L || musuhKabur
    val kamuHancur: Boolean
        get() = pasukanKamu <= 0L || kamuKabur

    // Jangkar formasi = titik tengah GARIS DEPAN tiap pihak.
    private var kx: Float = 0f
    private var ky: Float = 0f
    private var mx: Float = 0f
    private var my: Float = 0f
    private var targetX: Float = -1f
    private var targetY: Float = -1f
    private var formasiSiap: Boolean = false
    private var tick: Long = 0L
    private var trauma: Float = 0f
    private var jedaKejar: Int = 0
    private var timerAkhir: Int = -1
    private var selesaiDipanggil: Boolean = false
    private var gradienLatar: LinearGradient? = null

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

    private fun jarakBaris(): Float = dp(17f)
    private fun jarakKolom(): Float =
        if (width == 0) dp(26f)
        else min(width * 0.74f / KOLOM, dp(30f))
    private fun setengahFormasi(): Float = jarakKolom() * (KOLOM - 1) / 2f
    private fun dalamFormasi(): Float = jarakBaris() * (PER_SISI / KOLOM - 1)

    /** Tetapkan kolam kedua pihak (dipanggil Activity sebelum mulai). */
    fun siapkan(kamu: Long, musuh: Long) {
        pasukanKamu = kamu
        pasukanMusuh = musuh
        pasukanAwalKamu = kamu
        pasukanAwalMusuh = musuh
    }

    /**
     * Bangun latar + formasi begitu ukuran arena diketahui
     * (dipanggil malas dari onDraw/langkah — pola yang sama
     * dengan view Miger lainnya).
     */
    private fun cekSiap() {
        if (formasiSiap || pasukanAwalKamu <= 0L) return
        if (width == 0 || height == 0) return
        gradienLatar = LinearGradient(
            0f, 0f, 0f, height.toFloat(),
            Color.parseColor("#2A1660"),
            Color.parseColor("#1B2A4A"),
            Shader.TileMode.CLAMP
        )
        dekor.clear()
        val acak = Random(20261206)
        repeat(26) {
            dekor.add(
                floatArrayOf(
                    acak.nextFloat() * width, acak.nextFloat() * height,
                    dp(3f) + acak.nextFloat() * dp(7f)
                )
            )
        }
        bangunFormasi()
    }

    private fun bangunFormasi() {
        formasiSiap = true
        prajuritKamu.clear()
        prajuritMusuh.clear()
        for (i in 0 until PER_SISI) {
            val kol = i % KOLOM
            val bar = i / KOLOM
            prajuritKamu.add(
                Prajurit(
                    kol, bar,
                    (Random.nextFloat() - 0.5f) * dp(5f),
                    (Random.nextFloat() - 0.5f) * dp(3f),
                    Random.nextFloat() * 6.28f
                )
            )
            prajuritMusuh.add(
                Prajurit(
                    kol, bar,
                    (Random.nextFloat() - 0.5f) * dp(5f),
                    (Random.nextFloat() - 0.5f) * dp(3f),
                    Random.nextFloat() * 6.28f
                )
            )
        }
        kx = width / 2f
        mx = width / 2f
        ky = min(height * 0.60f, height - dalamFormasi() - dp(56f))
        my = max(height * 0.30f, dalamFormasi() + dp(56f))
        targetX = kx
        targetY = ky
    }

    fun mulai() {
        if (berjalan || !formasiSiap) return
        berjalan = true
        handler.post(putaran)
    }

    fun berhenti() {
        berjalan = false
        handler.removeCallbacks(putaran)
    }

    /** Akhiri paksa (waktu misi habis) — Activity yang menilai. */
    fun akhiri() {
        if (!berjalan) return
        berhenti()
        panggilSelesai()
    }

    private fun panggilSelesai() {
        if (selesaiDipanggil) return
        selesaiDipanggil = true
        onSelesai?.invoke()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN ||
            event.action == MotionEvent.ACTION_MOVE
        ) {
            targetX = event.x
            targetY = event.y
            return true
        }
        return super.onTouchEvent(event)
    }

    private fun langkah() {
        cekSiap()
        tick++
        if (trauma > 0f) trauma = max(0f, trauma - 0.03f)
        if (bonusSisa > 0) bonusSisa--
        gerakkanPasukan()
        val celah = ky - my
        val sedangBentur = formasiSiap && !kamuHancur && !musuhHancur &&
            celah <= dp(19f)
        if (sedangBentur && !bertarung) {
            // Tabrakan! Momentum yang terkumpul jadi bonus.
            bertarung = true
            trauma = max(trauma, 0.38f)
            if (momentum > 0.15f) {
                bonusAwal = momentum
                bonusSisa = 90
                tambahPopup(
                    kx, my + dp(6f), "💥 TABRAKAN!",
                    Color.parseColor("#FFC93D")
                )
            }
            momentum = 0f
            jedaKejar = 0
        } else if (!sedangBentur && bertarung && celah > dp(42f)) {
            bertarung = false
            jedaKejar = 25
        }
        if (bertarung && tick % TICK_DAMAGE == 0L) terapkanDamage()
        perbaruiPrajurit(prajuritKamu, 1f)
        perbaruiPrajurit(prajuritMusuh, -1f)
        perbaruiPartikelPopup()
        if (bertarung && tick % 3L == 0L) {
            // Debu beterbangan di garis kontak.
            tambahPartikel(
                (kx + mx) / 2f + (Random.nextFloat() - 0.5f) *
                    setengahFormasi() * 1.5f,
                (ky + my) / 2f, 2
            )
        }
        // Akhir pertempuran: satu pihak musnah/kabur → beri
        // waktu animasi jatuhnya selesai, lalu laporkan.
        if (timerAkhir < 0 && (kamuHancur || musuhHancur)) {
            timerAkhir = 42
        }
        if (timerAkhir > 0) {
            timerAkhir--
            if (timerAkhir == 0) {
                berhenti()
                panggilSelesai()
            }
        }
        invalidate()
        onBerubah?.invoke()
    }

    private fun gerakkanPasukan() {
        if (!formasiSiap || kamuHancur || musuhHancur) return
        // --- Pasukanmu menuju titik seretan ---
        val dx = targetX - kx
        val dy = targetY - ky
        val jauh = kotlin.math.sqrt(dx * dx + dy * dy)
        val menyerbu = dy < -dp(4f) && targetY < ky
        if (jauh > dp(2f)) {
            val cepat = dp(3.4f)
            val langkahX = dx / jauh * min(cepat, jauh)
            val langkahY = dy / jauh * min(cepat, jauh)
            kx += langkahX
            ky += langkahY
            if (menyerbu) {
                momentum = min(1f, momentum + 0.022f)
            } else {
                momentum = max(0f, momentum - 0.012f)
            }
        } else {
            momentum = max(0f, momentum - 0.012f)
        }
        val setengah = setengahFormasi()
        kx = kx.coerceIn(setengah + dp(8f), width - setengah - dp(8f))
        ky = ky.coerceIn(dp(150f), height - dalamFormasi() - dp(12f))
        // Formasi tak boleh menembus formasi musuh — tapi
        // jarak tempurnya RAPAT (badan nyaris bersentuhan,
        // permintaan pengguna: jangan ada celah menganga).
        ky = max(ky, my + dp(15f))
        // --- Musuh mengejar / menahan garis ---
        if (jedaKejar > 0) {
            jedaKejar--
        } else if (!bertarung) {
            val celah = ky - my
            if (celah > dp(21f)) {
                my += min(dp(2.3f), celah - dp(15f))
            }
            val geser = (kx - mx).coerceIn(-dp(1.2f), dp(1.2f))
            mx += geser
            mx = mx.coerceIn(setengah + dp(8f), width - setengah - dp(8f))
            my = my.coerceAtLeast(dalamFormasi() + dp(12f))
        }
    }

    /** Satu tik pertarungan: korban dihitung dari KOLAM. */
    private fun terapkanDamage() {
        val totalAwal = pasukanAwalKamu + pasukanAwalMusuh
        val totalKini = pasukanKamu + pasukanMusuh
        if (totalAwal <= 0L) return
        // Akhir pertempuran dipercepat supaya tak berlarut.
        val multAkhir =
            1f + (1f - totalKini.toFloat() / totalAwal.toFloat()) * 0.9f
        // Momentum penuh = kerusakan 2,3× selama bonus —
        // satu-satunya jalan menumbangkan musuh 1,4× (jenis
        // misi 2) adalah menyerbu, mundur, menyerbu lagi.
        val multMom = if (bonusSisa > 0) 1f + 1.3f * bonusAwal else 1f
        var korbanMusuh = (pasukanKamu * 0.0055 * multAkhir * multMom *
            Random.nextDouble(0.75, 1.25)).toLong()
        var korbanKamu = (pasukanMusuh * 0.0055 * multAkhir *
            Random.nextDouble(0.75, 1.25)).toLong()
        korbanMusuh = min(korbanMusuh, pasukanMusuh)
        korbanKamu = min(korbanKamu, pasukanKamu)
        pasukanMusuh -= korbanMusuh
        pasukanKamu -= korbanKamu
        sinkronkanVisual(prajuritMusuh, pasukanMusuh, pasukanAwalMusuh)
        sinkronkanVisual(prajuritKamu, pasukanKamu, pasukanAwalKamu)
        // Kilat kena di baris depan kedua pihak.
        kilatkan(prajuritKamu)
        kilatkan(prajuritMusuh)
        if (korbanMusuh > 0L) {
            tambahPopup(
                mx + (Random.nextFloat() - 0.5f) * setengahFormasi(),
                my - dp(8f), "-${formatAngka.format(korbanMusuh)}",
                Color.parseColor("#FF8A80")
            )
        }
        if (korbanKamu > 0L) {
            tambahPopup(
                kx + (Random.nextFloat() - 0.5f) * setengahFormasi(),
                ky + dp(16f), "-${formatAngka.format(korbanKamu)}",
                Color.parseColor("#82B1FF")
            )
        }
        trauma = max(trauma, 0.06f)
        cekKabur()
    }

    /** Jatuhkan prajurit gambar sampai sebanding dengan kolam. */
    private fun sinkronkanVisual(
        daftar: MutableList<Prajurit>,
        kolam: Long,
        kolamAwal: Long
    ) {
        if (kolamAwal <= 0L) return
        val targetHidup = if (kolam <= 0L) 0
            else max(1, ceil(PER_SISI * kolam.toDouble() / kolamAwal).toInt())
        var hidup = daftar.count { it.keadaan == HIDUP }
        var perlu = hidup - targetHidup
        if (perlu <= 0) return
        perlu = min(perlu, 12)
        val depan = daftar.filter {
            it.keadaan == HIDUP && it.barisTarget <= 3
        }.shuffled()
        val belakang = daftar.filter {
            it.keadaan == HIDUP && it.barisTarget > 3
        }.shuffled()
        var iDepan = 0
        var iBelakang = 0
        while (perlu > 0) {
            val dariDepan = iDepan < depan.size &&
                (iBelakang >= belakang.size || Random.nextFloat() < 0.72f)
            val korban = if (dariDepan) {
                depan[iDepan++]
            } else if (iBelakang < belakang.size) {
                belakang[iBelakang++]
            } else {
                break
            }
            korban.keadaan = JATUH
            korban.jatuhProg = 0f
            korban.matiSisa = 90
            perlu--
            hidup--
        }
        // Barisan belakang MAJU mengisi baris yang kosong.
        rapikanBarisan(daftar)
    }

    /**
     * Padatkan formasi per kolom: prajurit hidup diurutkan
     * ulang dari baris 0 — yang di belakang maju ke depan
     * (posBaris dianimasikan menuju barisTarget di
     * perbaruiPrajurit, jadi mereka terlihat melangkah).
     */
    private fun rapikanBarisan(daftar: List<Prajurit>) {
        for (kolom in 0 until KOLOM) {
            val hidupKolom = daftar.filter {
                it.kolom == kolom && it.keadaan == HIDUP
            }.sortedBy { it.baris }
            hidupKolom.forEachIndexed { indeks, p ->
                p.barisTarget = indeks
            }
        }
    }

    private fun kilatkan(daftar: List<Prajurit>) {
        val depan = daftar.filter {
            it.keadaan == HIDUP && it.barisTarget <= 1
        }
        repeat(min(4, depan.size)) {
            if (depan.isNotEmpty()) {
                depan[Random.nextInt(depan.size)].kilat = 3
            }
        }
    }

    /** Pihak yang kolamnya runtuh berbalik kabur dari medan. */
    private fun cekKabur() {
        if (!musuhKabur && pasukanAwalMusuh > 0L &&
            pasukanMusuh > 0L &&
            pasukanMusuh <= pasukanAwalMusuh * 0.15 &&
            pasukanMusuh < pasukanKamu * 0.45
        ) {
            musuhKabur = true
            prajuritMusuh.forEach {
                if (it.keadaan == HIDUP) it.keadaan = KABUR
            }
            tambahPopup(mx, my - dp(20f), "🏳️ MUSUH KABUR!",
                Color.parseColor("#FFC93D"))
        }
        if (!kamuKabur && pasukanAwalKamu > 0L &&
            pasukanKamu > 0L &&
            pasukanKamu <= pasukanAwalKamu * 0.15 &&
            pasukanKamu < pasukanMusuh * 0.45
        ) {
            kamuKabur = true
            prajuritKamu.forEach {
                if (it.keadaan == HIDUP) it.keadaan = KABUR
            }
            tambahPopup(kx, ky + dp(24f), "🏳️ PASUKANMU KABUR!",
                Color.parseColor("#FF8A80"))
        }
    }

    private fun perbaruiPrajurit(daftar: List<Prajurit>, arah: Float) {
        for (p in daftar) {
            if (p.kilat > 0) p.kilat--
            when (p.keadaan) {
                HIDUP -> {
                    // Melangkah maju mengisi baris yang kosong.
                    val selisih = p.barisTarget - p.posBaris
                    if (abs(selisih) > 0.001f) {
                        p.posBaris += selisih.coerceIn(-0.10f, 0.10f)
                    }
                }
                JATUH -> {
                    if (p.jatuhProg < 1f) {
                        p.jatuhProg = min(1f, p.jatuhProg + 0.14f)
                    } else if (p.matiSisa > 0) {
                        p.matiSisa--
                        if (p.matiSisa == 0) p.keadaan = HILANG
                    }
                }
                KABUR -> {
                    p.lari += dp(4.2f)
                    if (p.lari > dp(280f)) p.keadaan = HILANG
                }
            }
        }
    }

    private fun tambahPartikel(x: Float, y: Float, jumlah: Int) {
        repeat(jumlah) {
            partikels.add(
                Partikel(
                    x, y,
                    (Random.nextFloat() - 0.5f) * dp(1.6f),
                    -Random.nextFloat() * dp(1.4f),
                    16 + Random.nextInt(14),
                    Color.parseColor("#BCAAA4"),
                    dp(2f) + Random.nextFloat() * dp(3f)
                )
            )
        }
        if (partikels.size > 130) {
            partikels.subList(0, partikels.size - 130).clear()
        }
    }

    private fun tambahPopup(x: Float, y: Float, teks: String, warna: Int) {
        popups.add(Popup(x, y, teks, 46, warna))
        if (popups.size > 8) popups.removeAt(0)
    }

    private fun perbaruiPartikelPopup() {
        val itP = partikels.iterator()
        while (itP.hasNext()) {
            val p = itP.next()
            p.x += p.vx
            p.y += p.vy
            p.vy += dp(0.03f)
            if (--p.sisa <= 0) itP.remove()
        }
        val itT = popups.iterator()
        while (itT.hasNext()) {
            val t = itT.next()
            t.y -= dp(0.7f)
            if (--t.sisa <= 0) itT.remove()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return
        cekSiap()
        canvas.save()
        if (trauma > 0f) {
            val g = trauma * trauma * dp(7f)
            canvas.translate(
                (Random.nextFloat() - 0.5f) * 2f * g,
                (Random.nextFloat() - 0.5f) * 2f * g
            )
        }
        // Latar medan + zona kedua pihak.
        paint.shader = gradienLatar
        paint.style = Paint.Style.FILL
        canvas.drawRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), paint)
        paint.shader = null
        paint.color = Color.parseColor("#FF1744")
        paint.alpha = 34
        canvas.drawRect(RectF(0f, 0f, width.toFloat(), height * 0.34f), paint)
        paint.color = Color.parseColor("#2979FF")
        canvas.drawRect(
            RectF(0f, height * 0.66f, width.toFloat(), height.toFloat()),
            paint
        )
        paint.alpha = 255
        // Noda tanah dekoratif.
        paint.color = Color.parseColor("#000000")
        paint.alpha = 46
        for (d in dekor) {
            canvas.drawCircle(d[0], d[1], d[2], paint)
        }
        paint.alpha = 255
        // Garis tengah.
        paint.color = Color.parseColor("#FFC93D")
        paint.alpha = 70
        paint.strokeWidth = dp(1.5f)
        var garisX = dp(6f)
        while (garisX < width) {
            canvas.drawLine(
                garisX, height / 2f, min(garisX + dp(16f), width.toFloat()),
                height / 2f, paint
            )
            garisX += dp(26f)
        }
        paint.alpha = 255
        if (formasiSiap) {
            gambarPenandaTarget(canvas)
            gambarPasukan(canvas, prajuritMusuh, mx, my, -1f,
                Color.parseColor("#EF5350"), Color.parseColor("#B71C1C"))
            gambarPasukan(canvas, prajuritKamu, kx, ky, 1f,
                Color.parseColor("#42A5F5"), Color.parseColor("#0D47A1"))
            gambarLabel(canvas)
        }
        // Partikel debu.
        for (p in partikels) {
            paint.color = p.warna
            paint.alpha = min(200, p.sisa * 12)
            canvas.drawCircle(p.x, p.y, p.ukuran, paint)
        }
        paint.alpha = 255
        // Popup angka korban.
        paint.textSize = dp(13f)
        for (t in popups) {
            paint.color = t.warna
            paint.alpha = min(255, t.sisa * 8)
            canvas.drawText(t.teks, t.x, t.y, paint)
        }
        paint.alpha = 255
        canvas.restore()
    }

    private fun gambarPenandaTarget(canvas: Canvas) {
        if (targetX < 0f || kamuHancur) return
        val denyut = 1f + 0.18f * sin(tick * 0.25f)
        paint.color = Color.parseColor("#FFC93D")
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(2f)
        canvas.drawCircle(targetX, targetY, dp(11f) * denyut, paint)
        paint.style = Paint.Style.FILL
        canvas.drawCircle(targetX, targetY, dp(2.5f), paint)
        // Tiang + bendera tujuan.
        paint.strokeWidth = dp(2f)
        canvas.drawLine(targetX, targetY, targetX, targetY - dp(24f), paint)
        val bendera = Path()
        bendera.moveTo(targetX, targetY - dp(24f))
        bendera.lineTo(targetX + dp(13f), targetY - dp(19f))
        bendera.lineTo(targetX, targetY - dp(14f))
        bendera.close()
        canvas.drawPath(bendera, paint)
    }

    private fun gambarPasukan(
        canvas: Canvas,
        daftar: List<Prajurit>,
        ax: Float,
        ay: Float,
        arah: Float,
        warnaBadan: Int,
        warnaGelap: Int
    ) {
        val u = dp(6.5f)
        val jarakK = jarakKolom()
        val jarakB = jarakBaris()
        for (p in daftar) {
            if (p.keadaan == HILANG) continue
            val ox = (p.kolom - (KOLOM - 1) / 2f) * jarakK + p.jx
            val oy = p.posBaris * jarakB * arah + p.jy
            var x = ax + ox
            var y = ay + oy
            if (p.keadaan == KABUR) {
                y += -arah * p.lari
            }
            // Tusukan baris depan saat bertarung.
            var tusuk = 0f
            if (p.keadaan == HIDUP && bertarung && p.barisTarget <= 1) {
                tusuk = max(0f, sin(tick * 0.55f + p.fase)) * dp(5.5f)
            }
            val yTusuk = y - arah * tusuk
            canvas.save()
            canvas.translate(x, yTusuk)
            if (p.keadaan == JATUH) {
                canvas.rotate(arah * 80f * p.jatuhProg)
                paint.alpha = if (p.jatuhProg >= 1f) {
                    max(0, p.matiSisa * 255 / 90)
                } else 255
            } else if (p.keadaan == KABUR) {
                canvas.rotate(arah * 12f)
                paint.alpha = max(0, 255 - (p.lari / dp(280f) * 255).toInt())
            } else {
                paint.alpha = 255
            }
            // Bayangan.
            paint.color = Color.parseColor("#000000")
            val alphaBayangan = paint.alpha
            paint.alpha = (alphaBayangan * 0.35f).toInt()
            canvas.save()
            canvas.translate(0f, u * 1.25f)
            canvas.scale(1f, 0.35f)
            canvas.drawCircle(0f, 0f, u * 0.95f, paint)
            canvas.restore()
            paint.alpha = alphaBayangan
            // Tombak (diturunkan saat kabur).
            if (p.keadaan != KABUR) {
                paint.color = Color.parseColor("#D7CCC8")
                paint.strokeWidth = dp(1.6f)
                val ujungY = -arah * u * 2.3f - arah * tusuk * 0.6f
                canvas.drawLine(u * 0.7f, -u * 0.2f, u * 0.85f, ujungY, paint)
                paint.color = Color.parseColor("#ECEFF1")
                canvas.drawCircle(u * 0.85f, ujungY, dp(1.6f), paint)
            }
            // Badan + kepala.
            paint.color = warnaBadan
            paint.style = Paint.Style.FILL
            canvas.drawCircle(0f, 0f, u, paint)
            paint.color = warnaGelap
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dp(1.2f)
            canvas.drawCircle(0f, 0f, u, paint)
            paint.style = Paint.Style.FILL
            paint.color = Color.parseColor("#FFCC80")
            canvas.drawCircle(0f, -u * 1.05f, u * 0.55f, paint)
            // Kilat kena.
            if (p.kilat > 0 && p.keadaan == HIDUP) {
                paint.color = Color.parseColor("#FFFFFF")
                paint.alpha = 150
                canvas.drawCircle(0f, 0f, u * 1.15f, paint)
                paint.alpha = 255
            }
            canvas.restore()
        }
    }

    /** Label angka kolam tepat di formasi masing-masing. */
    private fun gambarLabel(canvas: Canvas) {
        paint.textSize = dp(13f)
        paint.color = Color.parseColor("#FF8A80")
        canvas.drawText(
            "🔴 ${formatAngka.format(pasukanMusuh)}",
            mx, my - dalamFormasi() - dp(16f), paint
        )
        paint.color = Color.parseColor("#82B1FF")
        canvas.drawText(
            "🔵 ${formatAngka.format(pasukanKamu)}",
            kx, ky + dalamFormasi() + dp(30f), paint
        )
        if (bonusSisa > 0) {
            paint.color = Color.parseColor("#FFC93D")
            paint.textSize = dp(12f)
            canvas.drawText(
                "💥 BONUS TABRAKAN!",
                kx, ky + dalamFormasi() + dp(48f), paint
            )
        } else if (momentum > 0.3f && !bertarung) {
            paint.color = Color.parseColor("#FFC93D")
            paint.textSize = dp(12f)
            canvas.drawText(
                "🔥 MOMENTUM ${(momentum * 100).toInt()}%",
                kx, ky + dalamFormasi() + dp(48f), paint
            )
        }
    }
}
