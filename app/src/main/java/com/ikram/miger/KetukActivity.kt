package com.ikram.miger

import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton

/**
 * TANGKAP KOIN (dulu "Ketuk Cepat"): geser keranjang
 * menangkap koin yang jatuh selama 30 detik. Skor jadi
 * koin (maks 150), tiap tiket tertangkap memberi peluang
 * tiket emas, dan rekor skor disimpan. Lihat
 * [TangkapKoinView] untuk mesin permainannya.
 */
class KetukActivity : AppCompatActivity() {

    private lateinit var arena: TangkapKoinView
    private lateinit var tvSkor: TextView
    private lateinit var tvWaktu: TextView
    private lateinit var tvInfo: TextView
    private lateinit var btnMulai: MaterialButton

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_ketuk)
        DataMiger.muat(this)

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
            "Rekor: ${DataMiger.rekorTangkap} • Tangkap koinnya, " +
                "hindari bomnya (3 nyawa)."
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
        val hadiahKoin = minOf(skor.toLong(), 150L)
        DataMiger.tambahKoin(hadiahKoin)
        DataMiger.totalMain++
        DataMiger.misiMini++
        DataMiger.tambahXp(10)
        val tiketBonus = minOf(arena.tiketTertangkap, 2)
        DataMiger.tiket += tiketBonus
        var pesan =
            "⏰ Selesai! Skor $skor → +$hadiahKoin koin"
        if (tiketBonus > 0) {
            pesan += " + $tiketBonus tiket emas"
        }
        if (skor > DataMiger.rekorTangkap) {
            DataMiger.rekorTangkap = skor
            pesan += "\n🏆 REKOR BARU!"
        }
        pesan += " • Rekor: ${DataMiger.rekorTangkap}"
        tvInfo.text = pesan
        btnMulai.text = "▶ MAIN LAGI"
        btnMulai.isEnabled = true
        DataMiger.simpan(this)
    }
}
