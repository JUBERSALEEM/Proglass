package proglass.core

import proglass.model.StockSheet

/**
 * Shared numeric-input safety rules (Phase 2 — DA-03/04/15/17/31).
 *
 * One home for the small pure decisions that were previously scattered
 * (and inconsistent) across parsers, calculators and UI fields:
 *
 *  - **Zero quantity is a legitimate value.** A cleared Qty cell is stored
 *    as 0 and must round-trip as 0 through save/load and import — never
 *    silently resurrected to 1 (DA-03). Negative quantities can only come
 *    from corruption/hostile files and are sanitised to 0 at the load
 *    boundary; entry-side validation rejects them with a message.
 *  - **Percentages live in 0..100.** Entry/save validation *rejects*
 *    out-of-range input with a clear error (see `ValidationLimits`) —
 *    values are never silently clamped at entry. [percentForCalc] is only
 *    a legacy-display safety net: stored records are never rewritten by
 *    loading, so the calculator coerces whatever it finds into range to
 *    keep historical documents from rendering negative/nonsensical totals.
 *  - **Money/quantity inputs must be finite and non-negative.** The same
 *    split applies: validation rejects at entry; calculators sanitise to
 *    0 as defence in depth so a bad legacy/imported value can never crash
 *    rendering (DA-17).
 *
 * Deliberately free of Android APIs so every rule is unit-testable on the JVM.
 */
object InputSafety {

    /** Current on-disk schema version (written as `"version"` in the store). */
    const val SCHEMA_VERSION = 1

    /** Max characters accepted by decimal entry fields (DA-17 paste guard). */
    const val MAX_DECIMAL_CHARS = 12

    /** Quantity coming from disk/import: preserve 0, sanitise negatives to 0. */
    fun qtyOnLoad(raw: Int): Int = if (raw < 0) 0 else raw

    /** True when [pct] is a finite percentage inside the permitted 0..100. */
    fun validPercent(pct: Double): Boolean = pct.isFinite() && pct >= 0.0 && pct <= 100.0

    /**
     * Effective percentage for calculation: finite values clamped to 0..100,
     * non-finite treated as 0. Legacy-display safety only — entry points
     * reject out-of-range input instead of relying on this.
     */
    fun percentForCalc(pct: Double): Double =
        if (pct.isFinite()) pct.coerceIn(0.0, 100.0) else 0.0

    /** True when [v] is a finite, non-negative amount/rate/price. */
    fun isValidAmount(v: Double): Boolean = v.isFinite() && v >= 0.0

    /** Effective amount for calculation: invalid (negative/NaN/Infinity) → 0. */
    fun nonNegativeFiniteOrZero(v: Double): Double = if (isValidAmount(v)) v else 0.0

    /**
     * Stocks coming from disk (DA-15): a present `"stocks"` key is respected
     * even when empty (the user deleted every sheet on purpose); defaults
     * are seeded only when the key is absent (never-initialised store).
     */
    fun stocksOnLoad(
        hasStocksKey: Boolean,
        parsed: List<StockSheet>,
        defaults: () -> List<StockSheet>,
    ): List<StockSheet> = if (hasStocksKey) parsed else defaults()

    /**
     * Schema-version gate (DA-31). A missing version is a legacy v1 file and
     * loads normally. A present version must be integral and equal to the
     * supported [SCHEMA_VERSION]; anything else (newer format, wrong type,
     * non-positive) throws so the Phase 1 recovery path (backup → quarantine)
     * takes over instead of silently mangling records.
     */
    fun requireSupportedSchemaVersion(hasVersion: Boolean, version: Any?) {
        if (!hasVersion) return
        val v = (version as? Number)?.toDouble()
        require(v != null && v == SCHEMA_VERSION.toDouble()) {
            "Unsupported store schema version: $version (supported: $SCHEMA_VERSION)"
        }
    }

    /** Parses [text] as a finite double, or null (empty/malformed/non-finite). */
    fun parseFiniteDouble(text: String): Double? =
        text.toDoubleOrNull()?.takeIf { it.isFinite() }

    /**
     * Whether [text] (already digit/dot-filtered) may replace a decimal
     * field's content: at most [MAX_DECIMAL_CHARS] characters and at most
     * one decimal point. Intermediate typing states ("", ".", "12.") pass;
     * megabyte pastes and multi-dot garbage are rejected wholesale, keeping
     * field text and model value in sync (DA-17).
     */
    fun isAcceptableDecimalText(text: String): Boolean =
        text.length <= MAX_DECIMAL_CHARS && text.count { it == '.' } <= 1
}
