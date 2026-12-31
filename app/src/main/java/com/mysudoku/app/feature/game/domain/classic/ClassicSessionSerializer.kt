package com.mysudoku.app.feature.game.domain.classic

import com.mysudoku.app.core.database.entity.GameSessionEntity
import com.mysudoku.app.core.model.Difficulty
import com.mysudoku.app.core.model.GameMode

data class ClassicUndoEntry(
    val board: SudokuGrid9x9,
    val notes: List<Int>,
) {
    init {
        require(notes.size == ClassicGeometry.CELL_COUNT) {
            "Undo notes must contain exactly ${ClassicGeometry.CELL_COUNT} masks, was ${notes.size}"
        }
    }
}

data class RestoredClassicSession(
    val difficulty: Difficulty,
    val initialBoard: SudokuGrid9x9,
    val board: SudokuGrid9x9,
    val solution: SudokuGrid9x9,
    val notes: List<Int>,
    val undoStack: List<ClassicUndoEntry>,
    val elapsedSeconds: Long,
    val mistakes: Int,
)

object ClassicSessionSerializer {
    const val MAX_PERSISTED_UNDO_STACK_SIZE: Int = 50
    const val MAX_RESTORABLE_MISTAKES: Int = 3

    private const val NOTES_HEX_LENGTH: Int = ClassicGeometry.CELL_COUNT * 3
    private const val UNDO_VERSION_PREFIX: String = "v1|"
    private val HEX_DIGITS: CharArray = charArrayOf(
        '0', '1', '2', '3', '4', '5', '6', '7',
        '8', '9', 'a', 'b', 'c', 'd', 'e', 'f',
    )
    private val EMPTY_NOTES: List<Int> = List(ClassicGeometry.CELL_COUNT) { 0 }

    fun encodeNotes(notes: List<Int>): String {
        require(notes.size == ClassicGeometry.CELL_COUNT) {
            "Notes must contain exactly ${ClassicGeometry.CELL_COUNT} masks, was ${notes.size}"
        }

        var hasAnyNote = false
        for (index in 0 until ClassicGeometry.CELL_COUNT) {
            if ((notes[index] and ClassicGeometry.ALL_DIGITS_MASK) != 0) {
                hasAnyNote = true
                break
            }
        }
        if (!hasAnyNote) return ""

        val sb = StringBuilder(NOTES_HEX_LENGTH)
        for (index in 0 until ClassicGeometry.CELL_COUNT) {
            val masked = notes[index] and ClassicGeometry.ALL_DIGITS_MASK
            sb.append(HEX_DIGITS[(masked ushr 8) and 0xF])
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

        val result = ArrayList<Int>(ClassicGeometry.CELL_COUNT)
        for (cellIndex in 0 until ClassicGeometry.CELL_COUNT) {
            val offset = cellIndex * 3
            val h0 = hexValueOrMinusOne(serialized[offset])
            val h1 = hexValueOrMinusOne(serialized[offset + 1])
            val h2 = hexValueOrMinusOne(serialized[offset + 2])
            if (h0 < 0 || h1 < 0 || h2 < 0) {
                return null
            }
            val mask = ((h0 shl 8) or (h1 shl 4) or h2) and ClassicGeometry.ALL_DIGITS_MASK
            result.add(mask)
        }
        return result
    }

    fun encodeUndoStack(entries: List<ClassicUndoEntry>): String {
        if (entries.isEmpty()) return ""

        val slice = if (entries.size > MAX_PERSISTED_UNDO_STACK_SIZE) {
            entries.takeLast(MAX_PERSISTED_UNDO_STACK_SIZE)
        } else {
            entries
        }

        val sb = StringBuilder(UNDO_VERSION_PREFIX.length + slice.size * 84)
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

    fun decodeUndoStack(serialized: String): List<ClassicUndoEntry> {
        if (serialized.isEmpty() || !serialized.startsWith(UNDO_VERSION_PREFIX)) {
            return emptyList()
        }
        val payload = serialized.substring(UNDO_VERSION_PREFIX.length)
        if (payload.isEmpty()) {
            return emptyList()
        }

        val decoded = ArrayList<ClassicUndoEntry>()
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

            val board = SudokuGrid9x9.fromStringOrNull(boardPart) ?: return emptyList()
            val notes = decodeNotesOrNull(notesPart) ?: return emptyList()
            decoded.add(ClassicUndoEntry(board = board, notes = notes))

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
        difficulty: Difficulty,
        initialBoard: SudokuGrid9x9,
        board: SudokuGrid9x9,
        solution: SudokuGrid9x9,
        notes: List<Int>,
        undoStack: List<ClassicUndoEntry>,
        elapsedSeconds: Long,
        mistakes: Int,
        updatedAtEpochMs: Long,
    ): GameSessionEntity = GameSessionEntity(
        id = GameSessionEntity.ACTIVE_SESSION_ID,
        mode = GameMode.CLASSIC_9X9.name,
        difficulty = difficulty.name,
        initialBoardState = initialBoard.toSerializedString(),
        boardState = board.toSerializedString(),
        solutionState = solution.toSerializedString(),
        notesState = encodeNotes(notes),
        undoStackState = encodeUndoStack(undoStack),
        elapsedSeconds = elapsedSeconds.coerceAtLeast(0L),
        mistakes = mistakes.coerceAtLeast(0),
        updatedAtEpochMs = updatedAtEpochMs,
    )

    fun fromEntityOrNull(entity: GameSessionEntity): RestoredClassicSession? {
        if (entity.mode != GameMode.CLASSIC_9X9.name) return null

        val difficulty = Difficulty.fromNameOrNull(entity.difficulty) ?: return null
        val initialBoard = SudokuGrid9x9.fromStringOrNull(entity.initialBoardState) ?: return null
        val board = SudokuGrid9x9.fromStringOrNull(entity.boardState) ?: return null
        val solution = SudokuGrid9x9.fromStringOrNull(entity.solutionState) ?: return null

        if (!solution.isSolved) return null
        for (index in 0 until ClassicGeometry.CELL_COUNT) {
            val given = initialBoard[index]
            if (given != 0 && (board[index] != given || solution[index] != given)) {
                return null
            }
        }
        if (board == solution) return null
        if (entity.mistakes !in 0 until MAX_RESTORABLE_MISTAKES) return null

        val decodedNotes = decodeNotesOrNull(entity.notesState) ?: EMPTY_NOTES
        val sanitizedNotes = List(ClassicGeometry.CELL_COUNT) { index ->
            if (board[index] != 0) {
                0
            } else {
                decodedNotes[index] and ClassicGeometry.ALL_DIGITS_MASK
            }
        }

        val undoStack = decodeUndoStack(entity.undoStackState)

        return RestoredClassicSession(
            difficulty = difficulty,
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
