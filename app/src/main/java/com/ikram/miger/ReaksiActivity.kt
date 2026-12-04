package com.ikram.miger

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import kotlin.random.Random

/**
 * REAKSI KILAT (mini-game solo): panel menyala merah —
 * tunggu sampai hijau, lalu ketuk secepat kilat.
 * 3 percobaan, yang dihitung yang TERCEPAT.
 * Hadiah berjenjang menurut milidetik; memecahkan rekor
 * pribadi memberi +1 tiket emas.
 */
class ReaksiActivity : AppCompatActivity() {

    private enum class Fase { IDLE, TUNGGU, SIAP, SELESAI }

    private lateinit var panel: TextView
    private lateinit var tvInfo: TextView
    private lateinit var tvHasil: TextView
    private lateinit var btnMulai: MaterialButton

    private val handler = Handler(Looper.getMainLooper())
    private var fase = Fase.IDLE
    private var percobaan = 0
    private var terbaik: Long = Long.MAX_VALUE
    private var waktuHijau = 0L

    private val penyala = Runnable {
        if (fase == Fase.TUNGGU) {
            fase = Fase.SIAP
            waktuHijau = System.currentTimeMillis()
            panel.setBackgroundResource(R.drawable.bg_panel_hijau)
            panel.text = "KETUK!"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_reaksi)

        panel = findViewById(R.id.panelReaksi)
        tvInfo = findViewById(R.id.tvInfoReaksi)
        tvHasil = findViewById(R.id.tvHasilReaksi)
        btnMulai = findViewById(R.id.btnMulaiReaksi)
        findViewById<TextView>(R.id.btnKembaliReaksi).setOnClickListener {
            finish()
        }

        panel.setOnClickListener { ketukPanel() }
        btnMulai.setOnClickListener { mulaiSesi() }

        DataMiger.muat(this)
        tvInfo.text =
            "Rekor reaksimu: " +
                if (DataMiger.rekorReaksi > 0) {
                    "${DataMiger.rekorReaksi} ms"
                } else {
                    "belum ada"
                } +
                ". 3 percobaan, diambil tercepat."
        panel.setBackgroundResource(R.drawable.bg_panel_netral)
        panel.text = "Tekan MULAI"
    }

    override fun onPause() {
        handler.removeCallbacksAndMessages(null)
        fase = Fase.IDLE
        DataMiger.simpan(this)
        super.onPause()
    }

    private fun mulaiSesi() {
        if (fase == Fase.TUNGGU || fase == Fase.SIAP) return
        percobaan = 0
        terbaik = Long.MAX_VALUE
        tvHasil.text = ""
        mulaiPercobaan()
    }

    private fun mulaiPercobaan() {
        percobaan++
        fase = Fase.TUNGGU
        panel.setBackgroundResource(R.drawable.bg_panel_merah)
        panel.text = "Tunggu hijau… ($percobaan/3)"
        handler.postDelayed(penyala, Random.nextLong(1200, 4200))
    }

    private fun ketukPanel() {
        when (fase) {
            Fase.TUNGGU -> {
                handler.removeCallbacks(penyala)
                fase = Fase.IDLE
                panel.setBackgroundResource(R.drawable.bg_panel_netral)
                panel.text = "Terlalu cepat! 💀"
                tvHasil.text =
                    "Kena jebakan — sesi batal. Tekan MULAI lagi."
            }
            Fase.SIAP -> {
                val ms = System.currentTimeMillis() - waktuHijau
                if (ms < terbaik) terbaik = ms
                tvHasil.text = "⚡ $ms ms (terbaik: $terbaik ms)"
                if (percobaan < 3) {
                    mulaiPercobaan()
                } else {
                    selesaikanSesi()
                }
            }
            else -> Unit
        }
    }

    private fun selesaikanSesi() {
        fase = Fase.SELESAI
        panel.setBackgroundResource(R.drawable.bg_panel_netral)
        panel.text = "Selesai!"
        val t = terbaik
        val hadiah = when {
            t < 230 -> 150L
            t < 280 -> 100L
            t < 330 -> 60L
            t < 400 -> 30L
            else -> 10L
        }
        DataMiger.tambahKoin(hadiah)
        DataMiger.totalMain++
        DataMiger.misiMini++
        DataMiger.tambahXp(10)
        var pesan = "⚡ Reaksi terbaikmu $t ms → +$hadiah koin!"
        if (DataMiger.rekorReaksi == 0 || t < DataMiger.rekorReaksi) {
            DataMiger.rekorReaksi = t.toInt()
            DataMiger.tiket++
            DataMiger.totalMenang++
            pesan += "\n🏆 REKOR BARU! +1 tiket emas 🎟️"
        }
        tvHasil.text = pesan
        tvInfo.text =
            "Rekor reaksimu: ${DataMiger.rekorReaksi} ms. " +
                "3 percobaan, diambil tercepat."
        DataMiger.simpan(this)
    }
}
