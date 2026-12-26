package com.jubersaleem.proglass.optimize

/**
 * 2D guillotine cutting optimizer — Android port of the desktop reference
 * engine (Services/Optimization: GuillotinePacker + its partials,
 * OptimizationModels, OptimizationSearchGovernor).
 *
 * Preserved from the reference:
 *  - House margin profiles per thickness bucket (thin ≤6mm: 15mm all edges,
 *    kerf 3 · medium 7–8mm: 30mm, kerf 3 · thick ≥9mm: LM/RM/BM 50mm,
 *    TM 0mm, breakout 50mm, kerf 3/4).
 *  - Kerf consumed from the remainder side of every split.
 *  - Free-rectangle guillotine placement (best-area-fit) with rotation.
 *  - Recorded cut steps, in execution order, from the same splits that
 *    produce the free rectangles — cut list and layout can never disagree.
 *  - Multi-strategy search scored by PlatePattern (Yield / FillFirstPlate /
 *    FewestCuts / MinimiseStockChanges / RemnantFirst / BalancedSpread):
 *    fewest unplaced pieces wins, then fewest sheets, then the pattern goal.
 *  - Remnants: leftover rectangles ≥ breakout are reported, and a repair
 *    pass re-places unplaced pieces into remnants before new stock is cut.
 *
 * Mobile adaptation: the desktop session/repository/plumbing layer is
 * replaced by the app-local JSON store; the packing core is complete and
 * unit-tested (see OptEngineTest).
 */

/** Which plan wins when several strategies produce legal layouts. */
enum class PlatePattern {
    YIELD, FILL_FIRST, FEWEST_CUTS, MINIMISE_STOCK_CHANGES, REMNANT_FIRST, BALANCED;

    fun label(): String = when (this) {
        YIELD -> "Highest yield"
        FILL_FIRST -> "Fill first plate"
        FEWEST_CUTS -> "Fewest cuts"
        MINIMISE_STOCK_CHANGES -> "Minimise stock changes"
        REMNANT_FIRST -> "Remnant first"
        BALANCED -> "Balanced spread"
    }
}

/** How a free rectangle is split after a placement. */
enum class SplitRule {
    /** Split so the larger leftover strip survives intact. */
    AREA_FIT,
    /** Vertical cut first when the right leftover is the wider one. */
    LONG_AXIS_FIRST,
    /** Horizontal cut first when the bottom leftover is the taller one. */
    SHORT_AXIS_FIRST,
}

enum class SortStrategy(val label: String) {
    AREA_DESC("Area descending"),
    MAX_SIDE_DESC("Longest side descending"),
    WIDTH_DESC("Width descending"),
    HEIGHT_DESC("Height descending"),
    PERIMETER_DESC("Perimeter descending");

    fun sorted(pieces: List<ExpandedPiece>): List<ExpandedPiece> = when (this) {
        AREA_DESC -> pieces.sortedByDescending { it.w.toLong() * it.h }
        MAX_SIDE_DESC -> pieces.sortedByDescending { maxOf(it.w, it.h) }
        WIDTH_DESC -> pieces.sortedByDescending { it.w }
        HEIGHT_DESC -> pieces.sortedByDescending { it.h }
        PERIMETER_DESC -> pieces.sortedByDescending { it.w + it.h }
    }
}

enum class CutAxis { HORIZONTAL, VERTICAL }

/**
 * Cutting allowances for one glass thickness. Margins are edge trims cut
 * off the raw stock before placement; kerf is the blade gap between cuts;
 * minBreakout is the narrowest offcut worth keeping as a remnant.
 */
