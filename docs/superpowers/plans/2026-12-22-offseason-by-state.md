# Off-season by Course State Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Decide each round's handicap off-season from the state its course is in, using a built-in copy of the USGA schedule, and remove the off-season setting.

**Architecture:** A pure `SeasonSchedule` table maps (state text, latitude) to a `SeasonRule`. A `CourseSeasonResolver` finds each tee's course, fills in a missing state through a `StateLookup` (Android `Geocoder` behind an interface), and returns the rule per tee. `HandicapEvaluator` stays the single entry point and passes an off-season per tee into `HandicapCalculator.evaluate`.

**Tech Stack:** Kotlin, Hilt, Room (no schema change; reuses `courses.state`), Android `Geocoder`, JUnit4 + kotlinx-coroutines-test.

**Spec:** `docs/superpowers/specs/2026-12-22-offseason-by-state-design.md`

## Global Constraints

- Paths are under `app/src/main/java/com/example/shottracker/` (main) and `app/src/test/java/com/example/shottracker/` (test).
- No database migration. No new dependencies.
- Unknown state, no tee, year-round state, or failed lookup: the round counts.
- A state already saved on a course is never overwritten.
- Lookup timeout: 3 seconds; after one failed lookup, no more lookups in that computation.
- Nevada and Utah: latitude `< 37.5` is year-round; `>= 37.5` follows the northern dates; latitude unknown is year-round.
- Do not shift existing UI: the History handicap card returns to its layout before commit `7528342`.
- One commit per task on branch `offseason-by-state`; nothing is pushed or merged without Eric asking.
- Test command: `./gradlew :app:testDebugUnitTest`.

## Review Focus

1. Lookup answers with a place that is not a US state ("Ontario"): rounds count, and the answer is saved so the lookup is not repeated every time. *(Task 2 test.)*
2. Phone offline when History opens: one wait of at most 3 seconds, rounds count, nothing saved, retried next time. *(Task 2 tests.)*
3. A round whose tee or course no longer exists: counts, no crash. *(Task 2 and Task 3 tests.)*
4. A round on Feb 29 in a state whose season starts Mar 1 is off-season; Mar 1 counts. *(Task 1 test.)*
5. State typed loosely in the create-course wizard (" massachusetts ", "ne"): understood; text that is not a state means no off-season and is left alone. *(Task 1 and Task 2 tests.)*

---

### Task 1: Season schedule table

**Files:**
- Modify: `domain/handicap/OffSeason.kt`
- Create: `domain/handicap/SeasonSchedule.kt`
- Test: `domain/handicap/OffSeasonTest.kt` (add), `domain/handicap/SeasonScheduleTest.kt` (create)

**Interfaces:**
- Produces:
  - `OffSeason.outside(activeStart: MonthDay, activeEnd: MonthDay): OffSeason` (companion) — the days not in the active season.
  - `OffSeason.label` prints an end (or start) of `MonthDay.of(2, 29)` as `end of Feb`.
  - `data class SeasonRule(val regionName: String, val offSeason: OffSeason)`
  - `object SeasonSchedule { const val SOUTHERN_LATITUDE_LIMIT = 37.5; fun stateCode(text: String?): String?; fun ruleFor(state: String?, latitude: Double?): SeasonRule? }`

- [ ] **Step 1: Write the failing tests**

`OffSeasonTest` additions:

```kotlin
@Test fun `outside an Apr 1 to Nov 14 active season is Nov 15 to Mar 31`() =
    assertEquals(OffSeason(MonthDay.of(11, 15), MonthDay.of(3, 31)),
        OffSeason.outside(MonthDay.of(4, 1), MonthDay.of(11, 14)))
@Test fun `outside a Mar 1 to Dec 31 active season is Jan 1 to Feb 29`() =
    assertEquals(OffSeason(MonthDay.of(1, 1), MonthDay.of(2, 29)),
        OffSeason.outside(MonthDay.of(3, 1), MonthDay.of(12, 31)))
@Test fun `a season ending on Feb 29 is labelled end of Feb`() =
    assertEquals("Jan 1 – end of Feb", OffSeason(MonthDay.of(1, 1), MonthDay.of(2, 29)).label)
@Test fun `a season ending on Feb 29 covers Feb 28 and Feb 29 but not Mar 1`()  // 2027-02-28, 2028-02-29 in; 2027-03-01, 2028-03-01 out
```

`SeasonScheduleTest`:

