# History Filters, Off-Season Handicap, Resume Hole — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Reopen an in-progress round on the next hole to play, keep off-season rounds out of every handicap calculation (with a per-round override), and let round history be filtered by date, course, and tee.

**Architecture:** Each rule is a pure function in `domain/` with JVM unit tests; view models and screens only call them. The handicap calculation, currently copied into three view models, is consolidated into one pure `HandicapCalculator.evaluate` plus a small injected `HandicapEvaluator` that supplies tee ratings and the season setting.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3), Hilt, Room (migration 7 → 8), SharedPreferences, JUnit4.

**Spec:** `docs/superpowers/specs/2026-12-21-history-filters-offseason-resume-design.md`

## Global Constraints

- Off-season setting is **off by default**; with it off and no per-round override, the handicap index must equal today's result.
- Off-season range: both ends inclusive; may wrap the new year. Defaults when first enabled: **Nov 15 – Mar 31**.
- Rule: `countsForHandicap ?: !(off-season enabled && round's local start date is inside it)`.
- Non-counting rounds are removed **before** the most-recent-20 window is taken.
- Filtering history never changes the handicap card, counted highlights, or labels.
- Do not move existing elements on the round card or active-round screen; only add.
- Exact copy: `Off-season`, `Not counted`, `Off-season: off`, `Off-season: Nov 15 – Mar 31` (en dash), `Counts toward handicap`, `All time`, `This year`, `Last 12 months`, `Custom range`, `All courses`, `All tees`, `Clear`, `No rounds match these filters`.
- One commit per task on branch `history-filters-offseason-resume`; nothing is pushed or merged without Eric asking.
- Test command: `./gradlew :app:testDebugUnitTest` from the repo root.

## Review Focus

1. Season boundaries and wrap: Nov 15 and Mar 31 are inside, Nov 14 and Apr 1 outside, Dec 31 / Jan 1 inside (Task 2).
2. Off-season rounds must not consume window slots: with the 5 newest of 25 rated rounds off-season, the window is the next 20 (Task 4).
3. Setting off + no overrides reproduces the previous index exactly (Task 4).
4. Resume with gaps, a back-nine start, a 9-hole round, and nothing/everything scored (Task 1).
5. Filters: custom range inclusive at both ends, a round with no tee under a tee filter, and changing course clearing a stale tee (Task 6).

---

### Task 1: Resume on the next hole to play

**Files:**
- Create: `app/src/main/java/com/example/shottracker/domain/round/ResumeHole.kt`
- Test: `app/src/test/java/com/example/shottracker/domain/round/ResumeHoleTest.kt`
- Modify: `app/src/main/java/com/example/shottracker/feature/round/ActiveRoundViewModel.kt` (`loadRound`)

**Interfaces:**
- Produces: `fun resumeHoleNumber(scoredHoles: Set<Int>, holeCount: Int): Int`

- [ ] **Step 1: Write the failing tests** — `resumeHoleNumber(scored, 18)` unless noted:
  `emptySet() → 1`; `(1..5) → 6`; `(10..14) → 15`; `(10..18) → 1`; `(10..18)+(1..3) → 4`;
  `(1..18) - 6 → 6`; `(1..18) → 1`; `(1..9), holeCount = 9 → 1`; `(1..4), holeCount = 9 → 5`;
  `setOf(18) → 1`.
- [ ] **Step 2: Run, expect compile failure** (`Unresolved reference 'resumeHoleNumber'`).
- [ ] **Step 3: Implement.** Start at `max(scored) + 1`, step forward wrapping at `holeCount`, return the first hole not in `scoredHoles`; `1` if empty or all scored. Ignore hole numbers outside `1..holeCount`.
- [ ] **Step 4: Run, expect PASS.**
- [ ] **Step 5: Wire in.** In `loadRound`, before `loadOrCreateCurrentHole()`: read `roundRepository.getHoleScoresForRoundSync(roundId)`, `holeCount = maxOfOrNull { holeNumber } ?: 18`, scored = holes with `score != null`, set `currentHoleNumber`. `loadRound` runs only from `init`, so returning from the scorecard is unaffected.
- [ ] **Step 6: `./gradlew :app:compileDebugKotlin` succeeds.**