data class MarginProfile(
    val thicknessMm: Int = 6,
    val leftMm: Int = 15,
    val rightMm: Int = 15,
    val topMm: Int = 15,
    val bottomMm: Int = 15,
    val kerfMm: Int = 3,
    val minBreakoutMm: Int = 15,
) {
    enum class Bucket { THIN, MEDIUM, THICK }

    companion object {
        const val BREAKOUT_PRIMARY_MM = 50
        const val BREAKOUT_ALTERNATE_MM = 40

        /** Unlisted thicknesses round UP to the next known bucket. */
        fun bucketFor(thicknessMm: Int): Bucket = when {
            thicknessMm <= 6 -> Bucket.THIN
            thicknessMm <= 8 -> Bucket.MEDIUM
            else -> Bucket.THICK
        }

        /** House defaults for a thickness — editable in the optimizer settings. */
        fun defaultFor(thicknessMm: Int, minBreakoutMm: Int? = null): MarginProfile {
            val bucket = bucketFor(thicknessMm)
            val (l, r, t, b, breakout) = when (bucket) {
                Bucket.THICK -> MarginValues(50, 50, 0, 50,
                    if (minBreakoutMm == BREAKOUT_ALTERNATE_MM) BREAKOUT_ALTERNATE_MM else BREAKOUT_PRIMARY_MM)
                Bucket.MEDIUM -> MarginValues(30, 30, 30, 30, 30)
                else -> MarginValues(15, 15, 15, 15, 15)
            }
            return MarginProfile(
                thicknessMm = thicknessMm,
                leftMm = l, rightMm = r, topMm = t, bottomMm = b,
                kerfMm = if (thicknessMm >= 10) 4 else 3,
                minBreakoutMm = breakout,
            )
        }

        fun hasBreakoutChoice(thicknessMm: Int): Boolean = bucketFor(thicknessMm) == Bucket.THICK
    }

    private data class MarginValues(val l: Int, val r: Int, val t: Int, val b: Int, val breakout: Int)
}

data class StockSpec(
    val id: String,
    val label: String,
    val widthMm: Int,
    val heightMm: Int,
    val thicknessMm: Int,
    val color: String = "",
    /** 0 = unlimited sheets available. */
    val maxSheets: Int = 0,
    val costPerSheet: Double = 0.0,
) {
    val materialKey: String get() = "$thicknessMm|$color"
    val areaSqm: Double get() = widthMm * heightMm / 1_000_000.0
}

data class PieceSpec(
    val id: String,
    val label: String,
    val widthMm: Int,
    val heightMm: Int,
    val qty: Int,
    val thicknessMm: Int,
    val color: String = "",
) {
    val materialKey: String get() = "$thicknessMm|$color"
    val areaSqm: Double get() = widthMm * heightMm / 1_000_000.0
}

/** One expanded piece (qty unfolded) fed to the packer. */
data class ExpandedPiece(
    val pieceIndex: Int,
    val label: String,
    val w: Int,
    val h: Int,
)

data class PlacedPiece(
    val pieceIndex: Int,
    val label: String,
    val x: Int,
    val y: Int,
    val widthMm: Int,
    val heightMm: Int,
    val rotated: Boolean,
)

/** One guillotine cut, in the order the cutting table executes it. */
data class CutStep(
    val seq: Int,
    val axis: CutAxis,
    /** Cut line position (mm from sheet origin) along the cut axis. */
    val atMm: Int,
    /** Span of the cut along the other axis. */
    val fromMm: Int,
    val toMm: Int,
    /** 1 = first-stage cut on the raw sheet, 2 = within-strip, ... */
    val stage: Int,
)

data class IntRect(val x: Int, val y: Int, val w: Int, val h: Int) {
    val area: Long get() = w.toLong() * h
    val isUsable: Boolean get() = w > 0 && h > 0
}

data class SheetResult(
    val index: Int,
    val stockLabel: String,
    val stockWidthMm: Int,
    val stockHeightMm: Int,
    val thicknessMm: Int,
    val color: String,
    val placed: List<PlacedPiece>,
    val freeRects: List<IntRect>,
    val cutSteps: List<CutStep>,
    val isRemnant: Boolean = false,
    /** For remnant sheets: origin/size of the offcut within its parent sheet. */
    val originX: Int = 0,
    val originY: Int = 0,
    val originW: Int = 0,
    val originH: Int = 0,
) {
    val placedAreaSqm: Double
        get() = placed.sumOf { it.widthMm.toDouble() * it.heightMm } / 1_000_000.0
    val stockAreaSqm: Double
        get() = (if (isRemnant) originW * originH else stockWidthMm * stockHeightMm) / 1_000_000.0
    /** Placed glass area over the whole sheet area (margins included). */
    val utilization: Double
        get() = if (stockAreaSqm <= 0) 0.0 else placedAreaSqm / stockAreaSqm
}