```kotlin
// One row per seasonal state, written as the OFF-season label (the code stores active seasons).
private val expected = mapOf(
    "AK" to "Nov 1 – Mar 31", "MI" to "Nov 1 – Mar 31", "MN" to "Nov 1 – Mar 31", "MT" to "Nov 1 – Mar 31",
    "SD" to "Nov 1 – Mar 31", "WI" to "Nov 1 – Mar 31", "WY" to "Nov 1 – Mar 31",
    "ME" to "Nov 1 – Apr 14", "VT" to "Nov 1 – Apr 14", "NY" to "Nov 1 – Apr 14",
    "DE" to "Nov 15 – Mar 31", "MA" to "Nov 15 – Mar 31", "NJ" to "Nov 15 – Mar 31", "PA" to "Nov 15 – Mar 31",
    "CT" to "Nov 16 – Mar 31", "IA" to "Nov 16 – Mar 31", "NH" to "Nov 16 – Mar 31", "RI" to "Nov 16 – Mar 31",
    "IL" to "Nov 15 – Mar 14",
    "CO" to "Nov 16 – Mar 14", "NE" to "Nov 16 – Mar 14", "ND" to "Nov 16 – Mar 14",
    "MD" to "Dec 1 – Mar 14", "OH" to "Dec 1 – Mar 14",
    "ID" to "Nov 15 – end of Feb", "IN" to "Nov 15 – end of Feb", "MO" to "Nov 15 – end of Feb", "WA" to "Nov 15 – end of Feb",
    "KY" to "Dec 1 – end of Feb", "OR" to "Dec 1 – end of Feb", "WV" to "Dec 1 – end of Feb",
    "KS" to "Jan 1 – end of Feb",
)
@Test fun `every seasonal state has the USGA off-season`()          // ruleFor(code, 45.0)?.offSeason?.label == expected[code] for all
@Test fun `year-round states have no rule`()                        // AL AZ AR CA FL GA HI LA MS NM NC OK SC TN TX VA → null
@Test fun `the region is named by the state`()                      // ruleFor("MA", 42.3)!!.regionName == "Massachusetts"
@Test fun `state text is understood as a code or a name in any case`()  // stateCode("MA"), ("ma"), (" Massachusetts "), ("nebraska") → "MA"/"NE"
@Test fun `text that is not a US state has no code and no rule`()   // stateCode("Ontario"), (""), (null), ("Mass.") → null; ruleFor("Ontario", 43.0) == null
@Test fun `northern Nevada is seasonal and southern Nevada is year-round`()
    // ruleFor("NV", 39.5) == SeasonRule("northern Nevada", Dec 1 – Mar 14); ruleFor("NV", 36.2) == null; ruleFor("NV", 37.5) != null; ruleFor("NV", null) == null
@Test fun `northern Utah is seasonal and southern Utah is year-round`()
    // ruleFor("Utah", 40.7) == SeasonRule("northern Utah", Nov 15 – Mar 14); ruleFor("UT", 37.1) == null
@Test fun `a state rule does not need a latitude`()                 // ruleFor("MA", null)!!.offSeason.label == "Nov 15 – Mar 31"
```

- [ ] **Step 2: Run to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "*OffSeasonTest" --tests "*SeasonScheduleTest"`
Expected: compilation fails with unresolved references `outside`, `SeasonSchedule`, `SeasonRule`.

- [ ] **Step 3: Implement**

`OffSeason.outside`: day after `activeEnd` to day before `activeStart`, computed in leap year 2000 so that the day before Mar 1 is Feb 29. `SeasonSchedule` holds two private maps: USPS code → full state name for all 50 states (used by `stateCode` and `regionName`), and code → active season as published in the spec's table. `ruleFor` normalises with `stateCode`, applies the Nevada/Utah latitude rule from Global Constraints, and returns null when there is no entry.

- [ ] **Step 4: Run to verify they pass**

Run: same command. Expected: BUILD SUCCESSFUL, 0 failures.

- [ ] **Step 5: Commit** — `Add the USGA handicap season schedule by state`

---

### Task 2: Course state lookup and season resolver

**Files:**
- Create: `domain/geo/StateLookup.kt`, `domain/handicap/CourseSeasonResolver.kt`, `core/di/GeoModule.kt`
- Modify: `core/geo/GeocodingService.kt`
- Test: `domain/handicap/CourseSeasonResolverTest.kt`

**Interfaces:**
- Consumes: `SeasonSchedule.ruleFor`, `SeasonSchedule.stateCode`, `SeasonRule` (Task 1); `CourseRepository.getTeeById`, `getCourseById`, `getHolesForCourse(courseId).first()`, `updateCourse`.
- Produces:
  - `fun interface StateLookup { suspend fun stateAt(latitude: Double, longitude: Double): String? }` — the state or province name at a point; null when the lookup failed or found nothing.
  - `class CourseSeasonResolver @Inject constructor(courseRepository: CourseRepository, stateLookup: StateLookup)` with `suspend fun rulesByTee(teeIds: Collection<Long>): Map<Long, SeasonRule>` (tees with no rule are absent) and `companion { const val LOOKUP_TIMEOUT_MS = 3_000L }`.
  - `GeocodingService : StateLookup`, bound in `GeoModule` with `@Binds`.

- [ ] **Step 1: Write the failing tests** (`runTest`; an in-memory `CourseRepository` built with `by FakeCourseRepository()` delegation, overriding the four methods above and recording `updateCourse` calls; a recording fake `StateLookup`)

```kotlin
@Test fun `a saved state gives the rule without a lookup`()            // course state "Nebraska" → rule NE, lookup calls == 0
@Test fun `a missing state is looked up at the centre of the greens and saved`()
    // greens at (42.0,-71.0) and (42.2,-71.4) → lookup called once with (42.1,-71.2); answers "Massachusetts";
    // updateCourse called with state == "Massachusetts"; rule label "Nov 15 – Mar 31"
