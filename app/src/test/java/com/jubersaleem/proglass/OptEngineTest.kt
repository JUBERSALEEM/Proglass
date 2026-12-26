package com.jubersaleem.proglass

import com.jubersaleem.proglass.optimize.MarginProfile
import com.jubersaleem.proglass.optimize.OptSettings
import com.jubersaleem.proglass.optimize.Optimizer
import com.jubersaleem.proglass.optimize.PieceSpec
import com.jubersaleem.proglass.optimize.StockSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OptEngineTest {

    private fun stock(maxSheets: Int = 0) = StockSpec(
        id = "s1", label = "6mm Clear 3300x2250", widthMm = 3300, heightMm = 2250,
        thicknessMm = 6, color = "Clear", maxSheets = maxSheets,
    )

    @Test
    fun houseMarginBucketsMatchReference() {
        val thin = MarginProfile.defaultFor(6)
        assertEquals(15, thin.leftMm); assertEquals(15, thin.topMm)
        assertEquals(3, thin.kerfMm); assertEquals(15, thin.minBreakoutMm)
        val medium = MarginProfile.defaultFor(8)
        assertEquals(30, medium.leftMm); assertEquals(30, medium.minBreakoutMm)
        val thick = MarginProfile.defaultFor(10)
        assertEquals(50, thick.leftMm); assertEquals(50, thick.rightMm)
        assertEquals(0, thick.topMm); assertEquals(50, thick.bottomMm)
        assertEquals(4, thick.kerfMm); assertEquals(50, thick.minBreakoutMm)
        // Unlisted thickness rounds UP to the next bucket.
        assertEquals(30, MarginProfile.defaultFor(7).leftMm)
    }

    @Test
    fun packsFourPanelsOnOneSheet() {
        val pieces = listOf(PieceSpec("p1", "1000x1000", 1000, 1000, 4, 6, "Clear"))
        val result = Optimizer.optimize(pieces, listOf(stock()), OptSettings(multiStart = false))
        assertEquals(0, result.unplacedCount)
        assertEquals(4, result.totalPlaced)
        assertEquals(1, result.newSheets.size)
        assertTrue(result.sheets.first().cutSteps.isNotEmpty())
    }

    @Test
    fun conservationWhenStockIsLimited() {
        val pieces = listOf(PieceSpec("p1", "2000x1500", 2000, 1500, 6, 6, "Clear"))
        val result = Optimizer.optimize(pieces, listOf(stock(maxSheets = 1)), OptSettings(multiStart = false))
        assertEquals(6, result.totalPlaced + result.unplacedCount)
        assertTrue(result.unplacedCount > 0)
        assertEquals(1, result.newSheets.size)
    }

    @Test
    fun rotationAllowsTallPiece() {
        // 300 x 3200 cannot fit the usable height (2220) unrotated, but
        // rotated 3200 x 300 fits the usable width (3270).
        val pieces = listOf(PieceSpec("p1", "300x3200", 300, 3200, 1, 6, "Clear"))
        val rotated = Optimizer.optimize(pieces, listOf(stock()), OptSettings(allowRotation = true, multiStart = false))
        assertEquals(0, rotated.unplacedCount)
        val straight = Optimizer.optimize(pieces, listOf(stock()), OptSettings(allowRotation = false, multiStart = false))
        assertEquals(1, straight.unplacedCount)
    }

    @Test
    fun oversizedPieceIsReportedUnplaced() {
        val pieces = listOf(PieceSpec("p1", "4000x1000", 4000, 1000, 2, 6, "Clear"))
        val result = Optimizer.optimize(pieces, listOf(stock()), OptSettings(multiStart = false))
        assertEquals(2, result.unplacedCount)
        assertEquals(0, result.totalPlaced)
    }

    @Test
    fun noOverlapInvariant() {
        val pieces = listOf(
            PieceSpec("p1", "900x1200", 900, 1200, 8, 6, "Clear"),
            PieceSpec("p2", "600x500", 600, 500, 12, 6, "Clear"),
        )
        val result = Optimizer.optimize(pieces, listOf(stock()), OptSettings(multiStart = true))
        for (sheet in result.sheets) {
            val rects = sheet.placed
            for (i in rects.indices) {
                for (j in i + 1 until rects.size) {
                    val a = rects[i]; val b = rects[j]
                    val overlapX = a.x < b.x + b.widthMm && b.x < a.x + a.widthMm
                    val overlapY = a.y < b.y + b.heightMm && b.y < a.y + a.heightMm
                    assertTrue("pieces overlap on sheet ${sheet.index}", !(overlapX && overlapY))
                }
            }
            // All placed pieces inside the (parent) stock sheet. Remnant
            // sheets keep parent-sheet coordinates.
            val maxW = if (sheet.isRemnant) 3300 else sheet.stockWidthMm
            val maxH = if (sheet.isRemnant) 2250 else sheet.stockHeightMm
            rects.forEach { p ->
                assertTrue(p.x + p.widthMm <= maxW)
                assertTrue(p.y + p.heightMm <= maxH)
            }
        }
        assertEquals(result.totalPieces, result.totalPlaced + result.unplacedCount)
    }
}
