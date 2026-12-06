package com.ikram.miger

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import java.text.NumberFormat
import java.util.Locale

/**
 * PERANG PASUKAN — menu baru Miger (perintah pengguna
 * 2026-12-06): pertempuran massal ala Rise of Kingdoms
 * tanpa libGDX. Selalu MODE MISI ACAK: misinya digambar
 * [DataMiger.misiPerangAcak] dan jumlah pasukan kedua pihak
 * diundi [DataMiger.undiPasukanPerang] — setara, menang
 * hemat pasukan, atau musuh 1,4× lebih besar.
 *
 * Kendali: SERET di arena untuk menggerakkan pasukanmu;
 * menyerbu dengan momentum memberi bonus tabrakan. Menang
 * = musuh musnah atau kabur sebelum waktu habis (jenis 1
 * juga menuntut sisa pasukanmu ≥ target). Pasukanmu musnah
 * atau kabur = gagal. Lihat [PerangView] untuk mesinnya.
 */
class PerangActivity : AppCompatActivity() {

    private lateinit var arena: PerangView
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

    private val formatAngka =
        NumberFormat.getIntegerInstance(Locale("in", "ID"))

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
        setContentView(R.layout.activity_perang)
        DataMiger.muat(this)
        misi = DataMiger.misiPerangAcak()

        arena = findViewById(R.id.arenaPerang)
        tvStatus = findViewById(R.id.tvStatusPerang)
        tvWaktu = findViewById(R.id.tvWaktuPerang)
        tvInfo = findViewById(R.id.tvInfoPerang)

        val (kamu, musuh) = DataMiger.undiPasukanPerang(misi.jenis)
        arena.siapkan(kamu, musuh)
        arena.onBerubah = { segarkanHud() }
        arena.onSelesai = { selesai() }
        sisaDetik = (misi.waktuMs / 1000L).toInt()
        val rekor = if (DataMiger.rekorPerang > 0L) {
            "Rekor: hancurkan ${formatAngka.format(DataMiger.rekorPerang)} musuh"
        } else {
            "Belum ada rekor kemenangan"
        }
        tvInfo.text =
            "${misi.teks} Hadiah: ${misi.hadiahKoin} koin • " +
                "$rekor • Mulai otomatis sebentar lagi…"
        segarkanHud()
        // Tanpa tombol mulai: pertempuran jalan sendiri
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
            "SERET jarimu untuk menggerakkan pasukan 🔵 — " +
                "menyerbu membangun 🔥 momentum, tabrakan " +
                "bermomentum memberi 💥 bonus kerusakan!"
        segarkanHud()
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
        var teks = "🔵 ${formatAngka.format(arena.pasukanKamu)} " +
            "⚔️ 🔴 ${formatAngka.format(arena.pasukanMusuh)}"
        if (arena.bonusSisa > 0) {
            teks += " • 💥 BONUS!"
        } else if (arena.momentum > 0.3f && !arena.bertarung) {
            teks += " • 🔥 ${(arena.momentum * 100).toInt()}%"
        } else if (arena.bertarung) {
            teks += " • ⚔️ BERTARUNG!"
        }
        tvStatus.text = teks
        tvWaktu.text = "⏱️ $sisaDetik dtk"
    }

    private fun selesai() {
        if (sudahSelesai) return
        sudahSelesai = true
        berjalan = false
        handler.removeCallbacks(hitungMundur)
        val sisaPersen = if (arena.pasukanAwalKamu > 0L) {
            (arena.pasukanKamu * 100L / arena.pasukanAwalKamu).toInt()
        } else {
            0
        }
        val menang = when {
            arena.kamuHancur -> false
            !arena.musuhHancur -> false
            misi.jenis == 1 -> sisaPersen >= misi.target
            else -> true
        }
        DataMiger.catatMisi(menang, misi.hadiahKoin)
        val musuhTumbang = arena.pasukanAwalMusuh - arena.pasukanMusuh
        val kamuTumbang = arena.pasukanAwalKamu - arena.pasukanKamu
        var pesan = when {
            menang ->
                "🏆 MUSUH HANCUR! Korban musuh " +
                    "${formatAngka.format(musuhTumbang)}, pasukanmu " +
                    "tersisa ${formatAngka.format(arena.pasukanKamu)} " +
                    "($sisaPersen%) → +${misi.hadiahKoin} koin"
            arena.kamuHancur ->
                "💀 PASUKANMU MUSNAH/KABUR setelah menumbangkan " +
                    "${formatAngka.format(musuhTumbang)} musuh — " +
                    "misi gagal."
            arena.musuhHancur && misi.jenis == 1 ->
                "⚔️ Musuh hancur, tapi pasukanmu tersisa " +
                    "$sisaPersen% (< ${misi.target}%) — terlalu " +
                    "mahal, misi gagal."
            waktuHabis ->
                "⏰ WAKTU HABIS! Musuh masih menyisakan " +
                    "${formatAngka.format(arena.pasukanMusuh)} " +
                    "pasukan — misi gagal."
            else ->
                "Pertempuran berakhir — misi gagal " +
                    "(korbanmu ${formatAngka.format(kamuTumbang)})."
        }
        if (menang && arena.pasukanAwalMusuh > DataMiger.rekorPerang) {
            DataMiger.rekorPerang = arena.pasukanAwalMusuh
            pesan += "\n🏆 REKOR BARU: musuh terbesar yang " +
                "pernah kau hancurkan!"
        }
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
