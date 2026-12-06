package com.ikram.miger

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import java.text.NumberFormat
import java.util.Locale
import kotlin.random.Random

/**
 * DUEL vs BOT — BALAPAN KETUK 1 vs 1 — kini selalu MODE
 * MISI ACAK (masuknya dari START MISI di lobi): misinya
 * mengalahkan bot ke garis finis sebelum batas waktu
 * balapan (25 detik) habis, dan TINGKAT BOTNYA DIGAMBAR
 * ULANG tiap sesi oleh [DataMiger.misiDuelAcak] (Pemula /
 * Pro / Bandar — hadiah ikut naik). Karena permainan
 * dipilih ACAK oleh lobi, mode misi TANPA biaya masuk;
 * menang dapat hadiah misi + peluang tiket emas tingkat
 * itu, seri/kalah = misi gagal. Lihat [DuelRaceView].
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

    /** Misi sesi ini — jenisnya = indeks tingkat bot yang diundi. */
    private lateinit var misi: MisiAcak

    private lateinit var arena: DuelRaceView
    private lateinit var tvKoin: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvSkor: TextView
    private lateinit var btnMulai: MaterialButton
    private lateinit var btnTap: MaterialButton
    private val btnTingkat = mutableListOf<MaterialButton>()

    private val formatAngka =
        NumberFormat.getIntegerInstance(Locale("in", "ID"))

    private var bertanding: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_duel)
        DataMiger.muat(this)
        misi = DataMiger.misiDuelAcak()

        arena = findViewById(R.id.arenaDuel)
        tvKoin = findViewById(R.id.tvKoinDuel)
        tvStatus = findViewById(R.id.tvStatusDuel)
        tvSkor = findViewById(R.id.tvSkorDuel)
        btnMulai = findViewById(R.id.btnMulaiDuel)
        btnTap = findViewById(R.id.btnTapDuel)

        findViewById<TextView>(R.id.btnKembaliDuel).setOnClickListener {
            finish()
        }
        // Pilihan tingkat disembunyikan: mode misi mengundi
        // tingkat botnya sendiri dan tidak memungut biaya masuk.
        val ids = listOf(R.id.btnTingkat1, R.id.btnTingkat2, R.id.btnTingkat3)
        for (i in tingkatList.indices) {
            val b = findViewById<MaterialButton>(ids[i])
            btnTingkat.add(b)
            b.visibility = View.GONE
        }
        btnMulai.setOnClickListener { mulaiDuel() }
        btnTap.setOnClickListener { arena.tapPemain() }
        arena.onBerubah = { segarkanSkor() }
        arena.onSelesai = { hasil -> selesaiDuel(hasil) }

        arena.siapkan(tingkatList[misi.jenis].kecepatanBot)
        btnTap.isEnabled = false
        tvStatus.text =
            "${misi.teks} Hadiah: ${misi.hadiahKoin} koin • " +
                "Gratis — tekan MULAI BALAPAN!"
        segarkanSkor()
        tampilkanSaldo()
    }

    override fun onPause() {
        arena.berhenti()
        DataMiger.simpan(this)
        super.onPause()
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
        // Mode misi: tanpa biaya masuk (permainan dipilih acak).
        bertanding = true
        btnMulai.isEnabled = false
        btnTap.isEnabled = true
        tvStatus.text = "🏁 Balapan dimulai — KETUK secepatnya!"
        arena.mulai()
    }

    private fun selesaiDuel(hasil: Int) {
        val t = tingkatList[misi.jenis]
        val menang = hasil == 1
        DataMiger.catatMisi(menang, misi.hadiahKoin)
        val pesan = when (hasil) {
            1 -> {
                DataMiger.misiDuelMenang++
                var teks = "🏆 MISI BERHASIL! Menang dari bot → " +
                    "+${misi.hadiahKoin} koin"
                if (Random.nextFloat() < t.peluangTiket) {
                    DataMiger.tiket++
                    teks += " + 1 tiket emas 🎟️"
                }
                teks
            }
            0 -> "🤝 SERI! Tak ada yang finis tepat waktu — " +
                "misi gagal (harus menang). Coba lagi!"
            else -> "💀 KALAH — bot duluan sampai finis. Misi gagal."
        }
        tvStatus.text = pesan
        bertanding = false
        btnTap.isEnabled = false
        tampilkanSaldo()
        DataMiger.simpan(this)
        tampilDialogSelesai(menang, pesan)
    }

    /**
     * Misi berakhir — menang, seri, atau kalah sama-sama
     * ditutup dialog "Misi Selesai" yang mengantar pulang
     * ke lobi. Tidak ada tombol balapan lagi: misi
     * berikutnya digambar dari START MISI di lobi.
     */
    private fun tampilDialogSelesai(menang: Boolean, pesan: String) {
        if (isFinishing) return
        AlertDialog.Builder(this)
            .setTitle(
                if (menang) "🏆 MISI SELESAI — BERHASIL!"
                else "💀 MISI SELESAI — GAGAL"
            )
            .setMessage(pesan)
            .setCancelable(false)
            .setPositiveButton("🏠 Kembali ke Lobi") { _, _ -> finish() }
            .show()
    }

    private fun tampilkanSaldo() {
        tvKoin.text =
            "🪙 ${formatAngka.format(DataMiger.koin)} • " +
                "🎟️ ${DataMiger.tiket}"
    }
}
