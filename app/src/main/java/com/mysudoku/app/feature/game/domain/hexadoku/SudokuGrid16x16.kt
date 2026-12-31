package com.mysudoku.app.feature.game.domain.hexadoku

object HexadokuGeometry {
    const val GRID_SIZE: Int = 16
    const val BOX_SIZE: Int = 4
    const val CELL_COUNT: Int = GRID_SIZE * GRID_SIZE
    const val ALL_SYMBOLS_MASK: Int = 0xFFFF
    const val PEER_COUNT: Int = 39

    val ALL_SYMBOL_CHARS: CharArray = charArrayOf(
        '1', '2', '3', '4', '5', '6', '7', '8', '9',
        'A', 'B', 'C', 'D', 'E', 'F', 'G',
    )

    val ALL_SYMBOL_LABELS: List<String> = List(GRID_SIZE) { index ->
        ALL_SYMBOL_CHARS[index].toString()
    }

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
        val peers = LinkedHashSet<Int>(PEER_COUNT)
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

    fun valueToChar(value: Int): Char {
        require(value in 0..GRID_SIZE) {
            "Hexadoku value must be in 0..16, was $value"
        }
        return if (value == 0) '0' else ALL_SYMBOL_CHARS[value - 1]
    }

    fun valueToSymbol(value: Int): String {
        require(value in 1..GRID_SIZE) {
            "Hexadoku symbol value must be in 1..16, was $value"
        }
        return ALL_SYMBOL_LABELS[value - 1]
    }

    fun charToValueOrNull(ch: Char): Int? = when (ch) {
        '0', '.' -> 0
        in '1'..'9' -> ch - '0'
        in 'A'..'G' -> (ch - 'A') + 10
        in 'a'..'g' -> (ch - 'a') + 10
        else -> null
    }

    fun symbolBit(value: Int): Int {
        require(value in 1..GRID_SIZE) {
            "Hexadoku value must be in 1..16, was $value"
        }
        return 1 shl (value - 1)
    }

    fun maskToValues(mask: Int): Set<Int> {
        val masked = mask and ALL_SYMBOLS_MASK
        if (masked == 0) return emptySet()
        val values = LinkedHashSet<Int>()
        for (value in 1..GRID_SIZE) {
            if ((masked and (1 shl (value - 1))) != 0) {
                values.add(value)
            }
        }
        return values
    }

    fun indexOf(row: Int, col: Int): Int {
        require(row in 0 until GRID_SIZE) {
            "Row must be in 0..15, was $row"
        }
        require(col in 0 until GRID_SIZE) {
            "Column must be in 0..15, was $col"
        }
        return row * GRID_SIZE + col
    }

    fun unitCells(unit: HexadokuUnit): IntArray = when (unit.type) {
        HexadokuUnitType.ROW -> rowCells[unit.index]
        HexadokuUnitType.COLUMN -> colCells[unit.index]
        HexadokuUnitType.BOX -> boxCells[unit.index]
    }
}

