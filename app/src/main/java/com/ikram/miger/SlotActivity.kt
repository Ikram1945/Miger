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

/**
 * SLOT MIGER ala Higgs Domino (FaFaFa): kotak 3×3 dengan
 * 5 garis bayar, simbol 🌟 WILD, dan 🎟️ SCATTER yang
 * memicu FREE SPIN (menang garis ×2). Taruhan total bisa
 * dipilih (20/50/100/250); logika penilaian ada di
 * [SlotMesin] yang murni. Free spin berjalan otomatis
 * berantai; sisa free spin hanya hidup di ingatan —
 * keluar dari layar di tengah rantai menghanguskannya.
 */
class SlotActivity : AppCompatActivity() {

    private lateinit var tvKoin: TextView
    private lateinit var tvHasil: TextView
    private lateinit var tvFreeSpin: TextView
    private lateinit var tvBet: TextView
    private lateinit var btnSpin: MaterialButton
    private lateinit var btnBetMin: MaterialButton
    private lateinit var btnBetPlus: MaterialButton
    private val sel = mutableListOf<TextView>()

    private val handler = Handler(Looper.getMainLooper())
    private val formatAngka =
        NumberFormat.getIntegerInstance(Locale("in", "ID"))
    private var berputar = false
    private var indeksBet = 0
    private var freeSpinSisa = 0

