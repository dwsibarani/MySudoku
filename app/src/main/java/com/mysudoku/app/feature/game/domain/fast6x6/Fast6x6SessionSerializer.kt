package com.mysudoku.app.feature.game.domain.fast6x6

import com.mysudoku.app.core.database.entity.GameSessionEntity
import com.mysudoku.app.core.model.GameMode

data class Fast6x6UndoEntry(
    val board: SudokuGrid6x6,
    val notes: List<Int>,
) {
    init {
        require(notes.size == Fast6x6Geometry.CELL_COUNT) {
            "Undo notes must contain exactly ${Fast6x6Geometry.CELL_COUNT} masks, was ${notes.size}"
        }
    }
}

data class RestoredFast6x6Session(
    val initialBoard: SudokuGrid6x6,
    val board: SudokuGrid6x6,
    val solution: SudokuGrid6x6,
    val notes: List<Int>,
    val undoStack: List<Fast6x6UndoEntry>,
    val elapsedSeconds: Long,
    val mistakes: Int,
)

object Fast6x6SessionSerializer {
    const val MAX_PERSISTED_UNDO_STACK_SIZE: Int = 50
    const val MAX_RESTORABLE_MISTAKES: Int = 3

    private const val NOTES_HEX_LENGTH: Int = Fast6x6Geometry.CELL_COUNT * 2
    private const val UNDO_VERSION_PREFIX: String = "v1|"
    private val HEX_DIGITS: CharArray = charArrayOf(
        '0', '1', '2', '3', '4', '5', '6', '7',
        '8', '9', 'a', 'b', 'c', 'd', 'e', 'f',
    )
    private val EMPTY_NOTES: List<Int> = List(Fast6x6Geometry.CELL_COUNT) { 0 }

    fun encodeNotes(notes: List<Int>): String {
        require(notes.size == Fast6x6Geometry.CELL_COUNT) {
            "Notes must contain exactly ${Fast6x6Geometry.CELL_COUNT} masks, was ${notes.size}"
        }

        var hasAnyNote = false
        for (index in 0 until Fast6x6Geometry.CELL_COUNT) {
            if ((notes[index] and Fast6x6Geometry.ALL_DIGITS_MASK) != 0) {
                hasAnyNote = true
                break
            }
        }
        if (!hasAnyNote) return ""

        val sb = StringBuilder(NOTES_HEX_LENGTH)
        for (index in 0 until Fast6x6Geometry.CELL_COUNT) {
            val masked = notes[index] and Fast6x6Geometry.ALL_DIGITS_MASK
            sb.append(HEX_DIGITS[(masked ushr 4) and 0xF])
            sb.append(HEX_DIGITS[masked and 0xF])
        }
        return sb.toString()
    }

    fun decodeNotesOrNull(serialized: String): List<Int>? {
        if (serialized.isBlank()) {
            return EMPTY_NOTES
        }
        if (serialized.length != NOTES_HEX_LENGTH) {
            return null
        }

        val result = ArrayList<Int>(Fast6x6Geometry.CELL_COUNT)
        for (cellIndex in 0 until Fast6x6Geometry.CELL_COUNT) {
            val offset = cellIndex * 2
            val high = hexValueOrMinusOne(serialized[offset])
            val low = hexValueOrMinusOne(serialized[offset + 1])
            if (high < 0 || low < 0) {
                return null
            }
            val mask = ((high shl 4) or low) and Fast6x6Geometry.ALL_DIGITS_MASK
            result.add(mask)
        }
        return result
    }

    fun encodeUndoStack(entries: List<Fast6x6UndoEntry>): String {
        if (entries.isEmpty()) return ""

        val slice = if (entries.size > MAX_PERSISTED_UNDO_STACK_SIZE) {
            entries.takeLast(MAX_PERSISTED_UNDO_STACK_SIZE)
        } else {
            entries
        }

        val sb = StringBuilder(UNDO_VERSION_PREFIX.length + slice.size * 40)
        sb.append(UNDO_VERSION_PREFIX)
        for (index in slice.indices) {
            if (index > 0) sb.append(';')
            val entry = slice[index]
            sb.append(entry.board.toSerializedString())
            sb.append(':')
            sb.append(encodeNotes(entry.notes))
        }
        return sb.toString()
    }

