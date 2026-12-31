package com.mysudoku.app.feature.game.domain.classic

object ClassicGeometry {
    const val GRID_SIZE: Int = 9
    const val BOX_SIZE: Int = 3
    const val CELL_COUNT: Int = GRID_SIZE * GRID_SIZE
    const val ALL_DIGITS_MASK: Int = 0x1FF

    val rowOf: IntArray = IntArray(CELL_COUNT) { index -> index / GRID_SIZE }

    val colOf: IntArray = IntArray(CELL_COUNT) { index -> index % GRID_SIZE }

    val boxOf: IntArray = IntArray(CELL_COUNT) { index ->
        val row = index / GRID_SIZE
        val col = index % GRID_SIZE
        (row / BOX_SIZE) * BOX_SIZE + (col / BOX_SIZE)
    }

    val rowCells: Array<IntArray> = Array(GRID_SIZE) { row ->
        IntArray(GRID_SIZE) { col -> row * GRID_SIZE + col }
    }

    val colCells: Array<IntArray> = Array(GRID_SIZE) { col ->
        IntArray(GRID_SIZE) { row -> row * GRID_SIZE + col }
    }

    val boxCells: Array<IntArray> = Array(GRID_SIZE) { box ->
        val startRow = (box / BOX_SIZE) * BOX_SIZE
        val startCol = (box % BOX_SIZE) * BOX_SIZE
        IntArray(GRID_SIZE) { offset ->
            val row = startRow + (offset / BOX_SIZE)
            val col = startCol + (offset % BOX_SIZE)
            row * GRID_SIZE + col
        }
    }

    val peersOf: Array<IntArray> = Array(CELL_COUNT) { index ->
        val peers = LinkedHashSet<Int>(20)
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
            "Digit must be in 1..9, was $digit"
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
            "Row must be in 0..8, was $row"
        }
        require(col in 0 until GRID_SIZE) {
            "Column must be in 0..8, was $col"
        }
        return row * GRID_SIZE + col
    }

    fun unitCells(unit: SudokuUnit): IntArray = when (unit.type) {
        UnitType.ROW -> rowCells[unit.index]
        UnitType.COLUMN -> colCells[unit.index]
        UnitType.BOX -> boxCells[unit.index]
    }
}

class SudokuGrid9x9 private constructor(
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
        get() = ClassicGeometry.CELL_COUNT - filledCount

    val isFull: Boolean
        get() = filledCount == ClassicGeometry.CELL_COUNT

    operator fun get(index: Int): Int {
        require(index in 0 until ClassicGeometry.CELL_COUNT) {
            "Cell index must be in 0..80, was $index"
        }
        return cells[index]
    }

    operator fun get(row: Int, col: Int): Int = cells[ClassicGeometry.indexOf(row, col)]

    operator fun get(coord: CellCoord): Int = cells[coord.index]

    fun isEmpty(index: Int): Boolean = get(index) == 0

    fun toIntArrayCopy(): IntArray = cells.copyOf()

    fun withValue(index: Int, digit: Int): SudokuGrid9x9 {
        require(index in 0 until ClassicGeometry.CELL_COUNT) {
            "Cell index must be in 0..80, was $index"
        }
        require(digit in 0..ClassicGeometry.GRID_SIZE) {
            "Digit must be in 0..9, was $digit"
        }
        if (cells[index] == digit) return this
        val next = cells.copyOf()
        next[index] = digit
        return SudokuGrid9x9(next)
    }

    fun withValue(row: Int, col: Int, digit: Int): SudokuGrid9x9 =
        withValue(ClassicGeometry.indexOf(row, col), digit)

    fun canPlace(index: Int, digit: Int): Boolean {
        require(index in 0 until ClassicGeometry.CELL_COUNT) {
            "Cell index must be in 0..80, was $index"
        }
        require(digit in 1..ClassicGeometry.GRID_SIZE) {
            "Digit must be in 1..9, was $digit"
        }
        for (peer in ClassicGeometry.peersOf[index]) {
            if (cells[peer] == digit) return false
        }
        return true
    }

    fun validCandidatesMask(index: Int): Int {
        require(index in 0 until ClassicGeometry.CELL_COUNT) {
            "Cell index must be in 0..80, was $index"
        }
        if (cells[index] != 0) return 0
        var usedMask = 0
        for (peer in ClassicGeometry.peersOf[index]) {
            val value = cells[peer]
            if (value != 0) {
                usedMask = usedMask or (1 shl (value - 1))
            }
        }
        return ClassicGeometry.ALL_DIGITS_MASK and usedMask.inv()
    }

    fun validCandidates(index: Int): Set<Int> =
        ClassicGeometry.maskToDigits(validCandidatesMask(index))

    fun findConflictingIndices(): Set<Int> {
        var conflicts: MutableSet<Int>? = null
        for (index in 0 until ClassicGeometry.CELL_COUNT) {
            val value = cells[index]
            if (value == 0) continue
            for (peer in ClassicGeometry.peersOf[index]) {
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
            if (hasUnitDuplicate(ClassicGeometry.rowCells)) return true
            if (hasUnitDuplicate(ClassicGeometry.colCells)) return true
            if (hasUnitDuplicate(ClassicGeometry.boxCells)) return true
            return false
        }

    val isSolved: Boolean
        get() = isFull && !hasConflicts

    fun toSerializedString(): String =
        CharArray(ClassicGeometry.CELL_COUNT) { index ->
            ('0'.code + cells[index]).toChar()
        }.concatToString()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SudokuGrid9x9) return false
        return cells.contentEquals(other.cells)
    }

    override fun hashCode(): Int = cells.contentHashCode()

    override fun toString(): String = "SudokuGrid9x9(${toSerializedString()})"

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
        val EMPTY: SudokuGrid9x9 = SudokuGrid9x9(IntArray(ClassicGeometry.CELL_COUNT))

        fun fromIntArray(values: IntArray): SudokuGrid9x9 {
            require(values.size == ClassicGeometry.CELL_COUNT) {
                "Sudoku 9x9 grid requires exactly 81 cells, was ${values.size}"
            }
            for (index in values.indices) {
                val value = values[index]
                require(value in 0..ClassicGeometry.GRID_SIZE) {
                    "Cell value at index $index must be in 0..9, was $value"
                }
            }
            return SudokuGrid9x9(values.copyOf())
        }

        fun fromString(serialized: String): SudokuGrid9x9 {
            require(serialized.length == ClassicGeometry.CELL_COUNT) {
                "Serialized Sudoku 9x9 string must have length 81, was ${serialized.length}"
            }
            val parsed = IntArray(ClassicGeometry.CELL_COUNT)
            for (index in 0 until ClassicGeometry.CELL_COUNT) {
                val ch = serialized[index]
                parsed[index] = when (ch) {
                    '0', '.' -> 0
                    in '1'..'9' -> ch - '0'
                    else -> throw IllegalArgumentException(
                        "Invalid character '$ch' at index $index; expected '0'..'9' or '.'"
                    )
                }
            }
            return SudokuGrid9x9(parsed)
        }

        fun fromStringOrNull(serialized: String?): SudokuGrid9x9? {
            if (serialized == null || serialized.length != ClassicGeometry.CELL_COUNT) {
                return null
            }
            val parsed = IntArray(ClassicGeometry.CELL_COUNT)
            for (index in 0 until ClassicGeometry.CELL_COUNT) {
                val ch = serialized[index]
                parsed[index] = when (ch) {
                    '0', '.' -> 0
                    in '1'..'9' -> ch - '0'
                    else -> return null
                }
            }
            return SudokuGrid9x9(parsed)
        }
    }
}