    private val taruhan: Long
        get() = SlotMesin.TARUHAN[indeksBet]

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_slot)

        tvKoin = findViewById(R.id.tvKoinSlot)
        tvHasil = findViewById(R.id.tvHasilSlot)
        tvFreeSpin = findViewById(R.id.tvFreeSpinSlot)
        tvBet = findViewById(R.id.tvBetSlot)
        btnSpin = findViewById(R.id.btnSpin)
        btnBetMin = findViewById(R.id.btnBetMin)
        btnBetPlus = findViewById(R.id.btnBetPlus)
        val idSel = listOf(
            R.id.tvSel1, R.id.tvSel2, R.id.tvSel3,
            R.id.tvSel4, R.id.tvSel5, R.id.tvSel6,
            R.id.tvSel7, R.id.tvSel8, R.id.tvSel9
        )
        for (id in idSel) sel.add(findViewById(id))
        findViewById<TextView>(R.id.btnKembaliSlot).setOnClickListener {
            finish()
        }
        btnSpin.setOnClickListener { putar(gratis = false) }
        btnBetMin.setOnClickListener { ubahBet(-1) }
        btnBetPlus.setOnClickListener { ubahBet(1) }

        DataMiger.muat(this)
        segarkanBet()
        tampilkanSaldo()
    }

    override fun onPause() {
        handler.removeCallbacksAndMessages(null)
        berputar = false
        DataMiger.simpan(this)
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        // Rantai free spin yang terpotong jeda dilanjutkan;
        // selain itu pastikan tombol putar tidak menggantung
        // nonaktif gara-gara animasi yang terpotong.
        if (!berputar && freeSpinSisa > 0) {
            freeSpinSisa--
            segarkanFreeSpin()
            btnSpin.isEnabled = false
            btnSpin.text = "🎁 FREE SPIN…"
            handler.postDelayed({ putar(gratis = true) }, 800)
        } else if (!berputar) {
            segarkanBet()
            btnSpin.isEnabled = true
        }
    }

    private fun tampilkanSaldo() {
        tvKoin.text =
            "🪙 ${formatAngka.format(DataMiger.koin)} • " +
                "🎟️ ${DataMiger.tiket}"
    }

    private fun ubahBet(arah: Int) {
        if (berputar || freeSpinSisa > 0) return
        indeksBet = (indeksBet + arah)
            .coerceIn(0, SlotMesin.TARUHAN.size - 1)
        segarkanBet()
    }

    private fun segarkanBet() {
        tvBet.text = "Taruhan: ${formatAngka.format(taruhan)} koin " +
            "(${formatAngka.format(taruhan / 5)} per garis)"
        btnSpin.text = "🎰 PUTAR — ${formatAngka.format(taruhan)} KOIN"
        btnBetMin.isEnabled = indeksBet > 0 && !berputar
        btnBetPlus.isEnabled =
            indeksBet < SlotMesin.TARUHAN.size - 1 && !berputar
    }

    private fun segarkanFreeSpin() {
        tvFreeSpin.text = if (freeSpinSisa > 0) {
            "🎁 FREE SPIN tersisa: $freeSpinSisa (kemenangan garis ×2!)"
        } else {
            ""
        }
    }

    private fun putar(gratis: Boolean) {
        if (berputar) return
        if (!gratis) {
            if (DataMiger.koin < taruhan) {
                Toast.makeText(
                    this,
                    "Koin kurang untuk taruhan " +
                        "${formatAngka.format(taruhan)}! Turunkan " +
                        "taruhan, klaim bonus harian, atau menangkan " +
                        "misi dulu.",
                    Toast.LENGTH_LONG
                ).show()
                return
            }
            DataMiger.tambahKoin(-taruhan)
            DataMiger.totalSpin++
            DataMiger.totalMain++
            DataMiger.misiSpin++
        }
        berputar = true
        btnSpin.isEnabled = false
        btnBetMin.isEnabled = false
        btnBetPlus.isEnabled = false
        tvHasil.text = if (gratis) "🎁 Free spin…" else "Berputar…"
        tampilkanSaldo()

        val akhir = SlotMesin.gridAcak()
        // Animasi: semua sel berganti cepat, lalu kolom
        // berhenti satu per satu (kiri, tengah, kanan).
        var centang = 0
        val animasi = object : Runnable {
            override fun run() {
                centang++
                for (i in 0 until 9) {
                    val kolom = i % 3
                    val berhentiPada = 6 + kolom * 5
                    sel[i].text = if (centang < berhentiPada) {
                        SlotMesin.simbolAcak()
                    } else {
                        akhir[i]
                    }
                }
                if (centang < 16) {
                    handler.postDelayed(this, 70)
                } else {
                    selesaikan(akhir, gratis)
                }
            }
        }
        handler.post(animasi)
    }

    private fun selesaikan(akhir: List<String>, gratis: Boolean) {
        berputar = false
        val hasil = SlotMesin.nilai(akhir, taruhan, sedangFreeSpin = gratis)
        if (hasil.koin > 0) {
            DataMiger.tambahKoin(hasil.koin)
            if (!gratis) DataMiger.totalMenang++
        }
        val pesan = StringBuilder()
        if (hasil.koin > 0) {
            pesan.append(
                "🎉 Menang ${formatAngka.format(hasil.koin)} koin " +
                    "dari ${hasil.garisMenang} garis!"
            )
            if (gratis) pesan.append(" (free spin ×2)")
        } else {
            pesan.append("Belum beruntung. Coba lagi!")
        }
        if (hasil.scatter >= 3) {
            DataMiger.tiket += hasil.scatter
            freeSpinSisa += SlotMesin.FREE_SPIN_DARI_SCATTER
            pesan.append(
                "\n🎟️ SCATTER ×${hasil.scatter}! " +
                    "+${hasil.scatter} tiket emas & " +
                    "+${SlotMesin.FREE_SPIN_DARI_SCATTER} FREE SPIN!"
            )
        }
        if (!gratis) DataMiger.tambahXp(5)
        DataMiger.simpan(this)
        tvHasil.text = pesan.toString()
        tampilkanSaldo()
        segarkanFreeSpin()
        if (freeSpinSisa > 0) {
            // Rantai free spin berjalan sendiri.
            freeSpinSisa--
            segarkanFreeSpin()
            btnSpin.text = "🎁 FREE SPIN…"
            handler.postDelayed({ putar(gratis = true) }, 1100)
        } else {
            segarkanBet()
            btnSpin.isEnabled = true
        }
    }
}
