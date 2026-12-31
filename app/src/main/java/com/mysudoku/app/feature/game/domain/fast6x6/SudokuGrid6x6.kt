package com.mysudoku.app.feature.game.domain.fast6x6

object Fast6x6Geometry {
    const val GRID_SIZE: Int = 6
    const val BOX_ROWS: Int = 2
    const val BOX_COLS: Int = 3
    const val CELL_COUNT: Int = GRID_SIZE * GRID_SIZE
    const val ALL_DIGITS_MASK: Int = 0x3F

    private const val BOXES_PER_ROW_BAND: Int = GRID_SIZE / BOX_COLS

    val rowOf: IntArray = IntArray(CELL_COUNT) { index -> index / GRID_SIZE }

    val colOf: IntArray = IntArray(CELL_COUNT) { index -> index % GRID_SIZE }

    val boxOf: IntArray = IntArray(CELL_COUNT) { index ->
        val row = index / GRID_SIZE
        val col = index % GRID_SIZE
        (row / BOX_ROWS) * BOXES_PER_ROW_BAND + (col / BOX_COLS)
    }

    val rowCells: Array<IntArray> = Array(GRID_SIZE) { row ->
        IntArray(GRID_SIZE) { col -> row * GRID_SIZE + col }
    }

    val colCells: Array<IntArray> = Array(GRID_SIZE) { col ->
        IntArray(GRID_SIZE) { row -> row * GRID_SIZE + col }
    }

    val boxCells: Array<IntArray> = Array(GRID_SIZE) { box ->
        val startRow = (box / BOXES_PER_ROW_BAND) * BOX_ROWS
        val startCol = (box % BOXES_PER_ROW_BAND) * BOX_COLS
        IntArray(GRID_SIZE) { offset ->
            val row = startRow + (offset / BOX_COLS)
            val col = startCol + (offset % BOX_COLS)
            row * GRID_SIZE + col
        }
    }

    val peersOf: Array<IntArray> = Array(CELL_COUNT) { index ->
        val peers = LinkedHashSet<Int>(12)
        for (cell in rowCells[rowOf[index]]) {
            if (cell != index) peers.add(cell)
        }
        for (cell in colCells[colOf[index]]) {
            if (cell != index) peers.add(cell)
        }
        for (cell in boxCells[boxOf[index]]) {
            if (cell != index) peers.add(cell)
        }
        peers.sorted().toIntArray()
    }

    fun digitBit(digit: Int): Int {
        require(digit in 1..GRID_SIZE) {
            "Digit must be in 1..6, was $digit"
        }
        return 1 shl (digit - 1)
    }

    fun maskToDigits(mask: Int): Set<Int> {
        val masked = mask and ALL_DIGITS_MASK
        if (masked == 0) return emptySet()
        val digits = LinkedHashSet<Int>()
        for (digit in 1..GRID_SIZE) {
            if ((masked and (1 shl (digit - 1))) != 0) {
                digits.add(digit)
            }
        }
        return digits
    }

    fun indexOf(row: Int, col: Int): Int {
        require(row in 0 until GRID_SIZE) {
            "Row must be in 0..5, was $row"
        }
        require(col in 0 until GRID_SIZE) {
            "Column must be in 0..5, was $col"
        }
        return row * GRID_SIZE + col
    }

    fun unitCells(unit: Fast6x6Unit): IntArray = when (unit.type) {
        Fast6x6UnitType.ROW -> rowCells[unit.index]
        Fast6x6UnitType.COLUMN -> colCells[unit.index]
        Fast6x6UnitType.BOX -> boxCells[unit.index]
    }
}

