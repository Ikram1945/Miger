package com.ikram.miger

import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton

/**
 * TUMPUK BALOK (dulu "Reaksi Kilat"): ketuk layar untuk
 * menjatuhkan balok yang berjalan; susun setinggi mungkin
 * sebelum lebar habis terpotong. Hadiah 4 koin per balok
 * + 3 per jatuhan sempurna (maks 160). Lihat [TumpukView].
 */
class ReaksiActivity : AppCompatActivity() {

    private lateinit var arena: TumpukView
    private lateinit var tvInfo: TextView
    private lateinit var btnAksi: MaterialButton
    private lateinit var btnAmbil: MaterialButton

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_reaksi)
        DataMiger.muat(this)

        arena = findViewById(R.id.arenaTumpuk)
        tvInfo = findViewById(R.id.tvInfoReaksi)
        btnAksi = findViewById(R.id.btnAksiReaksi)
        btnAmbil = findViewById(R.id.btnAmbilTumpuk)

        findViewById<TextView>(R.id.btnKembaliReaksi).setOnClickListener {
            finish()
        }
        btnAksi.setOnClickListener {
            btnAksi.isEnabled = false
            btnAmbil.isEnabled = true
            tvInfo.text =
                "Ketuk arena saat balok melintas di atas tumpukan!"
            arena.mulai()
        }
        btnAmbil.setOnClickListener { arena.akhiri() }
        arena.rekor = DataMiger.rekorTumpuk
        arena.onBerubah = {
            tvInfo.text =
                "🧱 ${arena.jumlahBalok} balok • " +
                    "⭐ sempurna ${arena.sempurna}×" +
                    if (arena.beruntun > 1) {
                        " (beruntun ${arena.beruntun}×!)"
                    } else {
                        ""
                    }
        }
        arena.onSelesai = { selesai() }
        tvInfo.text =
            "Rekor: ${DataMiger.rekorTumpuk} balok • Ketuk untuk " +
                "menjatuhkan balok — yang menggantung terpotong!"
    }

    override fun onPause() {
        arena.berhenti()
        DataMiger.simpan(this)
        super.onPause()
    }

    private fun selesai() {
        val balok = arena.jumlahBalok
        val hadiah = minOf(balok * 4L + arena.sempurna * 3L, 160L)
        DataMiger.tambahKoin(hadiah)
        DataMiger.totalMain++
        DataMiger.misiMini++
        DataMiger.tambahXp(10)
        var pesan =
            "🧱 Tumpukan runtuh di $balok balok → +$hadiah koin"
        if (balok > DataMiger.rekorTumpuk) {
            DataMiger.rekorTumpuk = balok
            pesan += "\n🏆 REKOR BARU!"
        }
        pesan += " • Rekor: ${DataMiger.rekorTumpuk} balok"
        arena.rekor = DataMiger.rekorTumpuk
        tvInfo.text = pesan
        btnAksi.text = "▶ MAIN LAGI"
        btnAksi.isEnabled = true
        btnAmbil.isEnabled = false
        DataMiger.simpan(this)
    }
}
