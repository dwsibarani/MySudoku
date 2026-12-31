package com.mysudoku.app.core.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// Light Palette — clean high-contrast tones for IPS LCD readability
val LightPrimary = Color(0xFF1F5FA8)
val LightOnPrimary = Color(0xFFFFFFFF)
val LightPrimaryContainer = Color(0xFFD6E4FF)
val LightOnPrimaryContainer = Color(0xFF001C3B)

val LightSecondary = Color(0xFF535F70)
val LightOnSecondary = Color(0xFFFFFFFF)
val LightSecondaryContainer = Color(0xFFD7E3F7)
val LightOnSecondaryContainer = Color(0xFF101C2B)

val LightTertiary = Color(0xFF0F766E)
val LightOnTertiary = Color(0xFFFFFFFF)
val LightTertiaryContainer = Color(0xFFCCFBF1)
val LightOnTertiaryContainer = Color(0xFF042F2E)

val LightError = Color(0xFFC62828)
val LightOnError = Color(0xFFFFFFFF)
val LightErrorContainer = Color(0xFFFFDAD6)
val LightOnErrorContainer = Color(0xFF410002)

val LightBackground = Color(0xFFF8F9FC)
val LightOnBackground = Color(0xFF12151C)
val LightSurface = Color(0xFFFFFFFF)
val LightOnSurface = Color(0xFF12151C)
val LightSurfaceVariant = Color(0xFFE7ECF4)
val LightOnSurfaceVariant = Color(0xFF444C59)
val LightOutline = Color(0xFF747C8A)
val LightOutlineVariant = Color(0xFFC6CEDB)

val LightSurfaceContainerLowest = Color(0xFFFFFFFF)
val LightSurfaceContainerLow = Color(0xFFF3F6FB)
val LightSurfaceContainer = Color(0xFFEDF1F7)
val LightSurfaceContainerHigh = Color(0xFFE5EAF2)
val LightSurfaceContainerHighest = Color(0xFFDCE3EE)

// Dark Palette — Material 3 slate/charcoal with clear surface hierarchy
val DarkPrimary = Color(0xFFA6C8FF)
val DarkOnPrimary = Color(0xFF00315F)
val DarkPrimaryContainer = Color(0xFF0F4785)
val DarkOnPrimaryContainer = Color(0xFFD6E4FF)

val DarkSecondary = Color(0xFFBBC7DB)
val DarkOnSecondary = Color(0xFF253140)
val DarkSecondaryContainer = Color(0xFF3C4858)
val DarkOnSecondaryContainer = Color(0xFFD7E3F7)

val DarkTertiary = Color(0xFF5EEAD4)
val DarkOnTertiary = Color(0xFF003733)
val DarkTertiaryContainer = Color(0xFF0B504B)
val DarkOnTertiaryContainer = Color(0xFFCCFBF1)

val DarkError = Color(0xFFFFB4AB)
val DarkOnError = Color(0xFF690005)
val DarkErrorContainer = Color(0xFF93000A)
val DarkOnErrorContainer = Color(0xFFFFDAD6)

val DarkBackground = Color(0xFF12151B)
val DarkOnBackground = Color(0xFFE4E8F0)
val DarkSurface = Color(0xFF151921)
val DarkOnSurface = Color(0xFFE4E8F0)
val DarkSurfaceVariant = Color(0xFF262D38)
val DarkOnSurfaceVariant = Color(0xFFBDC6D4)
val DarkOutline = Color(0xFF8791A1)
val DarkOutlineVariant = Color(0xFF3B4352)

val DarkSurfaceContainerLowest = Color(0xFF0E1117)
val DarkSurfaceContainerLow = Color(0xFF1A1F29)
val DarkSurfaceContainer = Color(0xFF1F2530)
val DarkSurfaceContainerHigh = Color(0xFF262D3A)
val DarkSurfaceContainerHighest = Color(0xFF2E3645)

// AMOLED Palette — pure #000000 canvas with subtle elevated dark containers
val AmoledPrimary = Color(0xFF8CB8FF)
val AmoledOnPrimary = Color(0xFF002952)
val AmoledPrimaryContainer = Color(0xFF0B3B70)
val AmoledOnPrimaryContainer = Color(0xFFD6E4FF)

