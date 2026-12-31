package com.mysudoku.app.feature.game.domain.hexadoku

import com.mysudoku.app.core.database.entity.GameSessionEntity
import com.mysudoku.app.core.model.GameMode

data class HexadokuUndoEntry(
    val board: SudokuGrid16x16,
    val notes: List<Int>,
) {
    init {
        require(notes.size == HexadokuGeometry.CELL_COUNT) {
            "Undo notes must contain exactly ${HexadokuGeometry.CELL_COUNT} masks, was ${notes.size}"
        }
    }
}

data class RestoredHexadokuSession(
    val initialBoard: SudokuGrid16x16,
    val board: SudokuGrid16x16,
    val solution: SudokuGrid16x16,
    val notes: List<Int>,
    val undoStack: List<HexadokuUndoEntry>,
    val elapsedSeconds: Long,
    val mistakes: Int,
)

object HexadokuSessionSerializer {
    const val MAX_PERSISTED_UNDO_STACK_SIZE: Int = 30
    const val MAX_RESTORABLE_MISTAKES: Int = 3

    private const val SPARSE_NOTES_THRESHOLD: Int = 96
    private const val SPARSE_NOTES_PREFIX: String = "s1|"
    private const val DENSE_NOTES_PREFIX: String = "d1|"
    private const val DENSE_NOTES_HEX_LENGTH: Int = HexadokuGeometry.CELL_COUNT * 4
    private const val SPARSE_ENTRY_LENGTH: Int = 6
    private const val UNDO_DELTA_PREFIX: String = "d1|"
    private const val DELTA_CHUNK_LENGTH: Int = 7

    private val HEX_DIGITS: CharArray = charArrayOf(
        '0', '1', '2', '3', '4', '5', '6', '7',
        '8', '9', 'a', 'b', 'c', 'd', 'e', 'f',
    )
    private val EMPTY_NOTES: List<Int> = List(HexadokuGeometry.CELL_COUNT) { 0 }

    fun encodeNotes(notes: List<Int>): String {
        require(notes.size == HexadokuGeometry.CELL_COUNT) {
            "Notes must contain exactly ${HexadokuGeometry.CELL_COUNT} masks, was ${notes.size}"
        }

        var nonEmptyCount = 0
        for (index in 0 until HexadokuGeometry.CELL_COUNT) {
            if ((notes[index] and HexadokuGeometry.ALL_SYMBOLS_MASK) != 0) {
                nonEmptyCount++
            }
        }
        if (nonEmptyCount == 0) return ""

        return if (nonEmptyCount <= SPARSE_NOTES_THRESHOLD) {
            val sb = StringBuilder(SPARSE_NOTES_PREFIX.length + nonEmptyCount * SPARSE_ENTRY_LENGTH)
            sb.append(SPARSE_NOTES_PREFIX)
            for (index in 0 until HexadokuGeometry.CELL_COUNT) {
                val masked = notes[index] and HexadokuGeometry.ALL_SYMBOLS_MASK
                if (masked != 0) {
                    appendHex2(sb, index)
                    appendHex4(sb, masked)
                }
            }
            sb.toString()
        } else {
            val sb = StringBuilder(DENSE_NOTES_PREFIX.length + DENSE_NOTES_HEX_LENGTH)
            sb.append(DENSE_NOTES_PREFIX)
            for (index in 0 until HexadokuGeometry.CELL_COUNT) {
                val masked = notes[index] and HexadokuGeometry.ALL_SYMBOLS_MASK
                appendHex4(sb, masked)
            }
            sb.toString()
        }
    }

    fun decodeNotesOrNull(serialized: String): List<Int>? {
        if (serialized.isBlank()) {
            return EMPTY_NOTES
        }

        return when {
            serialized.startsWith(SPARSE_NOTES_PREFIX) -> {
                val payload = serialized.substring(SPARSE_NOTES_PREFIX.length)
                if (payload.isEmpty()) return EMPTY_NOTES
                if (payload.length % SPARSE_ENTRY_LENGTH != 0) return null

                val masks = IntArray(HexadokuGeometry.CELL_COUNT)
                val seen = BooleanArray(HexadokuGeometry.CELL_COUNT)
                var offset = 0
                while (offset < payload.length) {
                    val cellIndex = parseHex2OrMinusOne(payload, offset)
                    val mask = parseHex4OrMinusOne(payload, offset + 2)
                    if (cellIndex < 0 || mask < 0 || seen[cellIndex]) {
                        return null
                    }
                    seen[cellIndex] = true
                    masks[cellIndex] = mask and HexadokuGeometry.ALL_SYMBOLS_MASK
                    offset += SPARSE_ENTRY_LENGTH
                }
                masks.toList()
            }

            serialized.startsWith(DENSE_NOTES_PREFIX) -> {
                val payload = serialized.substring(DENSE_NOTES_PREFIX.length)
                if (payload.length != DENSE_NOTES_HEX_LENGTH) return null

                val result = ArrayList<Int>(HexadokuGeometry.CELL_COUNT)
                for (cellIndex in 0 until HexadokuGeometry.CELL_COUNT) {
                    val mask = parseHex4OrMinusOne(payload, cellIndex * 4)
                    if (mask < 0) return null
                    result.add(mask and HexadokuGeometry.ALL_SYMBOLS_MASK)
                }
                result
            }

            else -> null
        }
    }