class SudokuGrid16x16 private constructor(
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
        get() = HexadokuGeometry.CELL_COUNT - filledCount

    val isFull: Boolean
        get() = filledCount == HexadokuGeometry.CELL_COUNT

    operator fun get(index: Int): Int {
        require(index in 0 until HexadokuGeometry.CELL_COUNT) {
            "Cell index must be in 0..255, was $index"
        }
        return cells[index]
    }

    operator fun get(row: Int, col: Int): Int = cells[HexadokuGeometry.indexOf(row, col)]

    operator fun get(coord: HexadokuCellCoord): Int = cells[coord.index]

    fun isEmpty(index: Int): Boolean = get(index) == 0

    fun toIntArrayCopy(): IntArray = cells.copyOf()

    fun withValue(index: Int, value: Int): SudokuGrid16x16 {
        require(index in 0 until HexadokuGeometry.CELL_COUNT) {
            "Cell index must be in 0..255, was $index"
        }
        require(value in 0..HexadokuGeometry.GRID_SIZE) {
            "Hexadoku value must be in 0..16, was $value"
        }
        if (cells[index] == value) return this
        val next = cells.copyOf()
        next[index] = value
        return SudokuGrid16x16(next)
    }

    fun withValue(row: Int, col: Int, value: Int): SudokuGrid16x16 =
        withValue(HexadokuGeometry.indexOf(row, col), value)

    fun canPlace(index: Int, value: Int): Boolean {
        require(index in 0 until HexadokuGeometry.CELL_COUNT) {
            "Cell index must be in 0..255, was $index"
        }
        require(value in 1..HexadokuGeometry.GRID_SIZE) {
            "Hexadoku value must be in 1..16, was $value"
        }
        for (peer in HexadokuGeometry.peersOf[index]) {
            if (cells[peer] == value) return false
        }
        return true
    }

    fun validCandidatesMask(index: Int): Int {
        require(index in 0 until HexadokuGeometry.CELL_COUNT) {
            "Cell index must be in 0..255, was $index"
        }
        if (cells[index] != 0) return 0
        var usedMask = 0
        for (peer in HexadokuGeometry.peersOf[index]) {
            val value = cells[peer]
            if (value != 0) {
                usedMask = usedMask or (1 shl (value - 1))
            }
        }
        return HexadokuGeometry.ALL_SYMBOLS_MASK and usedMask.inv()
    }

    fun validCandidates(index: Int): Set<Int> =
        HexadokuGeometry.maskToValues(validCandidatesMask(index))

    fun findConflictingIndices(): Set<Int> {
        var conflicts: MutableSet<Int>? = null
        for (index in 0 until HexadokuGeometry.CELL_COUNT) {
            val value = cells[index]
            if (value == 0) continue
            for (peer in HexadokuGeometry.peersOf[index]) {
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
            if (hasUnitDuplicate(HexadokuGeometry.rowCells)) return true
            if (hasUnitDuplicate(HexadokuGeometry.colCells)) return true
            if (hasUnitDuplicate(HexadokuGeometry.boxCells)) return true
            return false
        }

    val isSolved: Boolean
        get() = isFull && !hasConflicts

    fun toSerializedString(): String =
        CharArray(HexadokuGeometry.CELL_COUNT) { index ->
            HexadokuGeometry.valueToChar(cells[index])
        }.concatToString()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SudokuGrid16x16) return false
        return cells.contentEquals(other.cells)
    }

    override fun hashCode(): Int = cells.contentHashCode()

    override fun toString(): String = "SudokuGrid16x16(filled=$filledCount/256)"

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
        val EMPTY: SudokuGrid16x16 = SudokuGrid16x16(IntArray(HexadokuGeometry.CELL_COUNT))

        fun fromIntArray(values: IntArray): SudokuGrid16x16 {
            require(values.size == HexadokuGeometry.CELL_COUNT) {
                "Hexadoku 16x16 grid requires exactly 256 cells, was ${values.size}"
            }
            for (index in values.indices) {
                val value = values[index]
                require(value in 0..HexadokuGeometry.GRID_SIZE) {
                    "Cell value at index $index must be in 0..16, was $value"
                }
            }
            return SudokuGrid16x16(values.copyOf())
        }

        fun fromString(serialized: String): SudokuGrid16x16 {
            require(serialized.length == HexadokuGeometry.CELL_COUNT) {
                "Serialized Hexadoku 16x16 string must have length 256, was ${serialized.length}"
            }
            val parsed = IntArray(HexadokuGeometry.CELL_COUNT)
            for (index in 0 until HexadokuGeometry.CELL_COUNT) {
                val ch = serialized[index]
                val value = HexadokuGeometry.charToValueOrNull(ch)
                    ?: throw IllegalArgumentException(
                        "Invalid character '$ch' at index $index; expected '0', '.', '1'..'9', or 'A'..'G'"
                    )
                parsed[index] = value
            }
            return SudokuGrid16x16(parsed)
        }

        fun fromStringOrNull(serialized: String?): SudokuGrid16x16? {
            if (serialized == null || serialized.length != HexadokuGeometry.CELL_COUNT) {
                return null
            }
            val parsed = IntArray(HexadokuGeometry.CELL_COUNT)
            for (index in 0 until HexadokuGeometry.CELL_COUNT) {
                val value = HexadokuGeometry.charToValueOrNull(serialized[index]) ?: return null
                parsed[index] = value
            }
            return SudokuGrid16x16(parsed)
        }
    }
}
