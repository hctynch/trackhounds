# Logic review and user-flow notes

The original project was written quickly and never fully fleshed out, so version 3 treats the scoring
logic and the user flows as things to **verify**, not assume. This is the working document for that
review (iteration 6 in [CONVERSION_PLAN.md](CONVERSION_PLAN.md)). Keep it current: when a question is
answered, record the answer here and fix the code; when a defect is fixed, move it to "Fixed".

Reviewed on 2026-09-10 against `trackhounds/src/main/java/.../Service/DogService.java`,
`Entity/DailyScore.java`, `Service/HuntService.java`, the controllers and the tests in
`DogServiceTest.java`, which are the only written specification of the rules.

## 1. How scoring works today (as implemented)

- A **cross** is entered with a day, a start time, a cross time, a judge and the dogs in crossing order.
  The server proposes points for each dog as `firstDogPoints - position * pointStep` (35, 30, 25, ...), both set per hunt,
  never below zero; with **pack scoring** (a hunt setting) never below the hunt's minimum, normally 15, so every dog
  after the 15-point place also gets 15. The judge can overwrite any value. The points sent to the server are what is stored.
- A cross is stored as a row of its own (day, time, judge) and each dog's score carries the cross's id and the
  dog's place in it, so a cross can be listed, corrected and deleted as a whole.
- Each dog has one `DailyScore` per hunt day. A day's crosses are placed in **time buckets** of
  `huntInterval` minutes (the hunt's scoring interval) counted from the day's start time (`bucket = minutesSinceStart / interval`).
  Within one bucket only the dog's **highest** cross counts (`HighestScore`); the others are stored but
  marked `counted = false`. With `interval = 0` every cross counts.
- **Speed and drive** for a day (`dailyScore`) is the sum of the counted crosses of that day.
- **Endurance** adds 10 % of the day's speed and drive per day number (day 1 adds 10 %, day 2 20 %,
  day 3 30 %, day 4 40 %), exactly: half points and tenths are kept (455 on day 1 earns 45.5).
- **Hunting** and **trailing** scores are single entries: a judge gives one dog points at a time on a day
  (`CategoryScore`). There is no crossing order and no ladder. Every entry counts in full, whatever its time:
  the scoring interval is a rule of crosses only. Endurance is not taken on them.
- A dog's overall **points**, its grand total, is the sum over days of speed and drive plus endurance, plus
  its hunting and trailing points. A **day** is still ranked by its speed and drive alone; the day's total
  shown beside it is everything the dog earned that day.
- **Ties** in a ranking are broken by the dog's last crossing, whether or not that crossing counted: the
  later day first, then the later time of day. If the tied dogs were in the same last crossing, the dog that
  crossed ahead in it is placed higher, and if even that is equal the lower dog number is listed first
  (`DogService.RANKING`, `TieBreakTest`).
- **Dual stake** hunts award two parallel point ladders in one cross: all-age dogs count down from the
  first-dog points among themselves and derby dogs among themselves (`DogService.getCrossInfo`).
- Dogs take their stake from the hunt's **number ranges** when registered through the UI; the stake is
  stored on the dog. When the ranges are changed afterwards, every registered dog takes the stake of its
  number again and the saved crosses are scored again for the new stakes, typed-in points excepted
  (`StakeChangeService`, Q41 to Q43).
- A **scratch** records the dog, the day, the time, the judge and a reason and sets `dog.scratched = true`. The dog keeps what it scored each day and stays in the ranking of each day, but its totals for the hunt are 0 and it is not placed in the final standings. What it earned stays on record, so deleting the scratch restores it.

## 2. Decisions taken (answered by the author on 2026-09-10)

