package com.ikram.miger

import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton

/**
 * TANGKAP KOIN (dulu "Ketuk Cepat") — kini selalu MODE
 * MISI ACAK (masuknya dari START MISI di lobi): geser
 * keranjang menangkap koin yang jatuh selama 30 detik;
 * misinya DIGAMBAR ULANG tiap sesi oleh
 * [DataMiger.misiTangkapAcak] (kumpulkan poin / tangkap
 * tiket / poin tanpa kena bom). Berhasil dapat hadiah
 * misi, gagal tidak; tiket yang tertangkap tetap jadi
 * tiket emas dan rekor skor tetap disimpan. Lihat
 * [TangkapKoinView] untuk mesin permainannya.
 */
class KetukActivity : AppCompatActivity() {

    private lateinit var arena: TangkapKoinView
    private lateinit var tvSkor: TextView
    private lateinit var tvWaktu: TextView
    private lateinit var tvInfo: TextView
    private lateinit var btnMulai: MaterialButton

    /** Misi sesi ini — digambar sekali saat layar dibuka. */
    private lateinit var misi: MisiAcak

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_ketuk)
        DataMiger.muat(this)
        misi = DataMiger.misiTangkapAcak()

        arena = findViewById(R.id.arenaTangkap)
        tvSkor = findViewById(R.id.tvSkorKetuk)
        tvWaktu = findViewById(R.id.tvWaktuKetuk)
        tvInfo = findViewById(R.id.tvInfoKetuk)
        btnMulai = findViewById(R.id.btnMulaiKetuk)

        findViewById<TextView>(R.id.btnKembaliKetuk).setOnClickListener {
            finish()
        }
        btnMulai.setOnClickListener {
            btnMulai.isEnabled = false
            tvInfo.text =
                "Geser jarimu di arena — tangkap 🪙 dan 🎟️, hindari 💣!"
            arena.mulai()
        }
        arena.onBerubah = { segarkanHud() }
        arena.onSelesai = { selesai() }
        segarkanHud()
        tvInfo.text =
            "${misi.teks} Hadiah: ${misi.hadiahKoin} koin • " +
                "Rekor: ${DataMiger.rekorTangkap} • " +
                "Tangkap koinnya, hindari bomnya (3 nyawa)."
    }

    override fun onPause() {
        arena.berhenti()
        DataMiger.simpan(this)
        super.onPause()
    }

    private fun segarkanHud() {
        var teks = "🪙 ${arena.skor}  ${"❤️".repeat(arena.nyawa)}"
        if (arena.perisai) teks += " 🛡️"
        if (arena.combo >= 5) teks += " 🔥×${arena.pengganda()}"
        tvSkor.text = teks
        tvWaktu.text = if (arena.frenzySisaMs > 0L) {
            "⭐ FRENZY!"
        } else {
            "⏱️ ${(arena.sisaMs + 999) / 1000} dtk"
        }
    }

    private fun selesai() {
        val skor = arena.skor
        val menang = when (misi.jenis) {
            0 -> skor >= misi.target
            1 -> arena.tiketTertangkap >= misi.target
            else -> skor >= misi.target && arena.nyawa >= 3
        }
        DataMiger.catatMisi(menang, misi.hadiahKoin)
        val tiketBonus = minOf(arena.tiketTertangkap, 2)
        DataMiger.tiket += tiketBonus
        val progres = when (misi.jenis) {
            0 -> "Skor $skor/${misi.target}"
            1 -> "Tiket ${arena.tiketTertangkap}/${misi.target}"
            else -> "Skor $skor/${misi.target}, nyawa ${arena.nyawa}/3"
        }
        var pesan = if (menang) {
            "🏆 MISI BERHASIL! $progres → +${misi.hadiahKoin} koin"
        } else {
            "💀 MISI GAGAL — $progres. Coba lagi!"
        }
        if (tiketBonus > 0) {
            pesan += " + $tiketBonus tiket emas"
        }
        if (skor > DataMiger.rekorTangkap) {
            DataMiger.rekorTangkap = skor
            pesan += "\n🏆 REKOR BARU!"
        }
        pesan += " • Rekor: ${DataMiger.rekorTangkap}"
        DataMiger.simpan(this)
        tampilDialogSelesai(menang, pesan)
    }

    /**
     * Misi berakhir — menang atau gagal sama-sama ditutup
     * dialog "Misi Selesai" yang mengantar pulang ke lobi.
     * Tidak ada tombol main lagi: misi berikutnya digambar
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
