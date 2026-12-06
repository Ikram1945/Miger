package com.ikram.miger

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

/**
 * LOMPAT RINTANGAN — mini-game keempat, selalu MODE MISI
 * ACAK (masuknya dari START MISI di lobi): rubah berlari
 * sendiri di trek senja; ketuk layar untuk melompat,
 * ketuk lagi di udara untuk lompat ganda. Misinya
 * DIGAMBAR ULANG tiap sesi oleh [DataMiger.misiLompatAcak]
 * (lompati N rintangan / kumpulkan N koin / bertahan
 * N detik). Target tercapai → misi langsung dinilai;
 * nyawa habis atau waktu habis sebelum target = gagal.
 * Lihat [LompatView] untuk mesin permainannya.
 */
class LompatActivity : AppCompatActivity() {

    private lateinit var arena: LompatView
    private lateinit var tvStatus: TextView
    private lateinit var tvWaktu: TextView
    private lateinit var tvInfo: TextView

    /** Misi sesi ini — digambar sekali saat layar dibuka. */
    private lateinit var misi: MisiAcak

    private val handler = Handler(Looper.getMainLooper())
    private var sisaDetik: Int = 0
    private var berjalan: Boolean = false
    private var sudahSelesai: Boolean = false
    private var waktuHabis: Boolean = false

    private val hitungMundur = object : Runnable {
        override fun run() {
            if (!berjalan) return
            sisaDetik--
            segarkanHud()
            if (sisaDetik <= 0) {
                waktuHabis = true
                arena.akhiri()
                return
            }
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_lompat)
        DataMiger.muat(this)
        misi = DataMiger.misiLompatAcak()

        arena = findViewById(R.id.arenaLompat)
        tvStatus = findViewById(R.id.tvStatusLompat)
        tvWaktu = findViewById(R.id.tvWaktuLompat)
        tvInfo = findViewById(R.id.tvInfoLompat)

        arena.onBerubah = {
            segarkanHud()
            // Target tercapai di tengah jalan → nilai sekarang juga.
            if (berjalan && !sudahSelesai && tercapai()) {
                arena.akhiri()
            }
        }
        arena.onSelesai = { selesai() }
        sisaDetik = (misi.waktuMs / 1000L).toInt()
        tvInfo.text =
            "${misi.teks} Hadiah: ${misi.hadiahKoin} koin • " +
                "Rekor: ${DataMiger.rekorLompat} m • " +
                "Mulai otomatis sebentar lagi…"
        segarkanHud()
        // Tanpa tombol mulai: permainan jalan sendiri
        // setelah misi sempat terbaca.
        handler.postDelayed({ if (!isFinishing) mulaiMisi() }, 1200L)
    }

    /** Jalankan misi: arena mulai + hitung mundur berjalan. */
    private fun mulaiMisi() {
        if (berjalan || sudahSelesai) return
        berjalan = true
        sisaDetik = (misi.waktuMs / 1000L).toInt()
        handler.postDelayed(hitungMundur, 1000L)
        arena.mulai()
        tvInfo.text =
            "Ketuk layar untuk melompat — ketuk lagi di udara " +
                "untuk LOMPAT GANDA. Elang 🦅 dilewati dari bawah!"
        segarkanHud()
    }

    /** Target misi (jenis 2 dinilai dari waktu, bukan di sini). */
    private fun tercapai(): Boolean = when (misi.jenis) {
        0 -> arena.rintanganLolos >= misi.target
        1 -> arena.koinTertangkap >= misi.target
        else -> false
    }

    override fun onPause() {
        berjalan = false
        handler.removeCallbacksAndMessages(null)
        arena.berhenti()
        DataMiger.simpan(this)
        super.onPause()
    }

    private fun segarkanHud() {
        if (sudahSelesai) return
        tvStatus.text =
            "🏃 ${arena.jarakM} m • ✔ ${arena.rintanganLolos} • " +
                "🪙 ${arena.koinTertangkap} • " +
                "❤️".repeat(arena.nyawa)
        tvWaktu.text = "⏱️ $sisaDetik dtk"
    }

    private fun selesai() {
        if (sudahSelesai) return
        sudahSelesai = true
        berjalan = false
        handler.removeCallbacks(hitungMundur)
        val menang = when (misi.jenis) {
            0, 1 -> tercapai()
            else -> waktuHabis && arena.nyawa > 0
        }
        DataMiger.catatMisi(menang, misi.hadiahKoin)
        val progres = when (misi.jenis) {
            0 -> "rintangan ${arena.rintanganLolos}/${misi.target}"
            1 -> "koin ${arena.koinTertangkap}/${misi.target}"
            else -> "bertahan dengan ${arena.nyawa} nyawa " +
                "(${arena.jarakM} m)"
        }
        var pesan = if (menang) {
            "🏆 MISI BERHASIL! $progres → +${misi.hadiahKoin} koin"
        } else if (!waktuHabis && arena.nyawa <= 0) {
            "💀 NYAWA HABIS di $progres — misi gagal."
        } else {
            "⏰ WAKTU HABIS! Baru $progres — misi gagal."
        }
        if (arena.jarakM > DataMiger.rekorLompat) {
            DataMiger.rekorLompat = arena.jarakM
            pesan += "\n🏆 REKOR JARAK BARU!"
        }
        pesan += " • Rekor: ${DataMiger.rekorLompat} m"
        DataMiger.simpan(this)
        tampilDialogSelesai(menang, pesan)
    }

    /**
     * Misi berakhir — menang atau gagal sama-sama ditutup
     * dialog "Misi Selesai" yang mengantar pulang ke lobi.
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
}
