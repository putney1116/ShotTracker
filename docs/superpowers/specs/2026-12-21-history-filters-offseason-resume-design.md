# History filters, off-season handicap, and resume-on-next-hole — design

Date: 2026-12-21. Three small, independent changes agreed together.

## Why

- **Resume hole:** an in-progress round always reopens on hole 1, so coming back
  mid-round means tapping "next" until you reach where you are.
- **Off-season handicap:** northern states have an inactive season in which rounds
  are not acceptable for handicap purposes. Those rounds should stay in history but
  not move the handicap index.
- **History filters:** to look back at one course/tee or one period without
  scrolling the whole list.

## Goals

1. Reopening an in-progress round lands on the next hole to play.
2. Rounds played in the off-season are kept and shown, but excluded from every
   handicap calculation, with a per-round override.
3. Round history can be narrowed by date, course, and tee.

## Non-goals

- Deriving the season from the course's location (the app does not store a
  course's state; `Course.state` is never populated).
- Fixing how rounds ended early are treated (today any round with a total score
  and a rated tee gets an 18-hole differential). Unchanged.
- Summary stats (average, best) for a filtered list.

## Anti-goals

- Filtering the history list must never change the handicap index shown.
- Existing rounds must keep counting exactly as they do today until the user
  turns the off-season setting on (it is off by default).

## Approaches

**Off-season**

- *A. One date-range setting only.* Simplest, but a winter round played somewhere
  that is in season (which does count under the rules) would be wrongly excluded.
- *B. Date-range setting plus a per-round "counts toward handicap" switch.*
  **Chosen.** One setting covers the normal case; the switch covers trips, and
  also lets a round be excluded by hand.
- *C. A season per course.* Most faithful to the rules but needs setup on every
  course; rejected as more work for the same result as B for one golfer.

**Resume hole**

- *A. First hole without a score after the last scored hole, wrapping.*
  **Chosen** — it is what was asked for and handles a back-nine start.
- *B. Remember the hole last viewed.* Rejected: after finishing a hole it lands
  one hole behind, which is the common case.

**Filters:** filter in memory in the view model. The list is small and already
fully loaded, so SQL-side filtering buys nothing.

## Design

### Resume hole

When the active-round screen loads a round, the starting hole is:

- the first hole with no score after the highest-numbered hole that has a score,
  wrapping past the last hole back to hole 1 (so 10–14 scored → 15; 10–18 scored
  → 1; 10–18 and 1–3 scored → 4);
- hole 1 when no hole has a score, or when every hole has one.

A hole counts as finished ("has a score" above) once it has a score **and putts**.
The score alone is not enough: the app saves as you go, so the score is set from
the first shot tapped, and reopening mid-hole must stay on that hole. (Changed
after review; the first version used `score != null` and resumed one hole ahead
mid-hole. A hole holed out with no putts reopens on itself.)

The rule applies when the screen is opened fresh (Resume from Home, or after the
app was killed). Returning from the scorecard keeps the hole you were on.

### Off-season handicap

**Setting** (stored in `AppPreferences`, off by default): enabled flag, start
month/day, end month/day. Both ends inclusive. The range may wrap the new year
(Nov 15 – Mar 31). Default dates when first enabled: Nov 15 – Mar 31.

**Per-round override:** new nullable column `rounds.countsForHandicap`
(migration 7 → 8). `null` = follow the season setting; `true` = always count;
`false` = never count.

**Rule:** a round counts toward the handicap when
`countsForHandicap ?: !(offSeason enabled && round's local start date is inside it)`.

The rule is evaluated live from the current setting, so changing the dates
re-evaluates old rounds. Rounds that do not count are skipped *before* the "most
recent 20" window is taken, so they do not use up a slot.

**One calculation.** The differential + index logic is duplicated in
`HistoryViewModel`, `RoundDetailViewModel`, and `NewRoundSetupViewModel`. It moves
into one place (pure functions in `domain/handicap`, plus a small injected class
that supplies tee ratings and the setting), and all three use it. This is what
makes "respected everywhere" true: the history card, the counted-round highlight,
the round-detail screen, and the index snapshotted when a round starts.

**What you see**

- History, handicap card: a line under the formula text — "Off-season: Nov 15 –
  Mar 31" or "Off-season: off" — with an edit button opening a dialog (enable
  switch, start month + day, end month + day).
- History, round card: the differential line stays; a round that does not count
  gets an extra label, "Off-season" (excluded by date) or "Not counted" (excluded
  by the switch). The label is appended to the card's date line ("Jan 10, 2027 ·
  Off-season") so nothing else on the card moves.
- Round detail: a "Counts toward handicap" switch under the differential row, with
  a caption saying why when it is off by date ("Off-season: Nov 15 – Mar 31").
  Setting the switch back to what the dates would give clears the override.
- The divider that separates the handicap window from older rounds moves from
  "after the 20th row" to "after the last round inside the window", and is hidden
  while a filter is active.

### History filters

A row of three chips under the handicap card, each opening a menu:

```
[ All time ▾ ]  [ All courses ▾ ]  [ All tees ▾ ]   Clear
```

- **Date:** All time · This year · Last 12 months · Custom range (date-range
  picker). Matches on the round's local start date.
- **Course:** the distinct course names present in history.
- **Tee:** enabled once a course is chosen; lists the tees used in rounds at that
  course. Changing the course resets the tee.
- **Clear** appears when any filter is active. When nothing matches: "No rounds
  match these filters".

Filters affect only which round cards are listed. The handicap card, counted
highlights, and "Off-season" labels are always computed from all rounds. Filter
state lives in the view model and resets when the screen is left.

## Left to the builder

Composable structure, menu vs. dropdown widgets, naming, and test layout. Pure
logic (resume rule, season containment, eligibility, round filter) is unit-tested;
screens are verified on the device, as elsewhere in this app.
