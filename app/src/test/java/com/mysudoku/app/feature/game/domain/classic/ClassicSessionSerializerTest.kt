package com.mysudoku.app.feature.game.domain.classic

import com.mysudoku.app.core.database.entity.GameSessionEntity
import com.mysudoku.app.core.model.Difficulty
import com.mysudoku.app.core.model.GameMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClassicSessionSerializerTest {

    @Test
    fun encodeAndDecodeAllZeroNotesUsesEmptyString() {
        val emptyNotes = List(ClassicGeometry.CELL_COUNT) { 0 }

        assertEquals("", ClassicSessionSerializer.encodeNotes(emptyNotes))
        assertEquals(emptyNotes, ClassicSessionSerializer.decodeNotesOrNull(""))
        assertEquals(emptyNotes, ClassicSessionSerializer.decodeNotesOrNull("   "))
    }

    @Test
    fun encodeAndDecodePopulatedNotesRoundTripsExactly() {
        val notes = MutableList(ClassicGeometry.CELL_COUNT) { 0 }
        notes[0] = ClassicGeometry.digitBit(1)
        notes[12] = ClassicGeometry.digitBit(2) or ClassicGeometry.digitBit(7)
        notes[40] = ClassicGeometry.ALL_DIGITS_MASK // 0x1FF
        notes[80] = ClassicGeometry.digitBit(9)

        val encoded = ClassicSessionSerializer.encodeNotes(notes)
        assertEquals(ClassicGeometry.CELL_COUNT * 3, encoded.length)

        val decoded = ClassicSessionSerializer.decodeNotesOrNull(encoded)
        assertEquals(notes, decoded)
        assertEquals(notes, ClassicSessionSerializer.decodeNotesOrNull(encoded.uppercase()))
    }

    @Test
    fun decodeNotesReturnsNullForCorruptLengthOrInvalidHex() {
        assertNull(ClassicSessionSerializer.decodeNotesOrNull("001"))
        assertNull(ClassicSessionSerializer.decodeNotesOrNull("0".repeat(242)))
        assertNull(ClassicSessionSerializer.decodeNotesOrNull("0".repeat(244)))

        val badHex = "z" + "0".repeat(ClassicGeometry.CELL_COUNT * 3 - 1)
        assertNull(ClassicSessionSerializer.decodeNotesOrNull(badHex))
    }

    @Test
    fun encodeAndDecodeUndoStackHandlesEmptyAndCapsAtFiftyNewestEntries() {
        assertEquals("", ClassicSessionSerializer.encodeUndoStack(emptyList()))
        assertEquals(emptyList<ClassicUndoEntry>(), ClassicSessionSerializer.decodeUndoStack(""))

        val baseBoard = SudokuGrid9x9.fromString(CLASSIC_PUZZLE)
        val entries = (1..60).map { step ->
            val board = baseBoard.withValue(row = 0, col = 2, digit = ((step - 1) % 9) + 1)
            val notes = MutableList(ClassicGeometry.CELL_COUNT) { 0 }.apply {
                this[step % ClassicGeometry.CELL_COUNT] = ClassicGeometry.digitBit(((step - 1) % 9) + 1)
            }
            ClassicUndoEntry(board = board, notes = notes)
        }

        val encoded = ClassicSessionSerializer.encodeUndoStack(entries)
        assertTrue(encoded.startsWith("v1|"))

        val decoded = ClassicSessionSerializer.decodeUndoStack(encoded)
        assertEquals(ClassicSessionSerializer.MAX_PERSISTED_UNDO_STACK_SIZE, decoded.size)
        assertEquals(entries.takeLast(50), decoded)
    }

    @Test
    fun decodeUndoStackFailsSafelyToEmptyListOnCorruptPayload() {
        assertEquals(emptyList<ClassicUndoEntry>(), ClassicSessionSerializer.decodeUndoStack("v2|abc"))
        assertEquals(emptyList<ClassicUndoEntry>(), ClassicSessionSerializer.decodeUndoStack("v1|"))
        assertEquals(
            emptyList<ClassicUndoEntry>(),
            ClassicSessionSerializer.decodeUndoStack("v1|$CLASSIC_PUZZLE:;"),
        )
        assertEquals(
            emptyList<ClassicUndoEntry>(),
            ClassicSessionSerializer.decodeUndoStack("v1|shortboard:"),
        )
        assertEquals(
            emptyList<ClassicUndoEntry>(),
            ClassicSessionSerializer.decodeUndoStack("v1|$CLASSIC_PUZZLE:badnotes"),
        )
        assertEquals(
            emptyList<ClassicUndoEntry>(),
            ClassicSessionSerializer.decodeUndoStack("v1|${CLASSIC_PUZZLE}::"),
        )
    }

    @Test
    fun entityRoundTripRestoresSessionAndSanitizesNotesOnFilledCells() {
        val initialBoard = SudokuGrid9x9.fromString(CLASSIC_PUZZLE)
        val solution = SudokuGrid9x9.fromString(CLASSIC_SOLUTION)
        val filledIndex = ClassicGeometry.indexOf(row = 0, col = 2) // 0 in puzzle, 4 in solution
        val emptyIndex = ClassicGeometry.indexOf(row = 0, col = 3) // 0 in puzzle
        val currentBoard = initialBoard.withValue(filledIndex, solution[filledIndex])

        val notesWithStaleFilledCell = MutableList(ClassicGeometry.CELL_COUNT) { 0 }.apply {
            this[filledIndex] = ClassicGeometry.digitBit(4) or ClassicGeometry.digitBit(8)
            this[emptyIndex] = ClassicGeometry.digitBit(2) or ClassicGeometry.digitBit(6)
        }
        val undoStack = listOf(
            ClassicUndoEntry(
                board = initialBoard,
                notes = List(ClassicGeometry.CELL_COUNT) { 0 },
            ),
        )

        val entity = ClassicSessionSerializer.toEntity(
            difficulty = Difficulty.HARD,
            initialBoard = initialBoard,
            board = currentBoard,
            solution = solution,
            notes = notesWithStaleFilledCell,
            undoStack = undoStack,
            elapsedSeconds = 185L,
            mistakes = 2,
            updatedAtEpochMs = 1_700_000_000_000L,
        )

        val restored = ClassicSessionSerializer.fromEntityOrNull(entity)
        assertNotNull(restored)
        restored!!
        assertEquals(Difficulty.HARD, restored.difficulty)
        assertEquals(initialBoard, restored.initialBoard)
        assertEquals(currentBoard, restored.board)
        assertEquals(solution, restored.solution)
        assertEquals(0, restored.notes[filledIndex])
        assertEquals(
            ClassicGeometry.digitBit(2) or ClassicGeometry.digitBit(6),
            restored.notes[emptyIndex],
        )
        assertEquals(undoStack, restored.undoStack)
        assertEquals(185L, restored.elapsedSeconds)
        assertEquals(2, restored.mistakes)
    }

    @Test
    fun fromEntityOrNullRejectsInvalidModeDifficultyBoardsSolvedOrMaxMistakes() {
        val validEntity = GameSessionEntity(
            id = GameSessionEntity.ACTIVE_SESSION_ID,
            mode = GameMode.CLASSIC_9X9.name,
            difficulty = Difficulty.MEDIUM.name,
            initialBoardState = CLASSIC_PUZZLE,
            boardState = CLASSIC_PUZZLE,
            solutionState = CLASSIC_SOLUTION,
            notesState = "",
            undoStackState = "",
            elapsedSeconds = 40L,
            mistakes = 1,
            updatedAtEpochMs = 1_700_000_000_000L,
        )

        // Wrong mode
        assertNull(
            ClassicSessionSerializer.fromEntityOrNull(
                validEntity.copy(mode = GameMode.FAST_6X6.name),
            ),
        )
        // Invalid difficulty
        assertNull(
            ClassicSessionSerializer.fromEntityOrNull(
                validEntity.copy(difficulty = "UNKNOWN"),
            ),
        )
        // Unsolved solution
        assertNull(
            ClassicSessionSerializer.fromEntityOrNull(
                validEntity.copy(solutionState = CLASSIC_PUZZLE),
            ),
        )
        // Given cell tampered in board
        val tamperedBoard = SudokuGrid9x9.fromString(CLASSIC_PUZZLE)
            .withValue(row = 0, col = 0, digit = 9)
            .toSerializedString()
        assertNull(
            ClassicSessionSerializer.fromEntityOrNull(
                validEntity.copy(boardState = tamperedBoard),
            ),
        )
        // Already solved board
        assertNull(
            ClassicSessionSerializer.fromEntityOrNull(
                validEntity.copy(boardState = CLASSIC_SOLUTION),
            ),
        )
        // Mistakes >= 3 or negative
        assertNull(
            ClassicSessionSerializer.fromEntityOrNull(
                validEntity.copy(mistakes = 3),
            ),
        )
        assertNull(
            ClassicSessionSerializer.fromEntityOrNull(
                validEntity.copy(mistakes = -1),
            ),
        )
    }

    @Test
    fun fromEntityOrNullFallsBackToEmptyNotesWhenOnlyNotesStateIsCorrupt() {
        val entity = GameSessionEntity(
            id = GameSessionEntity.ACTIVE_SESSION_ID,
            mode = GameMode.CLASSIC_9X9.name,
            difficulty = Difficulty.EASY.name,
            initialBoardState = CLASSIC_PUZZLE,
            boardState = CLASSIC_PUZZLE,
            solutionState = CLASSIC_SOLUTION,
            notesState = "CORRUPT_NOTES_PAYLOAD",
            undoStackState = "",
            elapsedSeconds = -5L,
            mistakes = 0,
            updatedAtEpochMs = 1_700_000_000_000L,
        )

        val restored = ClassicSessionSerializer.fromEntityOrNull(entity)
        assertNotNull(restored)
        restored!!
        assertEquals(SudokuGrid9x9.fromString(CLASSIC_PUZZLE), restored.board)
        assertEquals(List(ClassicGeometry.CELL_COUNT) { 0 }, restored.notes)
        assertEquals(0L, restored.elapsedSeconds)
    }

    private companion object {
        const val CLASSIC_PUZZLE =
            "530070000" +
                "600195000" +
                "098000060" +
                "800060003" +
                "400803001" +
                "700020006" +
                "060000280" +
                "000419005" +
                "000080079"

        const val CLASSIC_SOLUTION =
            "534678912" +
                "672195348" +
                "198342567" +
                "859761423" +
                "426853791" +
                "713924856" +
                "961537284" +
                "287419635" +
                "345286179"
    }
}
