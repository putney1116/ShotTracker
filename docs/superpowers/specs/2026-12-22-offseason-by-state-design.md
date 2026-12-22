# Off-season by course state — design

Date: 2026-12-22. Replaces the off-season setting built on 2026-12-21
(`2026-12-21-history-filters-offseason-resume-design.md`, off-season part only).

## Intent

Eric should never have to tell the app what the handicap off-season is. A round counts
toward the handicap unless it was played in a state whose golf association had declared
an inactive season on that date. A January round in Florida counts; a January round in
Massachusetts does not. Rounds that do not count stay in the history.

## Goals

- Decide the off-season per round, from the state the course is in.
- Build the USGA "Handicap Active and Inactive Season Schedule" into the app.
- Remove the off-season switch and date dialog from the History screen.
- Keep the per-round "Counts toward handicap" switch as the manual override.

## Non-goals

- No in-app editing of the schedule. Associations move dates by a day or so between
  years; updating the table is a code change.
- No county-level association boundaries for New York or Ohio.
- No change to the handicap formula, the 20-round window, or the round filters.

## Anti-goals

- The handicap must not differ between History, round detail, and the index
  snapshotted at round start.
- The History handicap card and round cards must not shift: removing the off-season
  line returns the card to how it looked before 2026-12-21.
- A failed or slow state lookup must not hold up any screen or make a round stop
  counting.

## The schedule