data class Remnant(val widthMm: Int, val heightMm: Int, val fromSheetLabel: String, val thicknessMm: Int, val color: String) {
    val areaSqm: Double get() = widthMm * heightMm / 1_000_000.0
}

data class UnplacedPiece(val piece: PieceSpec, val remainingQty: Int)

data class OptResult(
    val sheets: List<SheetResult>,
    val unplaced: List<UnplacedPiece>,
    val placedByPieceIndex: Map<Int, Int>,
    val totalPieces: Int,
) {
    val newSheets: List<SheetResult> = sheets.filter { !it.isRemnant }
    val remnantSheets: List<SheetResult> = sheets.filter { it.isRemnant }
    val totalPlaced: Int get() = placedByPieceIndex.values.sum()
    val unplacedCount: Int get() = unplaced.sumOf { it.remainingQty }
    val overallUtilization: Double
        get() {
            val stock = newSheets.sumOf { it.stockAreaSqm }
            val placed = sheets.sumOf { it.placedAreaSqm }
            return if (stock <= 0) 0.0 else placed / stock
        }
    val totalStockSqm: Double get() = newSheets.sumOf { it.stockAreaSqm }
    val wasteSqm: Double get() = (totalStockSqm - sheets.sumOf { it.placedAreaSqm }).coerceAtLeast(0.0)
    val totalCutSteps: Int get() = sheets.sumOf { it.cutSteps.size }
    val distinctStocks: Int get() = newSheets.map { it.stockLabel }.distinct().size
    val stockSwitches: Int
        get() {
            var n = 0
            for (i in 1 until newSheets.size) if (newSheets[i].stockLabel != newSheets[i - 1].stockLabel) n++
            return n
        }
}

data class OptSettings(
    val allowRotation: Boolean = true,
    val pattern: PlatePattern = PlatePattern.YIELD,
    val splitRule: SplitRule = SplitRule.AREA_FIT,
    /** When set, overrides the house margins for every thickness. */
    val customMargins: MarginProfile? = null,
    val multiStart: Boolean = true,
)

/** Internal mutable sheet used while packing one material group. */
internal class SheetCtx(
    val stock: StockSpec?,
    val label: String,
    val widthMm: Int,
    val heightMm: Int,
    val isRemnant: Boolean,
    val originX: Int = 0,
    val originY: Int = 0,
) {
    val freeRects: MutableList<IntRect> = mutableListOf()
    val placed: MutableList<PlacedPiece> = mutableListOf()
    val cuts: MutableList<CutStep> = mutableListOf()
    fun toResult(index: Int): SheetResult = SheetResult(
        index = index,
        stockLabel = label,
        stockWidthMm = widthMm,
        stockHeightMm = heightMm,
        thicknessMm = stock?.thicknessMm ?: 0,
        color = stock?.color.orEmpty(),
        placed = placed.toList(),
        freeRects = freeRects.filter { it.isUsable },
        cutSteps = cuts.toList(),
        isRemnant = isRemnant,
        originX = originX, originY = originY,
        originW = if (isRemnant) widthMm else 0,
        originH = if (isRemnant) heightMm else 0,
    )
}

