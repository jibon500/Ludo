package com.example.domain

data class BoardPoint(val col: Float, val row: Float)

object LudoEngine {
    val START = intArrayOf(0, 13, 26, 39)
    val SAFE_ABSOLUTE = setOf(0, 8, 13, 21, 26, 34, 39, 47)

    /**
     * 52-square clockwise outer track coordinates (col, row) on a 15x15 grid (0..14).
     */
    val OUTER_TRACK: List<Pair<Int, Int>> = listOf(
        // Seat 0 (Red) arm going right -> up
        1 to 6, 2 to 6, 3 to 6, 4 to 6, 5 to 6,         // 0..4
        6 to 5, 6 to 4, 6 to 3, 6 to 2, 6 to 1, 6 to 0, // 5..10 (8 is safe star)
        7 to 0, 8 to 0,                                  // 11..12
        // Seat 1 (Green) arm going down -> right
        8 to 1, 8 to 2, 8 to 3, 8 to 4, 8 to 5,         // 13..17 (13 is Green start)
        9 to 6, 10 to 6, 11 to 6, 12 to 6, 13 to 6, 14 to 6, // 18..23 (21 is safe star)
        14 to 7, 14 to 8,                                // 24..25
        // Seat 2 (Yellow) arm going left -> down
        13 to 8, 12 to 8, 11 to 8, 10 to 8, 9 to 8,     // 26..30 (26 is Yellow start)
        8 to 9, 8 to 10, 8 to 11, 8 to 12, 8 to 13, 8 to 14, // 31..36 (34 is safe star)
        7 to 14, 6 to 14,                                // 37..38
        // Seat 3 (Blue) arm going up -> left
        6 to 13, 6 to 12, 6 to 11, 6 to 10, 6 to 9,     // 39..43 (39 is Blue start)
        5 to 8, 4 to 8, 3 to 8, 2 to 8, 1 to 8, 0 to 8, // 44..49 (47 is safe star)
        0 to 7, 0 to 6                                   // 50..51
    )

    fun absTrackSquare(seat: Int, pos: Int): Int {
        val safeSeat = seat.coerceIn(0, 3)
        return (START[safeSeat] + pos) % 52
    }

    fun isSafeCell(col: Int, row: Int): Boolean {
        val idx = OUTER_TRACK.indexOf(col to row)
        return idx >= 0 && idx in SAFE_ABSOLUTE
    }

    fun canTokenMove(pos: Int, dice: Int?): Boolean {
        if (dice == null || dice !in 1..6) return false
        return when {
            pos == -1 -> dice == 6
            pos in 0..55 -> pos + dice <= 56
            else -> false
        }
    }

    fun getCellCenter(seat: Int, pos: Int, tokenIndex: Int): BoardPoint {
        val safeSeat = seat.coerceIn(0, 3)
        return when {
            pos <= -1 -> homeYardSpot(safeSeat, tokenIndex)
            pos in 0..50 -> {
                val absIdx = absTrackSquare(safeSeat, pos)
                val (c, r) = OUTER_TRACK[absIdx]
                BoardPoint(c + 0.5f, r + 0.5f)
            }
            pos in 51..55 -> {
                val step = pos - 50 // 1..5
                val (c, r) = when (safeSeat) {
                    0 -> step to 7
                    1 -> 7 to step
                    2 -> (14 - step) to 7
                    else -> 7 to (14 - step)
                }
                BoardPoint(c + 0.5f, r + 0.5f)
            }
            else -> finishedSpot(safeSeat, tokenIndex)
        }
    }

    fun homeYardSpot(seat: Int, tokenIndex: Int): BoardPoint {
        val baseX = if (seat == 0 || seat == 3) 1.5f else 10.5f
        val baseY = if (seat == 0 || seat == 1) 1.5f else 10.5f
        val dx = if (tokenIndex % 2 == 0) 0.55f else 2.45f
        val dy = if (tokenIndex < 2) 0.55f else 2.45f
        return BoardPoint(baseX + dx, baseY + dy)
    }

    fun finishedSpot(seat: Int, tokenIndex: Int): BoardPoint {
        val jitterX = ((tokenIndex % 2) - 0.5f) * 0.34f
        val jitterY = ((tokenIndex / 2) - 0.5f) * 0.34f
        return when (seat) {
            0 -> BoardPoint(6.55f + jitterX * 0.5f, 7.5f + jitterY)
            1 -> BoardPoint(7.5f + jitterX, 6.55f + jitterY * 0.5f)
            2 -> BoardPoint(8.45f + jitterX * 0.5f, 7.5f + jitterY)
            else -> BoardPoint(7.5f + jitterX, 8.45f + jitterY * 0.5f)
        }
    }

    fun buildStepPath(oldPos: Int, newPos: Int): List<Int> {
        if (oldPos == newPos) return listOf(newPos)
        if (oldPos == -1 && newPos == 0) return listOf(-1, 0)
        if (newPos == -1 && oldPos >= 0) return listOf(oldPos, -1) // captured return to base
        if (newPos > oldPos && oldPos >= 0) {
            return (oldPos..newPos).toList()
        }
        return listOf(newPos)
    }
}