@Test fun `a blank state counts as missing`()                          // state "  " → looked up
@Test fun `a lookup answer that is not a US state is saved and gives no rule`()   // "Ontario" → saved, result empty
@Test fun `a failed lookup saves nothing and gives no rule`()          // lookup returns null → updateCourse not called, result empty
@Test fun `after one failed lookup the remaining courses are not looked up`()     // two courses missing state, lookup returns null → 1 call
@Test fun `a lookup that never answers is abandoned after three seconds`()        // lookup awaits forever → result empty, currentTime == 3_000 (use advanceUntilIdle + testScheduler via TestScope.currentTime)
@Test fun `a course without green coordinates is not looked up`()      // no greens, no state → 0 calls, no rule
@Test fun `a typed state is never overwritten`()                       // state "Gibberish" → 0 lookups, 0 updates, no rule
@Test fun `two tees of one course share one lookup`()                  // 1 call, both tee ids in the result
@Test fun `a tee or course that no longer exists gives no rule`()      // unknown tee id; tee whose course is gone → absent, no crash
@Test fun `Nevada uses the latitude of the greens`()                   // state "NV", greens at 36.2 → no rule; at 39.5 → "northern Nevada"
```

- [ ] **Step 2: Run to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "*CourseSeasonResolverTest"`
Expected: compilation fails with unresolved references `CourseSeasonResolver`, `StateLookup`.

- [ ] **Step 3: Implement**

Resolver: per call, cache by course id; centre = mean of non-null `greenCenterLat`/`greenCenterLng` pairs; lookup wrapped in `withTimeoutOrNull(LOOKUP_TIMEOUT_MS)`; a null answer sets a "stop looking up" flag for the rest of the call; a non-blank answer is saved with `updateCourse(course.copy(state = answer))`. `GeocodingService.stateAt`: reverse geocode with `Geocoder(context, Locale.US)`, one result, async listener on API 33+ and the blocking call on `Dispatchers.IO` below it (same shape as `geocode`); returns `adminArea`, else `countryName`, else null; never throws.

- [ ] **Step 4: Run to verify they pass** — same command; BUILD SUCCESSFUL, 0 failures.

- [ ] **Step 5: Commit** — `Look up each course's state and resolve its handicap season`

---

### Task 3: Use the course's season and remove the setting

**Files:**
- Modify: `domain/handicap/HandicapCalculator.kt`, `domain/handicap/HandicapEvaluator.kt`, `domain/handicap/OffSeason.kt`, `core/prefs/AppPreferences.kt`, `feature/history/HistoryViewModel.kt`, `feature/history/HistoryScreen.kt`, `feature/history/RoundDetailViewModel.kt`
- Test: `domain/handicap/HandicapEvaluationTest.kt`, `domain/handicap/OffSeasonTest.kt`, `feature/history/HistoryUiStateTest.kt`