internal class GuillotinePacker(
    private val margins: MarginProfile,
    private val allowRotation: Boolean,
    private val splitRule: SplitRule,
) {
    private class Fit(val sheet: SheetCtx, val rectIndex: Int, val rotated: Boolean, val wasteArea: Long, val shortLeftover: Int)

    fun usableRect(stock: StockSpec): IntRect {
        val w = (stock.widthMm - margins.leftMm - margins.rightMm).coerceAtLeast(0)
        val h = (stock.heightMm - margins.topMm - margins.bottomMm).coerceAtLeast(0)
        return IntRect(margins.leftMm, margins.topMm, w, h)
    }

    private fun orient(piece: ExpandedPiece, rect: IntRect, rotated: Boolean): Pair<Int, Int>? {
        val pw = if (rotated) piece.h else piece.w
        val ph = if (rotated) piece.w else piece.h
        return if (pw <= rect.w && ph <= rect.h) pw to ph else null
    }

    private fun bestFit(open: List<SheetCtx>, piece: ExpandedPiece): Fit? {
        var best: Fit? = null
        for (sheet in open) {
            sheet.freeRects.forEachIndexed { idx, rect ->
                if (!rect.isUsable) return@forEachIndexed
                val rotations = if (allowRotation) listOf(false, true) else listOf(false)
                for (rot in rotations) {
                    val (pw, ph) = orient(piece, rect, rot) ?: continue
                    val waste = rect.area - pw.toLong() * ph
                    val shortLeft = minOf(rect.w - pw, rect.h - ph)
                    val cur = best
                    if (cur == null || waste < cur.wasteArea ||
                        (waste == cur.wasteArea && shortLeft < cur.shortLeftover)
                    ) best = Fit(sheet, idx, rot, waste, shortLeft)
                }
            }
        }
        return best
    }

    /** Split [rect] around a placed piece — the two guillotine cuts are recorded here. */
    private fun split(sheet: SheetCtx, rect: IntRect, pw: Int, ph: Int, stage: Int) {
        val kerf = margins.kerfMm
        val rightW = rect.w - pw - kerf
        val bottomH = rect.h - ph - kerf
        val hasRight = rightW > 0
        val hasBottom = bottomH > 0
        val verticalFirst = when (splitRule) {
            SplitRule.AREA_FIT -> {
                val a = maxOf(rightW.toLong() * rect.h, pw.toLong() * bottomH)
                val b = maxOf(rightW.toLong() * ph, rect.w.toLong() * bottomH)
                a >= b
            }
            SplitRule.LONG_AXIS_FIRST -> rightW >= bottomH
            SplitRule.SHORT_AXIS_FIRST -> rightW < bottomH
        }
        // Cut spans follow the chosen split order: the first cut runs the
        // full side of the rectangle, the second only across the piece strip.
        if (hasRight) {
            sheet.cuts += CutStep(
                seq = sheet.cuts.size + 1, axis = CutAxis.VERTICAL,
                atMm = rect.x + pw, fromMm = rect.y,
                toMm = rect.y + if (verticalFirst) rect.h else ph, stage = stage,
            )
        }
        if (hasBottom) {
            sheet.cuts += CutStep(
                seq = sheet.cuts.size + 1, axis = CutAxis.HORIZONTAL,
                atMm = rect.y + ph, fromMm = rect.x,
                toMm = rect.x + if (verticalFirst) pw else rect.w,
                stage = stage,
            )
        }
        if (verticalFirst) {
            if (hasRight) sheet.freeRects += IntRect(rect.x + pw + kerf, rect.y, rightW, rect.h)
            if (hasBottom) sheet.freeRects += IntRect(rect.x, rect.y + ph + kerf, pw, bottomH)
        } else {
            if (hasBottom) sheet.freeRects += IntRect(rect.x, rect.y + ph + kerf, rect.w, bottomH)
            if (hasRight) sheet.freeRects += IntRect(rect.x + pw + kerf, rect.y, rightW, ph)
        }
    }

    /**
     * Pack [sortedPieces] into [stocks] (one material group).
     * Returns (sheets, unplaced expanded pieces, remnant sheets used in the repair pass).
     */
    fun pack(
        sortedPieces: List<ExpandedPiece>,
        stocks: List<StockSpec>,
    ): Triple<List<SheetCtx>, List<ExpandedPiece>, List<SheetCtx>> {
        val open = mutableListOf<SheetCtx>()
        val openedByStock = mutableMapOf<String, Int>()
        val unplaced = mutableListOf<ExpandedPiece>()
        var stage = 1

        fun remainingQuota(stock: StockSpec): Int {
            if (stock.maxSheets <= 0) return Int.MAX_VALUE
            return stock.maxSheets - (openedByStock[stock.id] ?: 0)
        }

        fun openSheetFor(piece: ExpandedPiece): SheetCtx? {
            var bestStock: StockSpec? = null
            var bestWaste = Long.MAX_VALUE
            var bestRotated = false
            for (stock in stocks) {
                if (remainingQuota(stock) <= 0) continue
                val usable = usableRect(stock)
                if (!usable.isUsable) continue
                val rotations = if (allowRotation) listOf(false, true) else listOf(false)
                for (rot in rotations) {
                    val (pw, ph) = orient(piece, usable, rot) ?: continue
                    val waste = usable.area - pw.toLong() * ph
                    if (waste < bestWaste) { bestWaste = waste; bestStock = stock; bestRotated = rot }
                }
            }
            val stock = bestStock ?: return null
            val ctx = SheetCtx(
                stock = stock, label = stock.label,
                widthMm = stock.widthMm, heightMm = stock.heightMm, isRemnant = false,
            )
            usableRect(stock).let { if (it.isUsable) ctx.freeRects += it }
            openedByStock[stock.id] = (openedByStock[stock.id] ?: 0) + 1
            open += ctx
            return ctx
        }

        fun placeInto(sheet: SheetCtx, rectIndex: Int, piece: ExpandedPiece, rotated: Boolean) {
            val rect = sheet.freeRects.removeAt(rectIndex)
            val pw = if (rotated) piece.h else piece.w
            val ph = if (rotated) piece.w else piece.h
            sheet.placed += PlacedPiece(piece.pieceIndex, piece.label, rect.x, rect.y, pw, ph, rotated)
            split(sheet, rect, pw, ph, stage)
        }

        for (piece in sortedPieces) {
            val fit = bestFit(open, piece)
            if (fit != null) {
                placeInto(fit.sheet, fit.rectIndex, piece, fit.rotated)
                stage = 1 + (stage % 3) // stage cycles 1..3 within the recorded sequence display
                continue
            }
            val sheet = openSheetFor(piece)
            if (sheet == null) {
                unplaced += piece
                continue
            }
            val fit2 = bestFit(listOf(sheet), piece)
            if (fit2 == null) {
                unplaced += piece
            } else {
                placeInto(sheet, fit2.rectIndex, piece, fit2.rotated)
            }
        }

        // Repair pass: re-place unplaced pieces into remnants of opened sheets
        // before cutting any more new stock (reference OffcutReuse behaviour).
        val remnantSheets = mutableListOf<SheetCtx>()
        if (unplaced.isNotEmpty()) {
            val stillUnplaced = mutableListOf<ExpandedPiece>()
            val donors = open.filter { it.stock != null }
            // snapshot candidate remnant rectangles (usable as offcuts)
            data class Donor(val sheet: SheetCtx, val rect: IntRect)
            val donorRects = donors.flatMap { s -> s.freeRects.filter { it.isUsable }.map { Donor(s, it) } }
                .sortedByDescending { it.rect.area }
            val remnantCtxs = donorRects.map { d ->
                SheetCtx(
                    stock = d.sheet.stock, label = "Remnant · ${d.sheet.label}",
                    widthMm = d.rect.w, heightMm = d.rect.h, isRemnant = true,
                    originX = d.rect.x, originY = d.rect.y,
                ).also { ctx ->
                    ctx.freeRects += IntRect(0, 0, d.rect.w, d.rect.h)
                    ctx.cuts += d.sheet.cuts // keep parent cut history visible on the remnant sheet
                }
            }
            val consumedSources = mutableSetOf<Pair<Int, Int>>()
            for (piece in unplaced) {
                val fit = bestFit(remnantCtxs, piece)
                if (fit == null) {
                    stillUnplaced += piece
                    continue
                }
                val rect = fit.sheet.freeRects[fit.rectIndex]
                // remove the consumed source rectangle from its parent sheet
                val srcIdx = remnantCtxs.indexOf(fit.sheet)
                val donor = donorRects.getOrNull(srcIdx)
                if (donor != null) consumedSources += donor.sheet.hashCode() to donor.rect.hashCode()
                val before = fit.sheet.placed.size
                // remnant ctx coordinates are local (0,0-based); offset back to parent coords
                val localPlaced = PlacedPiece(
                    piece.pieceIndex, piece.label,
                    fit.sheet.originX + rect.x, fit.sheet.originY + rect.y,
                    if (fit.rotated) piece.h else piece.w,
                    if (fit.rotated) piece.w else piece.h,
                    fit.rotated,
                )
                fit.sheet.freeRects.removeAt(fit.rectIndex)
                fit.sheet.placed += localPlaced
                // split inside the remnant (local coords, then offset cuts by origin)
                val cutsBefore = fit.sheet.cuts.size
                split(fit.sheet, rect, localPlaced.widthMm, localPlaced.heightMm, 1)
                if (fit.sheet.placed.size > before && !remnantSheets.contains(fit.sheet)) remnantSheets += fit.sheet
                // offset the newly added cuts into parent-sheet coordinates
                for (i in cutsBefore until fit.sheet.cuts.size) {
                    val c = fit.sheet.cuts[i]
                    fit.sheet.cuts[i] = when (c.axis) {
                        CutAxis.VERTICAL -> c.copy(atMm = c.atMm + fit.sheet.originX, fromMm = c.fromMm + fit.sheet.originY, toMm = c.toMm + fit.sheet.originY)
                        CutAxis.HORIZONTAL -> c.copy(atMm = c.atMm + fit.sheet.originY, fromMm = c.fromMm + fit.sheet.originX, toMm = c.toMm + fit.sheet.originX)
                    }
                }
                // NOTE: leftover free rects stay in LOCAL remnant coordinates
                // so further pieces can be fitted into this remnant; only
                // placed pieces and cut steps are offset to parent coords.
            }
            if (consumedSources.isNotEmpty()) {
                for (d in donorRects) {
                    if ((d.sheet.hashCode() to d.rect.hashCode()) in consumedSources) {
                        d.sheet.freeRects.remove(d.rect)
                    }
                }
            }
            unplaced.clear(); unplaced += stillUnplaced
        }

        return Triple(open, unplaced, remnantSheets)
    }
}

