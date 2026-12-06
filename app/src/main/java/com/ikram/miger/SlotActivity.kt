package com.ikram.miger

import android.animation.ValueAnimator
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import java.text.NumberFormat
import java.util.Locale

/**
 * SLOT MIGER ala Higgs Domino (FaFaFa) — versi canggih:
 * kotak 3×3, 5 garis bayar, 🌟 WILD, 🎟️ SCATTER → FREE
 * SPIN ×2, JACKPOT PROGRESIF (💎💎💎 garis tengah),
 * taruhan bertingkat, mode TURBO, PUTAR OTOMATIS
 * (10/30/50/100), dan animasi kasino: lampu kabinet
 * berkejaran, sel pemenang berdenyut, kolom berhenti
 * memantul, antisipasi scatter di kolom terakhir, hitung
 * naik kemenangan, dan spanduk BIG WIN / MEGA WIN.
 * Logika penilaian murni ada di [SlotMesin].
 *
 * Free spin & auto berjalan berantai lewat
 * [jadwalkanBerikutnya]; sisa rantai hanya hidup di
 * ingatan (keluar layar di tengah rantai
 * menghanguskannya), tapi rantai yang terpotong jeda
 * dilanjutkan lagi saat layar kembali.
 */
class SlotActivity : AppCompatActivity() {

    private lateinit var tvKoin: TextView
    private lateinit var tvLampu: TextView
    private lateinit var tvJackpot: TextView
    private lateinit var tvBigWin: TextView
    private lateinit var tvHasil: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvBet: TextView
    private lateinit var btnSpin: MaterialButton
    private lateinit var btnBetMin: MaterialButton
    private lateinit var btnBetPlus: MaterialButton
    private lateinit var btnAuto: MaterialButton
    private lateinit var btnTurbo: MaterialButton
    private val sel = mutableListOf<TextView>()

    private val handler = Handler(Looper.getMainLooper())
    private val formatAngka =
        NumberFormat.getIntegerInstance(Locale("in", "ID"))
    private var berputar = false
    private var indeksBet = 0
    private var freeSpinSisa = 0
    private var autoSisa = 0
    private var turbo = false

    private val taruhan: Long
        get() = SlotMesin.TARUHAN[indeksBet]