class SudokuGrid6x6 private constructor(
    private val cells: IntArray,
) {
    val filledCount: Int

    init {
        var filled = 0
        for (value in cells) {
            if (value != 0) filled++
        }
        filledCount = filled
    }

    val emptyCount: Int
        get() = Fast6x6Geometry.CELL_COUNT - filledCount

    val isFull: Boolean
        get() = filledCount == Fast6x6Geometry.CELL_COUNT

    operator fun get(index: Int): Int {
        require(index in 0 until Fast6x6Geometry.CELL_COUNT) {
            "Cell index must be in 0..35, was $index"
        }
        return cells[index]
    }

    operator fun get(row: Int, col: Int): Int = cells[Fast6x6Geometry.indexOf(row, col)]

    operator fun get(coord: Fast6x6CellCoord): Int = cells[coord.index]

    fun isEmpty(index: Int): Boolean = get(index) == 0

    fun toIntArrayCopy(): IntArray = cells.copyOf()

    fun withValue(index: Int, digit: Int): SudokuGrid6x6 {
        require(index in 0 until Fast6x6Geometry.CELL_COUNT) {
            "Cell index must be in 0..35, was $index"
        }
        require(digit in 0..Fast6x6Geometry.GRID_SIZE) {
            "Digit must be in 0..6, was $digit"
        }
        if (cells[index] == digit) return this
        val next = cells.copyOf()
        next[index] = digit
        return SudokuGrid6x6(next)
    }

    fun withValue(row: Int, col: Int, digit: Int): SudokuGrid6x6 =
        withValue(Fast6x6Geometry.indexOf(row, col), digit)

    fun canPlace(index: Int, digit: Int): Boolean {
        require(index in 0 until Fast6x6Geometry.CELL_COUNT) {
            "Cell index must be in 0..35, was $index"
        }
        require(digit in 1..Fast6x6Geometry.GRID_SIZE) {
            "Digit must be in 1..6, was $digit"
        }
        for (peer in Fast6x6Geometry.peersOf[index]) {
            if (cells[peer] == digit) return false
        }
        return true
    }

    fun validCandidatesMask(index: Int): Int {
        require(index in 0 until Fast6x6Geometry.CELL_COUNT) {
            "Cell index must be in 0..35, was $index"
        }
        if (cells[index] != 0) return 0
        var usedMask = 0
        for (peer in Fast6x6Geometry.peersOf[index]) {
            val value = cells[peer]
            if (value != 0) {
                usedMask = usedMask or (1 shl (value - 1))
            }
        }
        return Fast6x6Geometry.ALL_DIGITS_MASK and usedMask.inv()
    }

    fun validCandidates(index: Int): Set<Int> =
        Fast6x6Geometry.maskToDigits(validCandidatesMask(index))

    fun findConflictingIndices(): Set<Int> {
        var conflicts: MutableSet<Int>? = null
        for (index in 0 until Fast6x6Geometry.CELL_COUNT) {
            val value = cells[index]
            if (value == 0) continue
            for (peer in Fast6x6Geometry.peersOf[index]) {
                if (cells[peer] == value) {
                    if (conflicts == null) conflicts = LinkedHashSet()
                    conflicts.add(index)
                    conflicts.add(peer)
                }
            }
        }
        return conflicts ?: emptySet()
    }

    val hasConflicts: Boolean
        get() {
            if (hasUnitDuplicate(Fast6x6Geometry.rowCells)) return true
            if (hasUnitDuplicate(Fast6x6Geometry.colCells)) return true
            if (hasUnitDuplicate(Fast6x6Geometry.boxCells)) return true
            return false
        }

    val isSolved: Boolean
        get() = isFull && !hasConflicts

    fun toSerializedString(): String =
        CharArray(Fast6x6Geometry.CELL_COUNT) { index ->
            ('0'.code + cells[index]).toChar()
        }.concatToString()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SudokuGrid6x6) return false
        return cells.contentEquals(other.cells)
    }

    override fun hashCode(): Int = cells.contentHashCode()

    override fun toString(): String = "SudokuGrid6x6(${toSerializedString()})"

    private fun hasUnitDuplicate(units: Array<IntArray>): Boolean {
        for (unit in units) {
            var seenMask = 0
            for (cell in unit) {
                val value = cells[cell]
                if (value == 0) continue
                val bit = 1 shl (value - 1)
                if ((seenMask and bit) != 0) return true
                seenMask = seenMask or bit
            }
        }
        return false
    }

    companion object {
        val EMPTY: SudokuGrid6x6 = SudokuGrid6x6(IntArray(Fast6x6Geometry.CELL_COUNT))

        fun fromIntArray(values: IntArray): SudokuGrid6x6 {
            require(values.size == Fast6x6Geometry.CELL_COUNT) {
                "Sudoku 6x6 grid requires exactly 36 cells, was ${values.size}"
            }
            for (index in values.indices) {
                val value = values[index]
                require(value in 0..Fast6x6Geometry.GRID_SIZE) {
                    "Cell value at index $index must be in 0..6, was $value"
                }
            }
            return SudokuGrid6x6(values.copyOf())
        }

        fun fromString(serialized: String): SudokuGrid6x6 {
            require(serialized.length == Fast6x6Geometry.CELL_COUNT) {
                "Serialized Sudoku 6x6 string must have length 36, was ${serialized.length}"
            }
            val parsed = IntArray(Fast6x6Geometry.CELL_COUNT)
            for (index in 0 until Fast6x6Geometry.CELL_COUNT) {
                val ch = serialized[index]
                parsed[index] = when (ch) {
                    '0', '.' -> 0
                    in '1'..'6' -> ch - '0'
                    else -> throw IllegalArgumentException(
                        "Invalid character '$ch' at index $index; expected '0'..'6' or '.'"
                    )
                }
            }
            return SudokuGrid6x6(parsed)
        }

        fun fromStringOrNull(serialized: String?): SudokuGrid6x6? {
            if (serialized == null || serialized.length != Fast6x6Geometry.CELL_COUNT) {
                return null
            }
            val parsed = IntArray(Fast6x6Geometry.CELL_COUNT)
            for (index in 0 until Fast6x6Geometry.CELL_COUNT) {
                val ch = serialized[index]
                parsed[index] = when (ch) {
                    '0', '.' -> 0
                    in '1'..'6' -> ch - '0'
                    else -> return null
                }
            }
            return SudokuGrid6x6(parsed)
        }
    }
}