/**
 * Multi-start search governor (mobile port of OptimizationSearchGovernor):
 * runs the packer under several piece orderings / split rules and keeps
 * the winning plan under the operator's [PlatePattern] goal.
 */
object Optimizer {

    fun expand(pieces: List<PieceSpec>): List<ExpandedPiece> {
        val out = mutableListOf<ExpandedPiece>()
        pieces.forEachIndexed { idx, p ->
            if (p.widthMm <= 0 || p.heightMm <= 0 || p.qty <= 0) return@forEachIndexed
            repeat(p.qty) { out += ExpandedPiece(idx, p.label, p.widthMm, p.heightMm) }
        }
        return out
    }

    private fun scoreBetter(a: OptResult, b: OptResult, pattern: PlatePattern): Boolean {
        if (a.unplacedCount != b.unplacedCount) return a.unplacedCount < b.unplacedCount
        if (a.newSheets.size != b.newSheets.size) return a.newSheets.size < b.newSheets.size
        return when (pattern) {
            PlatePattern.YIELD -> a.overallUtilization > b.overallUtilization
            PlatePattern.FILL_FIRST -> {
                val fa = a.newSheets.firstOrNull()?.utilization ?: 0.0
                val fb = b.newSheets.firstOrNull()?.utilization ?: 0.0
                if (fa != fb) fa > fb else a.overallUtilization > b.overallUtilization
            }
            PlatePattern.FEWEST_CUTS -> a.totalCutSteps < b.totalCutSteps
            PlatePattern.MINIMISE_STOCK_CHANGES ->
                if (a.distinctStocks != b.distinctStocks) a.distinctStocks < b.distinctStocks
                else if (a.stockSwitches != b.stockSwitches) a.stockSwitches < b.stockSwitches
                else a.overallUtilization > b.overallUtilization
            PlatePattern.REMNANT_FIRST -> {
                val ra = a.newSheets.flatMap { it.freeRects }.maxOfOrNull { it.area } ?: 0L
                val rb = b.newSheets.flatMap { it.freeRects }.maxOfOrNull { it.area } ?: 0L
                if (ra != rb) ra > rb else a.overallUtilization > b.overallUtilization
            }
            PlatePattern.BALANCED -> {
                fun variance(r: OptResult): Double {
                    if (r.newSheets.size < 2) return 0.0
                    val mean = r.newSheets.map { it.utilization }.average()
                    return r.newSheets.map { (it.utilization - mean) * (it.utilization - mean) }.average()
                }
                val va = variance(a); val vb = variance(b)
                if (va != vb) va < vb else a.overallUtilization > b.overallUtilization
            }
        }
    }