    fun encodeUndoStack(entries: List<HexadokuUndoEntry>): String {
        if (entries.isEmpty()) return ""

        val slice = if (entries.size > MAX_PERSISTED_UNDO_STACK_SIZE) {
            entries.takeLast(MAX_PERSISTED_UNDO_STACK_SIZE)
        } else {
            entries
        }

        val base = slice[0]
        val baseNotesEncoded = encodeNotes(base.notes)
        val sb = StringBuilder(
            UNDO_DELTA_PREFIX.length +
                HexadokuGeometry.CELL_COUNT +
                1 +
                baseNotesEncoded.length +
                (slice.size - 1) * 32,
        )
        sb.append(UNDO_DELTA_PREFIX)
        sb.append(base.board.toSerializedString())
        sb.append(':')
        sb.append(baseNotesEncoded)

        var prevBoard = base.board
        var prevNotes = base.notes

        for (step in 1 until slice.size) {
            sb.append(';')
            val current = slice[step]
            val currentBoard = current.board
            val currentNotes = current.notes

            for (index in 0 until HexadokuGeometry.CELL_COUNT) {
                val boardVal = currentBoard[index]
                val noteMask = currentNotes[index] and HexadokuGeometry.ALL_SYMBOLS_MASK
                val prevNoteMask = prevNotes[index] and HexadokuGeometry.ALL_SYMBOLS_MASK
                if (boardVal != prevBoard[index] || noteMask != prevNoteMask) {
                    appendHex2(sb, index)
                    sb.append(HexadokuGeometry.valueToChar(boardVal))
                    appendHex4(sb, noteMask)
                }
            }

            prevBoard = currentBoard
            prevNotes = currentNotes
        }

        return sb.toString()
    }

    fun decodeUndoStack(serialized: String): List<HexadokuUndoEntry> {
        if (serialized.isEmpty() || !serialized.startsWith(UNDO_DELTA_PREFIX)) {
            return emptyList()
        }
        val payload = serialized.substring(UNDO_DELTA_PREFIX.length)
        if (payload.isEmpty()) {
            return emptyList()
        }

        val firstSep = payload.indexOf(';')
        val baseSegment = if (firstSep == -1) payload else payload.substring(0, firstSep)
        val colonIndex = baseSegment.indexOf(':')
        if (colonIndex <= 0 || baseSegment.indexOf(':', startIndex = colonIndex + 1) != -1) {
            return emptyList()
        }

        val baseBoard = SudokuGrid16x16.fromStringOrNull(baseSegment.substring(0, colonIndex))
            ?: return emptyList()
        val baseNotes = decodeNotesOrNull(baseSegment.substring(colonIndex + 1))
            ?: return emptyList()

        val decoded = ArrayList<HexadokuUndoEntry>()
        decoded.add(HexadokuUndoEntry(board = baseBoard, notes = baseNotes))

        if (firstSep == -1) {
            return decoded
        }

        val runningBoard = baseBoard.toIntArrayCopy()
        val runningNotes = baseNotes.toIntArray()
        var start = firstSep + 1

        while (true) {
            val nextSep = payload.indexOf(';', startIndex = start)
            val end = if (nextSep == -1) payload.length else nextSep
            val segmentLength = end - start
            if (segmentLength % DELTA_CHUNK_LENGTH != 0) {
                return emptyList()
            }

            val seenInStep = if (segmentLength > 0) BooleanArray(HexadokuGeometry.CELL_COUNT) else null
            var offset = start
            while (offset < end) {
                val cellIndex = parseHex2OrMinusOne(payload, offset)
                val boardValue = HexadokuGeometry.charToValueOrNull(payload[offset + 2])
                val noteMask = parseHex4OrMinusOne(payload, offset + 3)

                if (cellIndex < 0 || boardValue == null || noteMask < 0 || seenInStep!![cellIndex]) {
                    return emptyList()
                }
                seenInStep[cellIndex] = true
                runningBoard[cellIndex] = boardValue
                runningNotes[cellIndex] = noteMask and HexadokuGeometry.ALL_SYMBOLS_MASK
                offset += DELTA_CHUNK_LENGTH
            }

            decoded.add(
                HexadokuUndoEntry(
                    board = SudokuGrid16x16.fromIntArray(runningBoard),
                    notes = runningNotes.toList(),
                ),
            )

            if (nextSep == -1) break
            start = nextSep + 1
        }

        return if (decoded.size > MAX_PERSISTED_UNDO_STACK_SIZE) {
            decoded.takeLast(MAX_PERSISTED_UNDO_STACK_SIZE)
        } else {
            decoded
        }
    }