### Task 2: Off-season rule

**Files:**
- Create: `app/src/main/java/com/example/shottracker/domain/handicap/OffSeason.kt`
- Test: `app/src/test/java/com/example/shottracker/domain/handicap/OffSeasonTest.kt`
- Modify: `app/src/main/java/com/example/shottracker/domain/model/Round.kt` (add `val countsForHandicap: Boolean? = null` after `handicapIndex`)

**Interfaces:**
- Produces:
  - `data class OffSeason(val start: MonthDay, val end: MonthDay)` with `fun contains(date: LocalDate): Boolean` and `val label: String` (`"Nov 15 – Mar 31"`, `MMM d`, `Locale.US`)
  - `companion val OffSeason.DEFAULT = OffSeason(MonthDay.of(11, 15), MonthDay.of(3, 31))`
  - `enum class NotCountedReason { OFF_SEASON, MANUAL }`
  - `fun Round.notCountedReason(offSeason: OffSeason?, zone: ZoneId): NotCountedReason?` — `null` means the round counts

- [ ] **Step 1: Write the failing tests.**
  `contains`, season Nov 15 – Mar 31: Nov 15, Dec 31, Jan 1, Mar 31 → true; Nov 14, Apr 1, Jul 4 → false.
  Season Jun 1 – Aug 31 (no wrap): Jun 1, Aug 31 → true; May 31, Sep 1, Dec 25 → false.
  Season Feb 1 – Feb 1 (single day): Feb 1 → true; Feb 2 → false.
  `label`: `"Nov 15 – Mar 31"`.
  `notCountedReason` (zone `America/Chicago`): Jan 10 round, season on → `OFF_SEASON`; same round with `countsForHandicap = true` → `null`; Jul 4 round with `countsForHandicap = false` → `MANUAL`; Jan 10 round with `offSeason = null` → `null`; a round starting `2026-11-15T04:30:00Z` (Nov 14, 22:30 local) → `null`.
- [ ] **Step 2: Run, expect compile failure.**
- [ ] **Step 3: Implement.** Wrap when `start > end`: inside if `md >= start || md <= end`; otherwise `md in start..end`.
- [ ] **Step 4: Run, expect PASS.**

### Task 3: Persist the override and the setting

**Files:**
- Modify: `data/local/Migrations.kt` (add `MIGRATION_7_8`), `data/local/ShotTrackerDatabase.kt` (`version = 8`), `core/di/DatabaseModule.kt` (register it), `data/local/entity/RoundEntity.kt` (`val countsForHandicap: Boolean? = null`), `data/mapper/RoundMapper.kt` (both directions), `core/prefs/AppPreferences.kt`

**Interfaces:**
- Consumes: `OffSeason` (Task 2).
- Produces on `AppPreferences`: `var offSeasonEnabled: Boolean` (default `false`), `var offSeasonDates: OffSeason` (default `OffSeason.DEFAULT`; stored as four ints), `val offSeason: OffSeason?` (`offSeasonDates` when enabled, else `null`).

- [ ] **Step 1: Migration.** `ALTER TABLE rounds ADD COLUMN countsForHandicap INTEGER`, documented in the file's existing comment style ("null = follow the off-season setting").
- [ ] **Step 2: Entity, mapper, version, module, preferences** as listed.
- [ ] **Step 3: `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest` succeeds.** (Schema export is off, so the migration itself is verified on the device in Task 7.)

### Task 4: One handicap calculation

**Files:**
- Modify: `domain/handicap/HandicapCalculator.kt`
- Create: `domain/handicap/HandicapEvaluator.kt`
- Test: `app/src/test/java/com/example/shottracker/domain/handicap/HandicapEvaluationTest.kt`
- Modify: `feature/history/HistoryViewModel.kt`, `feature/history/RoundDetailViewModel.kt`, `feature/round/NewRoundSetupViewModel.kt` (delete their private differential loops)