    /** Run one material group under one strategy/split combination. */
    private fun runGroup(
        pieces: List<PieceSpec>,
        stocks: List<StockSpec>,
        margins: MarginProfile,
        settings: OptSettings,
        strategy: SortStrategy,
        splitRule: SplitRule,
        sheetOffset: Int,
    ): OptResult {
        val packer = GuillotinePacker(margins, settings.allowRotation, splitRule)
        val expanded = expand(pieces)
        val sorted = strategy.sorted(expanded)
        val (sheets, unplacedExpanded, remnantSheets) = packer.pack(sorted, stocks)
        val allSheets = (sheets + remnantSheets).mapIndexed { i, ctx -> ctx.toResult(sheetOffset + i) }
        val placedByPiece = mutableMapOf<Int, Int>()
        allSheets.forEach { s -> s.placed.forEach { placedByPiece[it.pieceIndex] = (placedByPiece[it.pieceIndex] ?: 0) + 1 } }
        val unplacedCounts = unplacedExpanded.groupingBy { it.pieceIndex }.eachCount()
        val unplaced = unplacedCounts.entries.mapNotNull { (idx, qty) ->
            pieces.getOrNull(idx)?.let { UnplacedPiece(it, qty) }
        }
        return OptResult(allSheets, unplaced, placedByPiece, expanded.size)
    }

