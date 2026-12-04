package com.ikram.miger

import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import java.text.NumberFormat
import java.util.Locale
import kotlin.random.Random

/**
 * DUEL vs BOT — BALAPAN KETUK 1 vs 1 ala MaGer: pilih
 * tingkat, bayar koin masuk, lalu ketuk tombol secepat
 * mungkin untuk mengalahkan bot ke garis finis. Menang
 * dibayar 2× modal dipotong 10% dan berpeluang dapat
 * tiket emas; seri mengembalikan modal. Lihat
 * [DuelRaceView] untuk arenanya.
 */
class DuelActivity : AppCompatActivity() {

    private data class Tingkat(
        val nama: String,
        val biaya: Long,
        val kecepatanBot: Float,
        val peluangTiket: Float
    )

    private val tingkatList = listOf(
        Tingkat("🌱 Pemula — 30 koin", 30L, 0.0075f, 0.25f),
        Tingkat("🔥 Pro — 75 koin", 75L, 0.0105f, 0.35f),
        Tingkat("👑 Bandar — 150 koin", 150L, 0.0140f, 0.50f)
    )

    private lateinit var arena: DuelRaceView
    private lateinit var tvKoin: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvSkor: TextView
    private lateinit var btnMulai: MaterialButton
    private lateinit var btnTap: MaterialButton
    private val btnTingkat = mutableListOf<MaterialButton>()

    private val formatAngka =
        NumberFormat.getIntegerInstance(Locale("in", "ID"))

    private var pilihan: Int = 0
    private var bertanding: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_duel)
        DataMiger.muat(this)

        arena = findViewById(R.id.arenaDuel)
        tvKoin = findViewById(R.id.tvKoinDuel)
        tvStatus = findViewById(R.id.tvStatusDuel)
        tvSkor = findViewById(R.id.tvSkorDuel)
        btnMulai = findViewById(R.id.btnMulaiDuel)
        btnTap = findViewById(R.id.btnTapDuel)

        findViewById<TextView>(R.id.btnKembaliDuel).setOnClickListener {
            finish()
        }
        val ids = listOf(R.id.btnTingkat1, R.id.btnTingkat2, R.id.btnTingkat3)
        for (i in tingkatList.indices) {
            val b = findViewById<MaterialButton>(ids[i])
            btnTingkat.add(b)
            b.text = tingkatList[i].nama
            b.setOnClickListener {
                pilihan = i
                arena.siapkan(tingkatList[i].kecepatanBot)
                segarkanPilihan()
            }
        }
        btnMulai.setOnClickListener { mulaiDuel() }
        btnTap.setOnClickListener { arena.tapPemain() }
        arena.onBerubah = { segarkanSkor() }
        arena.onSelesai = { hasil -> selesaiDuel(hasil) }

        arena.siapkan(tingkatList[0].kecepatanBot)
        btnTap.isEnabled = false
        segarkanPilihan()
        tampilkanSaldo()
    }

    override fun onPause() {
        arena.berhenti()
        DataMiger.simpan(this)
        super.onPause()
    }

    private fun segarkanPilihan() {
        for ((i, b) in btnTingkat.withIndex()) {
            b.text = if (i == pilihan) {
                "✅ ${tingkatList[i].nama}"
            } else {
                tingkatList[i].nama
            }
            b.isEnabled = !bertanding
        }
        tvStatus.text = "Tingkat dipilih: ${tingkatList[pilihan].nama}. " +
            "Tekan MULAI BALAPAN!"
        segarkanSkor()
    }

    private fun segarkanSkor() {
        tvSkor.text =
            "🤖 ${(arena.progresBot * 100).toInt()}%   •   " +
                "🏃 ${(arena.progresKamu * 100).toInt()}%"
        val fase = arena.teksFase()
        if (bertanding && fase != null) {
            tvStatus.text =
                if (fase == "GO!") "🏁 GO! KETUK!"
                else "Bersiap… $fase"
        } else if (bertanding && arena.boostSisa > 0) {
            tvStatus.text = "🔥 BOOST! Melaju kencang!"
        } else if (bertanding) {
            tvStatus.text = "🏁 Balapan berjalan — KETUK!"
        }
    }

    private fun mulaiDuel() {
        val t = tingkatList[pilihan]
        if (DataMiger.koin < t.biaya) {
            tvStatus.text =
                "Koin kurang! Perlu ${t.biaya} koin — kumpulkan dulu " +
                    "dari slot / mini-game / bonus harian."
            return
        }
        DataMiger.tambahKoin(-t.biaya)
        DataMiger.simpan(this)
        tampilkanSaldo()
        bertanding = true
        btnMulai.isEnabled = false
        btnTap.isEnabled = true
        for (b in btnTingkat) b.isEnabled = false
        tvStatus.text = "🏁 Balapan dimulai — KETUK secepatnya!"
        arena.mulai()
    }

    private fun selesaiDuel(hasil: Int) {
        val t = tingkatList[pilihan]
        DataMiger.totalMain++
        DataMiger.tambahXp(10)
        val pesan = when (hasil) {
            1 -> {
                val hadiah = t.biaya * 2 * 9 / 10
                DataMiger.tambahKoin(hadiah)
                DataMiger.totalMenang++
                DataMiger.misiDuelMenang++
                DataMiger.tambahXp(15)
                var teks = "🏆 MENANG! +$hadiah koin"
                if (Random.nextFloat() < t.peluangTiket) {
                    DataMiger.tiket++
                    teks += " + 1 tiket emas 🎟️"
                }
                teks
            }
            0 -> {
                DataMiger.tambahKoin(t.biaya)
                "🤝 SERI! Modal ${t.biaya} koin kembali."
            }
            else -> "💀 Bot duluan sampai finis. ${t.biaya} koin melayang."
        }
        tvStatus.text = pesan
        bertanding = false
        btnMulai.isEnabled = true
        btnTap.isEnabled = false
        for (b in btnTingkat) b.isEnabled = true
        tampilkanSaldo()
        DataMiger.simpan(this)
    }

    private fun tampilkanSaldo() {
        tvKoin.text =
            "🪙 ${formatAngka.format(DataMiger.koin)} • " +
                "🎟️ ${DataMiger.tiket}"
    }
}
