package com.ikram.miger

import android.graphics.Color
import android.os.Bundle
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton

/**
 * TUKAR HADIAH: katalog hadiah yang dibeli dengan tiket
 * emas. Baris katalog dibangun programatis — tiap hadiah
 * satu tombol Tukar. SEMUA hadiah di sini VIRTUAL
 * (simulasi): tidak ada voucher asli yang diterbitkan;
 * hadiah terkumpul sebagai koleksi "Hadiah Saya".
 */
class TukarActivity : AppCompatActivity() {

    private lateinit var tvTiket: TextView
    private lateinit var wadah: LinearLayout
    private lateinit var tvSaya: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_tukar)

        tvTiket = findViewById(R.id.tvTiketTukar)
        wadah = findViewById(R.id.wadahHadiah)
        tvSaya = findViewById(R.id.tvHadiahSaya)
        findViewById<TextView>(R.id.btnKembaliTukar).setOnClickListener {
            finish()
        }

        DataMiger.muat(this)
        tampilkan()
    }

    override fun onPause() {
        DataMiger.simpan(this)
        super.onPause()
    }

    private fun tampilkan() {
        tvTiket.text = "🎟️ Tiket emasmu: ${DataMiger.tiket}"
        wadah.removeAllViews()
        for (h in DataMiger.katalog) {
            val baris = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 10, 0, 10)
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            val label = TextView(this).apply {
                text = "${h.nama}\n${h.hargaTiket} tiket"
                setTextColor(Color.parseColor("#FFFFFF"))
                textSize = 14f
                layoutParams = LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
                )
            }
            val tombol = MaterialButton(this).apply {
                text = "Tukar"
                isEnabled = DataMiger.tiket >= h.hargaTiket
                setOnClickListener {
                    if (DataMiger.tukarHadiah(h.id)) {
                        DataMiger.simpan(this@TukarActivity)
                        Toast.makeText(
                            this@TukarActivity,
                            "🎉 ${h.nama} jadi milikmu!",
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        Toast.makeText(
                            this@TukarActivity,
                            "Tiket kurang!",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    tampilkan()
                }
            }
            baris.addView(label)
            baris.addView(tombol)
            wadah.addView(baris)
        }

        if (DataMiger.hadiahSaya.isEmpty()) {
            tvSaya.text =
                "Belum ada hadiah. Menangkan tiket emas dari " +
                    "slot, duel, dan rekor mini-game!"
        } else {
            val hitung = DataMiger.hadiahSaya
                .groupingBy { it }
                .eachCount()
            val sb = StringBuilder()
            for ((id, n) in hitung) {
                if (sb.isNotEmpty()) sb.append("\n")
                sb.append("• ${DataMiger.namaHadiah(id)}")
                if (n > 1) sb.append(" ×$n")
            }
            tvSaya.text = sb.toString()
        }
    }
}