    fun toEntity(
        initialBoard: SudokuGrid16x16,
        board: SudokuGrid16x16,
        solution: SudokuGrid16x16,
        notes: List<Int>,
        undoStack: List<HexadokuUndoEntry>,
        elapsedSeconds: Long,
        mistakes: Int,
        updatedAtEpochMs: Long,
    ): GameSessionEntity = GameSessionEntity(
        id = GameSessionEntity.ACTIVE_SESSION_ID,
        mode = GameMode.HEXADOKU_16X16.name,
        difficulty = null,
        initialBoardState = initialBoard.toSerializedString(),
        boardState = board.toSerializedString(),
        solutionState = solution.toSerializedString(),
        notesState = encodeNotes(notes),
        undoStackState = encodeUndoStack(undoStack),
        elapsedSeconds = elapsedSeconds.coerceAtLeast(0L),
        mistakes = mistakes.coerceAtLeast(0),
        updatedAtEpochMs = updatedAtEpochMs,
    )

    fun fromEntityOrNull(entity: GameSessionEntity): RestoredHexadokuSession? {
        if (entity.mode != GameMode.HEXADOKU_16X16.name) return null
        if (entity.difficulty != null) return null

        val initialBoard = SudokuGrid16x16.fromStringOrNull(entity.initialBoardState) ?: return null
        val board = SudokuGrid16x16.fromStringOrNull(entity.boardState) ?: return null
        val solution = SudokuGrid16x16.fromStringOrNull(entity.solutionState) ?: return null

        if (!solution.isSolved) return null
        for (index in 0 until HexadokuGeometry.CELL_COUNT) {
            val given = initialBoard[index]
            if (given != 0 && (board[index] != given || solution[index] != given)) {
                return null
            }
        }
        if (board == solution) return null
        if (entity.mistakes !in 0 until MAX_RESTORABLE_MISTAKES) return null

        val decodedNotes = decodeNotesOrNull(entity.notesState) ?: EMPTY_NOTES
        val sanitizedNotes = List(HexadokuGeometry.CELL_COUNT) { index ->
            if (board[index] != 0) {
                0
            } else {
                decodedNotes[index] and HexadokuGeometry.ALL_SYMBOLS_MASK
            }
        }

        val undoStack = decodeUndoStack(entity.undoStackState)

        return RestoredHexadokuSession(
            initialBoard = initialBoard,
            board = board,
            solution = solution,
            notes = sanitizedNotes,
            undoStack = undoStack,
            elapsedSeconds = entity.elapsedSeconds.coerceAtLeast(0L),
            mistakes = entity.mistakes,
        )
    }

    private fun appendHex2(sb: StringBuilder, value: Int) {
        sb.append(HEX_DIGITS[(value ushr 4) and 0xF])
        sb.append(HEX_DIGITS[value and 0xF])
    }

    private fun appendHex4(sb: StringBuilder, value: Int) {
        sb.append(HEX_DIGITS[(value ushr 12) and 0xF])
        sb.append(HEX_DIGITS[(value ushr 8) and 0xF])
        sb.append(HEX_DIGITS[(value ushr 4) and 0xF])
        sb.append(HEX_DIGITS[value and 0xF])
    }

    private fun parseHex2OrMinusOne(input: String, offset: Int): Int {
        val h0 = hexValueOrMinusOne(input[offset])
        val h1 = hexValueOrMinusOne(input[offset + 1])
        return if (h0 < 0 || h1 < 0) -1 else (h0 shl 4) or h1
    }

    private fun parseHex4OrMinusOne(input: String, offset: Int): Int {
        val h0 = hexValueOrMinusOne(input[offset])
        val h1 = hexValueOrMinusOne(input[offset + 1])
        val h2 = hexValueOrMinusOne(input[offset + 2])
        val h3 = hexValueOrMinusOne(input[offset + 3])
        return if (h0 < 0 || h1 < 0 || h2 < 0 || h3 < 0) {
            -1
        } else {
            (h0 shl 12) or (h1 shl 8) or (h2 shl 4) or h3
        }
    }

    private fun hexValueOrMinusOne(ch: Char): Int = when (ch) {
        in '0'..'9' -> ch - '0'
        in 'a'..'f' -> ch - 'a' + 10
        in 'A'..'F' -> ch - 'A' + 10
        else -> -1
    }
}