    // Lampu kabinet berkejaran selama mesin sibuk / merayakan.
    private val polaLampu = listOf(
        "🔴 🟡 🟢 🔵 🟣 🟠 🔴",
        "🟠 🔴 🟡 🟢 🔵 🟣 🟠",
        "🟣 🟠 🔴 🟡 🟢 🔵 🟣",
        "🔵 🟣 🟠 🔴 🟡 🟢 🔵"
    )
    private var indeksLampu = 0
    private val animasiLampu = object : Runnable {
        override fun run() {
            indeksLampu = (indeksLampu + 1) % polaLampu.size
            tvLampu.text = polaLampu[indeksLampu]
            handler.postDelayed(this, if (turbo) 140L else 280L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_slot)

        tvKoin = findViewById(R.id.tvKoinSlot)
        tvLampu = findViewById(R.id.tvLampuSlot)
        tvJackpot = findViewById(R.id.tvJackpotSlot)
        tvBigWin = findViewById(R.id.tvBigWinSlot)
        tvHasil = findViewById(R.id.tvHasilSlot)
        tvStatus = findViewById(R.id.tvFreeSpinSlot)
        tvBet = findViewById(R.id.tvBetSlot)
        btnSpin = findViewById(R.id.btnSpin)
        btnBetMin = findViewById(R.id.btnBetMin)
        btnBetPlus = findViewById(R.id.btnBetPlus)
        btnAuto = findViewById(R.id.btnAutoSlot)
        btnTurbo = findViewById(R.id.btnTurboSlot)
        val idSel = listOf(
            R.id.tvSel1, R.id.tvSel2, R.id.tvSel3,
            R.id.tvSel4, R.id.tvSel5, R.id.tvSel6,
            R.id.tvSel7, R.id.tvSel8, R.id.tvSel9
        )
        for (id in idSel) sel.add(findViewById(id))
        findViewById<TextView>(R.id.btnKembaliSlot).setOnClickListener {
            finish()
        }
        btnSpin.setOnClickListener { putar(gratis = false) }
        btnBetMin.setOnClickListener { ubahBet(-1) }
        btnBetPlus.setOnClickListener { ubahBet(1) }
        btnAuto.setOnClickListener { tekanAuto() }
        btnTurbo.setOnClickListener { tekanTurbo() }

        DataMiger.muat(this)
        segarkanBet()
        segarkanJackpot()
        tampilkanSaldo()
    }

    override fun onPause() {
        handler.removeCallbacksAndMessages(null)
        berputar = false
        DataMiger.simpan(this)
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        // Rantai (free spin / auto) yang terpotong jeda
        // dilanjutkan; selain itu pastikan tombol tidak
        // menggantung nonaktif gara-gara animasi terpotong.
        if (!berputar && (freeSpinSisa > 0 || autoSisa > 0)) {
            btnSpin.isEnabled = false
            handler.postDelayed({ jadwalkanBerikutnya() }, 800)
        } else if (!berputar) {
            segarkanBet()
            btnSpin.isEnabled = true
        }
    }

    private fun tampilkanSaldo() {
        tvKoin.text =
            "🪙 ${formatAngka.format(DataMiger.koin)} • " +
                "🎟️ ${DataMiger.tiket}"
    }

    private fun segarkanJackpot() {
        tvJackpot.text =
            "👑 JACKPOT: ${formatAngka.format(DataMiger.jackpotSlot)} koin"
    }

    private fun ubahBet(arah: Int) {
        if (berputar || freeSpinSisa > 0 || autoSisa > 0) return
        indeksBet = (indeksBet + arah)
            .coerceIn(0, SlotMesin.TARUHAN.size - 1)
        segarkanBet()
    }

    private fun segarkanBet() {
        tvBet.text = "Taruhan: ${formatAngka.format(taruhan)} koin " +
            "(${formatAngka.format(taruhan / 5)} per garis)"
        btnSpin.text = "🎰 PUTAR — ${formatAngka.format(taruhan)} KOIN"
        btnBetMin.isEnabled = indeksBet > 0 && !berputar
        btnBetPlus.isEnabled =
            indeksBet < SlotMesin.TARUHAN.size - 1 && !berputar
    }

    private fun segarkanStatus() {
        val bagian = mutableListOf<String>()
        if (freeSpinSisa > 0) {
            bagian.add("🎁 FREE SPIN tersisa: $freeSpinSisa (garis ×2!)")
        }
        if (autoSisa > 0) {
            bagian.add("🔁 AUTO tersisa: $autoSisa")
        }
        tvStatus.text = bagian.joinToString(" • ")
        btnAuto.text = if (autoSisa > 0) {
            "⏹ STOP AUTO ($autoSisa)"
        } else {
            "🔁 PUTAR OTOMATIS"
        }
    }

    /** Tombol auto: mulai lewat menu pilihan, atau hentikan. */
    private fun tekanAuto() {
        if (autoSisa > 0) {
            autoSisa = 0
            segarkanStatus()
            tvHasil.text = "🔁 Putar otomatis dihentikan."
            return
        }
        if (berputar || freeSpinSisa > 0) return
        val pilihan: Array<CharSequence> = arrayOf(
            "10 putaran", "30 putaran", "50 putaran", "100 putaran"
        )
        val jumlah = intArrayOf(10, 30, 50, 100)
        AlertDialog.Builder(this)
            .setTitle("🔁 Putar Otomatis")
            .setItems(pilihan) { _, i ->
                autoSisa = jumlah[i]
                segarkanStatus()
                if (!jadwalkanBerikutnya()) {
                    autoSisa = 0
                    segarkanStatus()
                }
            }
            .show()
    }

    private fun tekanTurbo() {
        if (berputar) return
        turbo = !turbo
        btnTurbo.text = if (turbo) "⚡ TURBO: NYALA" else "⚡ TURBO: MATI"
        Toast.makeText(
            this,
            if (turbo) "⚡ Turbo NYALA — putaran kilat!"
            else "⚡ Turbo mati — putaran normal.",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun putar(gratis: Boolean) {
        if (berputar) return
        if (!gratis) {
            if (DataMiger.koin < taruhan) {
                Toast.makeText(
                    this,
                    "Koin kurang untuk taruhan " +
                        "${formatAngka.format(taruhan)}! Turunkan " +
                        "taruhan, klaim bonus harian, atau menangkan " +
                        "misi dulu.",
                    Toast.LENGTH_LONG
                ).show()
                autoSisa = 0
                segarkanStatus()
                return
            }
            DataMiger.tambahKoin(-taruhan)
            DataMiger.tumbuhJackpot(taruhan)
            DataMiger.totalSpin++
            DataMiger.totalMain++
            DataMiger.misiSpin++
            segarkanJackpot()
        }
        berputar = true
        btnSpin.isEnabled = false
        btnBetMin.isEnabled = false
        btnBetPlus.isEnabled = false
        tvBigWin.visibility = View.INVISIBLE
        for (s in sel) {
            s.scaleX = 1f
            s.scaleY = 1f
        }
        tvHasil.text = if (gratis) "🎁 Free spin…" else "Berputar…"
        tampilkanSaldo()
        handler.removeCallbacks(animasiLampu)
        handler.post(animasiLampu)

        val akhir = SlotMesin.gridAcak()
        // Antisipasi: 2+ scatter sudah tampak di dua kolom
        // pertama → kolom terakhir berputar jauh lebih lama.
        val duaKolom = listOf(0, 3, 6, 1, 4, 7).count {
            akhir[it] == SlotMesin.SCATTER
        }
        val antisipasi = duaKolom >= 2
        val jeda = if (turbo) 35L else 70L
        val hentiDasar = if (turbo) intArrayOf(3, 6, 9)
            else intArrayOf(6, 11, 16)
        val hentiAkhir = if (antisipasi) hentiDasar[2] + 14
            else hentiDasar[2]
        var centang = 0
        val animasi = object : Runnable {
            override fun run() {
                centang++
                for (i in 0 until 9) {
                    val kolom = i % 3
                    val berhentiPada = if (kolom == 2) {
                        hentiAkhir
                    } else {
                        hentiDasar[kolom]
                    }
                    if (centang < berhentiPada) {
                        sel[i].text = SlotMesin.simbolAcak()
                        if (antisipasi && kolom == 2 &&
                            centang >= hentiDasar[2]
                        ) {
                            // Kolom penentu berdenyut menunggu.
                            val skala = if (centang % 2 == 0) 1.18f else 1f
                            sel[i].scaleX = skala
                            sel[i].scaleY = skala
                        }
                    } else {
                        if (sel[i].text != akhir[i]) {
                            sel[i].text = akhir[i]
                            sel[i].scaleX = 1f
                            sel[i].scaleY = 1f
                            // Pantulan kecil saat kolom berhenti.
                            sel[i].animate().scaleX(1.16f).scaleY(1.16f)
                                .setDuration(90)
                                .withEndAction {
                                    sel[i].animate().scaleX(1f).scaleY(1f)
                                        .setDuration(120).start()
                                }
                                .start()
                        }
                    }
                }
                if (antisipasi && centang == hentiDasar[2]) {
                    tvHasil.text =
                        "🎟️🎟️ Dua scatter! Satu lagi untuk FREE SPIN…"
                }
                if (centang < hentiAkhir) {
                    handler.postDelayed(this, jeda)
                } else {
                    selesaikan(akhir, gratis)
                }
            }
        }
        handler.post(animasi)
    }

    private fun selesaikan(akhir: List<String>, gratis: Boolean) {
        berputar = false
        val hasil = SlotMesin.nilai(akhir, taruhan, sedangFreeSpin = gratis)
        var hadiahJackpot = 0L
        if (hasil.jackpot) {
            hadiahJackpot = DataMiger.ambilJackpot()
            segarkanJackpot()
        }
        val totalMenang = hasil.koin + hadiahJackpot
        if (totalMenang > 0) {
            DataMiger.tambahKoin(totalMenang)
            if (!gratis) DataMiger.totalMenang++
        }
        if (hasil.scatter >= 3) {
            DataMiger.tiket += hasil.scatter
            freeSpinSisa += SlotMesin.FREE_SPIN_DARI_SCATTER
        }
        if (!gratis) DataMiger.tambahXp(5)
        DataMiger.simpan(this)
        tampilkanSaldo()
        segarkanStatus()

        // Sorot sel pemenang dengan denyut.
        for (i in hasil.selMenang) {
            sel[i].animate().scaleX(1.28f).scaleY(1.28f)
                .setDuration(170)
                .withEndAction {
                    sel[i].animate().scaleX(1f).scaleY(1f)
                        .setDuration(170)
                        .withEndAction {
                            sel[i].animate().scaleX(1.22f).scaleY(1.22f)
                                .setDuration(170)
                                .withEndAction {
                                    sel[i].animate().scaleX(1f).scaleY(1f)
                                        .setDuration(170).start()
                                }
                                .start()
                        }
                        .start()
                }
                .start()
        }

        val pesanAkhir = buildString {
            if (hasil.jackpot) {
                append(
                    "👑👑👑 JACKPOT PROGRESIF! " +
                        "+${formatAngka.format(hadiahJackpot)} koin!!"
                )
            }
            if (hasil.koin > 0) {
                if (isNotEmpty()) append("\n")
                append(
                    "🎉 Menang ${formatAngka.format(hasil.koin)} koin " +
                        "dari ${hasil.garisMenang} garis!"
                )
                if (gratis) append(" (free spin ×2)")
            }
            if (hasil.scatter >= 3) {
                if (isNotEmpty()) append("\n")
                append(
                    "🎟️ SCATTER ×${hasil.scatter}! " +
                        "+${hasil.scatter} tiket emas & " +
                        "+${SlotMesin.FREE_SPIN_DARI_SCATTER} FREE SPIN!"
                )
            }
            if (isEmpty()) append("Belum beruntung. Coba lagi!")
        }

        if (totalMenang > 0) {
            // Hitung naik menuju total kemenangan.
            val penghitung = ValueAnimator.ofInt(0, totalMenang.toInt())
            penghitung.duration = 900L
            var tuntas = false
            penghitung.addUpdateListener { a ->
                val v = a.animatedValue as Int
                tvHasil.text =
                    "🎉 Menang ${formatAngka.format(v.toLong())} koin…"
                if (v >= totalMenang.toInt() && !tuntas) {
                    tuntas = true
                    tvHasil.text = pesanAkhir
                }
            }
            penghitung.start()
            // Spanduk perayaan untuk kemenangan besar.
            val spanduk = when {
                hasil.jackpot -> "👑 JACKPOT!!! 👑"
                totalMenang >= taruhan * 25 -> "👑 MEGA WIN!"
                totalMenang >= taruhan * 10 -> "💰 BIG WIN!"
                else -> null
            }
            if (spanduk != null) {
                tvBigWin.text = spanduk
                tvBigWin.visibility = View.VISIBLE
                tvBigWin.alpha = 1f
                tvBigWin.scaleX = 0.4f
                tvBigWin.scaleY = 0.4f
                tvBigWin.animate().scaleX(1.08f).scaleY(1.08f)
                    .setDuration(260)
                    .withEndAction {
                        tvBigWin.animate().scaleX(1f).scaleY(1f)
                            .setDuration(140)
                            .withEndAction {
                                tvBigWin.animate().alpha(0f)
                                    .setStartDelay(1500)
                                    .setDuration(400)
                                    .withEndAction {
                                        tvBigWin.visibility = View.INVISIBLE
                                        tvBigWin.alpha = 1f
                                    }
                                    .start()
                            }
                            .start()
                    }
                    .start()
            }
        } else {
            tvHasil.text = pesanAkhir
        }

        // Lampu berhenti berkejaran kecuali sedang merayakan.
        if (totalMenang < taruhan * 10 && !hasil.jackpot) {
            handler.removeCallbacks(animasiLampu)
        } else {
            handler.postDelayed(
                { handler.removeCallbacks(animasiLampu) }, 2000L
            )
        }

        if (!jadwalkanBerikutnya()) {
            segarkanBet()
            btnSpin.isEnabled = true
        }
    }

    /**
     * Tentukan langkah rantai berikutnya: free spin selalu
     * didahulukan, lalu putaran otomatis berbayar (berhenti
     * sendiri bila koin kurang). True bila ada yang terjadwal.
     */
    private fun jadwalkanBerikutnya(): Boolean {
        if (freeSpinSisa > 0) {
            freeSpinSisa--
            segarkanStatus()
            btnSpin.isEnabled = false
            btnSpin.text = "🎁 FREE SPIN…"
            handler.postDelayed(
                { putar(gratis = true) }, if (turbo) 550L else 1100L
            )
            return true
        }
        if (autoSisa > 0) {
            if (DataMiger.koin < taruhan) {
                autoSisa = 0
                segarkanStatus()
                tvHasil.text =
                    "🔁 Putar otomatis berhenti: koin kurang."
                return false
            }
            autoSisa--
            segarkanStatus()
            btnSpin.isEnabled = false
            btnSpin.text = "🔁 AUTO…"
            handler.postDelayed(
                { putar(gratis = false) }, if (turbo) 550L else 1100L
            )
            return true
        }
        return false
    }
}