**Interfaces:**
- Consumes: `CourseSeasonResolver.rulesByTee` (Task 2), `SeasonRule` (Task 1).
- Produces:
  - `HandicapCalculator.evaluate(rounds: List<Round>, teeRatings: Map<Long, TeeRating>, offSeasonByTeeId: Map<Long, OffSeason>, zone: ZoneId): HandicapEvaluation`
  - `HandicapEvaluator @Inject constructor(courseRepository: CourseRepository, seasonResolver: CourseSeasonResolver)` with `suspend fun evaluate(rounds: List<Round>): HandicapEvaluation` and `suspend fun seasonRuleFor(round: Round): SeasonRule?`. The `offSeason` property is removed.
  - `fun offSeasonCaption(rule: SeasonRule): String` (top level, `RoundDetailViewModel.kt`) = `"Off-season in ${rule.regionName}: ${rule.offSeason.label}"`.
  - `HistoryViewModel @Inject constructor(roundRepository, courseRepository, handicapEvaluator)`; `HistoryUiState.offSeasonEnabled`, `offSeasonDates` and `setOffSeason` are removed.

- [ ] **Step 1: Write the failing tests**

`HandicapEvaluationTest`: change every existing call from `offSeason = winter` to `offSeasonByTeeId = mapOf(1L to winter)` and from `offSeason = null` to `offSeasonByTeeId = emptyMap()`; add:

```kotlin
@Test fun `the same winter day counts at a year-round course and not at a seasonal one`()
    // tee 1 has winter, tee 2 has none; january round at each → notCounted == {tee-1 round: OFF_SEASON}
@Test fun `each tee is judged by its own season`()
    // tee 1: Nov 15 – Mar 31, tee 2: Dec 1 – Mar 14; rounds on 2026-11-20 at both → only the tee-1 round is not counted
@Test fun `a round with no tee counts`()   // teeId = null in January, tee 1 has winter → not in notCounted
```

`HistoryUiStateTest` additions:

```kotlin
@Test fun `the caption names the state and its off-season`() =
    assertEquals("Off-season in Massachusetts: Nov 15 – Mar 31",
        offSeasonCaption(SeasonRule("Massachusetts", OffSeason(MonthDay.of(11, 15), MonthDay.of(3, 31)))))
@Test fun `the caption for a season ending in February reads end of Feb`()  // SeasonRule("Kansas", Jan 1 – Feb 29) → "Off-season in Kansas: Jan 1 – end of Feb"
```

`OffSeasonTest`: delete `default season is Nov 15 to Mar 31`.

- [ ] **Step 2: Run to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "*HandicapEvaluationTest" --tests "*HistoryUiStateTest"`
Expected: compilation fails: no parameter `offSeasonByTeeId`, unresolved `offSeasonCaption`.

- [ ] **Step 3: Implement**

- `evaluate`: each round uses `round.teeId?.let { offSeasonByTeeId[it] }` in `notCountedReason`.
- `HandicapEvaluator.evaluate`: tee ratings as today; `seasonResolver.rulesByTee(distinct tee ids).mapValues { it.value.offSeason }`. `seasonRuleFor(round)`: `round.teeId?.let { rulesByTee(listOf(it))[it] }`.
- `RoundDetailViewModel`: `loadRound` and `setCountsForHandicap` use `seasonRuleFor(round)?.offSeason`; caption is `offSeasonCaption(rule)` only when the reason is `OFF_SEASON`.
- `HistoryViewModel`/`HistoryScreen`: remove the off-season state, `setOffSeason`, the `prefs` parameter, the handicap card's off-season row and pencil (`offSeasonText`, `onEditOffSeason`), `OffSeasonDialog`, and helpers and imports used only by them. The card's remaining rows keep their modifiers and spacing as in `git show 7528342^:app/src/main/java/com/example/shottracker/feature/history/HistoryScreen.kt`.
- `AppPreferences`: remove `offSeasonEnabled`, `offSeasonDates`, `offSeason`, their keys and imports. `OffSeason.DEFAULT` removed.

- [ ] **Step 4: Run to verify they pass** — same command; BUILD SUCCESSFUL, 0 failures.

- [ ] **Step 5: Commit** — `Take the off-season from the course's state and remove the setting`

---

## Closing checks

- [ ] `./gradlew :app:testDebugUnitTest` — Expected: BUILD SUCCESSFUL, 0 failures, 0 errors.
- [ ] `grep -rn "offSeasonEnabled\|offSeasonDates\|OffSeasonDialog\|OffSeason.DEFAULT\|setOffSeason" app/src` — Expected: no output.
- [ ] `./gradlew :app:assembleDebug` — Expected: BUILD SUCCESSFUL (proves the Hilt graph resolves `StateLookup`).
- [ ] On the phone, if connected: back up the database, install, open Round History once, then pull the database. Expected: every course with greens has a state saved; the Nov 22, 2026 Kettle Brook card reads "Nov 22, 2026 · Off-season"; the handicap card has no off-season line.
