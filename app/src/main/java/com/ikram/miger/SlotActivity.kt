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
 * SLOT MIGER: mesin slot 3 gulungan. Sekali putar
 * [BIAYA_SPIN] koin. Simbol berbobot — yang mahal lebih
 * langka. Tiga serangkai membayar sesuai tabel; pasangan
 * apa pun membayar kecil; tiga 💎 memberi tiket emas,
 * tiga 🎟️ memberi banyak tiket emas.
 */
class SlotActivity : AppCompatActivity() {

    companion object {
        const val BIAYA_SPIN = 20L
        private val SIMBOL = listOf("🍒", "🍋", "⭐", "🪙", "💎", "🎟️")
        private val BOBOT = intArrayOf(30, 26, 20, 13, 7, 4)

        /** Bayaran koin untuk tiga serangkai, per simbol. */
        private fun bayaranTiga(simbol: String): Long = when (simbol) {
            "🍒" -> 60L
            "🍋" -> 100L
            "⭐" -> 200L
            "🪙" -> 400L
            "💎" -> 1_000L
            "🎟️" -> 50L
            else -> 0L
        }

        /** Tiket emas untuk tiga serangkai, per simbol. */
        private fun tiketTiga(simbol: String): Int = when (simbol) {
            "💎" -> 2
            "🎟️" -> 5
            else -> 0
        }
    }

    private lateinit var tvKoin: TextView
    private lateinit var tvReel1: TextView
    private lateinit var tvReel2: TextView
    private lateinit var tvReel3: TextView
    private lateinit var tvHasil: TextView
    private lateinit var btnSpin: MaterialButton

    private val handler = Handler(Looper.getMainLooper())
    private val formatAngka =
        NumberFormat.getIntegerInstance(Locale("in", "ID"))
    private var berputar = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_slot)

        tvKoin = findViewById(R.id.tvKoinSlot)
        tvReel1 = findViewById(R.id.tvReel1)
        tvReel2 = findViewById(R.id.tvReel2)
        tvReel3 = findViewById(R.id.tvReel3)
        tvHasil = findViewById(R.id.tvHasilSlot)
        btnSpin = findViewById(R.id.btnSpin)
        findViewById<TextView>(R.id.btnKembaliSlot).setOnClickListener {
            finish()
        }
        btnSpin.setOnClickListener { putar() }

        DataMiger.muat(this)
        tampilkanSaldo()
    }

    override fun onPause() {
        handler.removeCallbacksAndMessages(null)
        berputar = false
        DataMiger.simpan(this)
        super.onPause()
    }

    private fun tampilkanSaldo() {
        tvKoin.text =
            "🪙 ${formatAngka.format(DataMiger.koin)} • " +
                "🎟️ ${DataMiger.tiket}"
    }

    private fun simbolAcak(): String {
        var r = Random.nextInt(BOBOT.sum())
        for ((i, b) in BOBOT.withIndex()) {
            if (r < b) return SIMBOL[i]
            r -= b
        }
        return SIMBOL[0]
    }

    private fun putar() {
        if (berputar) return
        if (DataMiger.koin < BIAYA_SPIN) {
            Toast.makeText(
                this,
                "Koin kurang! Klaim bonus harian atau menangkan permainan lain dulu.",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        DataMiger.tambahKoin(-BIAYA_SPIN)
        DataMiger.totalSpin++
        DataMiger.totalMain++
        DataMiger.misiSpin++
        berputar = true
        btnSpin.isEnabled = false
        tvHasil.text = "Berputar…"
        tampilkanSaldo()

        val akhir = arrayOf(simbolAcak(), simbolAcak(), simbolAcak())
        val reels = arrayOf(tvReel1, tvReel2, tvReel3)
        // Animasi: semua gulungan berganti cepat, lalu
        // berhenti satu per satu (reel 1, 2, 3).
        var centang = 0
        val animasi = object : Runnable {
            override fun run() {
                centang++
                for ((i, tv) in reels.withIndex()) {
                    val berhentiPada = 6 + i * 5
                    if (centang < berhentiPada) {
                        tv.text = simbolAcak()
                    } else {
                        tv.text = akhir[i]
                    }
                }
                if (centang < 16) {
                    handler.postDelayed(this, 70)
                } else {
                    selesaikan(akhir)
                }
            }
        }
        handler.post(animasi)
    }

    private fun selesaikan(akhir: Array<String>) {
        berputar = false
        btnSpin.isEnabled = true
        val (a, b, c) = akhir
        var menangKoin = 0L
        var menangTiket = 0
        val pesan: String
        if (a == b && b == c) {
            menangKoin = bayaranTiga(a)
            menangTiket = tiketTiga(a)
            pesan = if (a == "🎟️") {
                "🎟️🎟️🎟️ JACKPOT TIKET! +$menangTiket tiket emas!"
            } else if (a == "💎") {
                "💎💎💎 TIGA BERLIAN! +${formatAngka.format(menangKoin)} koin +$menangTiket tiket!"
            } else {
                "🎉 TIGA SERANGKAI $a! +${formatAngka.format(menangKoin)} koin!"
            }
            DataMiger.totalMenang++
        } else if (a == b || b == c || a == c) {
            menangKoin = 10L
            pesan = "Dua sama — +10 koin. Lumayan!"
        } else {
            pesan = "Belum beruntung. Coba lagi!"
        }
        if (menangKoin > 0) DataMiger.tambahKoin(menangKoin)
        if (menangTiket > 0) DataMiger.tiket += menangTiket
        DataMiger.tambahXp(5)
        DataMiger.simpan(this)
        tvHasil.text = pesan
        tampilkanSaldo()
    }
}
