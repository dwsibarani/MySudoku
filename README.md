# Sudoku (MySudoku)

A 100% offline, ad-free, privacy-first Android Sudoku app (`com.mysudoku.app`) built with Kotlin and Jetpack Compose. Designed for focused daily play with **zero ads**, **zero coins or revive paywalls**, **zero analytics**, and **zero Android permissions** (not even `INTERNET`).

---

## Key Features

### Game Modes
- **Classic 9×9**
  - Six logic-graded difficulties: **Beginner**, **Easy**, **Medium**, **Hard**, **Expert**, and **Extreme**.
  - Guaranteed unique solutions powered by a bitmask solver and a human-style logic solver supporting *Naked Single*, *Hidden Single*, *Pointing Pair/Triple*, *Box-Line Reduction*, *Naked Pair*, *Hidden Pair*, *Naked Triple*, *X-Wing*, and *XY-Wing*.
  - Visual **Smart Hint** highlighting target cells, related units, and candidate eliminations with step-by-step explanations.
- **Fast 6×6**
  - Quick `2×3` sub-box puzzles (`1–6`) with guaranteed unique solutions, single-`Canvas` rendering, Smart Hint, and a dedicated `1–6` number pad.
- **16×16 Hexadoku**
  - Full `4×4` sub-box puzzles using symbols `1–9` and `A–G`.
  - Anti-ANR background generation (`Dispatchers.Default`) combining O(1) symmetry-permuted solved-grid construction with bounded 16-bit bitmask + MRV uniqueness verification.
  - Single-`Canvas` viewport with Level-of-Detail (LOD) pencil notes, viewport culling, pinch-to-zoom & pan, a **Selected-Cell Candidate Inspector** strip (`2× / 1×` quick zoom), and a 2-page swipeable keypad (`1–9` ↔ `A–G`).

### Gameplay & Quality of Life
- **Strict `0/3` Mistake Rule:** Wrong entries highlight immediately with conflict indicators; reaching 3 mistakes ends the game cleanly (no revive paywalls), with instant *Restart Puzzle* or *New Game*.
- **Dual Input Modes:** Switch anytime between **Cell-First** and **Number-First** (with configurable default in Settings).
- **Free Solving Tools:** Unlimited **Undo**, **Erase**, **Pencil** notes (with optional automatic peer note cleanup), **Fast Pencil**, and **Smart Hint**.
- **Privacy Pause & Process-Death Safe Persistence:** Solid anti-peek Pause curtain, automatic pause on backgrounding via `MainActivity.onStop()`, and real-time **Room FIFO auto-save** powering instant **Continue** from Home.
- **Local Statistics & Win Streaks:** Filterable by game mode and Classic difficulty, tracking games played, wins, win rate, best/average time, current streak, and best streak, plus a confirmed reset action.
- **Themes & Built-in Guide:** **Light**, **Dark**, and pure **`#000000` AMOLED** themes with edge-to-edge transparent system bars and an offline **How to Play** sheet.
- **Custom Adaptive Icon & Theme-Aware Splash Screen:** Minimalist 3×3 vector Sudoku launcher icon with Android 13/14 monochrome themed-icon support and a zero-dependency splash screen synced across **Light** (`#F8F9FC`), **Dark** (`#12151B`), and **AMOLED** (`#000000`) modes for both API 30 and native API 31+.

---

## Architecture & Tech Stack

### Architecture
- **Modular Feature Packaging:** Clean separation between shared infrastructure (`core/`) and feature slices (`feature/`).
- **MVVM + Unidirectional `StateFlow`:** Stateless Jetpack Compose UI screens collecting state via `collectAsState()` and fully safe under `LocalInspectionMode` (`@Preview`).
- **Manual Dependency Injection:** Lightweight `AppContainer` (`DefaultAppContainer`) wired in `SudokuApplication`—no Hilt/Dagger overhead.
- **Pure Kotlin Domain Engines:** Solvers, puzzle generators, Smart Hint engines, and serializers live in pure Kotlin with zero Android SDK dependencies.
- **60Hz/120Hz Rendering Efficiency:** Single-`Canvas` boards with cached `TextLayoutResult` glyphs and isolated timer recomposition (`StateFlow<Long>`) for special modes.

### Project Structure
```text
app/src/main/java/com/mysudoku/app/
├── core/
│   ├── database/          # Room v1 DB (exported schema), DAOs, entities, FIFO repository
│   ├── di/                # Manual DI container (AppContainer)
│   ├── model/             # GameMode, Difficulty, ThemeMode, InputMode
│   ├── preferences/       # DataStore Preferences (theme & gameplay settings)
│   └── ui/theme/          # Material 3 Light, Dark, and pure #000000 AMOLED palettes
├── feature/
│   ├── game/
│   │   ├── domain/        # Pure Kotlin engines: classic/, fast6x6/, hexadoku/
│   │   └── presentation/  # ViewModels, UiStates, Canvas boards & shared chrome
│   ├── help/              # Built-in How to Play bottom sheet
│   ├── home/              # Home screen, Continue card & New Game selector
│   ├── settings/          # Appearance, gameplay preferences & About/Version
│   └── stats/             # Local history analytics & win streaks
└── navigation/            # NavHost routes & lightweight screen transitions
```

### Tech Stack
| Category | Technology / Version |
| :--- | :--- |
| **Language & JVM** | Kotlin `2.2.10` • Java `11` |
| **Build System** | Android Gradle Plugin `9.5.3` (built-in Kotlin) • Gradle `9.6.0` (Configuration Cache enabled) |
| **Android SDK** | `minSdk = 30` (Android 11+) • `targetSdk = 37` • `compileSdk = 37` |
| **UI Toolkit** | Jetpack Compose (BOM `2026.02.01`), Material 3, Material Icons Extended `1.7.8` |
| **Navigation & Lifecycle** | Navigation Compose `2.10.2` • Lifecycle ViewModel Compose `2.11.1` |
| **Local Storage** | Room `2.8.5` (KSP `2.3.16`, `version = 1`, `exportSchema = true`) • DataStore Preferences `1.3.0` |
| **Release Optimization** | R8 full mode & optimized resource shrinking (`app/src/main/keepRules/rules.keep`) |
| **Permissions** | None (`0` declared permissions in `AndroidManifest.xml`) |

---

## Testing & Verification

The project includes **117 unit tests** across 16 test suites (`JUnit 4` + `kotlinx-coroutines-test`) covering:
- **Classic 9×9:** Grid geometry, bitmask solver, human-logic solver, Smart Hint engine, difficulty-graded generator, session serializer, ViewModel flows, and Room persistence/restore.
- **Fast 6×6 & 16×16 Hexadoku:** Solvers, anti-ANR generators, Smart Hint engines, session serializers, and ViewModel interactions.
- **App Features:** `HomeViewModel`, `StatisticsCalculator` & `StatisticsViewModel` (including streaks and filters), and `ThemeMode` persistence logic.

Run full local verification with Gradle:
```bash
./gradlew :app:compileDebugKotlin
./gradlew :app:testDebugUnitTest --rerun-tasks
./gradlew :app:compileDebugAndroidTestKotlin
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```

---

## License & Ownership

**Personal Project — All Rights Reserved.**

This repository is maintained as a single-author public portfolio project and is not licensed for commercial redistribution.
