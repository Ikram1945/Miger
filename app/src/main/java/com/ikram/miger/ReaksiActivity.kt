package com.ikram.miger

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton

/**
 * TUMPUK BALOK (dulu "Reaksi Kilat") — kini selalu MODE
 * MISI ACAK (masuknya dari START MISI di lobi): ketuk
 * layar untuk menjatuhkan balok yang berjalan; misinya
 * DIGAMBAR ULANG tiap sesi oleh [DataMiger.misiTumpukAcak]
 * (susun N balok / capai N jatuhan sempurna, masing-masing
 * dengan batas waktunya). Target tercapai → misi langsung
 * dinilai berhasil; tumpukan runtuh atau waktu habis
 * sebelum target = gagal. Lihat [TumpukView].
 */
class ReaksiActivity : AppCompatActivity() {

    private lateinit var arena: TumpukView
    private lateinit var tvInfo: TextView
    private lateinit var btnAmbil: MaterialButton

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
            segarkanInfo()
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
        setContentView(R.layout.activity_reaksi)
        DataMiger.muat(this)
        misi = DataMiger.misiTumpukAcak()

        arena = findViewById(R.id.arenaTumpuk)
        tvInfo = findViewById(R.id.tvInfoReaksi)
        btnAmbil = findViewById(R.id.btnAmbilTumpuk)

        findViewById<TextView>(R.id.btnKembaliReaksi).setOnClickListener {
            finish()
        }
        btnAmbil.setOnClickListener { arena.akhiri() }
        arena.rekor = DataMiger.rekorTumpuk
        arena.onBerubah = {
            segarkanInfo()
            // Target tercapai di tengah jalan → nilai sekarang juga.
            if (berjalan && !sudahSelesai && tercapai()) {
                arena.akhiri()
            }
        }
        arena.onSelesai = { selesai() }
        sisaDetik = (misi.waktuMs / 1000L).toInt()
        tvInfo.text =
            "${misi.teks} Hadiah: ${misi.hadiahKoin} koin • " +
                "Rekor: ${DataMiger.rekorTumpuk} balok • " +
                "Mulai otomatis sebentar lagi…"
        // Tanpa tombol mulai: permainan jalan sendiri
        // setelah misi sempat terbaca.
        handler.postDelayed({ if (!isFinishing) mulaiMisi() }, 1200L)
    }

    /** Jalankan misi: arena mulai + hitung mundur berjalan. */
    private fun mulaiMisi() {
        if (berjalan || sudahSelesai) return
        btnAmbil.isEnabled = true
        berjalan = true
        sisaDetik = (misi.waktuMs / 1000L).toInt()
        handler.postDelayed(hitungMundur, 1000L)
        arena.mulai()
        segarkanInfo()
    }

    /** Apakah target misi sesi ini sudah tercapai saat ini. */
    private fun tercapai(): Boolean = when (misi.jenis) {
        0 -> arena.jumlahBalok >= misi.target
        else -> arena.sempurna >= misi.target
    }

    override fun onPause() {
        berjalan = false
        handler.removeCallbacksAndMessages(null)
        arena.berhenti()
        DataMiger.simpan(this)
        super.onPause()
    }

    private fun segarkanInfo() {
        if (sudahSelesai) return
        val progres = when (misi.jenis) {
            0 -> "🧱 ${arena.jumlahBalok}/${misi.target} balok"
            else -> "⭐ sempurna ${arena.sempurna}/${misi.target}"
        }
        var teks = "⏱️ $sisaDetik dtk • $progres • " +
            "🧱 ${arena.jumlahBalok} balok"
        if (arena.beruntun > 1) {
            teks += " (beruntun ${arena.beruntun}×!)"
        }
        tvInfo.text = teks
    }

    private fun selesai() {
        if (sudahSelesai) return
        sudahSelesai = true
        berjalan = false
        handler.removeCallbacks(hitungMundur)
        val balok = arena.jumlahBalok
        val menang = tercapai()
        DataMiger.catatMisi(menang, misi.hadiahKoin)
        val progres = when (misi.jenis) {
            0 -> "$balok/${misi.target} balok"
            else -> "sempurna ${arena.sempurna}/${misi.target} " +
                "($balok balok)"
        }
        var pesan = if (menang) {
            "🏆 MISI BERHASIL! $progres → +${misi.hadiahKoin} koin"
        } else if (waktuHabis) {
            "⏰ WAKTU HABIS! Baru $progres — misi gagal."
        } else {
            "💀 Misi berakhir di $progres — target tak tercapai."
        }
        if (balok > DataMiger.rekorTumpuk) {
            DataMiger.rekorTumpuk = balok
            pesan += "\n🏆 REKOR BARU!"
        }
        pesan += " • Rekor: ${DataMiger.rekorTumpuk} balok"
        arena.rekor = DataMiger.rekorTumpuk
        btnAmbil.isEnabled = false
        DataMiger.simpan(this)
        tampilDialogSelesai(menang, pesan)
    }

    /**
     * Misi berakhir — menang atau gagal sama-sama ditutup
     * dialog "Misi Selesai" yang mengantar pulang ke lobi.
     * Tidak ada tombol misi lagi: misi berikutnya digambar
     * dari START MISI di lobi.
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
