package proglass.core

/**
 * Document-number allocation (Phase 2 — DA-14).
 *
 * Numbers look like `PI-2026-047` (prefix-year-sequence, sequential per
 * year). Allocation is driven by a **persisted high-water mark** per
 * prefix-year (`numberSeq` in the store file) instead of max(existing)+1:
 * deleting the highest-numbered document can therefore never make its
 * number reusable, and manually typed numbers are honoured by taking the
 * max of the high-water mark and every existing number at allocation time.
 *
 * Legacy stores have no `numberSeq`; the high-water mark is then derived
 * from the existing documents on load (see [bumpFromNumbers]).
 *
 * Pure and Android-free so the rules are unit-testable on the JVM.
 */
object DocNumbers {

    private val NUMBER_PATTERN = Regex("""^(INQ|PI|LPO)-(\d{4})-(\d+)$""")

    /** High-water map key for a prefix-year pair. */
    fun key(prefix: String, year: String): String = "$prefix-$year"

    fun format(prefix: String, year: String, seq: Int): String =
        "%s-%s-%03d".format(prefix, year, seq)

    /** Sequence part of [number] for [prefix]/[year], or null if it doesn't match. */
    fun seqOf(prefix: String, year: String, number: String): Int? {
        val parsed = parse(number) ?: return null
        if (parsed.first != prefix || parsed.second != year) return null
        return parsed.third
    }

    /** (prefix, year, seq) of a well-formed document number, or null. */
    fun parse(number: String): Triple<String, String, Int>? {
        val m = NUMBER_PATTERN.matchEntire(number.trim()) ?: return null
        val seq = m.groupValues[3].toIntOrNull() ?: return null
        return Triple(m.groupValues[1], m.groupValues[2], seq)
    }

    /** Highest sequence used by [prefix]/[year] among [existing] (0 if none). */
    fun maxSeq(prefix: String, year: String, existing: Collection<String>): Int =
        existing.mapNotNull { seqOf(prefix, year, it) }.maxOrNull() ?: 0

    /**
     * Next allocatable sequence: one above both the persisted high-water
     * mark and every existing number — so a number is never reused, even
     * after its document was deleted or typed manually out of order.
     */
    fun nextSeq(
        prefix: String,
        year: String,
        existing: Collection<String>,
        highWater: Map<String, Int>,
    ): Int = maxOf(highWater[key(prefix, year)] ?: 0, maxSeq(prefix, year, existing)) + 1

    /**
     * Raises every entry of [highWater] to cover [numbers] (load-time
     * derivation for legacy files without a persisted counter, and a
     * safety net if a manually typed number outruns the counter).
     * Returns the updated map.
     */
    fun bumpFromNumbers(
        highWater: MutableMap<String, Int>,
        numbers: Collection<String>,
    ): MutableMap<String, Int> {
        for (n in numbers) {
            val (prefix, year, seq) = parse(n) ?: continue
            val k = key(prefix, year)
            if (seq > (highWater[k] ?: 0)) highWater[k] = seq
        }
        return highWater
    }

    /**
     * True when [number] is already used by a *different* document in
     * [docs] (id → number pairs). Blank numbers never collide (they are
     * auto-assigned at save). Comparison is trimmed and case-insensitive.
     */
    fun findDuplicate(
        number: String,
        selfId: String,
        docs: List<Pair<String, String>>,
    ): Boolean {
        val target = number.trim()
        if (target.isEmpty()) return false
        return docs.any { it.first != selfId && it.second.trim().equals(target, ignoreCase = true) }
    }
}
