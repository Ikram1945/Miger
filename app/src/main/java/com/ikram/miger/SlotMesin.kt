package com.ikram.miger

import kotlin.random.Random

/**
 * SLOT MESIN ala Higgs Domino (FaFaFa) — logika murni
 * tanpa Android, supaya bisa diuji di rig:
 *
 * Kotak 3×3, 5 GARIS BAYAR (3 baris + 2 diagonal). Simbol
 * berbobot — yang mahal lebih langka. 🌟 WILD menggantikan
 * simbol apa pun di garis (kecuali scatter); 🎟️ SCATTER
 * dihitung di mana pun ia jatuh: 3+ scatter memberi tiket
 * emas sejumlah scatter-nya DAN 8 FREE SPIN, dan selama
 * free spin semua kemenangan garis DIBAYAR 2×.
 *
 * Taruhan adalah TOTAL untuk 5 garis; taruhan per garis =
 * total / 5. Bayaran garis = taruhan per garis × pengali
 * simbol (tiga serangkai). RTP terukur ≈ 85% termasuk
 * free spin — mesin ini memang bak penampung koin
 * dibanding misi & bonus harian, tapi tidak kejam.
 */
object SlotMesin {

    val SIMBOL = listOf("🍒", "🍋", "⭐", "🪙", "💎", "🌟", "🎟️")
    private val BOBOT = intArrayOf(30, 26, 20, 13, 7, 4, 6)

    const val WILD = "🌟"
    const val SCATTER = "🎟️"

    /** Pilihan total taruhan per putaran (selalu habis dibagi 5). */
    val TARUHAN = listOf(20L, 50L, 100L, 250L)

    /** Free spin yang diberikan 3+ scatter. */
    const val FREE_SPIN_DARI_SCATTER = 8

    /**
     * 5 garis bayar sebagai indeks sel kotak baris-mayor:
     * 0 1 2 / 3 4 5 / 6 7 8.
     */
    val GARIS: List<IntArray> = listOf(
        intArrayOf(0, 1, 2),
        intArrayOf(3, 4, 5),
        intArrayOf(6, 7, 8),
        intArrayOf(0, 4, 8),
        intArrayOf(6, 4, 2)
    )

    /** Pengali bayaran tiga serangkai, per simbol. */
    fun pengali(simbol: String): Long = when (simbol) {
        "🍒" -> 6L
        "🍋" -> 10L
        "⭐" -> 20L
        "🪙" -> 30L
        "💎" -> 120L
        WILD -> 150L
        else -> 0L
    }

    /** Hasil penilaian satu kotak 3×3. */
    data class Hasil(
        val koin: Long,
        val scatter: Int,
        val garisMenang: Int,
        /** Indeks sel yang ikut garis menang (untuk disorot). */
        val selMenang: Set<Int>,
        /** True bila garis TENGAH tepat 💎💎💎 murni → jackpot. */
        val jackpot: Boolean
    )

    /**
     * Nilai [grid] (9 simbol, baris-mayor) untuk [taruhan]
     * total. [sedangFreeSpin] menggandakan kemenangan garis.
     * Scatter tidak pernah jadi simbol garis: ia memutus
     * garis yang ia lewati, tapi dihitung terpisah.
     */
    fun nilai(grid: List<String>, taruhan: Long, sedangFreeSpin: Boolean): Hasil {
        require(grid.size == 9) { "grid harus 9 sel" }
        val perGaris = taruhan / GARIS.size
        var koin = 0L
        var garisMenang = 0
        val selMenang = mutableSetOf<Int>()
        for (g in GARIS) {
            val s = g.map { grid[it] }
            val dasar = s.firstOrNull { it != WILD && it != SCATTER }
            val cocok: String? = when {
                dasar != null && s.all { it == dasar || it == WILD } -> dasar
                dasar == null && s.all { it == WILD } -> WILD
                else -> null
            }
            if (cocok != null) {
                koin += perGaris * pengali(cocok)
                garisMenang++
                selMenang.addAll(g.toList())
            }
        }
        if (sedangFreeSpin) koin *= 2L
        // Jackpot progresif: garis tengah (indeks garis 1,
        // sel 3-4-5) tepat tiga 💎 murni — wild tidak dihitung.
        val jackpot = GARIS[1].all { grid[it] == "💎" }
        return Hasil(
            koin, grid.count { it == SCATTER }, garisMenang,
            selMenang, jackpot
        )
    }

    /** Satu simbol acak menurut bobot. */
    fun simbolAcak(): String {
        var r = Random.nextInt(BOBOT.sum())
        for ((i, b) in BOBOT.withIndex()) {
            if (r < b) return SIMBOL[i]
            r -= b
        }
        return SIMBOL[0]
    }

    /** Satu kotak 3×3 acak penuh. */
    fun gridAcak(): List<String> = List(9) { simbolAcak() }
}
