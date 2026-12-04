package com.ikram.miger

import android.content.Intent
import android.os.Bundle
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import java.text.NumberFormat
import java.util.Locale

/**
 * LOBI MIGER: saldo koin & tiket emas, level pemain,
 * bonus harian, dan pintu ke semua permainan — slot,
 * duel bot, dua mini-game, dan penukaran hadiah.
 * Semua lawan adalah bot; semua hadiah virtual.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var tvKoin: TextView
    private lateinit var tvTiket: TextView
    private lateinit var tvLevel: TextView
    private lateinit var tvStatistik: TextView
    private lateinit var btnBonus: MaterialButton

    private val formatAngka =
        NumberFormat.getIntegerInstance(Locale("in", "ID"))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvKoin = findViewById(R.id.tvKoinLobby)
        tvTiket = findViewById(R.id.tvTiketLobby)
        tvLevel = findViewById(R.id.tvLevelLobby)
        tvStatistik = findViewById(R.id.tvStatistikLobby)
        btnBonus = findViewById(R.id.btnBonus)

        findViewById<MaterialButton>(R.id.btnSlot).setOnClickListener {
            startActivity(Intent(this, SlotActivity::class.java))
        }
        findViewById<MaterialButton>(R.id.btnDuel).setOnClickListener {
            startActivity(Intent(this, DuelActivity::class.java))
        }
        findViewById<MaterialButton>(R.id.btnKetuk).setOnClickListener {
            startActivity(Intent(this, KetukActivity::class.java))
        }
        findViewById<MaterialButton>(R.id.btnReaksi).setOnClickListener {
            startActivity(Intent(this, ReaksiActivity::class.java))
        }
        findViewById<MaterialButton>(R.id.btnTukar).setOnClickListener {
            startActivity(Intent(this, TukarActivity::class.java))
        }
        btnBonus.setOnClickListener {
            if (DataMiger.klaimHarian()) {
                DataMiger.simpan(this)
                Toast.makeText(
                    this,
                    "🎁 Bonus harian: +${DataMiger.BONUS_KOIN} koin " +
                        "+${DataMiger.BONUS_TIKET} tiket emas!",
                    Toast.LENGTH_LONG
                ).show()
            } else {
                Toast.makeText(
                    this,
                    "Bonus hari ini sudah diklaim. Besok lagi ya!",
                    Toast.LENGTH_SHORT
                ).show()
            }
            tampilkan()
        }

        DataMiger.muat(this)
        tampilkan()
    }

    override fun onResume() {
        super.onResume()
        DataMiger.muat(this)
        tampilkan()
    }

    override fun onPause() {
        DataMiger.simpan(this)
        super.onPause()
    }

    private fun tampilkan() {
        tvKoin.text = "🪙 ${formatAngka.format(DataMiger.koin)} koin"
        tvTiket.text = "🎟️ ${formatAngka.format(DataMiger.tiket)} tiket emas"
        tvLevel.text =
            "Level ${DataMiger.level()} • XP ${DataMiger.xp}"
        tvStatistik.text =
            "Main ${DataMiger.totalMain}× • Menang " +
                "${DataMiger.totalMenang}× • Spin slot " +
                "${DataMiger.totalSpin}×\n" +
                "Rekor Ketuk Cepat: ${DataMiger.rekorKetuk} • " +
                "Rekor Reaksi: " +
                if (DataMiger.rekorReaksi > 0) {
                    "${DataMiger.rekorReaksi} ms"
                } else {
                    "belum ada"
                }
        btnBonus.text = if (DataMiger.bisaKlaimHarian()) {
            "🎁 Klaim Bonus Harian (+${DataMiger.BONUS_KOIN} koin)"
        } else {
            "✅ Bonus Harian Sudah Diklaim"
        }
    }
}
