package com.mysudoku.app.feature.game.domain.hexadoku

import com.mysudoku.app.core.database.entity.GameSessionEntity
import com.mysudoku.app.core.model.Difficulty
import com.mysudoku.app.core.model.GameMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class HexadokuSessionSerializerTest {

    private val generator = HexadokuPuzzleGenerator()

    @Test
    fun adaptiveNotesEncodeDecode_handlesEmptySparseDenseAndRejectsCorrupt() {
        val emptyNotes = List(HexadokuGeometry.CELL_COUNT) { 0 }
        assertEquals("", HexadokuSessionSerializer.encodeNotes(emptyNotes))
        assertEquals(emptyNotes, HexadokuSessionSerializer.decodeNotesOrNull(""))
        assertEquals(emptyNotes, HexadokuSessionSerializer.decodeNotesOrNull("   "))

        // Sparse mode (10 active cells, including high bit 0x8000 for 'G', 0xFFFF, and out-of-range bits).
        val sparse10 = List(HexadokuGeometry.CELL_COUNT) { index ->
            when (index) {
                0 -> HexadokuGeometry.symbolBit(1) or HexadokuGeometry.symbolBit(16) or 0x7FFF0000
                15 -> 0x8000
                128 -> HexadokuGeometry.ALL_SYMBOLS_MASK
                255 -> HexadokuGeometry.symbolBit(10) or HexadokuGeometry.symbolBit(11)
                in 20..25 -> HexadokuGeometry.symbolBit((index % 16) + 1)
                else -> 0
            }
        }
        val sparse10Encoded = HexadokuSessionSerializer.encodeNotes(sparse10)
        assertTrue(sparse10Encoded.startsWith("s1|"))
        assertEquals(3 + 10 * 6, sparse10Encoded.length)
        val sparse10Decoded = HexadokuSessionSerializer.decodeNotesOrNull(sparse10Encoded)
        assertNotNull(sparse10Decoded)
        assertEquals(HexadokuGeometry.symbolBit(1) or HexadokuGeometry.symbolBit(16), sparse10Decoded!![0])
        assertEquals(0x8000, sparse10Decoded[15])
        assertEquals(0xFFFF, sparse10Decoded[128])
        assertEquals(HexadokuGeometry.symbolBit(10) or HexadokuGeometry.symbolBit(11), sparse10Decoded[255])

        // Exact sparse boundary: 96 active cells -> still "s1|".
        val sparse96 = List(HexadokuGeometry.CELL_COUNT) { index ->
            if (index < 96) ((index * 131 + 1) and 0xFFFF).coerceAtLeast(1) else 0
        }
        val sparse96Encoded = HexadokuSessionSerializer.encodeNotes(sparse96)
        assertTrue(sparse96Encoded.startsWith("s1|"))
        assertEquals(sparse96, HexadokuSessionSerializer.decodeNotesOrNull(sparse96Encoded))

        // Exact dense boundary: 97 active cells -> switches to "d1|", length 1027.
        val dense97 = List(HexadokuGeometry.CELL_COUNT) { index ->
            if (index < 97) ((index * 73 + 5) and 0xFFFF).coerceAtLeast(1) else 0
        }
        val dense97Encoded = HexadokuSessionSerializer.encodeNotes(dense97)
        assertTrue(dense97Encoded.startsWith("d1|"))
        assertEquals(1027, dense97Encoded.length)
        assertEquals(dense97, HexadokuSessionSerializer.decodeNotesOrNull(dense97Encoded))

        // Full 256 active cells (e.g. Fast Pencil) -> "d1|", length 1027.
        val denseFull = List(HexadokuGeometry.CELL_COUNT) { index ->
            ((index * 257 + 17) and 0xFFFF).coerceAtLeast(1)
        }
        val denseFullEncoded = HexadokuSessionSerializer.encodeNotes(denseFull)
        assertTrue(denseFullEncoded.startsWith("d1|"))
        assertEquals(1027, denseFullEncoded.length)
        assertEquals(denseFull, HexadokuSessionSerializer.decodeNotesOrNull(denseFullEncoded))

        // Reject corrupt formats.
        assertNull(HexadokuSessionSerializer.decodeNotesOrNull("x1|000001"))
        assertNull(HexadokuSessionSerializer.decodeNotesOrNull("s1|00001")) // not multiple of 6
        assertNull(HexadokuSessionSerializer.decodeNotesOrNull("s1|050001050002")) // duplicate index 05
        assertNull(HexadokuSessionSerializer.decodeNotesOrNull("s1|05zzzz")) // non-hex
        assertNull(HexadokuSessionSerializer.decodeNotesOrNull("d1|0000")) // wrong dense length
        assertNull(HexadokuSessionSerializer.decodeNotesOrNull("d1|" + "z".repeat(1024))) // non-hex dense
    }

    @Test
    fun deltaUndoStackEncodeDecode_roundTripsCompactlyCapsAt30AndHandlesCorruptSafely() {
        assertEquals("", HexadokuSessionSerializer.encodeUndoStack(emptyList()))
        assertEquals(emptyList<HexadokuUndoEntry>(), HexadokuSessionSerializer.decodeUndoStack(""))

        val generated = generator.generate(Random(505L), maxTimeMillis = Long.MAX_VALUE)
        val emptyCells = (0 until HexadokuGeometry.CELL_COUNT).filter { generated.puzzle.isEmpty(it) }
        val emptyNotes = List(HexadokuGeometry.CELL_COUNT) { 0 }

        // Transition across empty -> sparse notes -> dense notes -> sparse notes + symbol placements (1..9 & A..G).
        val sparseNotes = emptyNotes.toMutableList().apply {
            this[emptyCells[0]] = HexadokuGeometry.symbolBit(10) or HexadokuGeometry.symbolBit(16)
        }.toList()
        val denseNotes = List(HexadokuGeometry.CELL_COUNT) { idx ->
            if (generated.puzzle.isEmpty(idx)) generated.puzzle.validCandidatesMask(idx) else 0
        }

        val step0 = HexadokuUndoEntry(board = generated.puzzle, notes = emptyNotes)
        val step1 = HexadokuUndoEntry(
            board = generated.puzzle.withValue(emptyCells[0], 10), // 'A'
            notes = sparseNotes,
        )
        val step2 = HexadokuUndoEntry(
            board = step1.board.withValue(emptyCells[1], 16), // 'G'
            notes = denseNotes,
        )
        val step3 = HexadokuUndoEntry(
            board = step2.board.withValue(emptyCells[2], 7),
            notes = sparseNotes,
        )

        val entries = listOf(step0, step1, step2, step3)
        val encoded = HexadokuSessionSerializer.encodeUndoStack(entries)
        assertTrue(encoded.startsWith("d1|"))
        assertEquals(entries, HexadokuSessionSerializer.decodeUndoStack(encoded))

        // Verify compactness & 30-entry cap with 40 single-cell moves.
        val fortyEntries = ArrayList<HexadokuUndoEntry>(40)
        var runningBoard = generated.puzzle
        val runningNotes = emptyNotes.toMutableList()
        for (i in 0 until 40) {
            val target = emptyCells[i]
            if (i % 2 == 0) {
                runningBoard = runningBoard.withValue(target, generated.solution[target])
                runningNotes[target] = 0
            } else {
                runningNotes[target] = HexadokuGeometry.symbolBit((i % 16) + 1)
            }
            fortyEntries.add(HexadokuUndoEntry(board = runningBoard, notes = runningNotes.toList()))
        }

        val cappedEncoded = HexadokuSessionSerializer.encodeUndoStack(fortyEntries)
        assertTrue(
            "30-step delta undo payload should stay compact (< 2000 chars), was ${cappedEncoded.length}",
            cappedEncoded.length < 2_000,
        )
        val cappedDecoded = HexadokuSessionSerializer.decodeUndoStack(cappedEncoded)
        assertEquals(HexadokuSessionSerializer.MAX_PERSISTED_UNDO_STACK_SIZE, cappedDecoded.size)
        assertEquals(fortyEntries.takeLast(30), cappedDecoded)

        // Corrupt payloads fail safely to emptyList.
        assertEquals(emptyList<HexadokuUndoEntry>(), HexadokuSessionSerializer.decodeUndoStack("v1|wrong"))
        assertEquals(emptyList<HexadokuUndoEntry>(), HexadokuSessionSerializer.decodeUndoStack("d1|"))
        assertEquals(emptyList<HexadokuUndoEntry>(), HexadokuSessionSerializer.decodeUndoStack("d1|bad_board:"))
        assertEquals(
            emptyList<HexadokuUndoEntry>(),
            HexadokuSessionSerializer.decodeUndoStack("d1|${generated.puzzle.toSerializedString()}:;12345"), // delta not multiple of 7
        )
        assertEquals(
            emptyList<HexadokuUndoEntry>(),
            HexadokuSessionSerializer.decodeUndoStack("d1|${generated.puzzle.toSerializedString()}:;00Z0001"), // invalid board char 'Z'
        )
        assertEquals(
            emptyList<HexadokuUndoEntry>(),
            HexadokuSessionSerializer.decodeUndoStack("d1|${generated.puzzle.toSerializedString()}:;zz10001"), // invalid hex index
        )
    }

    @Test
    fun entityRoundTrip_setsNullDifficultySanitizesFilledCellNotesAndClampsNegativeElapsed() {
        val generated = generator.generate(Random(606L), maxTimeMillis = Long.MAX_VALUE)
        val emptyCells = (0 until HexadokuGeometry.CELL_COUNT).filter { generated.puzzle.isEmpty(it) }
        val filledByPlayer = emptyCells[0]
        val stillEmpty = emptyCells[1]

        val currentBoard = generated.puzzle.withValue(filledByPlayer, generated.solution[filledByPlayer])
        val notes = List(HexadokuGeometry.CELL_COUNT) { index ->
            when (index) {
                filledByPlayer -> HexadokuGeometry.symbolBit(10) or HexadokuGeometry.symbolBit(16)
                stillEmpty -> HexadokuGeometry.symbolBit(2) or HexadokuGeometry.symbolBit(15)
                else -> 0
            }
        }
        val undoStack = listOf(
            HexadokuUndoEntry(
                board = generated.puzzle,
                notes = List(HexadokuGeometry.CELL_COUNT) { 0 },
            ),
        )

        val entity = HexadokuSessionSerializer.toEntity(
            initialBoard = generated.puzzle,
            board = currentBoard,
            solution = generated.solution,
            notes = notes,
            undoStack = undoStack,
            elapsedSeconds = 412L,
            mistakes = 2,
            updatedAtEpochMs = 1_700_000_000_000L,
        )

        assertEquals(GameSessionEntity.ACTIVE_SESSION_ID, entity.id)
        assertEquals(GameMode.HEXADOKU_16X16.name, entity.mode)
        assertNull(entity.difficulty)

        val restored = HexadokuSessionSerializer.fromEntityOrNull(entity)
        assertNotNull(restored)
        assertEquals(generated.puzzle, restored!!.initialBoard)
        assertEquals(currentBoard, restored.board)
        assertEquals(generated.solution, restored.solution)
        assertEquals(0, restored.notes[filledByPlayer])
        assertEquals(
            HexadokuGeometry.symbolBit(2) or HexadokuGeometry.symbolBit(15),
            restored.notes[stillEmpty],
        )
        assertEquals(undoStack, restored.undoStack)
        assertEquals(412L, restored.elapsedSeconds)
        assertEquals(2, restored.mistakes)

        val clampedNegative = HexadokuSessionSerializer.fromEntityOrNull(
            entity.copy(elapsedSeconds = -99L),
        )
        assertNotNull(clampedNegative)
        assertEquals(0L, clampedNegative!!.elapsedSeconds)
    }

    @Test
    fun fromEntityOrNull_rejectsInvalidModeDifficultyBoardsGivensSolvedAndMistakes() {
        val generated = generator.generate(Random(707L), maxTimeMillis = Long.MAX_VALUE)
        val validEntity = HexadokuSessionSerializer.toEntity(
            initialBoard = generated.puzzle,
            board = generated.puzzle,
            solution = generated.solution,
            notes = List(HexadokuGeometry.CELL_COUNT) { 0 },
            undoStack = emptyList(),
            elapsedSeconds = 90L,
            mistakes = 0,
            updatedAtEpochMs = 5000L,
        )

        // Wrong modes.
        assertNull(HexadokuSessionSerializer.fromEntityOrNull(validEntity.copy(mode = GameMode.FAST_6X6.name)))
        assertNull(HexadokuSessionSerializer.fromEntityOrNull(validEntity.copy(mode = GameMode.CLASSIC_9X9.name)))

        // Non-null difficulty must be rejected for HEXADOKU_16X16.
        assertNull(
            HexadokuSessionSerializer.fromEntityOrNull(
                validEntity.copy(difficulty = Difficulty.HARD.name),
            ),
        )

        // Corrupt / wrong length board strings.
        assertNull(HexadokuSessionSerializer.fromEntityOrNull(validEntity.copy(initialBoardState = "1234")))
        assertNull(HexadokuSessionSerializer.fromEntityOrNull(validEntity.copy(boardState = "1234")))
        assertNull(HexadokuSessionSerializer.fromEntityOrNull(validEntity.copy(solutionState = "1234")))

        // Unsolved solutionState.
        assertNull(
            HexadokuSessionSerializer.fromEntityOrNull(
                validEntity.copy(solutionState = generated.puzzle.toSerializedString()),
            ),
        )

        // Given cell altered on board.
        val givenIndex = (0 until HexadokuGeometry.CELL_COUNT).first { !generated.puzzle.isEmpty(it) }
        val alteredBoard = generated.puzzle.withValue(givenIndex, 0)
        assertNull(
            HexadokuSessionSerializer.fromEntityOrNull(
                validEntity.copy(boardState = alteredBoard.toSerializedString()),
            ),
        )

        // Already solved board (board == solution).
        assertNull(
            HexadokuSessionSerializer.fromEntityOrNull(
                validEntity.copy(boardState = generated.solution.toSerializedString()),
            ),
        )

        // Mistakes out of 0..2 range.
        assertNull(HexadokuSessionSerializer.fromEntityOrNull(validEntity.copy(mistakes = -1)))
        assertNull(HexadokuSessionSerializer.fromEntityOrNull(validEntity.copy(mistakes = 3)))
    }

    @Test
    fun fromEntityOrNull_fallsBackSafelyWhenNotesOrUndoCorrupt() {
        val generated = generator.generate(Random(808L), maxTimeMillis = Long.MAX_VALUE)
        val validEntity = HexadokuSessionSerializer.toEntity(
            initialBoard = generated.puzzle,
            board = generated.puzzle,
            solution = generated.solution,
            notes = List(HexadokuGeometry.CELL_COUNT) { 0 },
            undoStack = emptyList(),
            elapsedSeconds = 120L,
            mistakes = 1,
            updatedAtEpochMs = 9000L,
        )

        val corruptAuxEntity = validEntity.copy(
            notesState = "CORRUPT_NOTES",
            undoStackState = "d1|corrupt_undo",
        )

        val restored = HexadokuSessionSerializer.fromEntityOrNull(corruptAuxEntity)
        assertNotNull(restored)
        assertEquals(generated.puzzle, restored!!.board)
        assertEquals(List(HexadokuGeometry.CELL_COUNT) { 0 }, restored.notes)
        assertEquals(emptyList<HexadokuUndoEntry>(), restored.undoStack)
        assertEquals(120L, restored.elapsedSeconds)
        assertEquals(1, restored.mistakes)
    }
}
