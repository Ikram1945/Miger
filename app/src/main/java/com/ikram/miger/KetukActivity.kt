package com.ikram.miger

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import kotlin.random.Random

/**
 * KETUK CEPAT (mini-game solo): target 🎯 muncul di
 * posisi acak di arena; ketuk sebanyak-banyaknya dalam
 * 20 detik. Tiap ketukan = 1 koin (maksimum 150).
 * Memecahkan rekor pribadi memberi +1 tiket emas.
 */
class KetukActivity : AppCompatActivity() {

    companion object {
        private const val DURASI_MS = 20_000L
        private const val MAKS_KOIN = 150L
    }

    private lateinit var tvInfo: TextView
    private lateinit var tvSkor: TextView
    private lateinit var tvWaktu: TextView
    private lateinit var arena: FrameLayout
    private lateinit var target: TextView
    private lateinit var btnMulai: MaterialButton

    private val handler = Handler(Looper.getMainLooper())
    private var bermain = false
    private var skor = 0
    private var akhirWaktu = 0L

    private val pemukul = object : Runnable {
        override fun run() {
            if (!bermain) return
            val sisa = akhirWaktu - System.currentTimeMillis()
            if (sisa <= 0) {
                selesai()
                return
            }
            tvWaktu.text = "⏱️ ${(sisa + 999) / 1000} detik"
            handler.postDelayed(this, 100)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_ketuk)

        tvInfo = findViewById(R.id.tvInfoKetuk)
        tvSkor = findViewById(R.id.tvSkorKetuk)
        tvWaktu = findViewById(R.id.tvWaktuKetuk)
        arena = findViewById(R.id.arenaKetuk)
        target = findViewById(R.id.targetKetuk)
        btnMulai = findViewById(R.id.btnMulaiKetuk)
        findViewById<TextView>(R.id.btnKembaliKetuk).setOnClickListener {
            finish()
        }

        target.setOnClickListener {
            if (bermain) {
                skor++
                tvSkor.text = "Skor: $skor"
                pindahkanTarget()
            }
        }
        btnMulai.setOnClickListener { mulai() }

        DataMiger.muat(this)
        tvInfo.text =
            "Rekormu: ${DataMiger.rekorKetuk} ketukan. " +
                "Ketuk target sebanyak mungkin dalam 20 detik!"
        target.visibility = View.INVISIBLE
    }

    override fun onPause() {
        handler.removeCallbacksAndMessages(null)
        bermain = false
        DataMiger.simpan(this)
        super.onPause()
    }

    private fun pindahkanTarget() {
        val lebar = arena.width - target.width
        val tinggi = arena.height - target.height
        if (lebar <= 0 || tinggi <= 0) return
        target.x = Random.nextInt(lebar).toFloat()
        target.y = Random.nextInt(tinggi).toFloat()
    }

    private fun mulai() {
        if (bermain) return
        skor = 0
        bermain = true
        akhirWaktu = System.currentTimeMillis() + DURASI_MS
        btnMulai.isEnabled = false
        tvSkor.text = "Skor: 0"
        target.visibility = View.VISIBLE
        // Target pertama di tengah arena.
        target.post { pindahkanTarget() }
        handler.post(pemukul)
    }

    private fun selesai() {
        bermain = false
        btnMulai.isEnabled = true
        target.visibility = View.INVISIBLE
        tvWaktu.text = "⏱️ Selesai!"
        val hadiah = minOf(skor.toLong(), MAKS_KOIN)
        DataMiger.tambahKoin(hadiah)
        DataMiger.totalMain++
        DataMiger.misiMini++
        DataMiger.tambahXp(10)
        var pesan = "🎯 $skor ketukan → +$hadiah koin!"
        if (skor > DataMiger.rekorKetuk) {
            DataMiger.rekorKetuk = skor
            DataMiger.tiket++
            pesan += "\n🏆 REKOR BARU! +1 tiket emas 🎟️"
            DataMiger.totalMenang++
        }
        tvInfo.text = pesan
        DataMiger.simpan(this)
    }
}