| # | Decision | Implemented as |
| - | -------- | -------------- |
| Q1 | The **scoring interval** (minutes) and the **point step** (points between dogs in a cross) are two different hunt settings. Only a dog's highest cross within each interval, counted from the day's start time, is scored. The point step is normally 5 but is set per hunt. | `HuntEntity.huntInterval` is the scoring interval in minutes and `HuntEntity.pointStep` (default 5) the point step. The server buckets crosses with the hunt's interval and ignores the value sent with a cross (it is only used when no hunt exists, in unit tests). The hunt form has both fields; the score entry page prefills the point step from the hunt and shows the scoring interval. |
| Q4 | A **scratch** flags the dog; the dog keeps its points and stays in the standings, and every report indicates that the dog was scratched. | Replaced on 2026-11-30 by Q34: a scratched dog has 0 for the totals of the hunt and is not placed. The badge and the "(scratched)" mark on the daily sheets stay. |
| Q2 | Endurance is 10 % of the day's speed and drive **per day number** (day 3 adds 30 %). | As coded and tested. Since 2026-11-30 exactly, with the half points kept (Q33). |
| Q3 | Ties are broken in favour of the **later** last cross. | As coded and tested; made precise on 2026-11-30 by Q31 and Q32. |
| Q5 | A scratch **records the day** it happened on. | `Scratch.day` (default 1 for existing rows), validated against the hunt's day count; day selector on the scratch sheet and a Day column on the sheet and the scratch report. |
| Q6 | Hunts have **1 to 4 days, set per hunt**. | `HuntEntity.huntDays` (default 4); the hunt form has a day selector and every day list (dashboard, score entry, scores, scratch sheet, report options) only offers those days. |
| Q7 | A cross can have **more than seven dogs**; rows are added as needed. | Score entry starts with seven rows and has an "Add dog" button; the keyboard map grows with the rows. |
| Q8 | Changing the hunt's number ranges does **not** re-derive registered dogs' stakes. | Replaced on 2026-12-01 by Q41: the dogs follow the ranges and their crosses are scored again. |
| Q9 | A dog that is not registered is shown with an explicit message and two choices: **register it on the spot** or **skip it**. | Score entry shows "Dog N is not registered" with "Register dog N" (a small dialog; the stake is pre-filled from the number ranges) and "Skip" (the row is excluded from the cross; the other dogs keep their places). The server still rejects unknown dogs, so a skipped row is never sent. |
| Q10 | A day's start time **can be changed** and the day's crosses are re-sorted into intervals. | "Change" next to the start time opens a dialog; `PUT /dogs/day/{day}` re-buckets every cross of the day (`DailyScore.rebucket`) and recalculates points. The new time cannot be later than the day's first cross. |
| Q11 | The **first-dog points** are set per hunt. | `HuntEntity.firstDogPoints` (default 35); the hunt form has the field and score entry prefills it. |
| Q12 | Scores are **not edited in place**; delete and re-enter. | Replaced on 2026-11-24 by Q18: a cross is corrected as a whole. |
| Q13 | The judge **member PIN** is a reference number only. | Kept as an optional field. |
| Q14 | Scratch reasons are a **fixed list plus "Other"** with free text. | `SCRATCH_REASONS` in `frontend/src/lib/hunt.js`: injured, withdrawn by owner, not found, disqualified, other. Adjust the list there. |
| Q15 | Dog numbers are **combinations of digits** and leading zeros are significant: "0" and "00" are two different dogs. | The dog number is a text key (digits only, up to six). Numbers order by value, then by length ("0", "00", "1", "01"). Every screen sends and shows numbers as text. Databases from the release candidates are upgraded on first start (see F18). |

Also confirmed: **dual stake** hunts must score all-age and derby dogs separately within one cross. That is
what `getCrossInfo` does (two point ladders); it stays and is covered by `testGetCrossInfo`.

### From the first test hunt (2026-11-24, [FIRST_NOTES.md](FIRST_NOTES.md))

| # | Decision | Implemented as |
| - | -------- | -------------- |
| Q16 | **Pack scoring** is an option chosen when the hunt is set up: points count down from 35 to 15 and every dog after the 15-point place also receives 15. | `HuntEntity.packScoring` and `packMinimumPoints` (default 15). `DogService.ladderPoints` is the one formula, `max(lowest, firstDogPoints - pointStep * position)`, with `lowest` the pack minimum or 0. The hunt form explains the choice with the hunt's own numbers. |
| Q17 | A time may be typed **without the colon**: 0600, 1300. | `parseTime` on the page (`lib/time.js`) and on the server (`DogService.parseTime`): with digits only, the last two are the minutes. |
| Q18 | The scores of one crossing are shown **together**, and a crossing can be **opened and corrected**. | `CrossEntity` (table `crosses`), `Score.crossId` and `crossPosition`. `DogService.updateCross` replaces the scores of a cross under the same id after the same checks as a new cross; `deleteCross` removes it whole. View scores groups by cross. |
| Q19 | The operator sees **the last cross they entered**, not the day's latest cross by time. | Cross ids grow in the order of entry; the score entry page lists the three highest. A corrected cross keeps its id, so correcting an old cross does not move it to the top. |
| Q20 | **Special awards** (Best Mouth, Classiest Hound) are entered for specific dogs and printed. | `Award` (title, dog number, notes), free-text title. The same title can go to several dogs but not twice to one. Printed on the Special awards sheet and the hunt summary. |

