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

/** Satu misi harian ala MaGer ("Tugas Harian"). */
data class Misi(
    val id: Int,
    val teks: String,
    val target: Int,
    val hadiahKoin: Long,
    val hadiahTiket: Int
)

/**
 * Satu MISI ACAK untuk satu sesi mini-game: digambar ulang
 * setiap kali pemain masuk permainan dari START MISI, jadi
 * misi berikutnya tidak pernah bisa ditebak sama.
 * [jenis] dimaknai per permainan (lihat generatornya di
 * DataMiger); [waktuMs] hanya dipakai permainan yang
 * batas waktunya tidak tetap.
 */
data class MisiAcak(
    val jenis: Int,
    val teks: String,
    val target: Int,
    val hadiahKoin: Long,
    val waktuMs: Long = 0L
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

    /** Benih jackpot progresif slot (diisi ulang sesudah dibobol). */
    const val JACKPOT_AWAL = 2_000L

    /** Kolam jackpot progresif slot — tumbuh dari tiap putaran berbayar. */
    var jackpotSlot: Long = JACKPOT_AWAL

    /** Tiap putaran berbayar menyisihkan taruhan/20 ke jackpot. */
    fun tumbuhJackpot(taruhan: Long) {
        jackpotSlot += taruhan / 20L
    }

    /** Ambil seluruh jackpot (pemenang) dan isi ulang benihnya. */
    fun ambilJackpot(): Long {
        val j = jackpotSlot
        jackpotSlot = JACKPOT_AWAL
        return j
    }
    var xp: Int = 0
    var totalMain: Int = 0
    var totalMenang: Int = 0
    var totalSpin: Int = 0
    /** Rekor Tangkap Koin: skor tertinggi satu sesi. */
    var rekorTangkap: Int = 0

    /** Rekor Tumpuk Balok: tumpukan tertinggi satu sesi. */
    var rekorTumpuk: Int = 0

    /** Rekor Lompat Rintangan: jarak terjauh (meter). */
    var rekorLompat: Int = 0

    /** Rekor Perang Pasukan: kolam musuh terbesar yang
     *  pernah dihancurkan dalam satu kemenangan. */
    var rekorPerang: Long = 0L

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

    // ===== Misi harian (diatur ulang tiap ganti tanggal) =====

    /** Tanggal misi yang sedang berjalan (yyyy-MM-dd). */
    var misiTanggal: String = ""
    var misiSpin: Int = 0
    var misiDuelMenang: Int = 0
    var misiMini: Int = 0

    /** Id misi yang hadiahnya sudah diklaim, dipisah koma. */
    var misiKlaim: String = ""

    val misiHarian: List<Misi> = listOf(
        Misi(1, "Putar Slot Miger 3 kali", 3, 30L, 0),
        Misi(2, "Menangkan 1 duel vs bot", 1, 0L, 1),
        Misi(3, "Selesaikan 2 mini-game", 2, 40L, 0)
    )

    fun progresMisi(id: Int): Int = when (id) {
        1 -> misiSpin
        2 -> misiDuelMenang
        3 -> misiMini
        else -> 0
    }

    fun misiSelesai(m: Misi): Boolean = progresMisi(m.id) >= m.target

    fun misiSudahKlaim(m: Misi): Boolean =
        m.id.toString() in misiKlaim.split(",")

    /** Klaim hadiah misi; false bila belum selesai / sudah diklaim. */
    fun klaimMisi(m: Misi): Boolean {
        if (!misiSelesai(m) || misiSudahKlaim(m)) return false
        misiKlaim = (misiKlaim.split(",").filter { it.isNotEmpty() } +
            m.id.toString()).joinToString(",")
        tambahKoin(m.hadiahKoin)
        tiket += m.hadiahTiket
        return true
    }

    /** Ganti tanggal → semua misi mulai dari nol lagi. */
    private fun cekTanggalMisi() {
        val t = hariIni()
        if (misiTanggal != t) {
            misiTanggal = t
            misiSpin = 0
            misiDuelMenang = 0
            misiMini = 0
            misiKlaim = ""
        }
    }

    // ===== Mode MISI ACAK (sejak v5 satu-satunya jalan masuk mini-game) =====
    //
    // Lobi tak lagi punya menu per mini-game: satu tombol START MISI
    // memilih permainan secara ACAK, dan setiap masuk permainan,
    // MISINYA DIGAMBAR ULANG (jenis + target + hadiah berubah-ubah,
    // tak pernah bisa ditebak sama). Berhasil sebelum waktu habis
    // = menang (hadiah koin dari undian + XP); waktu habis / target
    // tak tercapai = gagal (hanya XP hiburan). Duel versi misi:
    // TANPA biaya masuk (permainan dipilih acak — pemain tak boleh
    // dipaksa bertaruh) dan tingkat botnya ikut diacak.

    const val MISI_XP_MENANG = 25
    const val MISI_XP_GAGAL = 5

    /** Catat satu misi selesai dimainkan; dipanggil tiap mini-game. */
    fun catatMisi(menang: Boolean, hadiahKoin: Long) {
        totalMain++
        misiMini++
        if (menang) {
            totalMenang++
            tambahKoin(hadiahKoin)
            tambahXp(MISI_XP_MENANG)
        } else {
            tambahXp(MISI_XP_GAGAL)
        }
    }

    /**
     * Undian misi Tangkap Koin (arena selalu 30 detik):
     * jenis 0 = kumpulkan poin, 1 = tangkap tiket,
     * 2 = kumpulkan poin TANPA kena bom (nyawa tetap 3).
     */
    fun misiTangkapAcak(): MisiAcak =
        when (kotlin.random.Random.nextInt(3)) {
            0 -> {
                val t = listOf(30, 40, 50, 60).random()
                val h = when (t) {
                    30 -> 50L
                    40 -> 75L
                    50 -> 100L
                    else -> 125L
                }
                MisiAcak(0, "🎯 Kumpulkan $t poin dalam 30 detik!", t, h, 30_000L)
            }
            1 -> {
                val t = listOf(2, 3).random()
                MisiAcak(
                    1, "🎯 Tangkap $t tiket 🎟️ yang jatuh!", t,
                    if (t == 2) 75L else 110L, 30_000L
                )
            }
            else -> {
                val t = listOf(25, 35).random()
                MisiAcak(
                    2, "🎯 Kumpulkan $t poin TANPA kena bom sekali pun!", t,
                    if (t == 25) 75L else 110L, 30_000L
                )
            }
        }

    /**
     * Undian misi Tumpuk Balok: jenis 0 = susun balok
     * (waktu 6 detik per balok target), 1 = jatuhan
     * SEMPURNA dalam 60 detik.
     */
    fun misiTumpukAcak(): MisiAcak =
        if (kotlin.random.Random.nextInt(2) == 0) {
            val t = listOf(8, 10, 12, 14).random()
            val h = when (t) {
                8 -> 50L
                10 -> 75L
                12 -> 100L
                else -> 125L
            }
            MisiAcak(
                0, "🎯 Susun $t balok sebelum waktu habis!", t, h,
                t * 6_000L
            )
        } else {
            val t = listOf(2, 3, 4).random()
            val h = when (t) {
                2 -> 75L
                3 -> 110L
                else -> 140L
            }
            MisiAcak(
                1, "🎯 Capai $t jatuhan SEMPURNA dalam 60 detik!", t, h,
                60_000L
            )
        }

    /**
     * Undian misi Duel Balapan: tingkat bot diacak
     * (jenis = indeks tingkat 0 Pemula / 1 Pro / 2 Bandar);
     * makin kuat botnya, makin besar hadiahnya.
     */
    fun misiDuelAcak(): MisiAcak {
        val tier = kotlin.random.Random.nextInt(3)
        val nama = listOf("🌱 Pemula", "🔥 Pro", "👑 Bandar")[tier]
        val hadiah = listOf(50L, 75L, 125L)[tier]
        return MisiAcak(
            tier, "🎯 Kalahkan bot $nama ke garis finis!", 1, hadiah
        )
    }

    /**
     * Undian misi Lompat Rintangan: jenis 0 = lompati
     * rintangan (batas 60 detik), 1 = kumpulkan koin di
     * udara (batas 60 detik), 2 = bertahan hidup selama
     * target detik (waktu misi = targetnya sendiri).
     */
    fun misiLompatAcak(): MisiAcak =
        when (kotlin.random.Random.nextInt(3)) {
            0 -> {
                val t = listOf(8, 10, 12, 14).random()
                val h = when (t) {
                    8 -> 50L
                    10 -> 75L
                    12 -> 100L
                    else -> 125L
                }
                MisiAcak(0, "🎯 Lompati $t rintangan!", t, h, 60_000L)
            }
            1 -> {
                val t = listOf(6, 9, 12).random()
                val h = when (t) {
                    6 -> 75L
                    9 -> 110L
                    else -> 140L
                }
                MisiAcak(
                    1, "🎯 Kumpulkan $t koin 🪙 sambil berlari!", t, h,
                    60_000L
                )
            }
            else -> {
                val t = listOf(20, 25, 30).random()
                val h = when (t) {
                    20 -> 75L
                    25 -> 110L
                    else -> 140L
                }
                MisiAcak(
                    2, "🎯 Bertahan $t detik — jangan sampai " +
                        "nyawamu habis!", t, h, t * 1_000L
                )
            }
        }

    /**
     * Undian misi Perang Pasukan (selalu 90 detik):
     * jenis 0 = jumlah setara, hancurkan musuh;
     * 1 = menang dengan sisa pasukanmu minimal 35%
     * (target = persennya); 2 = musuh 1,4× lebih besar.
     */
    fun misiPerangAcak(): MisiAcak =
        when (kotlin.random.Random.nextInt(3)) {
            0 -> MisiAcak(
                0, "🎯 Jumlah setara — HANCURKAN pasukan musuh!",
                0, 100L, 90_000L
            )
            1 -> MisiAcak(
                1, "🎯 Menang dengan sisa pasukanmu minimal 35%!",
                35, 140L, 90_000L
            )
            else -> MisiAcak(
                2, "🎯 Musuh 1,4× lebih besar — HANCURKAN mereka!",
                0, 175L, 90_000L
            )
        }

    /**
     * Undian jumlah pasukan Perang Pasukan: pasukanmu
     * 40–90 ribu; musuh mengikuti jenis misi (setara /
     * sedikit di bawahmu / 1,4× lipat), dibulatkan ke
     * ratusan. Mengembalikan (pasukanmu, pasukanMusuh).
     */
    fun undiPasukanPerang(jenis: Int): Pair<Long, Long> {
        val kamu = listOf(40_000L, 55_000L, 70_000L, 90_000L).random()
        val faktor = when (jenis) {
            0 -> 0.90 + kotlin.random.Random.nextDouble(0.15)
            1 -> 0.95
            else -> 1.40
        }
        val musuh = (kamu * faktor).toLong() / 100L * 100L
        return kamu to musuh
    }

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
        jackpotSlot = p.getLong("jackpotSlot", JACKPOT_AWAL)
        xp = p.getInt("xp", 0)
        totalMain = p.getInt("totalMain", 0)
        totalMenang = p.getInt("totalMenang", 0)
        totalSpin = p.getInt("totalSpin", 0)
        rekorTangkap = p.getInt("rekorTangkap", 0)
        rekorTumpuk = p.getInt("rekorTumpuk", 0)
        rekorLompat = p.getInt("rekorLompat", 0)
        rekorPerang = p.getLong("rekorPerang", 0L)
        klaimTerakhir = p.getString("klaimTerakhir", "") ?: ""
        hadiahSaya.clear()
        val mentah = p.getString("hadiahSaya", "") ?: ""
        if (mentah.isNotEmpty()) {
            hadiahSaya.addAll(mentah.split(","))
        }
        misiTanggal = p.getString("misiTanggal", "") ?: ""
        misiSpin = p.getInt("misiSpin", 0)
        misiDuelMenang = p.getInt("misiDuelMenang", 0)
        misiMini = p.getInt("misiMini", 0)
        misiKlaim = p.getString("misiKlaim", "") ?: ""
        cekTanggalMisi()
    }

    fun simpan(c: Context) {
        val e = c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
        e.putLong("koin", koin)
        e.putInt("tiket", tiket)
        e.putLong("jackpotSlot", jackpotSlot)
        e.putInt("xp", xp)
        e.putInt("totalMain", totalMain)
        e.putInt("totalMenang", totalMenang)
        e.putInt("totalSpin", totalSpin)
        e.putInt("rekorTangkap", rekorTangkap)
        e.putInt("rekorTumpuk", rekorTumpuk)
        e.putInt("rekorLompat", rekorLompat)
        e.putLong("rekorPerang", rekorPerang)
        e.putString("klaimTerakhir", klaimTerakhir)
        e.putString("hadiahSaya", hadiahSaya.joinToString(","))
        e.putString("misiTanggal", misiTanggal)
        e.putInt("misiSpin", misiSpin)
        e.putInt("misiDuelMenang", misiDuelMenang)
        e.putInt("misiMini", misiMini)
        e.putString("misiKlaim", misiKlaim)
        e.apply()
    }
}
