package com.ikram.miger

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * MIGER — tiruan MaGer versi lokal (perintah pengguna
 * 2026-12-04): kumpulan mini-game lawan BOT (tanpa
 * server, tanpa pemain sungguhan), mesin slot, koin, dan
 * tiket emas yang bisa ditukar hadiah.
 *
 * Semua hadiah di sini VIRTUAL (simulasi): tidak ada
 * uang beneran, tidak ada iklan, tidak ada voucher asli.
 * Ekonomi ditutup di dalam aplikasi: koin hanya lahir
 * dari bonus harian dan kemenangan bermain, dan hanya
 * habis untuk bermain — persis pola kas tertutup yang
 * dipakai proyek-proyek pengguna sebelumnya.
 *
 * DataMiger = pusat keadaan: saldo koin/tiket, XP &
 * level, statistik, rekor mini-game, bonus harian, dan
 * hadiah yang sudah ditukar. Tersimpan di
 * SharedPreferences "miger".
 */
data class Hadiah(
    val id: String,
    val nama: String,
    val hargaTiket: Int
)

object DataMiger {

    private const val PREF = "miger"

    /** Koin awal pemain baru. */
    const val KOIN_AWAL = 500L

    /** Bonus harian: koin + tiket, sekali per hari kalender. */
    const val BONUS_KOIN = 300L
    const val BONUS_TIKET = 1

    var koin: Long = KOIN_AWAL
    var tiket: Int = 0
    var xp: Int = 0
    var totalMain: Int = 0
    var totalMenang: Int = 0
    var totalSpin: Int = 0
    var rekorKetuk: Int = 0

    /** Rekor reaksi terbaik (ms); 0 = belum pernah. */
    var rekorReaksi: Int = 0

    /** Tanggal klaim bonus terakhir (yyyy-MM-dd). */
    var klaimTerakhir: String = ""

    /** Id hadiah yang sudah ditukar (boleh berulang). */
    val hadiahSaya = mutableListOf<String>()

    /** Katalog tukar hadiah — semuanya virtual. */
    val katalog: List<Hadiah> = listOf(
        Hadiah("bingkai", "🖼️ Bingkai Avatar Emas (koleksi)", 150),
        Hadiah("pulsa", "📱 Voucher Pulsa Rp5.000 (virtual)", 300),
        Hadiah("diamond", "💎 50 Diamond Game (virtual)", 500),
        Hadiah("ewallet", "💰 Saldo E-Wallet Rp10.000 (virtual)", 800),
        Hadiah("game", "🎮 Voucher Game Rp20.000 (virtual)", 1_200),
        Hadiah("mahkota", "👑 Mahkota Miger (koleksi)", 2_000)
    )

    fun level(): Int = xp / 500 + 1

    fun tambahKoin(n: Long) {
        koin += n
        if (koin < 0) koin = 0
    }

    fun tambahXp(n: Int) {
        xp += n
        if (xp < 0) xp = 0
    }

    fun bisaKlaimHarian(): Boolean = klaimTerakhir != hariIni()

    /** Klaim bonus harian; false bila sudah diklaim hari ini. */
    fun klaimHarian(): Boolean {
        if (!bisaKlaimHarian()) return false
        klaimTerakhir = hariIni()
        tambahKoin(BONUS_KOIN)
        tiket += BONUS_TIKET
        return true
    }

    /** Tukar tiket dengan hadiah katalog; false bila
     *  tiket kurang atau id tidak dikenal. */
    fun tukarHadiah(id: String): Boolean {
        val h = katalog.firstOrNull { it.id == id } ?: return false
        if (tiket < h.hargaTiket) return false
        tiket -= h.hargaTiket
        hadiahSaya.add(id)
        return true
    }

    fun namaHadiah(id: String): String =
        katalog.firstOrNull { it.id == id }?.nama ?: id

    private fun hariIni(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun muat(c: Context) {
        val p = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        koin = p.getLong("koin", KOIN_AWAL)
        tiket = p.getInt("tiket", 0)
        xp = p.getInt("xp", 0)
        totalMain = p.getInt("totalMain", 0)
        totalMenang = p.getInt("totalMenang", 0)
        totalSpin = p.getInt("totalSpin", 0)
        rekorKetuk = p.getInt("rekorKetuk", 0)
        rekorReaksi = p.getInt("rekorReaksi", 0)
        klaimTerakhir = p.getString("klaimTerakhir", "") ?: ""
        hadiahSaya.clear()
        val mentah = p.getString("hadiahSaya", "") ?: ""
        if (mentah.isNotEmpty()) {
            hadiahSaya.addAll(mentah.split(","))
        }
    }

    fun simpan(c: Context) {
        val e = c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
        e.putLong("koin", koin)
        e.putInt("tiket", tiket)
        e.putInt("xp", xp)
        e.putInt("totalMain", totalMain)
        e.putInt("totalMenang", totalMenang)
        e.putInt("totalSpin", totalSpin)
        e.putInt("rekorKetuk", rekorKetuk)
        e.putInt("rekorReaksi", rekorReaksi)
        e.putString("klaimTerakhir", klaimTerakhir)
        e.putString("hadiahSaya", hadiahSaya.joinToString(","))
        e.apply()
    }
}