**Interfaces:**
- Consumes: `OffSeason`, `Round.notCountedReason`, `AppPreferences.offSeason`.
- Produces:
  - `data class TeeRating(val rating: Double, val slope: Int)`
  - `fun HandicapCalculator.differential(totalScore: Int, totalAdjustment: Int, rating: Double, slope: Int, pcc: Int): Double` = `(totalScore − totalAdjustment − rating − pcc) × 113 / slope`
  - `data class HandicapEvaluation(val differentialsById: Map<Long, Double>, val notCounted: Map<Long, NotCountedReason>, val windowRoundIds: Set<Long>, val eligibleRoundCount: Int, val result: HandicapIndexResult?)`
  - `fun HandicapCalculator.evaluate(rounds: List<Round>, teeRatings: Map<Long, TeeRating>, offSeason: OffSeason?, zone: ZoneId): HandicapEvaluation` — `differentialsById` covers every round with a score and a rated tee, counting or not; `notCounted` covers every non-counting round; `windowRoundIds` = the ≤ 20 most recent counting rounds that have a differential; `result` = `computeIndex` over counting rounds only.
  - `class HandicapEvaluator @Inject constructor(courseRepository: CourseRepository, prefs: AppPreferences)` with `suspend fun evaluate(rounds: List<Round>): HandicapEvaluation` (looks up each distinct tee once; `ZoneId.systemDefault()`).

- [ ] **Step 1: Write the failing tests** (rounds most-recent-first, all on tee 1 rated 72.0 / 113 so differential = score − 72):
  - `differential(90, 2, 71.5, 125, 1)` = `(90 − 2 − 71.5 − 1) × 113 / 125`.
  - Regression: 20 rounds, `offSeason = null`, no overrides → `result` equals `computeIndex(rounds, differentials)` and `notCounted` is empty.
  - Window: 25 July rounds, then mark the 5 newest as January dates with season Nov 15 – Mar 31 → those 5 are in `notCounted` as `OFF_SEASON`, absent from `windowRoundIds`, still present in `differentialsById`; `windowRoundIds` is exactly the other 20.
  - Index moves: 3 rounds scoring 80/85/90 → index from lowest (8.0 − 2.0 = 6.0); mark the 80 as `countsForHandicap = false` → `result == null`, `eligibleRoundCount == 2`, reason `MANUAL`.
  - Override in: a January round with `countsForHandicap = true` is in `windowRoundIds`.
  - A round with no tee or no score has no differential and is not in the window.
- [ ] **Step 2: Run, expect compile failure.**
- [ ] **Step 3: Implement `differential`, `evaluate`, `HandicapEvaluator`.**
- [ ] **Step 4: Run, expect PASS** (new tests and the existing `HandicapCalculatorTest`).
- [ ] **Step 5: Replace the three copies.** `HistoryViewModel` and `NewRoundSetupViewModel` call `handicapEvaluator.evaluate(rounds)`; `RoundDetailViewModel.computeIsCounted` uses it and the live `handicapDifferential` getter uses `HandicapCalculator.differential`. `HistoryUiState` gains `notCounted: Map<Long, NotCountedReason>` and `handicapWindowRoundIds: Set<Long>`; `handicapEligibleRoundCount` comes from the evaluation.
- [ ] **Step 6: `./gradlew :app:testDebugUnitTest` passes; `grep -rn "113.0 / slope" app/src/main` finds only `HandicapCalculator.kt`.**

### Task 5: Off-season on screen

**Files:**
- Modify: `feature/history/HistoryViewModel.kt`, `feature/history/HistoryScreen.kt`, `feature/history/RoundDetailViewModel.kt`, `feature/history/RoundDetailScreen.kt`

**Interfaces:**
- Consumes: Tasks 2–4.
- Produces: `HistoryViewModel.setOffSeason(enabled: Boolean, dates: OffSeason)` (writes preferences, re-evaluates the rounds last emitted); `HistoryUiState.offSeasonEnabled: Boolean`, `offSeasonDates: OffSeason`; `RoundDetailViewModel.setCountsForHandicap(counts: Boolean)`; `RoundDetailUiState.countsForHandicap: Boolean`, `offSeasonCaption: String?`.

