package com.mysudoku.app.feature.game.domain.fast6x6

import com.mysudoku.app.core.database.entity.GameSessionEntity
import com.mysudoku.app.core.model.Difficulty
import com.mysudoku.app.core.model.GameMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class Fast6x6SessionSerializerTest {

    private val generator = Fast6x6PuzzleGenerator()

    @Test
    fun notesEncodeDecode_emptyAndActiveMasks_roundTripAndRejectInvalid() {
        val emptyNotes = List(Fast6x6Geometry.CELL_COUNT) { 0 }
        assertEquals("", Fast6x6SessionSerializer.encodeNotes(emptyNotes))
        assertEquals(emptyNotes, Fast6x6SessionSerializer.decodeNotesOrNull(""))
        assertEquals(emptyNotes, Fast6x6SessionSerializer.decodeNotesOrNull("   "))

        val notesWithOutOfRangeBits = List(Fast6x6Geometry.CELL_COUNT) { index ->
            when (index) {
                0 -> Fast6x6Geometry.digitBit(1) or Fast6x6Geometry.digitBit(6) or 0xFF00
                17 -> Fast6x6Geometry.ALL_DIGITS_MASK
                35 -> Fast6x6Geometry.digitBit(3) or (1 shl 6)
                else -> 0
            }
        }

        val encoded = Fast6x6SessionSerializer.encodeNotes(notesWithOutOfRangeBits)
        assertEquals(72, encoded.length)

        val decoded = Fast6x6SessionSerializer.decodeNotesOrNull(encoded)
        assertNotNull(decoded)
        assertEquals(Fast6x6Geometry.CELL_COUNT, decoded!!.size)
        assertEquals(Fast6x6Geometry.digitBit(1) or Fast6x6Geometry.digitBit(6), decoded[0])
        assertEquals(Fast6x6Geometry.ALL_DIGITS_MASK, decoded[17])
        assertEquals(Fast6x6Geometry.digitBit(3), decoded[35])
        assertEquals(0, decoded[1])

        // Reject wrong lengths or non-hex characters.
        assertNull(Fast6x6SessionSerializer.decodeNotesOrNull("00"))
        assertNull(Fast6x6SessionSerializer.decodeNotesOrNull(encoded + "00"))
        assertNull(Fast6x6SessionSerializer.decodeNotesOrNull("zz" + encoded.substring(2)))
    }

    @Test
    fun undoStackEncodeDecode_preservesOrderCapsAt50AndHandlesCorruptSafely() {
        val generated = generator.generate(Random(101L))
        val emptyNotes = List(Fast6x6Geometry.CELL_COUNT) { 0 }
        val emptyCell = (0 until Fast6x6Geometry.CELL_COUNT).first { generated.puzzle.isEmpty(it) }

        val entry1 = Fast6x6UndoEntry(
            board = generated.puzzle,
            notes = emptyNotes,
        )
        val notesWithBit = emptyNotes.toMutableList().apply {
            this[emptyCell] = Fast6x6Geometry.digitBit(2) or Fast6x6Geometry.digitBit(5)
        }.toList()
        val entry2 = Fast6x6UndoEntry(
            board = generated.puzzle.withValue(emptyCell, generated.solution[emptyCell]),
            notes = notesWithBit,
        )

        val serialized = Fast6x6SessionSerializer.encodeUndoStack(listOf(entry1, entry2))
        assertTrue(serialized.startsWith("v1|"))
        val restored = Fast6x6SessionSerializer.decodeUndoStack(serialized)
        assertEquals(listOf(entry1, entry2), restored)

        // Cap at MAX_PERSISTED_UNDO_STACK_SIZE (50), keeping the last 50 entries.
        val manyEntries = (0 until 65).map { step ->
            val stepNotes = emptyNotes.toMutableList().apply {
                this[emptyCell] = (step % Fast6x6Geometry.ALL_DIGITS_MASK) + 1
            }.toList()
            Fast6x6UndoEntry(board = generated.puzzle, notes = stepNotes)
        }
        val cappedSerialized = Fast6x6SessionSerializer.encodeUndoStack(manyEntries)
        val cappedDecoded = Fast6x6SessionSerializer.decodeUndoStack(cappedSerialized)
        assertEquals(Fast6x6SessionSerializer.MAX_PERSISTED_UNDO_STACK_SIZE, cappedDecoded.size)
        assertEquals(manyEntries.takeLast(50), cappedDecoded)

        // Corrupt payloads fail safely to emptyList.
        assertEquals(emptyList<Fast6x6UndoEntry>(), Fast6x6SessionSerializer.decodeUndoStack(""))
        assertEquals(emptyList<Fast6x6UndoEntry>(), Fast6x6SessionSerializer.decodeUndoStack("v2|invalid"))
        assertEquals(emptyList<Fast6x6UndoEntry>(), Fast6x6SessionSerializer.decodeUndoStack("v1|"))
        assertEquals(emptyList<Fast6x6UndoEntry>(), Fast6x6SessionSerializer.decodeUndoStack("v1|bad_board:"))
        assertEquals(emptyList<Fast6x6UndoEntry>(), Fast6x6SessionSerializer.decodeUndoStack("v1|${generated.puzzle.toSerializedString()}:zz"))
    }

    @Test
    fun entityRoundTrip_setsNullDifficultySanitizesFilledCellNotesAndClampsNegativeElapsed() {
        val generated = generator.generate(Random(202L))
        val emptyCells = (0 until Fast6x6Geometry.CELL_COUNT).filter { generated.puzzle.isEmpty(it) }
        val filledByPlayer = emptyCells[0]
        val stillEmpty = emptyCells[1]

        val currentBoard = generated.puzzle.withValue(filledByPlayer, generated.solution[filledByPlayer])
        val notes = List(Fast6x6Geometry.CELL_COUNT) { index ->
            when (index) {
                filledByPlayer -> Fast6x6Geometry.digitBit(1) or Fast6x6Geometry.digitBit(4)
                stillEmpty -> Fast6x6Geometry.digitBit(2) or Fast6x6Geometry.digitBit(6)
                else -> 0
            }
        }
        val undoStack = listOf(
            Fast6x6UndoEntry(
                board = generated.puzzle,
                notes = List(Fast6x6Geometry.CELL_COUNT) { 0 },
            ),
        )

        val entity = Fast6x6SessionSerializer.toEntity(
            initialBoard = generated.puzzle,
            board = currentBoard,
            solution = generated.solution,
            notes = notes,
            undoStack = undoStack,
            elapsedSeconds = 128L,
            mistakes = 1,
            updatedAtEpochMs = 1_700_000_000_000L,
        )

        assertEquals(GameSessionEntity.ACTIVE_SESSION_ID, entity.id)
        assertEquals(GameMode.FAST_6X6.name, entity.mode)
        assertNull(entity.difficulty)

        val restored = Fast6x6SessionSerializer.fromEntityOrNull(entity)
        assertNotNull(restored)
        assertEquals(generated.puzzle, restored!!.initialBoard)
        assertEquals(currentBoard, restored.board)
        assertEquals(generated.solution, restored.solution)
        assertEquals(0, restored.notes[filledByPlayer])
        assertEquals(Fast6x6Geometry.digitBit(2) or Fast6x6Geometry.digitBit(6), restored.notes[stillEmpty])
        assertEquals(undoStack, restored.undoStack)
        assertEquals(128L, restored.elapsedSeconds)
        assertEquals(1, restored.mistakes)

        // Negative elapsedSeconds in stored entity clamps to 0L.
        val negativeElapsedEntity = entity.copy(elapsedSeconds = -45L)
        val restoredNegative = Fast6x6SessionSerializer.fromEntityOrNull(negativeElapsedEntity)
        assertNotNull(restoredNegative)
        assertEquals(0L, restoredNegative!!.elapsedSeconds)
    }

    @Test
    fun fromEntityOrNull_rejectsInvalidModeDifficultyBoardsGivensSolvedAndMistakes() {
        val generated = generator.generate(Random(303L))
        val validEntity = Fast6x6SessionSerializer.toEntity(
            initialBoard = generated.puzzle,
            board = generated.puzzle,
            solution = generated.solution,
            notes = List(Fast6x6Geometry.CELL_COUNT) { 0 },
            undoStack = emptyList(),
            elapsedSeconds = 30L,
            mistakes = 0,
            updatedAtEpochMs = 1000L,
        )

        // Wrong mode.
        assertNull(
            Fast6x6SessionSerializer.fromEntityOrNull(
                validEntity.copy(mode = GameMode.CLASSIC_9X9.name),
            ),
        )

        // Non-null difficulty must be rejected for FAST_6X6.
        assertNull(
            Fast6x6SessionSerializer.fromEntityOrNull(
                validEntity.copy(difficulty = Difficulty.MEDIUM.name),
            ),
        )

        // Corrupt board / wrong length.
        assertNull(Fast6x6SessionSerializer.fromEntityOrNull(validEntity.copy(initialBoardState = "123")))
        assertNull(Fast6x6SessionSerializer.fromEntityOrNull(validEntity.copy(boardState = "123")))
        assertNull(Fast6x6SessionSerializer.fromEntityOrNull(validEntity.copy(solutionState = "123")))

        // Unsolved solutionState.
        assertNull(
            Fast6x6SessionSerializer.fromEntityOrNull(
                validEntity.copy(solutionState = generated.puzzle.toSerializedString()),
            ),
        )

        // Given cell altered on board.
        val givenIndex = (0 until Fast6x6Geometry.CELL_COUNT).first { !generated.puzzle.isEmpty(it) }
        val alteredBoard = generated.puzzle.withValue(givenIndex, 0)
        assertNull(
            Fast6x6SessionSerializer.fromEntityOrNull(
                validEntity.copy(boardState = alteredBoard.toSerializedString()),
            ),
        )

        // Already solved board (board == solution).
        assertNull(
            Fast6x6SessionSerializer.fromEntityOrNull(
                validEntity.copy(boardState = generated.solution.toSerializedString()),
            ),
        )

        // Mistakes out of 0..2 range.
        assertNull(Fast6x6SessionSerializer.fromEntityOrNull(validEntity.copy(mistakes = -1)))
        assertNull(Fast6x6SessionSerializer.fromEntityOrNull(validEntity.copy(mistakes = 3)))
    }

    @Test
    fun fromEntityOrNull_fallsBackSafelyWhenNotesOrUndoCorrupt() {
        val generated = generator.generate(Random(404L))
        val validEntity = Fast6x6SessionSerializer.toEntity(
            initialBoard = generated.puzzle,
            board = generated.puzzle,
            solution = generated.solution,
            notes = List(Fast6x6Geometry.CELL_COUNT) { 0 },
            undoStack = emptyList(),
            elapsedSeconds = 55L,
            mistakes = 2,
            updatedAtEpochMs = 2000L,
        )

        val corruptAuxEntity = validEntity.copy(
            notesState = "CORRUPT_NOTES_PAYLOAD",
            undoStackState = "v1|corrupt_undo_data",
        )

        val restored = Fast6x6SessionSerializer.fromEntityOrNull(corruptAuxEntity)
        assertNotNull(restored)
        assertEquals(generated.puzzle, restored!!.board)
        assertEquals(List(Fast6x6Geometry.CELL_COUNT) { 0 }, restored.notes)
        assertEquals(emptyList<Fast6x6UndoEntry>(), restored.undoStack)
        assertEquals(55L, restored.elapsedSeconds)
        assertEquals(2, restored.mistakes)
    }
}
