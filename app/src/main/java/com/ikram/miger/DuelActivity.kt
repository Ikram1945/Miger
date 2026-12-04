package com.ikram.miger

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import java.text.NumberFormat
import java.util.Locale
import kotlin.random.Random

/**
 * DUEL KETUK 1 vs 1 lawan BOT: 10 detik adu cepat
 * mengetuk tombol. Tiga tingkat bot — makin jago botnya,
 * makin besar biaya masuk dan hadiahnya. Menang membayar
 * dua kali biaya masuk dipotong 10% (bagian rumah),
 * seri mengembalikan biaya masuk, kalah hangus.
 * Kemenangan juga berpeluang memberi tiket emas.
 */
class DuelActivity : AppCompatActivity() {

    /** Tingkat bot: nama, biaya masuk, ketukan/detik bot. */
    private data class Tingkat(
        val namaBot: String,
        val biaya: Long,
        val kecepatan: Double,
        val peluangTiket: Double
    )

    companion object {
        private val TINGKATAN = listOf(
            Tingkat("Bot Pemula 🤖", 30L, 3.2, 0.25),
            Tingkat("Bot Pro 🤖", 75L, 5.2, 0.35),
            Tingkat("Bot Bandar 👹", 150L, 7.4, 0.50)
        )
        private const val DURASI_MS = 10_000L
    }

    private lateinit var tvKoin: TextView
    private lateinit var tvInfo: TextView
    private lateinit var tvSkorKamu: TextView
    private lateinit var tvSkorBot: TextView
    private lateinit var tvWaktu: TextView
    private lateinit var tvHasil: TextView
    private lateinit var btnTap: MaterialButton
    private lateinit var btnMulai: MaterialButton
    private val tierButtons = mutableListOf<MaterialButton>()

    private val handler = Handler(Looper.getMainLooper())
    private val formatAngka =
        NumberFormat.getIntegerInstance(Locale("in", "ID"))

    private var tingkat: Tingkat = TINGKATAN[0]
    private var bermain = false
    private var skorKamu = 0
    private var skorBot = 0
    private var akhirWaktu = 0L

    private val pemukul = object : Runnable {
        override fun run() {
            if (!bermain) return
            val sisa = akhirWaktu - System.currentTimeMillis()
            if (sisa <= 0) {
                selesai()
                return
            }
            // Bot mengetuk: peluang per 100 ms mengikuti
            // kecepatannya, sesekali meledak 2 ketukan.
            val peluang = tingkat.kecepatan / 10.0
            if (Random.nextDouble() < peluang) {
                skorBot++
                if (Random.nextDouble() < 0.12) skorBot++
            }
            tvWaktu.text = "⏱️ ${(sisa + 999) / 1000} detik"
            tvSkorBot.text = "Bot: $skorBot"
            handler.postDelayed(this, 100)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_duel)

        tvKoin = findViewById(R.id.tvKoinDuel)
        tvInfo = findViewById(R.id.tvInfoDuel)
        tvSkorKamu = findViewById(R.id.tvSkorKamu)
        tvSkorBot = findViewById(R.id.tvSkorBot)
        tvWaktu = findViewById(R.id.tvWaktuDuel)
        tvHasil = findViewById(R.id.tvHasilDuel)
        btnTap = findViewById(R.id.btnTapDuel)
        btnMulai = findViewById(R.id.btnMulaiDuel)
        findViewById<TextView>(R.id.btnKembaliDuel).setOnClickListener {
            finish()
        }

        val idTombol = listOf(
            R.id.btnTierPemula, R.id.btnTierPro, R.id.btnTierBandar
        )
        for ((i, id) in idTombol.withIndex()) {
            val b = findViewById<MaterialButton>(id)
            tierButtons.add(b)
            b.setOnClickListener {
                if (!bermain) {
                    tingkat = TINGKATAN[i]
                    tampilkanInfo()
                }
            }
        }

        btnTap.setOnClickListener {
            if (bermain) {
                skorKamu++
                tvSkorKamu.text = "Kamu: $skorKamu"
            }
        }
        btnMulai.setOnClickListener { mulai() }

        DataMiger.muat(this)
        tampilkanInfo()
        tampilkanSaldo()
    }

    override fun onPause() {
        handler.removeCallbacksAndMessages(null)
        bermain = false
        DataMiger.simpan(this)
        super.onPause()
    }

    private fun tampilkanSaldo() {
        tvKoin.text =
            "🪙 ${formatAngka.format(DataMiger.koin)} • " +
                "🎟️ ${DataMiger.tiket}"
    }

    private fun tampilkanInfo() {
        tvInfo.text =
            "Lawan: ${tingkat.namaBot} • Biaya masuk: " +
                "${tingkat.biaya} koin • Menang: " +
                "${tingkat.biaya * 2 * 9 / 10} koin" +
                if (tingkat.peluangTiket > 0) {
                    " + peluang tiket emas"
                } else {
                    ""
                }
    }

    private fun mulai() {
        if (bermain) return
        if (DataMiger.koin < tingkat.biaya) {
            Toast.makeText(
                this,
                "Koin kurang untuk tingkat ini!",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        DataMiger.tambahKoin(-tingkat.biaya)
        DataMiger.totalMain++
        skorKamu = 0
        skorBot = 0
        bermain = true
        akhirWaktu = System.currentTimeMillis() + DURASI_MS
        btnMulai.isEnabled = false
        tvHasil.text = "Ketuk sekencang-kencangnya!"
        tvSkorKamu.text = "Kamu: 0"
        tvSkorBot.text = "Bot: 0"
        tampilkanSaldo()
        handler.post(pemukul)
    }

    private fun selesai() {
        bermain = false
        btnMulai.isEnabled = true
        tvWaktu.text = "⏱️ Selesai!"
        DataMiger.tambahXp(10)
        when {
            skorKamu > skorBot -> {
                val hadiah = tingkat.biaya * 2 * 9 / 10
                DataMiger.tambahKoin(hadiah)
                DataMiger.totalMenang++
                DataMiger.misiDuelMenang++
                DataMiger.tambahXp(15)
                var ekstra = ""
                if (Random.nextDouble() < tingkat.peluangTiket) {
                    DataMiger.tiket++
                    ekstra = " +1 tiket emas 🎟️"
                }
                tvHasil.text =
                    "🏆 MENANG $skorKamu–$skorBot! " +
                        "+${formatAngka.format(hadiah)} koin$ekstra"
            }
            skorKamu == skorBot -> {
                DataMiger.tambahKoin(tingkat.biaya)
                tvHasil.text =
                    "🤝 SERI $skorKamu–$skorBot. Biaya masuk kembali."
            }
            else -> {
                tvHasil.text =
                    "💀 KALAH $skorKamu–$skorBot. " +
                        "${tingkat.namaBot} terlalu cepat!"
            }
        }
        DataMiger.simpan(this)
        tampilkanSaldo()
    }
}