- [ ] **Step 1: Handicap card.** Under the existing text column add one line, `Off-season: off` or `Off-season: <label>`, with an edit icon button. It opens a dialog: enable switch, then start month + day and end month + day (dropdowns; day list sized to the chosen month, 29 for February), Save / Cancel.
- [ ] **Step 2: Round card.** After the differential line add a label when the round is in `notCounted`: `Off-season` or `Not counted`. A non-counting round's differential uses the non-highlighted color.
- [ ] **Step 3: Divider.** Replace the `take(20)` / `drop(20)` split with one list; draw the divider after the last listed round that is in `handicapWindowRoundIds`, only when rounds follow it. (Task 6 hides it while a filter is active.)
- [ ] **Step 4: Round detail.** Under the differential row add a `Counts toward handicap` switch. `setCountsForHandicap(counts)` stores `null` when `counts` equals what the season dates alone would give, otherwise `counts`; then reloads. When the switch is off because of the dates, caption `Off-season: <label>`.
- [ ] **Step 5: `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest` succeeds.**

### Task 6: History filters

**Files:**
- Create: `feature/history/RoundFilter.kt`
- Test: `app/src/test/java/com/example/shottracker/feature/history/RoundFilterTest.kt`
- Modify: `feature/history/HistoryViewModel.kt`, `feature/history/HistoryScreen.kt`

**Interfaces:**
- Produces:
  - `sealed interface DateFilter { data object AllTime; data object ThisYear; data object Last12Months; data class Custom(val start: LocalDate, val end: LocalDate) }`
  - `data class RoundFilter(val date: DateFilter = DateFilter.AllTime, val courseName: String? = null, val teeId: Long? = null)` with `val isActive: Boolean`, `fun matches(round: Round, today: LocalDate, zone: ZoneId): Boolean`, `fun withCourse(courseName: String?): RoundFilter` (clears `teeId`)
  - `HistoryUiState`: `filter: RoundFilter`, `visibleRounds: List<Round>`, `courseOptions: List<String>` (distinct, sorted), `teeOptions: List<Tee>` (tees used at the chosen course; empty when none chosen)
  - `HistoryViewModel`: `setDateFilter(DateFilter)`, `setCourseFilter(String?)`, `setTeeFilter(Long?)`, `clearFilters()`

- [ ] **Step 1: Write the failing tests** (`today = 2026-12-21`, zone `America/Chicago`):
  default filter matches everything and `isActive == false`;
  `ThisYear`: 2026-01-01 → true, 2025-12-31 → false;
  `Last12Months`: 2025-12-21 → true, 2025-12-20 → false;
  `Custom(2026-06-01, 2026-06-30)`: Jun 1 and Jun 30 → true, May 31 and Jul 1 → false;
  course filter matches by exact `courseName`;
  tee filter: `teeId` equal → true, different → false, round with `teeId == null` → false;
  date + course + tee combine with AND;
  `withCourse("B")` on a filter holding a tee → `teeId == null`.
- [ ] **Step 2: Run, expect compile failure.**
- [ ] **Step 3: Implement `RoundFilter`.** `Last12Months` = on or after `today.minusMonths(12)`.
- [ ] **Step 4: Run, expect PASS.**
- [ ] **Step 5: View model.** Keep all rounds for the handicap; derive `visibleRounds`, `courseOptions`, `teeOptions` from them and the filter.
- [ ] **Step 6: Screen.** Chip row under the handicap card (`All time`, `All courses`, `All tees`, each showing the chosen value when set; the tee chip disabled until a course is chosen; `Clear` when `filter.isActive`). `Custom range` opens a Material 3 date-range picker. List `visibleRounds`; hide the window divider while `filter.isActive`; show `No rounds match these filters` when the filtered list is empty but rounds exist.
- [ ] **Step 7: `./gradlew :app:testDebugUnitTest` passes.**

### Task 7: Verify on the phone

- [ ] **Step 1:** `./gradlew :app:installDebug`, launch, and confirm via `adb logcat` that the app opens with no Room migration error (this is the real 7 → 8 migration on existing data).
- [ ] **Step 2:** Open Round History: handicap index unchanged from before the update (setting is off), filter row present, existing cards unmoved.
- [ ] **Step 3:** Report what was checked on the device and what is left for Eric to try (season dialog, per-round switch, resume on an in-progress round).