val AmoledSecondary = Color(0xFFB5C2D6)
val AmoledOnSecondary = Color(0xFF1D2836)
val AmoledSecondaryContainer = Color(0xFF202733)
val AmoledOnSecondaryContainer = Color(0xFFDCE6F7)

val AmoledTertiary = Color(0xFF5EEAD4)
val AmoledOnTertiary = Color(0xFF00332F)
val AmoledTertiaryContainer = Color(0xFF08423D)
val AmoledOnTertiaryContainer = Color(0xFFCCFBF1)

val AmoledError = Color(0xFFFF8A80)
val AmoledOnError = Color(0xFF5E0004)
val AmoledErrorContainer = Color(0xFF6B0910)
val AmoledOnErrorContainer = Color(0xFFFFDAD6)

val AmoledBackground = Color(0xFF000000)
val AmoledOnBackground = Color(0xFFF0F3F8)
val AmoledSurface = Color(0xFF000000)
val AmoledOnSurface = Color(0xFFF0F3F8)
val AmoledSurfaceVariant = Color(0xFF12161D)
val AmoledOnSurfaceVariant = Color(0xFFB8C1CF)
val AmoledOutline = Color(0xFF6B7484)
val AmoledOutlineVariant = Color(0xFF262C36)

val AmoledSurfaceContainerLowest = Color(0xFF000000)
val AmoledSurfaceContainerLow = Color(0xFF0B0D11)
val AmoledSurfaceContainer = Color(0xFF0F1115)
val AmoledSurfaceContainerHigh = Color(0xFF13171D)
val AmoledSurfaceContainerHighest = Color(0xFF161A20)

@Immutable
data class SudokuBoardColors(
    val boardBackground: Color,
    val selectedCell: Color,
    val relatedCell: Color,
    val sameNumberCell: Color,
    val errorCell: Color,
    val givenNumber: Color,
    val userNumber: Color,
    val errorNumber: Color,
    val notesText: Color,
    val thinGridLine: Color,
    val thickGridLine: Color,
    val hintHighlight: Color,
    val hintRelatedCell: Color,
    val hintAccent: Color,
)

val LightBoardColors = SudokuBoardColors(
    boardBackground = Color(0xFFFFFFFF),
    selectedCell = Color(0xFFBBDEFB),
    relatedCell = Color(0xFFEDF4FC),
    sameNumberCell = Color(0xFFD2E4FA),
    errorCell = Color(0xFFFFE5E5),
    givenNumber = Color(0xFF12151C),
    userNumber = Color(0xFF1F5FA8),
    errorNumber = Color(0xFFC62828),
    notesText = Color(0xFF5A6475),
    thinGridLine = Color(0xFFD0D7E2),
    thickGridLine = Color(0xFF2C3442),
    hintHighlight = Color(0xFFCCFBF1),
    hintRelatedCell = Color(0xFFE6FCF7),
    hintAccent = Color(0xFF0F766E),
)

val DarkBoardColors = SudokuBoardColors(
    boardBackground = Color(0xFF181D26),
    selectedCell = Color(0xFF1E497A),
    relatedCell = Color(0xFF212835),
    sameNumberCell = Color(0xFF273952),
    errorCell = Color(0xFF4D1B21),
    givenNumber = Color(0xFFE8ECF4),
    userNumber = Color(0xFF8CB8FF),
    errorNumber = Color(0xFFFF8A80),
    notesText = Color(0xFF9BA6B8),
    thinGridLine = Color(0xFF313949),
    thickGridLine = Color(0xFF8D99AE),
    hintHighlight = Color(0xFF0E443E),
    hintRelatedCell = Color(0xFF142E30),
    hintAccent = Color(0xFF5EEAD4),
)

val AmoledBoardColors = SudokuBoardColors(
    boardBackground = Color(0xFF000000),
    selectedCell = Color(0xFF123A66),
    relatedCell = Color(0xFF0F131A),
    sameNumberCell = Color(0xFF182A40),
    errorCell = Color(0xFF3D0E14),
    givenNumber = Color(0xFFF2F5FA),
    userNumber = Color(0xFF8CB8FF),
    errorNumber = Color(0xFFFF8A80),
    notesText = Color(0xFF94A0B3),
    thinGridLine = Color(0xFF222833),
    thickGridLine = Color(0xFF7A8599),
    hintHighlight = Color(0xFF083A35),
    hintRelatedCell = Color(0xFF061E1D),
    hintAccent = Color(0xFF5EEAD4),
)