Source: USGA, "Handicap Active and Inactive Season Schedule"
(https://www.usga.org/handicapping-articles/handicap-active-and-inactive-season-schedule-25489.html),
read 2026-12-22. The page lists each association's **active** season; the off-season is
every other day of the year. The table is stored as active seasons, as published, so it
can be checked against the page line by line.

| State | Active season | Off-season |
|---|---|---|
| AK, MI, MN, MT, SD, WI, WY | Apr 1 – Oct 31 | Nov 1 – Mar 31 |
| ME, VT, NY | Apr 15 – Oct 31 | Nov 1 – Apr 14 |
| DE, MA, NJ, PA | Apr 1 – Nov 14 | Nov 15 – Mar 31 |
| CT, IA, NH, RI | Apr 1 – Nov 15 | Nov 16 – Mar 31 |
| IL, UT (north) | Mar 15 – Nov 14 | Nov 15 – Mar 14 |
| CO, NE, ND | Mar 15 – Nov 15 | Nov 16 – Mar 14 |
| MD, OH, NV (north) | Mar 15 – Nov 30 | Dec 1 – Mar 14 |
| ID, IN, MO, WA | Mar 1 – Nov 14 | Nov 15 – end of Feb |
| KY, OR, WV | Mar 1 – Nov 30 | Dec 1 – end of Feb |
| KS | Mar 1 – Dec 31 | Jan 1 – end of Feb |

Year-round (no off-season): AL, AZ, AR, CA, FL, GA, HI, LA, MS, NM, NC, OK, SC, TN, TX,
VA, Puerto Rico, southern Nevada, southern Utah, and anywhere not listed (including
District of Columbia and courses outside the United States).

Split states:

- **New York** has three associations. The table uses the New York State Golf
  Association dates (also Rochester's). The Metropolitan Golf Association (New York
  City area) runs Apr 1 – Nov 14, two weeks longer at each end; a round there in those
  two weeks is corrected with the per-round switch. *Decided with Eric.*
- **Ohio** has four associations. The table uses the Ohio Golf Association dates
  (also Miami Valley's). Northern Ohio and Greater Cincinnati end on Nov 14 and
  Northern Ohio starts Apr 1; the per-round switch covers those. *Decided with Eric.*
- **Nevada and Utah** are split north/south by the same association. Courses south of
  latitude 37.5°N are year-round (Las Vegas, Pahrump, Mesquite; St. George, Hurricane,
  Kanab). Courses at or north of it follow the northern dates. Eric approved "the Las
  Vegas and St. George areas stay year-round"; the latitude line is my way of drawing
  it, chosen because the app already has each course's coordinates and the
  associations publish no county list.

"End of Feb" means Feb 28, or Feb 29 in a leap year.

## Behaviour

- **A round's state** is the state of its course (round → tee → course).
- **A course's state** is the text saved on the course if there is any. It may be a
  two-letter code or a full name in any case ("MA", "Nebraska"); both are understood.
  Text that is not a US state means "no off-season".
- **Filling in a missing state.** When a course has no state saved and at least one
  green with coordinates, the app looks the state up from the centre of its greens
  using the phone's built-in address lookup (the one ZIP search uses), and saves it on
  the course. This happens **when the course is added** (imported from search, or
  created by hand with the state field left blank), as the last step of saving it; it
  waits 3 seconds at most and the course is saved either way. As a safety net, History
  also does it for every course with a round, and round detail for its own course,
  **in the background after the screen is shown**: no screen that shows rounds waits
  on a lookup. When a state is saved, History and round detail re-evaluate on their own.
  A state typed in the create-course wizard is never overwritten.
- **Which answers are saved.** A recognised US state (or District of Columbia, which
  has no off-season), or a place outside the United States (saved as its province or
  country, so it is not looked up again). A United States answer that is not a state,
  or no answer for the point, is not saved and is tried again another time.
- **When the lookup fails** (no connection, an error, no answer within 3 seconds):
  nothing is saved, the course has no off-season for now, and the app tries again the
  next time History or that round is opened. After one failure the app stops trying
  the remaining courses for that pass.
- **Until a state is saved**, rounds at that course count. All screens read only saved
  states, so they always agree with each other.
- **The rule.** A round does not count when its local start date falls inside the
  off-season of its course's state, unless the per-round switch says otherwise. Unknown
  state, no tee, or a year-round state: the round counts.
- **Per-round switch** is unchanged: it overrides either way, and setting it back to
  what the state's dates give clears the override.

## What Eric sees

- **History handicap card:** the "Off-season: …" line and pencil are gone. The card is
  as it was before 2026-12-21.
- **Round cards:** unchanged. An off-season round still reads "Nov 22, 2026 · Off-season".
- **Round detail:** under the "Counts toward handicap" switch, a round that is off
  because of the dates shows where the dates come from:
  `Off-season in Massachusetts: Nov 15 – Mar 31`
  (`Off-season in northern Nevada: Dec 1 – Mar 14`,
  `Off-season in Kansas: Jan 1 – end of Feb`).
- **His data on first run:** the Nov 22, 2026 round at Kettle Brook (Massachusetts)
  becomes an off-season round. Nine of his eleven courses have no state saved; all
  eleven have green coordinates.

## Approaches

1. **Phone's address lookup, saved on the course (chosen).** Accurate at state borders
   (Connecticut National sits a few miles from two of them), no new data in the app,
   uses the existing `courses.state` column so there is no database change. Costs a
   network call per course, once.
2. **Built-in state outlines, no network.** Works offline and is fully deterministic,
   but needs boundary data and point-in-polygon code, and simplified outlines get
   border courses wrong.
3. **Ask for the state when a course is added.** Simple, but it is the manual step
   Eric asked to remove, and nine existing courses would need filling in by hand.

Eric approved approach 1 on 2026-12-22.

## Left to the builder

- Names and file layout of the schedule table, the lookup interface, and the resolver.
- How the History and round-detail view models obtain the rule for a round, provided
  all handicap numbers still come from one place.
- Removing the now-unused off-season preference keys from `AppPreferences` (old values
  left in SharedPreferences are harmless).

## My calls (not Eric's)

- The 37.5°N line for Nevada and Utah.
- Unlisted places, including District of Columbia, have no off-season.
- A Nevada or Utah course with a typed state but no coordinates has no off-season.
- New-round setup does not look anything up, so an index snapshotted at round start
  can include a round whose course has not been resolved yet (only possible when the
  lookup failed at the time the course was added).
- Looking the state up when a course is added was requested by Eric on 2026-12-22,
  after the first version left it to the next time History opened.
- Lookups moved to the background, and only trusted answers are saved, after the
  independent review (2026-12-22): the first version waited on lookups before showing
  History and saved whatever the lookup returned.
- The lookup asks for English names so the saved state reads the same whatever the
  phone's language.