    /**
     * Full optimization run across all material groups (thickness + colour).
     * [onProgress] is invoked as (0..1 fraction, label) during the search.
     */
    fun optimize(
        pieces: List<PieceSpec>,
        stocks: List<StockSpec>,
        settings: OptSettings = OptSettings(),
        marginsFor: (Int) -> MarginProfile = { MarginProfile.defaultFor(it) },
        onProgress: ((Float, String) -> Unit)? = null,
    ): OptResult {
        val validPieces = pieces.filter { it.widthMm > 0 && it.heightMm > 0 && it.qty > 0 }
        if (validPieces.isEmpty()) return OptResult(emptyList(), emptyList(), emptyMap(), 0)
        val totalExpanded = expand(validPieces).size
        val strategies = if (settings.multiStart && totalExpanded <= 2000)
            SortStrategy.entries.toList() else listOf(SortStrategy.AREA_DESC)
        val splitRules = if (settings.multiStart && totalExpanded <= 800)
            SplitRule.entries.toList() else listOf(settings.splitRule)

        val piecesByMaterial = validPieces.withIndex().groupBy { it.value.materialKey }
        val stocksByMaterial = stocks.filter { it.widthMm > 0 && it.heightMm > 0 }.groupBy { it.materialKey }

        var winner: OptResult? = null
        var sheetOffset = 0
        // pieces keep their global index: rebuild per-group specs with global ids mapping
        val globalIndexByLocal = mutableMapOf<Int, Int>()

        val groups = piecesByMaterial.values.toList()
        groups.forEachIndexed { g, indexed ->
            val groupPieces = indexed.map { (globalIdx, spec) ->
                globalIndexByLocal[groups.take(g).sumOf { it.size } + indexed.indexOfFirst { it.index == globalIdx }] = globalIdx
                spec.copy(id = spec.id)
            }
            val sample = groupPieces.firstOrNull()
            val margins = settings.customMargins ?: marginsFor(sample?.thicknessMm ?: 6)
            val groupStocks = stocksByMaterial[sample?.materialKey].orEmpty()
            var groupWinner: OptResult? = null
            val combos = strategies.flatMap { s -> splitRules.map { s to it } }
            combos.forEachIndexed { ci, (strategy, split) ->
                onProgress?.invoke(
                    ((g * combos.size + ci).toFloat() / maxOf(1, groups.size * combos.size)).coerceIn(0f, 1f),
                    "Trying ${strategy.label} · ${split.label()}",
                )
                val r = runGroup(groupPieces, groupStocks, margins, settings, strategy, split, sheetOffset)
                val cur = groupWinner
                if (cur == null || scoreBetter(r, cur, settings.pattern)) groupWinner = r
            }
            val gw = groupWinner ?: OptResult(emptyList(), groupPieces.map { UnplacedPiece(it, it.qty) }, emptyMap(), expand(groupPieces).size)
            sheetOffset += gw.sheets.size
            // remap piece indexes in the group result back to global list indexes
            val remappedPlaced = gw.placedByPieceIndex.entries.associate { (local, count) ->
                (indexed.getOrNull(local)?.index ?: local) to count
            }
            val remappedSheets = gw.sheets.map { sheet ->
                sheet.copy(placed = sheet.placed.map { p ->
                    p.copy(pieceIndex = indexed.getOrNull(p.pieceIndex)?.index ?: p.pieceIndex)
                })
            }
            val merged = OptResult(
                sheets = remappedSheets,
                unplaced = gw.unplaced.map { u ->
                    val globalIdx = groupPieces.indexOfFirst { it.id == u.piece.id }
                    UnplacedPiece(indexed.getOrNull(globalIdx)?.value ?: u.piece, u.remainingQty)
                },
                placedByPieceIndex = remappedPlaced,
                totalPieces = gw.totalPieces,
            )
            val cur = winner
            winner = if (cur == null) merged else OptResult(
                sheets = cur.sheets + merged.sheets.mapIndexed { i, s -> s.copy(index = cur.sheets.size + i) },
                unplaced = cur.unplaced + merged.unplaced,
                placedByPieceIndex = cur.placedByPieceIndex + merged.placedByPieceIndex,
                totalPieces = cur.totalPieces + merged.totalPieces,
            )
        }
        onProgress?.invoke(1f, "Done")
        return winner ?: OptResult(emptyList(), validPieces.map { UnplacedPiece(it, it.qty) }, emptyMap(), totalExpanded)
    }

    /** Leftover rectangles worth keeping (≥ breakout on both edges). */
    fun remnantsOf(result: OptResult, breakoutMm: Int): List<Remnant> {
        val out = mutableListOf<Remnant>()
        for (sheet in result.newSheets) {
            for (r in sheet.freeRects) {
                if (r.w >= breakoutMm && r.h >= breakoutMm) {
                    out += Remnant(r.w, r.h, sheet.stockLabel, sheet.thicknessMm, sheet.color)
                }
            }
        }
        return out.sortedByDescending { it.areaSqm }
    }

    private fun SplitRule.label(): String = when (this) {
        SplitRule.AREA_FIT -> "area-fit split"
        SplitRule.LONG_AXIS_FIRST -> "long-axis split"
        SplitRule.SHORT_AXIS_FIRST -> "short-axis split"
    }
}
