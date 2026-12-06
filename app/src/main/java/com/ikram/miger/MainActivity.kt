package com.ikram.miger

import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import java.text.NumberFormat
import java.util.Locale

/**
 * LOBI MIGER ala MaGer: bilah atas berisi avatar, level,
 * dan pil saldo koin/tiket; banner promosi dengan bonus
 * harian; kartu Slot dan kartu START MISI (satu-satunya
 * jalan ke mini-game: permainan dipilih acak dan membawa
 * misi berwaktu); kartu tukar hadiah; dan Misi Harian
 * yang bisa diklaim hadiahnya.
 * Semua lawan adalah bot; semua hadiah virtual.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var tvKoin: TextView
    private lateinit var tvTiket: TextView
    private lateinit var tvLevel: TextView
    private lateinit var tvStatistik: TextView
    private lateinit var btnBonus: MaterialButton
    private val tvMisi = mutableListOf<TextView>()
    private val btnMisi = mutableListOf<MaterialButton>()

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

        findViewById<LinearLayout>(R.id.cardSlot).setOnClickListener {
            startActivity(Intent(this, SlotActivity::class.java))
        }
        findViewById<LinearLayout>(R.id.cardMisi).setOnClickListener {
            mulaiMisiAcak()
        }
        findViewById<LinearLayout>(R.id.cardPerang).setOnClickListener {
            startActivity(Intent(this, PerangActivity::class.java))
        }
        findViewById<LinearLayout>(R.id.cardTukar).setOnClickListener {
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

        val idTvMisi = listOf(R.id.tvMisi1, R.id.tvMisi2, R.id.tvMisi3)
        val idBtnMisi = listOf(R.id.btnMisi1, R.id.btnMisi2, R.id.btnMisi3)
        for ((i, m) in DataMiger.misiHarian.withIndex()) {
            tvMisi.add(findViewById(idTvMisi[i]))
            val b = findViewById<MaterialButton>(idBtnMisi[i])
            btnMisi.add(b)
            b.setOnClickListener {
                if (DataMiger.klaimMisi(m)) {
                    DataMiger.simpan(this)
                    Toast.makeText(
                        this,
                        "📋 Misi selesai: ${m.teks} — hadiah masuk!",
                        Toast.LENGTH_LONG
                    ).show()
                }
                tampilkan()
            }
        }

        DataMiger.muat(this)
        tampilkan()
    }

    /**
     * START MISI: mini-game dipilih ACAK (Tangkap Koin /
     * Tumpuk Balok / Duel Balapan / Lompat Rintangan /
     * Perang Pasukan). Tiap permainan membawa misi
     * berwaktunya sendiri — berhasil sebelum waktu habis
     * berarti menang, kehabisan waktu berarti gagal.
     * Selain dari sini, Perang Pasukan juga punya kartu
     * menunya sendiri di lobi (perintah pengguna).
     */
    private fun mulaiMisiAcak() {
        val tujuan = listOf(
            KetukActivity::class.java,
            ReaksiActivity::class.java,
            DuelActivity::class.java,
            LompatActivity::class.java,
            PerangActivity::class.java
        )
        val nama = listOf(
            "🎯 Tangkap Koin", "🧱 Tumpuk Balok", "🏁 Duel Balapan",
            "🦊 Lompat Rintangan", "⚔️ Perang Pasukan"
        )
        val i = kotlin.random.Random.nextInt(tujuan.size)
        Toast.makeText(
            this,
            "🎲 Misi acak: ${nama[i]} — selesaikan misinya " +
                "sebelum waktu habis!",
            Toast.LENGTH_LONG
        ).show()
        startActivity(Intent(this, tujuan[i]))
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
        tvKoin.text = "🪙 ${formatAngka.format(DataMiger.koin)}"
        tvTiket.text = "🎟️ ${formatAngka.format(DataMiger.tiket)}"
        tvLevel.text =
            "Level ${DataMiger.level()} • XP ${DataMiger.xp}"
        tvStatistik.text =
            "Main ${DataMiger.totalMain}× • Menang " +
                "${DataMiger.totalMenang}× • Spin slot " +
                "${DataMiger.totalSpin}×\n" +
                "Rekor Tangkap Koin: ${DataMiger.rekorTangkap} • " +
                "Rekor Tumpuk Balok: ${DataMiger.rekorTumpuk}"
        btnBonus.text = if (DataMiger.bisaKlaimHarian()) {
            "🎁 Klaim Bonus (+${DataMiger.BONUS_KOIN} koin)"
        } else {
            "✅ Bonus Sudah Diklaim"
        }
        for ((i, m) in DataMiger.misiHarian.withIndex()) {
            val progres = minOf(DataMiger.progresMisi(m.id), m.target)
            val hadiah = buildString {
                if (m.hadiahKoin > 0) append("+${m.hadiahKoin} koin")
                if (m.hadiahTiket > 0) {
                    if (isNotEmpty()) append(" ")
                    append("+${m.hadiahTiket} tiket")
                }
            }
            tvMisi[i].text = "${m.teks} ($progres/${m.target}) • $hadiah"
            val b = btnMisi[i]
            when {
                DataMiger.misiSudahKlaim(m) -> {
                    b.text = "✅"
                    b.isEnabled = false
                }
                DataMiger.misiSelesai(m) -> {
                    b.text = "Klaim"
                    b.isEnabled = true
                }
                else -> {
                    b.text = "🔒"
                    b.isEnabled = false
                }
            }
        }
    }
}