    fun decodeUndoStack(serialized: String): List<Fast6x6UndoEntry> {
        if (serialized.isEmpty() || !serialized.startsWith(UNDO_VERSION_PREFIX)) {
            return emptyList()
        }
        val payload = serialized.substring(UNDO_VERSION_PREFIX.length)
        if (payload.isEmpty()) {
            return emptyList()
        }

        val decoded = ArrayList<Fast6x6UndoEntry>()
        var start = 0
        while (start <= payload.length) {
            val nextSep = payload.indexOf(';', startIndex = start)
            val end = if (nextSep == -1) payload.length else nextSep
            if (end <= start) {
                return emptyList()
            }

            val item = payload.substring(start, end)
            val colonIndex = item.indexOf(':')
            if (colonIndex <= 0 || item.indexOf(':', startIndex = colonIndex + 1) != -1) {
                return emptyList()
            }

            val boardPart = item.substring(0, colonIndex)
            val notesPart = item.substring(colonIndex + 1)

            val board = SudokuGrid6x6.fromStringOrNull(boardPart) ?: return emptyList()
            val notes = decodeNotesOrNull(notesPart) ?: return emptyList()
            decoded.add(Fast6x6UndoEntry(board = board, notes = notes))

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
        initialBoard: SudokuGrid6x6,
        board: SudokuGrid6x6,
        solution: SudokuGrid6x6,
        notes: List<Int>,
        undoStack: List<Fast6x6UndoEntry>,
        elapsedSeconds: Long,
        mistakes: Int,
        updatedAtEpochMs: Long,
    ): GameSessionEntity = GameSessionEntity(
        id = GameSessionEntity.ACTIVE_SESSION_ID,
        mode = GameMode.FAST_6X6.name,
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

    fun fromEntityOrNull(entity: GameSessionEntity): RestoredFast6x6Session? {
        if (entity.mode != GameMode.FAST_6X6.name) return null
        if (entity.difficulty != null) return null

        val initialBoard = SudokuGrid6x6.fromStringOrNull(entity.initialBoardState) ?: return null
        val board = SudokuGrid6x6.fromStringOrNull(entity.boardState) ?: return null
        val solution = SudokuGrid6x6.fromStringOrNull(entity.solutionState) ?: return null

        if (!solution.isSolved) return null
        for (index in 0 until Fast6x6Geometry.CELL_COUNT) {
            val given = initialBoard[index]
            if (given != 0 && (board[index] != given || solution[index] != given)) {
                return null
            }
        }
        if (board == solution) return null
        if (entity.mistakes !in 0 until MAX_RESTORABLE_MISTAKES) return null

        val decodedNotes = decodeNotesOrNull(entity.notesState) ?: EMPTY_NOTES
        val sanitizedNotes = List(Fast6x6Geometry.CELL_COUNT) { index ->
            if (board[index] != 0) {
                0
            } else {
                decodedNotes[index] and Fast6x6Geometry.ALL_DIGITS_MASK
            }
        }

        val undoStack = decodeUndoStack(entity.undoStackState)

        return RestoredFast6x6Session(
            initialBoard = initialBoard,
            board = board,
            solution = solution,
            notes = sanitizedNotes,
            undoStack = undoStack,
            elapsedSeconds = entity.elapsedSeconds.coerceAtLeast(0L),
            mistakes = entity.mistakes,
        )
    }

    private fun hexValueOrMinusOne(ch: Char): Int = when (ch) {
        in '0'..'9' -> ch - '0'
        in 'a'..'f' -> ch - 'a' + 10
        in 'A'..'F' -> ch - 'A' + 10
        else -> -1
    }
}