The notes left several points open. They were built on an assumption first and then put to the author,
who answered all of them on 2026-11-24:

| # | Decision | Implemented as |
| - | -------- | -------------- |
| Q21 | The pack **minimum is a hunt setting**, 15 unless the hunt changes it. | `HuntEntity.packMinimumPoints`, shown on the hunt form when pack scoring is chosen. As built. |
| Q22 | In a **dual** hunt with pack scoring, all age and derby each count down to the minimum on their **own ladder**. | `DogService.getCrossInfo`: one place counter per stake. As built. |
| Q23 | Pack scoring changes **only the points of a cross**. The scoring interval, the highest cross per interval and endurance are the same as under standard scoring. | Nothing but `ladderPoints` reads the setting. As built. |
| Q24 | Without pack scoring, the **eighth dog** of a cross and every dog after it gets **0** and is still recorded. | `ladderPoints` with a lowest of 0. As built. |
| Q25 | When a dog is **taken out of a saved cross**, the dogs behind it **move up a place**; points a judge typed in by hand stay as typed. | Score entry in edit mode: proposed points follow the dogs as they stand, typed-in points are kept (`autoPoints`, `customPoints`). As built. |
| Q26 | **Enter skips the points boxes**: time, judge, then down the dog numbers. Tab and the arrow keys reach the points. | `ScoreEntry.enterTarget`. As built. |
| Q27 | A cross is corrected or deleted **as a whole**; there is no delete button per dog. | View scores has Edit and Delete on the cross only. As built. |
| Q28 | "The last cross entered" is the **last three crosses typed in, on any day**, newest first. | Score entry, `lastEntered`. As built. |
| Q29 | Special awards print in **four places**: their own sheet, the hunt summary, next to the dog on the final standings, and as a column the report builder can place on any dog sheet. | All four are built. The `dogs` dataset has an `awards` column (a dog's award titles on one line); Overall speed and drive and Top dogs overall carry it after the name with `whenFilled`, which leaves the column out while no dog on the sheet has an award. |
| Q30 | President and Master of Hounds print on the **hunt summary only**; the location prints on every sheet. | `HuntSummaryReport` facts; `ReportGenerator` header. As built. |

### Tie-break, confirmed 2026-11-30

The author came back with confirmation of the rule: dogs with the same score are placed by the last
crossing of the day. Two points of detail were asked and answered the same day.

| # | Decision | Implemented as |
| - | -------- | -------------- |
| Q31 | A tie is broken by the dog's **very last crossing**, counted or not. Dog A crosses at 10:02 (counted) and 10:08 (not counted, a higher cross in the same interval); dog B's last cross is 10:05; with the same score, **A** is placed first because it was still crossing at 10:08. | `DailyScore.lastCross` and `associatedPoints` are taken from every crossing of the day, not only the counted ones (`recount`). Over the whole hunt the later day wins before the later time. `V3__tie_break_by_last_crossing.sql` brings the stored values of existing hunts in line. |
| Q32 | When tied dogs were in the **same last crossing**, the dog that **crossed ahead** in it (more points from it) is placed higher. If that is equal too, the lower dog number is listed first; places are not shared. | `DogService.RANKING`, the one comparator behind all four rankings (one day or the whole hunt, every dog or one stake). |

### From the hunt's printed sheets, 2026-11-30

The author sent the three sheets printed at every hunt (Top 40 Grand Total Points, Daily Score Sheet,
Rank by Speed and Drive only). Besides the sheets themselves they showed two places where the hunt
scores differently from what was built; those and the layout questions were asked and answered the
same day. The figures of the sheets are reproduced by `PrintedSheetTest`.

| # | Decision | Implemented as |
| - | -------- | -------------- |
| Q33 | Endurance **keeps its half points**: 455 on day 1 earns 45.5, and a grand total can end in .5. (It was cut to whole points per day, F4.) | Totals are added in tenths of a point and divided once (`DogService.enduranceTenths`, `pointsFromTenths`), so equal totals are exactly equal. `dogs.points` is a decimal column. Numbers are sent and printed whole when they are whole (146) and with the fraction when not (45.5). `V4` works out the points of existing hunts again. |
| Q34 | A **scratched dog keeps its daily scores, but its totals for the hunt are 0 and it is not placed** in the final standings. The ranking of a day still lists it. Replaces Q4. | `DogEntity.standingPoints()` is 0 for a scratched dog while `points` keeps what it earned, so deleting the scratch restores the dog. Whole-hunt rankings use the standing; in the report dataset the speed and drive total, endurance total and grand total are 0 and `place` is empty. A place in the final standings goes to dogs with points. |
| Q35 | **Hunting and trailing are placeholders for now.** The rules are not known yet; the Daily score sheet prints the columns for every hunt, reading 0. | Replaced on 2026-12-01 by Q39 and Q40: they are entered and scored. The columns kept their names. |
| Q36 | The **Grand total points** sheet (GTP is a dog's total after everything is added up) is the old "Top dogs overall" brought in line with the printed one: top 40 unless changed, the special awards listed under the placings, the judges at the end, President and Master of Hounds in the header. This is where the officials print besides the hunt summary (Q30), and the awards are rows here rather than a column (Q29). | Built-in `top-dogs-overall` with `defaults`, `showOfficials`, `appendAwards` and `appendJudges`; the same four options are in the report builder for custom sheets. Only placed dogs are listed. |
| Q37 | A dog's **owner has a town and a state**, printed on the Grand total points sheet. The sheet's ID number and the hunt's grade are not wanted. | `DogEntity.ownerTown` and `ownerState` (`V4`); Add dogs (also for the owner typed at the top), Edit dog, the CSV import and its template; `ownerLocation` in the datasets. |
| Q38 | The **scratch reasons stay as they are** (not the sheet's codes W, WM, FTA, L, B). The Scratch column prints the reason in words with the day and the time: "Injured (3) 06:25". | `ReportDatasetService.scratchText`. |

### Hunting and trailing, and correcting the stakes, 2026-12-01

The author came with two things. The hunting and trailing scores are known now: single entries the scorer
types for a dog, with a points box, the judge who gave them and a time, for both categories, possibly on one
page with a switch between the two. And the stake ranges set at the start of a hunt must be correctable
after the hunt has started, with the program going back over the dogs' stakes and the scoring of every cross
those dogs are in. Four points of detail were asked and answered the same day.

| # | Decision | Implemented as |
| - | -------- | -------------- |
| Q39 | Hunting and trailing points **count in the grand total**, and **endurance stays on speed and drive only**. | `DogService.calculateTotalPoints` adds the dog's hunting and trailing points to its days; `enduranceTenths` is untouched. On the Daily score sheet `huntingDay*`, `trailingDay*` and their totals are real figures, and `total` is the four totals added. |
| Q40 | **Every entry counts**, also two hunting scores of one dog inside one scoring interval. The time is kept for the record. | `CategoryScore` has no counted flag and no interval; a day's figure is the sum of its entries (`CategoryPoints`). The time is not checked against the day's start time. |
| Q41 | When the number ranges are changed, **every registered dog follows the new ranges**: a stake that was picked by hand for a dog is overwritten by the stake of its number. Replaces Q8. | `StakeChangeService`, called by `HuntService.editHunt` before the hunt takes its new values. `HuntEntity.stakeForNumber` is the rule of the ranges on the server (the same as `stakeForNumber` in `lib/hunt.js`). Nothing moves when the ranges are saved unchanged. |
| Q42 | In a cross that is scored again, **points a judge typed in by hand stay as typed**; the crosses that hold such a figure are listed so they can be checked. | A cross stores only the points, so typed-in is read off them: a figure equal to what the scoring proposed under the old stakes was proposed and follows the new stakes, any other figure stays. Kept figures that differ from the new proposal are returned as `kept`, shown before saving and listed on Edit hunt afterwards with a link to each cross. |

How the correction of the stakes works, for reference:

- The page asks first. **Edit hunt → Save changes** sends the hunt to `POST /hunt/stake-change`, which
  answers what saving would change without changing anything: the dogs that move, the crosses that are
  scored again with each dog's points before and after, and the typed-in figures that are kept. With
  nothing in the answer the hunt is saved at once.
- On **Change stakes and save** the page first saves a backup named `trackhounds-before-stake-change-<time>.db`
  (`POST /data/backups?label=…`), then saves the hunt (`PUT /hunt`), which applies the change in one
  transaction. Restoring that backup puts the hunt back exactly as it was.
- Only a **dual** hunt has points that depend on the stake (two ladders in one cross). In a hunt of one
  stake the dogs change stake and no cross changes.
- A dog that changes ladder moves the dogs behind it up or down on both ladders, so a cross is compared
  as a whole: what the scoring proposed for its dogs under the old stakes, and under the new ones.
- After the points, each affected dog's day is counted again (which cross of an interval is the highest,
  the day's speed and drive, the points that break a tie) and its total is worked out again.

## 3. Questions still open

The four rule questions of 2026-12-01 are answered (Q39 to Q42). What follows was **built on an assumption**
on the same day. The list was put to the author with the summary of the work; the answer was that it looked
good and to release it, without a word on any single point. They stand as built, and each is easy to change.

| # | Assumption | Where |
| - | ---------- | ----- |
| A1 | The **tie-break is unchanged**: dogs on the same points are placed by their last *crossing*. The time of a hunting or trailing score is not a crossing, and a dog with points but no crossing comes after a dog on the same points that crossed. | `DogService.RANKING`, `rankOverall`. |
| A2 | A **day is ranked by speed and drive only**, as the hunt's own sheet is called. The day's total beside it includes that day's hunting and trailing, so the days add up to the grand total. A dog with a hunting score but no cross on a day is not listed for that day. | `DogService.getDogScoresByDay`, `ReportDatasetService.dogRows` (`dayTotal`, `totalDay*`). |
| A3 | Hunting and trailing points are **whole numbers, 0 or more**, and a dog can be given **any number of scores** a day. | `CategoryScoreService.apply`. |
| A4 | A **scratched dog** keeps its hunting and trailing of each day on the sheet and has 0 for their totals, like its other totals (Q34). It can still be given a score. | `ReportDatasetService.dogRows`. |
| A5 | **Changing the stake of the hunt itself** (to or from dual) scores the saved crosses again as well: making a hunt dual puts its mixed crosses on two ladders, making it one stake puts them on one. No dog changes stake by that alone. | `StakeChangeService.work` (`huntStakeChanged`). |
| A6 | Crosses are scored again on **the ladder the hunt had before the change** (first-dog points, point step, pack minimum). Changing those settings, even in the same save, still does not alter saved crosses. A cross that was saved with other first-dog points than the hunt's therefore looks typed in from end to end: it is kept and listed. | `StakeChangeService.work`. |
| A7 | A dog whose **number is below the first range** keeps its stake when the ranges change: the ranges say nothing about it. | `HuntEntity.stakeForNumber`. |
| A8 | Changing **one dog's stake by hand** on Edit dog does not score its crosses again; only a change of the ranges or of the hunt's stake does. | `DogService.editDog`. See section 5. |

From 2026-12-03 (bench show awards, and a hunt from one computer to another). The author asked for
Best in Show and Best Opposite Sex beside the two awards already offered, and for the export made
friendlier: one person saves the hunt straight to a flash drive, another imports it. How that works
was left to the build; these are its choices. They were listed to the author with the summary of the
work, who tried the export with a flash drive and said everything looked good, without a word on any
single point. They stand as built.

| # | Assumption | Where |
| - | ---------- | ----- |
| A9 | **Importing opens the file** as the current hunt, after the dialog has shown what is in it; the hunt that was open goes to past hunts. A file can also be kept in past hunts without opening. Two computers are never merged: the file replaces what is open. | `DataService.replaceCurrent`, `ImportHuntDialog`. |
| A10 | A hunt file written by a **newer TrackHounds is refused** until the computer is updated, rather than opened and shown by older rules. | `DatabaseMigration.isNewer`, `DataService.prepare`. |
| A11 | Export writes to the folder **`TrackHounds` on the drive**, as `<hunt title> <date> <time>.db`, never over an earlier file. Only drives Windows calls **removable** are listed. | `DataService.exportTo`, `FlashDrives`. |
| A12 | The same hunt with **fewer scores in the file** than are open is called an older copy. Only crosses are counted for this, so a file that differs in hunting and trailing scores alone is not noticed. | `ImportHuntDialog` (`olderCopy`). |

## 4. Fixed in iteration 6 so far

| # | Defect | Fix |
| - | ------ | --- |
| F1 | `editDog` validated the **existing** dog's name instead of the submitted one, so a dog could be renamed to an empty string. | Validates the submitted name; owner is required too, as in the UI. |
| F2 | `createDogs` accepted the same number twice in one batch; the second silently overwrote the first. | Duplicate numbers in a batch are rejected with a per-row error. |
| F3 | `createScore` silently **dropped** dogs that were not registered, so a mistyped number lost a score without anyone noticing. Duplicated numbers in one cross created two scores. | Unknown and duplicated dog numbers are rejected with per-row errors; nothing is saved. |
| F4 | Overall points summed fractional endurance and truncated once, while the daily sheets truncate per day, so the overall total could differ by one point from the sum of the daily sheets. | Endurance is `speedAndDrive * day / 10` in whole points on both server and UI; the by-day results now carry `endurance` and `dayTotal` so the UI no longer recomputes them. |
| F5 | Buckets were computed from the start time **sent with each cross**, while the day's stored start time (set by the first cross) was ignored, so changing the field later put crosses in inconsistent buckets. | The day's stored start time is authoritative; the field is read-only in the UI once the day has started. |
| F6 | Deleting a scratch left the dog flagged as scratched. | Deleting the last scratch of a dog clears the flag. |
| F7 | `Score.equals` compared boxed `Long` ids with `==` (wrong above 127); `DogEntity.hashCode` used the mutable score list and disagreed with `equals`; `JudgeEntity.equals` threw on a missing PIN and had no `hashCode`. | Identity-based `equals`/`hashCode` on the key fields only. |
| F8 | `getCrossInfo` checked `stakeRange` twice instead of `stakeTypeRange`. | Checks both arrays. |
| F9 | One number served as both the point step and the scoring interval (Q1). | Separate `pointStep` on the hunt; buckets always use the hunt's interval. |
| F10 | Scratched dogs were indistinguishable in standings and reports (Q4). | `scratched` flag in every result; badges in the UI and "(scratched)" on printed sheets. |
| F11 | The day count, first-dog points and scratch day were hard-coded or missing (Q5, Q6, Q11). | Hunt settings `huntDays` and `firstDogPoints`; `Scratch.day`; every day list follows the hunt. |
| F12 | A wrong day start time could not be corrected (Q10). | `changeStartTime` re-buckets the day and recalculates points; dialog on the score entry page. |
| F13 | Unknown dogs in a cross had no path but "fix the number" (Q9); crosses were limited to seven rows (Q7). | Register-on-the-spot dialog and Skip on the row; rows can be added. |
| F14 | `GET /dogs` and `GET /dogs/{n}` recalculated and **saved** points on every read. | Reads are pure; points are maintained when scores change (cross saved, score deleted, start time changed). |
| F15 | Daily scores were addressed by list position (`scores.get(day - 1)`), so scoring day 4 first created empty filler days 1-3. | `DogEntity.dailyScoreFor(day)`; one `DailyScore` per scored day, in any order. |
| F16 | Judge number 0 was accepted by the server. | Must be greater than 0. |
| F17 | `Score` was reachable from two join tables (`time_bucket_score`, `highest_score`) and deleting a dog only worked because SQLite has no foreign keys here. | Scores are owned by their `DailyScore`; the scoring interval and the counted flag live on the score. `getTimeBucketScores()`/`getHighestScores()` remain as read-only views. |
| F18 | Dog numbers were integers (Q15) and the schema had no migration path. | `LegacySchemaMigration` runs before Hibernate on start-up: backs the database up to `backups/`, moves the score links onto the scores, drops the join tables and rebuilds the four dog-number columns with text affinity (SQLite would coerce "00" to 0 in an integer column). Covered by `LegacySchemaMigrationTest` against a copy of the release-candidate schema. |
| F19 | A dog's number could not be corrected once it had scores; the only way was delete and re-enter everything. | `PUT /dogs/{number}/number` rewrites the key in place across `dogs`, `daily_score`, `score` and `scratch` in one transaction (score and scratch ids are kept). The Edit dog page exposes it. |
| F20 | No sheet said what each judge had recorded, and there was no front page for the hunt's paperwork. | `ReportService`: `GET /reports/judges` (crosses and dog placings per judge per day, scratches recorded) and `GET /reports/hunt-summary` (settings, entries, each day, top five placings per stake, scratches). A "cross" is one judge's entry at one time on one day. |
| F21 | On score entry the proposed points of a row were frozen by the first answer from the server: retyping a number, or in a dual hunt typing a dog of the other stake over it, kept the old points, and changing First dog points did nothing for rows already filled. | The page keeps proposed points and typed-in points apart (`autoPoints`, `customPoints`); emptying a points box goes back to the proposal. |
| F22 | `getCrossInfo` proposed negative points from the eighth dog on (35 - 5 × 8), which `createScore` then refused. | `ladderPoints` never goes below zero (or the pack minimum). |
| F23 | A cross typed and saved from the keyboard faster than the proposal came back was saved with the page's own estimate, which is wrong in a dual hunt. Server messages per dog (`dogNumbers2`) were shown on the wrong row when a row above was empty or skipped. | The save asks for a fresh proposal for exactly the dogs being saved, and row messages are mapped back to the rows they belong to. |
| F24 | A dog whose only cross of a day was deleted kept an empty daily score and was still listed as scored that day (a place and 0 points on the daily sheets). | `getDogScoresByDay` skips a day without crosses. |
| F25 | Crosses were counted as distinct (day, judge, time), so two crosses by one judge in the same minute counted once. | Counted by cross id (`ReportService.crossKey`). |
| F26 | The tie-break looked only at a dog's last **counted** crossing, so a dog whose last crossing of the day did not count (a higher cross in the same interval) lost ties it should have won (Q31). | The last crossing of the day, counted or not; existing hunts are refreshed by `V3`. |
| F27 | In the whole-hunt ranking a day left without crossings (its cross was deleted, or moved to another day) still counted as a day the dog had crossed on, at 00:00, and won ties on "later day". | A day without crossings is skipped when the last crossing of the hunt is looked up. |
| F28 | Dogs that were equal on everything (same points, same last crossing time, same points in it) came out in whatever order the database returned them, so two prints could differ. | The lower dog number is listed first. |
| F29 | The ranking rule was written out four times in `DogService` (day, day and stake, whole hunt, stake), each with its own copy of the tie-break, including a comparison of scoring intervals that could never decide anything the time did not. | One comparator, `DogService.RANKING`, and two ranking methods (`rankDay`, `rankOverall`). About 200 lines fewer. |
| F30 | Endurance was cut to whole points per day, so totals were up to a point or two below the hunt's own sheets (Q33). A scratched dog kept its place in the final standings (Q34). | See Q33 and Q34. |
| F31 | The number of dogs on a ranking sheet could not be left open: an emptied box fell back to 10. | Emptied, the sheet lists every dog; a sheet can also carry its own starting number (`defaults`). |
| F32 | Hunting and trailing could not be entered; their columns read 0 (Q35). | `CategoryScore` with its own page, endpoints and sheet; the points are in the grand total (Q39, Q40). Schema version 5. |
| F33 | A wrong number range could only be put right dog by dog on Edit dog, and the crosses those dogs were in kept the points of the wrong ladder: every one had to be opened and re-saved. | Changing the ranges moves the dogs and scores the crosses again (Q41, Q42), after showing what changes and saving a backup. |
| F34 | Taking a hunt to another computer took a Save window that had to be steered to the drive and gave no word when it was done, and on the other side a choice between Restore from a file and Import a hunt file, the second needing an Open after it. | Export lists the flash drives and saves onto one; Import lists the hunt files on the drive, shows what is in the chosen one, and opens it (A9, A11). |
| F35 | A hunt file written by a newer TrackHounds was opened without a warning and shown by the older rules. | Refused on import, open and restore, with a message to update (A10). Start-up on a newer database is still not caught. |
| F36 | Opening a hunt archived the current one before the file was looked at, so a file that was refused left a needless copy in past hunts; and a restore on a new installation left a safety copy of the empty database, listed as an unreadable file. | The file is checked first; with no hunt open nothing is put away. |

## 5. Still to do (defects and rough edges that do not need a rules decision)

- `GET /dogs/day/{day}` answers `400` when the day has no start time yet; `404` or an empty value is the
  honest answer.
- Two routes do similar things with different shapes: `/dogs/scores/{day}` (raw scores) and
  `/dogs/scores/day/{day}` (per-dog summaries). Rename for clarity when the API is next touched.
- `Days` has no link to the hunt; `Score.day` duplicates `DailyScore.day`. Fine for one hunt at a time,
  a problem for multiple hunts (iteration 7).
- There is no way to edit a scratch (delete it and record it again). A score is corrected by editing its cross (Q18).
- A dog's stake changed by hand on **Edit dog** leaves the crosses the dog is in as they were scored (A8). In a
  dual hunt they would have to be opened and saved again. The scoring-again of `StakeChangeService` could be
  run for that dog's crosses, with the same question first; not asked for yet.
- A hunting or trailing score is not checked against the day's start time or the hunt's hours, and nothing stops
  the same score from being entered twice; the page only points out that the dog already has one that day.
- The special awards are listed by name on every sheet; the hunt's own sheet lists them in an order of its
  own (Dual, Combo, Best Mouth, Classy Hound). An order field on the award would be needed to follow it.
- "Overall speed and drive" shows speed and drive totals in the order of the grand total placings, not
  ranked by speed and drive itself.
- `DELETE /dogs/{number}/scores/{id}` (one score) is no longer used by the UI; drop it or keep it for scripts when the
  API is next tidied.
- `Score` still carries its own copy of the day, time and judge next to `crosses`. They are written together and cannot
  drift today, but one of the two should go.
- `GET /dogs/{number}` answers `400` for an unknown dog; `404` would be the honest answer.

## 6. User-flow notes (to smooth out)

- **First run**: done. The dashboard shows a "Getting this hunt ready" checklist (hunt → judges → dogs →
  first cross) with the counts and a link to the next step, until every step is done.
- **Creating a new hunt wipes everything.** Done: "New hunt" now asks for confirmation naming the current
  hunt before leaving the dashboard, and the create page repeats the warning. Keeping old hunts readable
  is iteration 7 (export / multiple hunts).
- **Score entry**: done. The judge number is kept between crosses and the cross time warns when it is earlier
  than that judge's last cross, or when that judge already has a cross at that time. Since 2026-11-24: times are
  typed with or without the colon, Enter moves forward through the cross (time, judge, dog numbers, Save), and the
  list under the form is the last three crosses **entered** (any day, newest first, uncounted scores greyed) with
  an Edit link on each.
- **Correcting a cross**: done (2026-11-24). View scores groups the scores under their cross; Edit opens the cross
  on the score entry page as it was saved, and saving replaces it. Delete removes the whole cross.
- **Long lists** (2026-11-30): done. With a full hunt in it (688 crosses) View scores drew every cross at once,
  4,140 table rows, and typing in its search froze the page. It now shows one day, 50 crosses to a page, opening on
  the latest day that has crosses; the Day list says how many crosses each day has, the dog and judge filters look
  through the whole chosen day, and Edit comes back to the same day, page and filters. The dog list shows 100 dogs
  to a page with the same rules. The printed sheets are not paged: paper has to carry everything.
- **Hunting and trailing** (2026-12-01): done. One page under Scores for both, with a switch at the top of the form:
  day, time, judge, dog and points, Enter from box to box and saving from the points, the judge kept for the next
  score. The scores of the chosen category and day are listed beside the form, the last one entered on top, each
  with a pencil (the score opens in the form, the category included) and a bin. The page names the dog and the
  judge as their numbers are typed and says when the dog already has a score in that category that day.
- **Correcting the number ranges** (2026-12-01): done. Edit hunt shows which dogs move and which crosses are scored
  again before anything is saved, writes a backup, and afterwards lists the typed-in figures that were kept, with a
  link to each cross; the list stays until it is dismissed.
- **A hunt from one computer to another** (2026-12-03): done. Export on Home and Backups saves the hunt onto a
  plugged-in flash drive in one click; Import, on Home of a computer without a hunt and on Backups, lists the hunt
  files on the drive, shows the chosen one beside what is open, and opens it with the open hunt kept in past hunts.
- **Special awards**: done (2026-11-24). The Awards page takes the award's name and the dog's number; printed on
  the Special awards sheet and the hunt summary. Since 2026-12-03 four names are one click each: Best Mouth,
  Classiest Hound and, for after the bench shows, Best in Show and Best Opposite Sex.
- **Unknown dog in a cross**: now blocked (F3). If that is too strict at a real hunt (Q9), offer
  "register dog N now" inline.
- **Scratch sheet**: no day (Q5); the reason is free text while hunts probably use a fixed set of
  reasons (injured, withdrawn, not found); the dog's name is copied at scratch time and not shown as
  scratched anywhere else in the UI.
- **Reports**: done. Scratched dogs are marked on every sheet (F10) and the Scratches report lists them;
  the Judge summary shows crosses and dog placings per judge and day; the Hunt summary is the one-page
  front sheet (F20). Day columns follow the hunt's day count (Q6).
- **Stakes in a dual hunt** (2026-09-12): done. All age and derby are two competitions, so the dashboard
  offers "Both stakes / All age / Derby" views of the standings (per-stake rankings from the server) and
  tags every dog with its stake when both are listed together; the score list shows the dog's name and
  stake and can be filtered by stake; the "All dogs" rankings sheets add a Stake column. In a single-stake
  hunt the tag appears only on a dog whose stake differs from the hunt's (registered outside the ranges).
- **Judges**: the member PIN is kept as a reference only (Q13); the dialog says so.
- **Dogs**: done. Add dogs has Import CSV (`number, name, stake, sire, dam, owner`, header optional,
  unreadable rows listed and skipped, rows land in the table for checking before saving) and a per-row
  owner; Edit dog can change the number (F19).
- **Quick start**: the Docs page opens with the whole hunt in order (before, each day, end of hunt) and a
  "Fixing mistakes" list; the same guide is `docs/QUICK_START.md` with screenshots, linked from the README
  and from the Home checklist.
