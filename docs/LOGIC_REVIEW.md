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
- Each dog has one `DailyScore` per hunt day. Which of the day's crosses count is the hunt's **time
  scoring**: by blocks or by intervals (`HuntEntity.intervalScoring`), with the hunt's minutes
  (`huntInterval`). The crosses that do not count are stored but marked `counted = false`. With 0
  minutes every cross counts, either way.
  - **Blocks** (what the program has always done): a day's crosses are placed in blocks of the hunt's
    minutes counted from the day's start time (`block = minutesSinceStart / minutes`, `Score.timeBucket`).
    Within one block only the dog's **highest** cross counts, and of two equal ones the later (Q55).
  - **Intervals**: the dog keeps one cross in any stretch of the hunt's minutes, wherever it falls, so
    two kept crosses are at least the minutes apart, and the crosses kept are the ones that give the dog
    its **highest total** for the day (`IntervalScoring.keep`, Q56). The start time decides nothing.
- **Speed and drive** for a day (`dailyScore`) is the sum of the counted crosses of that day.
- **Endurance** adds a percentage of the day's speed and drive: 10 % on day 1 and 20 % on day 2 in every
  hunt, and on days 3 and 4 what the hunt sets, 30 % and 40 % unless changed (Q49). Exactly: nothing is
  rounded (455 on day 1 earns 45.5; 35 at 25 % earns 8.75).
- **Hunting** and **trailing** scores are single entries: a judge gives one dog points at a time on a day
  (`CategoryScore`). There is no crossing order and no ladder. Every entry counts in full, whatever its time:
  blocks and intervals are a rule of crosses only. Endurance is not taken on them.
- A dog's overall **points**, its grand total, is the sum over days of speed and drive plus endurance, plus
  its hunting and trailing points. A **day** is still ranked by its speed and drive alone; the day's total
  shown beside it is everything the dog earned that day.
- **Ties** in a ranking are broken by the dog's last crossing, whether or not that crossing counted: the
  later day first, then the later time of day. If the tied dogs were in the same last crossing, the dog that
  crossed ahead in it is placed higher, and if even that is equal the lower dog number is listed first
  (`DogService.RANKING`, `TieBreakTest`).
- **Dual stake** hunts award two parallel point ladders in one cross: all-age dogs count down from the
  first-dog points among themselves and derby dogs among themselves (`DogService.getCrossInfo`).
- Dogs take their stake from their number when registered through the UI: by the hunt's **number
  ranges** or, when the hunt goes by them, by **evens and odds** (the even numbers one stake, the odd
  numbers the other; a number counts by its value, so 0 and 00 are both even, Q50). The stake is
  stored on the dog. When the ranges are changed afterwards, or the hunt goes from one way to the
  other, every registered dog takes the stake of its number again and the saved crosses are scored
  again for the new stakes, typed-in points excepted (`StakeChangeService`, Q41 to Q43).
- A **scratch** records the dog, the day, the time, the judge and a reason and sets `dog.scratched = true`. The dog keeps what it scored each day and stays in the ranking of each day, but its totals for the hunt are 0 and it is not placed in the final standings. What it earned stays on record, so deleting the scratch restores it, and the Daily score sheet and All dogs, all days print it with the scratch beside it (Q52).
- A **new hunt** replaces the one before it: its dogs, judges, scores, scratches and awards are cleared (the judges since Q51). The report options and the custom sheets belong to the installation and stay.

## 2. Decisions taken (answered by the author on 2026-09-10)

| # | Decision | Implemented as |
| - | -------- | -------------- |
| Q1 | The **scoring interval** (minutes) and the **point step** (points between dogs in a cross) are two different hunt settings. Only a dog's highest cross within each interval, counted from the day's start time, is scored. The point step is normally 5 but is set per hunt. | `HuntEntity.huntInterval` is the scoring interval in minutes and `HuntEntity.pointStep` (default 5) the point step. The server buckets crosses with the hunt's interval and ignores the value sent with a cross (it is only used when no hunt exists, in unit tests). The hunt form has both fields; the score entry page prefills the point step from the hunt and shows the scoring interval. Since 2026-12-23 the minutes are the length of a block, the hunts' own word for it, and a hunt can be scored by intervals instead (Q54 to Q56). |
| Q4 | A **scratch** flags the dog; the dog keeps its points and stays in the standings, and every report indicates that the dog was scratched. | Replaced on 2026-11-30 by Q34: a scratched dog has 0 for the totals of the hunt and is not placed. The badge and the "(scratched)" mark on the daily sheets stay. |
| Q2 | Endurance is 10 % of the day's speed and drive **per day number** (day 3 adds 30 %). | As coded and tested. Since 2026-11-30 exactly, with the half points kept (Q33). Since 2026-12-19 the percentage of days 3 and 4 is a setting of the hunt, with 30 and 40 as what it is unless changed (Q49). |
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
| Q14 | Scratch reasons are a **fixed list plus "Other"** with free text. | The list itself was replaced on 2026-12-31 by Q59: the faults of the hunts' fault list (`SCRATCH_FAULTS` in `frontend/src/lib/hunt.js`). It was: injured, withdrawn by owner, not found, disqualified, other. |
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
| Q33 | Endurance **keeps its half points**: 455 on day 1 earns 45.5, and a grand total can end in .5. (It was cut to whole points per day, F4.) | Totals are added in tenths of a point and divided once (`DogService.enduranceTenths`, `pointsFromTenths`), so equal totals are exactly equal. `dogs.points` is a decimal column. Numbers are sent and printed whole when they are whole (146) and with the fraction when not (45.5). `V4` works out the points of existing hunts again. Since Q49 the sums are in hundredths (`enduranceHundredths`, `pointsFromHundredths`), because a percentage such as 25 gives quarters of a point. |
| Q34 | A **scratched dog keeps its daily scores, but its totals for the hunt are 0 and it is not placed** in the final standings. The ranking of a day still lists it. Replaces Q4. | `DogEntity.standingPoints()` is 0 for a scratched dog while `points` keeps what it earned, so deleting the scratch restores the dog. Whole-hunt rankings use the standing; in the report dataset the speed and drive total, endurance total and grand total are 0 and `place` is empty. A place in the final standings goes to dogs with points. Since Q52 the dataset also has what the dog earned, and two sheets print that. |
| Q35 | **Hunting and trailing are placeholders for now.** The rules are not known yet; the Daily score sheet prints the columns for every hunt, reading 0. | Replaced on 2026-12-01 by Q39 and Q40: they are entered and scored. The columns kept their names. |
| Q36 | The **Grand total points** sheet (GTP is a dog's total after everything is added up) is the old "Top dogs overall" brought in line with the printed one: top 40 unless changed, the special awards listed under the placings, the judges at the end, President and Master of Hounds in the header. This is where the officials print besides the hunt summary (Q30), and the awards are rows here rather than a column (Q29). | Built-in `top-dogs-overall` with `defaults`, `showOfficials`, `appendAwards` and `appendJudges`; the same four options are in the report builder for custom sheets. Only placed dogs are listed. |
| Q37 | A dog's **owner has a town and a state**, printed on the Grand total points sheet. The sheet's ID number and the hunt's grade are not wanted. | `DogEntity.ownerTown` and `ownerState` (`V4`); Add dogs (also for the owner typed at the top), Edit dog, the CSV import and its template; `ownerLocation` in the datasets. |
| Q38 | The **scratch reasons stay as they are** (not the sheet's codes W, WM, FTA, L, B). The Scratch column prints the reason in words with the day and the time: "Injured (3) 06:25". | `ReportDatasetService.scratchText`. The reasons are the fault list's since 2026-12-31 (Q59); the column still prints them in words: "Loafing (3) 06:25" (A72). |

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

### Registration numbers, and unregistered dogs shown to the judges, 2026-12-13

Two requests from the author. A dog gets an optional **registration number**: "This number is used by
other organizations but not all hunts use them, so it doesn't need to be required. It will be some
string of letters and numbers. This number needs to show next to the dogs if entered and it should
show on the GTP report if it is entered and be an option to add to reports." And the cross with a dog
that is not registered, which so far only the score keeper was warned about, should also reach the
judge: "They'd also like the cross to show next to the judges if it has a dog that isn't registered
that way the judge can easily see it and correct it if possible. This would probably be easiest to
show on the judges page and possibly a judge report with crosses that had dogs that weren't
registered."

| # | Decision | Implemented as |
| - | -------- | -------------- |
| Q43 | A dog has an **optional registration number**, letters and digits. It is shown with the dog where it is entered, printed on the Grand total points sheet when dogs have one, and can be added to any sheet. | `DogEntity.registrationNumber` (schema version 6). Add dogs (last column), Edit dog, the register-on-the-spot dialog and the CSV import take it; the dog list shows it. A `registrationNumber` column in the datasets `dogs`, `scores`, `categoryScores`, `scratches` and `awards`; on the built-in Grand total points sheet with `whenFilled`. How it is stored and where else it shows: A13, A14. |
| Q44 | A cross with a **dog number that is not registered is shown next to its judge**, on the Judges page and on a sheet for the judges. | Skip on the score entry page now keeps the number with the cross (`UnregisteredDog`, table `unregistered_dog`). `GET /dogs/crosses/unregistered` lists them judge by judge; the Judges page shows each judge's crosses with a link to correct them; the built-in sheet "Unregistered dogs in crosses" (dataset `unregistered`) prints the list, and the Judge summary counts them. What a kept number means and how it is settled: A15 to A19. |

How a number that is not registered travels, for reference:

- **Score entry.** A number without a dog stops the save, as before: register the dog on the spot, or
  **Skip**. A skipped row is sent apart from the scored dogs, as `unregisteredNumbers` with
  `unregisteredPositions` (its place among all the rows of the cross, from 0). The dogs behind it keep
  their places and points (Q9), so nothing about anyone's score changes by keeping it.
- **Stored** in `unregistered_dog` (cross, place, number). A cross answers with two lists: `scores` as
  before, and `unregistered` (`id`, `position`, `dogNumber`, `registered`, `dogName`, `stake`).
  `position` counts from 1 over both lists together, so the cross reads in crossing order whichever list
  a row comes from (`crossEntries` in `lib/crosses.js`).
- **Shown** on the Judges page beside the judge ("day 1, 07:10: dog 99 not registered", with the cross
  as entered, the number in brackets), in View scores at its place in the cross, in the last crosses
  entered, on the sheet and as a count on the Judge summary.
- **Settled** on the Edit cross page, which opens with the number back in its row, still skipped: type
  the right number over it, register the dog there, or empty the row; saving replaces the cross and its
  kept numbers. Deleting the cross removes them too.

### Lists without scores, Grand total points in landscape, and the One Day Option, 2026-12-13

Four more requests from the author on the same day: "They want a default report to just print the judge
lists without the scores just the judge information. There is also a request to have the GTP report print
in Landscape instead of portrait. Add a report to just print all the dogs only the number, name, sire, dam,
and owner. We also need a field to check beside a dog being entered that says they are a \"One Day Option\"
if they are marked as a \"One Day Option\" it should show on the reports where that dog is printed."

| # | Decision | Implemented as |
| - | -------- | -------------- |
| Q45 | A built-in sheet prints **the judges on their own**: the judge information, no scores. | "Judge list" (`judge-list`, dataset `judges`): number, name, and the member PIN when one is entered. What it lists: A23. |
| Q46 | **Grand total points prints landscape** instead of portrait. | `landscape: true` on the sheet; the page is turned by the browser's print rule and, in the application window, by the print bridge. The type keeps its size: A25. |
| Q47 | A built-in sheet prints **all the dogs with only the number, name, sire, dam and owner**. | "Dog list" (`dog-list`, dataset `dogs`), in number order. What it lists: A24. |
| Q48 | A dog can be ticked as a **"One Day Option"** where it is entered, and the sheets that print the dog show it. | `DogEntity.oneDayOption` (schema version 7). A box on Add dogs (last column), Edit dog, the register-on-the-spot dialog and a tenth CSV column; a tag in the dog list. Every sheet marks the dog "(One Day Option)" beside its name (`toCells` in `lib/reports.js`, `dogLabel` for the hunt summary); a `oneDayOption` column in the datasets `dogs`, `scores`, `categoryScores`, `scratches` and `awards`. What the mark means and how it prints: A20 to A22. |

### The endurance percentage of days 3 and 4, 2026-12-19

One more request from the author: "We need to be able to adjust the endurance percentage on day 3, instead
of the default 30% we need to be able to set it at the beginning of the hunt. It may be a good idea to have
it for day 3 and 4."

| # | Decision | Implemented as |
| - | -------- | -------------- |
| Q49 | The **endurance percentage of day 3 is a setting of the hunt**, set when the hunt is created, and that of **day 4** with it. A hunt that sets nothing has 30 and 40, as every hunt had. | `HuntEntity.endurancePercentDay3` and `endurancePercentDay4` (schema version 8, 30 and 40 for every hunt there is), read through `HuntEntity.endurancePercent(day)` by the totals (`DogService.calculateTotalPoints`), the standings of a day and the sheets (`ReportDatasetService`). Two boxes in the Scoring panel of the hunt form, on Create a hunt and on Edit hunt. What is left to the build: A26 to A30. |

### Evens and odds, the judges of a new hunt, a scratched dog's scores, and the look of the sheets, 2026-12-23

Four notes from the author ([NEW_NOTES.md](NEW_NOTES.md)), with the sheets of a hunt as the old program
prints them (Top 40 Grand Total Points, Daily Score Sheet, Rank by Speed and Drive only) as the example
for the last one.

| # | Decision | Implemented as |
| - | -------- | -------------- |
| Q50 | Beside the number ranges the hunt can give stakes by **evens and odds**: all age the even numbers and derby the odd ones, or the other way round. **0 and 00 are different numbers, and both are even.** | `HuntEntity.stakesByEvenOdd` and `evenNumbersDerby` (schema version 9, off for every hunt there is). `HuntEntity.stakeForNumber` is the one place that knows the rule, for the dog entry, the register-on-the-spot dialog, the CSV import, the ladder of an unregistered number in a dual cross and the stake change. The number is taken by its value (`DogEntity.numericValue`), so leading zeros do not count; the dogs stay apart because a number is text (Q15). A switch "How numbers give the stake" in the panel "Stakes by number" of the hunt form, on Create a hunt and on Edit hunt. What is left to the build: A31 to A34. |
| Q51 | **A new hunt starts without the judges** of the hunt before it, as it starts without its dogs and scores. They were kept. | `HuntService.clearOldHunt` deletes the judges with the rest. The pages already said so (Create a hunt, the guide); the warning on Create a hunt names them. A35. |
| Q52 | On the **Daily score sheet a scratched dog shows its score** instead of 0, with the indication that it is scratched. | The dataset `dogs` has what a dog earned whether or not it stands: `earnedHuntingTotal`, `earnedTrailingTotal`, `earnedSpeedAndDrive`, `earnedEndurance`, `earnedTotal`. The Daily score sheet prints those; the Scratch column beside them is the indication. The standing columns (`total` and the others, 0 for a scratched dog) and the placings are unchanged: Q34 still decides who is placed. A36. |
| Q53 | The text of the reports is **darker and slightly bigger**; there is **more colour**, with the headings Hunting, Trailing, Speed and drive and Endurance each in a colour that can be changed in the report options; and on some reports the text is **in blocks**, as on the example. | `ReportGenerator.jsx`: black type in a medium weight, a step larger; a heading over a group of columns is a band of the group's colour and the columns under it a light shade; the hunt is named in a band of label-and-value blocks under the title; `blocks` on a sheet draws a box around every cell or around the first column. A page **Report options** (`ReportOptions.jsx`, `/reports/options`) sets the text size and five colours, kept by `ReportStyleService` in `report-style.json` beside the database. A37 to A40. |

### Blocks and intervals, 2026-12-23

A note from the hunts, passed on by the author the day 3.7.0 was released: "Blocks/ Intervals: These are
two scoring options for the times. They want both options to be added in. So that would be something
that would need to be decided when the computer operator is setting up the new hunt." What the program
did until now is what the note calls blocks; the word it used for it, scoring interval, is the hunts'
word for the other.

| # | Decision | Implemented as |
| - | -------- | -------------- |
| Q54 | A hunt is scored by **blocks or by intervals**, chosen when the hunt is set up. | `HuntEntity.intervalScoring` (schema version 10, off for every hunt there is, so every hunt stays on blocks). The hunt form has **Time scoring** with Blocks and Intervals and the minutes under it, named "Block length" or "Interval length" by the choice, and says in the hunt's own minutes what each does. Home, Enter scores, the Scores page and the hunt summary name the time scoring of the hunt ("Blocks of 5 min", "Intervals of 5 min"). A41, A45. |
| Q55 | **Blocks**: "the intervals are predetermined by the cast time and they are the same for each hound. If cast is at 7:00 then the first block is 7:00 to 7:04. Each hound gets to keep his highest score with the latest time during that block." A score in one block has no bearing on the next: 35 at 7:04 and 35 at 7:05 both count. | As the program scored before (`DailyScore`, `Score.timeBucket`). One thing follows the note more closely: of two crosses with the same points in a block, the **later** is now the one marked as counted; it was the one entered first. No total, place or tie-break depends on it (A44). |
| Q56 | **Intervals**, "the old school National Rules way": "a hound can only keep one score in ANY interval of 5 minutes". The intervals are not set by the cast time: "if you keep a 35 point score at 7:07 then that would mean it would be the only score you could keep from 7:03 thru 7:11". The hound gets **the highest total possible**, "and that means sometimes you have to throw out one higher score to keep two lower scores": 35 at 7:07 with 20 at 7:04 and 20 at 7:10 keeps the two of 20. | `IntervalScoring.keep`, called by `DailyScore` whenever a cross of the dog's day is entered, corrected or deleted. The answer is **exact**, not an estimate and not a search that might stop early: the crosses are taken in order of time, and for each one the best total up to it is the higher of the best without it and its points on top of the best of the crosses at least the minutes before it; working back from the last cross says which were kept. A day of a hundred crosses is a hundred steps. `IntervalScoringTest` checks it against every possible choice, tried one by one, on 3000 made-up days, and checks the note's own sentence that blocks never give less than intervals. A42 to A44, A47, A48. |

### An updater in the program, 2026-12-25

Not a scoring rule, but a decision of the author's that the pages follow. Asked on 2026-12-25 with the
choice "only when clicked, as now" beside it, after: "I also wonder if we should build an updater into the
program itself because currently you have to manually go to the github link download the newest release
and then install it."

| # | Decision | Implemented as |
| - | -------- | -------------- |
| Q57 | TrackHounds **looks for a new version when it starts and shows a notice**. Nothing is downloaded or installed without a click. This takes back "no update checks" of version 3.0. | `UpdateService`, `UpdateController` (`/app/update`), `InstalledCopy`; `hooks/useUpdate.jsx`, `Update.jsx` (the notice on Home, the panel on Docs and help), the mark in `Sidebar.jsx`. A51 to A62. |

### A dog by its number alone, and the fault list on the scratch sheet, 2026-12-31

The author's two requests, with a picture of the hunts' sheet "Fault List Abb.": "The first one is to make
it where the only requirement for a dog entry is the number when they are being added. The second is to
replace the options in the Scratch drop down list with the ones provided in this picture, also leave the
other option in case some hunts have other scratches."

| # | Decision | Implemented as |
| - | -------- | -------------- |
| Q58 | **A dog needs its number and nothing else to be entered.** The name, the sire, the dam and the owner may be left empty. | `DogService.createDogs` and `editDog` (no name is asked for; a name left out is kept as an empty text); `AddDogs.jsx`, `lib/csv.js`, the Register dog dialog of `ScoreEntry.jsx`, `EditDog.jsx`. Where else it reaches: A70, A71, A75. |
| Q59 | **The scratch reasons are the faults of the fault list, and Other**: B Babbling, CBO Crated by Owner, FA Failed to Answer, FTH Failed to Hark, H Howling, L Loafing, RBT Running Back Track, RCT Running Covered Tracks, RDT Running Dog Tracks, RTC Return to Cast, WD Withdrawn. Other takes a reason of the hunt's own, typed in. This replaces the list of Q14. | `SCRATCH_FAULTS` and `OTHER_SCRATCH_REASON` in `frontend/src/lib/hunt.js`, `ScratchSheet.jsx`. How they are shown and kept: A72 to A74. |

## 3. Questions still open

From 2026-12-31, a dog by its number alone and the fault list (Q58 and Q59 above). Both requests were
plain; these are the things they did not say, **built on an assumption** and listed to the author with the
summary of the work.

| # | Assumption | Where |
| - | ---------- | ----- |
| A70 | **Nothing but the number is asked for wherever a dog is entered or changed**, not on Add dogs alone: in a CSV file, in the dialog that registers a dog from a cross (name and owner were required there), and on Edit dog (name and owner were required there too, so a dog entered without them could not have been saved again until both were typed). The stake is not something to type: the page proposes it from the number and always sends one. | `AddDogs.jsx`, `lib/csv.js`, `ScoreEntry.jsx`, `EditDog.jsx`, `DogService` |
| A71 | **A dog without a name is shown with an empty name**, on the pages and on every sheet; nothing is printed in its place. A hunt that enters numbers only would otherwise have "no name" on every line. Scores, Hunting and trailing and Awards said "Not registered" for a row without a name: they are now told by the server whether the number is a dog of the hunt (`registered`). Where a typed number is answered with the dog's name (Hunting and trailing, Awards), a dog without one is answered with "Registered, no name entered". | `DogService.describeCross`, `CategoryScoreService.describe`, `AwardService.describe`; `ViewScores.jsx`, `HuntingTrailing.jsx`, `Awards.jsx`, `ScratchSheet.jsx`, `Dogs.jsx` |
| A72 | **A scratch is kept and printed with the fault in words** ("Running Back Track"), as Q38 decided for the Scratch column. The abbreviation is shown in the list only, in front of the words ("RBT – Running Back Track"), so a fault is found as the judge's card has it. If the sheets should print the abbreviation instead, or both, it is a small change. | `scratchFaultLabel` in `lib/hunt.js`, `ScratchSheet.jsx` |
| A73 | **No fault is chosen to begin with.** The list starts at "Choose the fault" and a scratch is not recorded without a choice. Before, the first reason of the list stood there and was recorded whenever nobody changed it; with faults in the list that would put Babbling against a dog by oversight. | `ScratchSheet.jsx` |
| A74 | **Scratches recorded before keep their reasons**: "Injured" stays "Injured" on the page and on the sheets. The four reasons of before are no longer offered; any of them can be typed under Other. | nothing changes in the database |
| A75 | **A CSV file of numbers alone is a list of dogs.** Every column but the number may be empty or missing. A first line is taken for a heading when it names the number column and either names the name column too or has no number in it, so a first line "7, Dog" is dog 7, named Dog. A line with a name and no number is skipped and reported; a line with neither is passed over, as before. The template that ships with the program has a line with a number alone. | `lib/csv.js` (`detectHeader`, `dogsFromCsv`), `frontend/public/dogs-template.csv` |

From 2026-12-25, the updater (Q57 above). The decision was the look at start-up and that nothing
happens without a click; these are the choices of the build, **built on an assumption** and listed to the
author with the summary of the work. A52 was proposed in the plan and not answered.

| # | Assumption | Where |
| - | ---------- | ----- |
| A51 | **Two clicks, not one.** Download update fetches the installer in the background while the work goes on; Install and restart is a second click, with a question first. TrackHounds never closes by itself at the end of a download, however long it took. | `Update.jsx`, `UpdateService.startDownload`, `install` |
| A52 | **During a hunt the install is allowed, with a warning.** The question before it names the hunt that is open and says that a computer taking the hunt over by flash drive needs the same version, since an older one refuses a file a newer one has opened. It is not held back until the hunt is over, and "a hunt is open" is any hunt, scored or not. | `Update.jsx` (`InstallDialog`) |
| A53 | **Later** puts the notice on Home away until TrackHounds is started again, for every window. A mark stays on Docs and help, and that page goes on offering the version. A download that is running and the note about the last update are shown regardless. | `UpdateService.later`, `UpdateNotice`, `Sidebar.jsx` |
| A54 | **The look at start-up** is asked for by the page four seconds after it is up, and made once in the life of the program: a reload or a second window does not ask again. Without an answer nothing is shown and nothing is said. The switch is on Docs and help, on unless turned off, kept in `settings.json` in the data folder: it belongs to the computer and stays through a new hunt. | `useUpdate.jsx`, `UpdateService.check`, `setCheckAtStart` |
| A55 | **What GitHub is told**: nothing about the hunt or the computer. The request is the address of the project's latest release with the program's name as its sender. GitHub sees the internet address it comes from, as every website does. | `UpdateService.fetchLatest` |
| A56 | **Only a copy the installer put there is updated in place.** It is known by the packaged launcher and by Windows listing its folder as the place a program is installed in. The portable folder and a jar started by hand get the notice with a link to the download page: run over them, the installer would put a second copy on the computer. | `InstalledCopy` |
| A57 | **The folder.** In the folder the installer picks by itself (`%LOCALAPPDATA%\TrackHoundsProgram` since 3.9.2, see A63; `%LOCALAPPDATA%\TrackHounds`, the data folder, before) no folder is named, which is the path every update by hand has taken. Neither is one named for a copy that has the data folder inside its own (A66). In a folder of the user's choosing the installer is told the folder. If that path has a space in it, which the installer's command line cannot carry, the installer shows its pages and the folder is chosen there; the question before the install says so. | `InstalledCopy.mode`, `UpdateService.helperCommand` |
| A58 | **What is taken from GitHub's answer**: the one file named `TrackHounds-<version>.exe`, from the project's own downloads, and only with a size and a SHA-256 listed for it. The download is compared with both before it counts; a file that differs is deleted. A release that lists the installer otherwise is left to the download page. The comparison catches a file that arrived broken or was swapped on the way; it comes from the same place as the file, so it is no signature. | `UpdateService.release`, `verified` |
| A59 | **A backup named "before update to <version>" is written before every install**, whether or not the new version changes the database. A version that does change it writes its own backup when it starts, as before. | `UpdateService.install` |
| A60 | **When the installer fails or is cancelled, the version from before starts again and says so**, with a sentence for the installer's code. The download is kept for another try. That the new version is running is what counts as installed: the code alone is not trusted. | `UpdateService.lookForOutcome`, `whyNotInstalled`, the helper script |
| A61 | **What is new** in the notice is the list under "What is new" in the release's notes, which the release workflow takes from `docs/WHATS_NEW.md`. A release without such a list shows the link to its page only. | `UpdateService.highlights`, `.github/scripts/release-notes.sh` |
| A62 | **Pre-releases are not offered**: GitHub's "latest release" leaves them out, and a copy that is itself ahead of the latest release is told that it is. | `UpdateService.check` |

From 2026-12-26, after the live test of the updater failed and showed that an upgrade with the
installer deleted the data folder (F50, F51 below). The remedy was built without a question to the
author, who was waiting on the failure; these are its choices.

| # | Assumption | Where |
| - | ---------- | ----- |
| A63 | **The program gets a folder of its own, `%LOCALAPPDATA%\TrackHoundsProgram`, and the data stays where it is documented, `%LOCALAPPDATA%\TrackHounds`.** The other way round, moving the data, would have meant carrying a hunt from one folder to another at a first start; this way only the program moves, and the installer does it. The name is one level because jpackage's installer does not link with two for an installation for one user. | `pom.xml` (`app.win.installDir`), `InstalledCopy.PROGRAM_FOLDER_ENDING` |
| A64 | **When the installer's step that protects the data cannot do its work, the installation stops** before any version is removed: no upgrade rather than a deleted hunt. The user then has the old version and all its data, and an installer that ended with an error. | `keep-user-files.xml` (`Return="check"`) |
| A65 | **The new version clears the old program out of the data folder at start-up, without asking**: the `runtime` folder when it is a Java runtime, the `app` folder when it holds nothing but what the installer puts there, and the old launcher by its name. Only a program that runs from its own folder does this, and nothing else in the data folder is looked at. | `OldProgramFiles` |
| A66 | **A copy whose data folder is inside its program's folder is updated without a folder being named**, even when the user chose that folder: the installer puts the program into its own folder, so the two come apart at the next update. | `InstalledCopy.mode` |
| A67 | **After an update from 3.9.0 or 3.9.1 the program is not started again by itself.** Their helper is the one that runs, and it looks in the old place. The notes of 3.9.2 say to start TrackHounds once by hand. Nothing was built to work around it. | `docs/WHATS_NEW.md` |
| A68 | **A real uninstall of 3.9.2 or later removes the program's folder and leaves the data.** Nothing asks whether the data should go too; it is removed by deleting the folder by hand. | the installer |
| A69 | **The release workflow tries each installer against release 3.8.0** with files in its folder, and does not publish when one is gone. 3.8.0 stands for every version up to 3.9.1: they are built the same way. | `.github/scripts/installer-check.ps1`, `release.yml` |

From 2026-12-23, blocks and intervals (Q54 to Q56 above). The note said how each is scored; these are
the choices of the build, **built on an assumption** and listed to the author with the summary of the
work. A44 and A46 change something a hunt of today would see.

| # | Assumption | Where |
| - | ---------- | ----- |
| A41 | The **minutes are one setting** for both ways: the number the hunt already had is the length of a block, or of an interval when the hunt is scored by intervals. Any whole number of minutes, 5 when a hunt is created; 0 means every cross counts, as before. | `HuntEntity.huntInterval`, `HuntForm.jsx` |
| A42 | **Far enough apart is the minutes or more, by the clock**: with 5 minutes, 7:07 and 7:12 are both kept and 7:07 and 7:11 are not, which is the note's "7:03 thru 7:11". Seconds do not count. An interval does not run from one day into the next: each day of a dog is scored by itself. | `IntervalScoring.keep`, `minuteOf` |
| A43 | **Two crosses of a dog at the same minute** (two judges at one crossing) are in one interval, so one of them is kept, the higher. By blocks it was so already. | `IntervalScoring.keep` |
| A44 | **When two choices give the same total, the later cross is kept**, in both ways of scoring: the note says "highest score with the latest time" of blocks, and the same is done for intervals (35 at 7:07 and 35 at 7:09 keeps 7:09). By blocks this is new: the cross entered first was marked until now. It changes which of two equal crosses reads "Yes" under Counted, and nothing else: the totals are the same, and ties between dogs are broken by the last crossing whether it counted or not (Q31). A hunt scored before keeps its marks until one of its days is scored again. | `DailyScore.beats`, `IntervalScoring.keep` |
| A45 | The choice **can be corrected after crosses are entered**, on Edit hunt. "When the operator is setting up the new hunt" is when it is meant to be made; a hunt set up the wrong way must not have to be typed in again. Every day of every dog is then scored again; the crosses keep their points, times and judges. Before anything is saved the page lists each dog's day whose speed and drive changes, with the figure before and after, and a backup named "before time scoring change" is written first. A hunt without crosses is saved without the question. | `HuntService.editHunt`, `DogService.rescoreTimes`, `EditHunt.jsx` |
| A46 | **Changing the minutes scores every day again too.** Until now other minutes applied to crosses entered from then on, and the crosses already saved stayed in the blocks they had, so a day could end up scored partly one way and partly the other (F48). Which crosses count belongs to the hunt as a whole. The same question and backup as for A45. | `HuntEntity.timesScoredLike`, `HuntService.editHunt` |
| A47 | Intervals are **a rule of crosses**, like blocks: speed and drive, and endurance through it. Hunting and trailing scores count in full whatever their time (Q40). Stakes, pack scoring and the points of a cross are not touched: the rule only chooses among the points that were entered. | `DailyScore` |
| A48 | By intervals **the start time of a day decides nothing** about which crosses count. It is still set with the first cross, no cross can be before it, and it is printed; correcting it changes no score, and the page says so. | `DogService.changeStartTime`, `lib/hunt.js` |
| A49 | **Why a cross does not count** is said on the Scores page: by blocks the block it lost ("No, block 3"), by intervals the kept cross or two crosses of the dog it is less than the minutes from ("No, 07:04 and 07:10 kept"). Every cross that is left out is close to one that is kept; a test checks it. The printed sheets say Counted yes or no, as before; the column of the scores dataset that numbers the block, called Interval until now, is called **Block** and is empty by intervals. | `ViewScores.jsx`, `ReportDatasetService` |
| A50 | **The boxes of the sheets are called boxes.** The report builder said "Blocks" for the box drawn around the text (Q53, A40), three days before the hunts' note used the word for a way of scoring. The setting is called Boxes now; saved sheets are not affected. | `ReportBuilder.jsx` |

Not asked and **not built**: a sheet that prints, for a hunt scored by intervals, which kept crosses put
each other cross out (the Scores page shows it, cross by cross); and the same hunt shown both ways side
by side (Edit hunt shows the difference before a change, dog and day by dog and day).

From 2026-12-23, the four notes (Q50 to Q53 above). The notes said what is wanted; these are the choices
of the build, **built on an assumption** and listed to the author with the summary of the work. A36 and
A37 are the ones most likely to need a word.

| # | Assumption | Where |
| - | ---------- | ----- |
| A31 | Evens and odds is **a second way beside the ranges, chosen with a switch**, not a fifth range. The ranges of the hunt are kept while it goes by evens and odds, so switching back finds them as they were. The switch is offered for every stake of hunt, as the ranges are: in a hunt of one stake the dogs are tagged by it and nothing is scored differently. | `HuntForm.jsx`, `HuntEntity.stakeForNumber` |
| A32 | The two stakes are **always all age and derby, one each**: the form asks only which way round, and choosing the stake of the even numbers sets that of the odd ones. | `HuntForm.jsx` |
| A33 | A number is even or odd **by its value**: 0, 00 and 000 are even, 012 is even, 07 is odd. A number that is not a number (it cannot be entered through the pages) gets no stake from the rule. | `DogEntity.numericValue`, `lib/hunt.js` |
| A34 | Going **from ranges to evens and odds, turning them round, or going back, after dogs are registered**, is a correction of the stakes like a change of the ranges (Q41 to Q43): the page shows which dogs move and which crosses are scored again before anything is saved, a backup is written, and points a judge typed in stay as typed. Ranges changed while the hunt goes by evens and odds change no dog. A dog whose stake was set by hand against its number is moved to the stake of its number by such a change, as with the ranges. | `StakeChangeService`, `HuntEntity.numbersStakesLike` |
| A35 | The judges are cleared **when a hunt replaces another**. Judges typed in before the first hunt of an installation exists are kept, because nothing is being replaced. A past hunt that is opened again, or a hunt that is imported, brings its own judges as before. Keeping the judges as a choice of the New hunt dialog was not asked for and is not offered. | `HuntService.clearOldHunt` |
| A36 | "The score of the dog" is read as **everything the dog earned**: its totals for hunting, trailing, speed and drive and endurance and its grand total, since the days themselves were already printed. The **indication is the Scratch column** with the reason, the day and the time, as on the hunt's own sheet; the row is not struck through or greyed. **All dogs, all days**, the shorter version of the same sheet, prints the earned total too, with "(scratched)" beside the number. **Nowhere else changes**: Grand total points does not list the dog, Overall speed and drive and Home show it on 0 and unplaced, the hunt summary counts it as scratched. If the old total of 0 is wanted on one of the two sheets, the standing columns are still there for a custom sheet. | `ReportDatasetService.dogRows`, `Reports/builtin.js` |
| A37 | **Darker and slightly bigger** is: black instead of the dark green-grey of the pages, a medium weight instead of regular (bold for the figure a sheet is about), and one pixel more: 14 where it was 13, 12 where it was 11 on the sheets with many columns, the title 24. The size is one of three on Report options: **Smaller is what the sheets had**, Standard the new size, Larger one more step. The cells are a little closer together, so a sheet keeps the pages it had: printed to Letter from the sample hunt, Grand total points with its awards and judges is three pages and the Daily score sheet of 48 dogs two, at every size, as in 3.6.0. **A long name takes a second line sooner**: on that Grand total points 9 of the 40 rows have a name on two lines at Standard, where 3.6.0 had none and Smaller has none. | `lib/reportStyle.js` (`typeSizes`), `ReportGenerator.jsx` |
| A38 | **The colours are five**: one for the sheet (the band under the title, the plain column headings, any other group heading) and one each for Hunting, Trailing, Speed and drive and Endurance; pine, green, brass, blue and red until changed. A heading is a solid band with white or black text, whichever reads better on the colour, so a light colour of the club's own stays readable. A colour is picked from a row of twelve or typed as a code (#1f4d3a); there is no colour wheel, because the application window has none. | `ReportOptions.jsx`, `lib/reportStyle.js` |
| A39 | The options are **the club's, not the hunt's**: kept with the installation, they stay through a new hunt, a restore and an imported hunt, and they do not travel with a backup or an exported hunt. A file that cannot be read gives the usual look instead of an error. | `ReportStyleService` |
| A40 | **"In blocks, like the example"** is read as the ruled boxes of the hunt's own sheets: **every cell in a box** on the Daily score sheet and All dogs, all days; **the place in a box** on Grand total points, Daily speed and drive and Daily top dogs, and the name of each award in one under the placings; and the hunt, its dates and place as blocks of a label over its value on every sheet. The other sheets keep a rule under each row. A custom sheet chooses under "On the sheet" in the builder. Blocks are not a report option for all sheets at once. | `Reports/builtin.js`, `ReportGenerator.jsx` (`blocks`), `ReportBuilder.jsx` |

Seen on the example and **not changed**: the old program prints the grand total on its Top 40 sheet as a
whole number (2536.5 as 2536, 2793.5 as 2794), where TrackHounds prints the total exactly, half points
included, as decided on 2026-11-30 (Q33). The placings do not depend on it. If the sheet should print
whole numbers, that is a question for the author.

From 2026-12-19, the endurance percentage (Q49 above). The request said what should be adjustable and
when; these are the choices of the build, **built on an assumption** and listed to the author with the
summary of the work. A28 and A29 are the ones that matter for the results.

| # | Assumption | Where |
| - | ---------- | ----- |
| A26 | **Days 1 and 2 stay at 10 and 20 percent** and are not settings. The request named day 3 and suggested day 4; a box for every day would be four numbers to get right where two were asked for. If days 1 and 2 are wanted too, it is two more columns and two more boxes. | `HuntEntity.endurancePercent` |
| A27 | A percentage is **a whole number from 0 to 100**. 0 means no endurance on that day; 100 doubles the day's speed and drive. Fractions of a percent and more than 100 are refused, on the form and by the server. | `HuntService.validateDaysAndPoints`, `HuntForm.validate` |
| A28 | Endurance **stays exact, as since Q33: nothing is rounded**. With 30 percent every result ended in a half or a tenth; with another percentage a day can earn quarters (35 at 25 % is 8.75), so a day's endurance, a day's total and a grand total can show two decimals. Rounding to half or whole points would have been a new rule nobody asked for, and it would bring back the difference between the daily sheets and the total that F4 removed. | `DogService.enduranceHundredths`, `pointsFromHundredths` |
| A29 | The percentage **can be changed after the hunt has started**, on Edit hunt: the total of every dog is added up again in the same step, scratched dogs included, and the crosses and the days' speed and drive stay as they were entered. "At the beginning of the hunt" is when it is meant to be set, and Create a hunt has the boxes; a hunt that forgot must not have to be started over. There is no question before the save and no backup: nothing is lost by it, and typing the old number back gives the old totals exactly. The message that confirms the save says that the totals were added up again. | `HuntService.editHunt`, `DogService.refreshAllPoints`, `EditHunt.jsx` |
| A30 | **Where it is seen**: the form shows the box of a day only when the hunt has that day (a two day hunt shows none, and a day that is not shown keeps its number). The hunt summary states the percentage of every day of the hunt among its facts. Home names the day's percentage above the daily standings. The other sheets keep their headings ("Endurance, Day 3") and do not print the percentage. | `HuntForm.jsx`, `HuntSummaryReport.jsx`, `Home.jsx` |

From 2026-12-13, the second set of requests (Q45 to Q48 above). As before, these are the choices of the
build, **built on an assumption** and listed to the author with the summary of the work. A20 is the one
that matters for the results; the others are about what a sheet shows.

| # | Assumption | Where |
| - | ---------- | ----- |
| A20 | The One Day Option is **a mark and nothing else**. The request asked for a box to tick and for the mark on the sheets; it did not say that such a dog is scored or placed differently, so it is not: its crosses count on every day they are entered, it has endurance, it is ranked and placed with the other dogs, and it is in every count. The program does not know which day is the dog's day and does not hold it to one. If a One Day Option dog must stay out of the final placings, or count on one day only, that is a rule to be given. | `DogEntity.oneDayOption` is read by no scoring code; `OneDayOptionTest.itDoesNotChangeWhatADogScores`. |
| A21 | **How it prints**: "(One Day Option)" after the dog's name, on every built-in sheet and every custom one, without the sheet asking for it, as "(scratched)" is. A sheet without a name column marks the dog's number instead. The two built-in sheets that list dogs by number alone (Daily score sheet; All dogs, all days) have a One Day Option column that says Yes, and is left out while no dog on the sheet is one. A custom sheet that has the column is not marked on the name as well. The hunt summary marks the dog in its placings, awards and scratches and counts the One Day Option dogs when there are any. The words are printed in full; no abbreviation was given. | `lib/reports.js` (`toCells`, `appendixSections`), `Reports/format.js`, `builtin.js`, `HuntSummaryReport.jsx`. |
| A22 | **Where it is ticked and seen on the screen**: the last box of a row on Add dogs (after the registration number, so a hunt that does not use it types a row as before), Edit dog, the dialog that registers a dog from a cross, and a tenth CSV column (`yes`, `y`, `x`, `1` or `true`; empty or `no` for the others; anything else is reported and the row skipped). The dog list shows a tag beside the name. The standings on Home, View scores, the scratch sheet and the Awards page do not show it: they are pages, not sheets. | `AddDogs.jsx`, `EditDog.jsx`, `ScoreEntry.jsx`, `Dogs.jsx`, `csv.js` (`normalizeYesNo`). |
| A23 | The **Judge list** prints every judge in number order, whether they have recorded anything or not, with the **member PIN when at least one judge has one**. "Just the judge information" is the three things a judge has here: number, name, PIN. If the PIN should not be on paper, the column comes off the sheet. | `builtin.js` (`judge-list`). |
| A24 | The **Dog list** has exactly the five columns that were named: no stake, no town, no registration number, no points. It lists every dog in number order, scratched dogs included and marked, and asks for the stake so that a dual hunt can print one list per stake (all dogs unless chosen). Both lists are in a group of their own, "Lists", under Daily on the Reports page. | `builtin.js` (`dog-list`), `Reports.jsx`. |
| A25 | Grand total points in landscape **keeps the type size of the other sheets**. The Daily score sheet, the other landscape sheet, is set smaller because of its many number columns; the placings have room once the page is turned. The report builder therefore has two boxes where it had one ("Print landscape" and "Smaller type"); a custom sheet saved as a wide sheet before keeps both. A custom copy of Grand total points made before this change is a copy of the portrait sheet and stays portrait until the box is ticked. | `builtin.js` (`compact: false`), `ReportGenerator.jsx`, `ReportBuilder.jsx`. |

From 2026-12-13 (registration numbers, and unregistered dogs shown to the judges; Q43 and Q44 above).
The two requests said what was wanted and left the detail to the build. These are its choices, **built
on an assumption** and listed to the author with the summary of the work. Each is easy to change.

| # | Assumption | Where |
| - | ---------- | ----- |
| A13 | The registration number is **free text, kept as typed** (no change of case, spaces around it dropped), **40 characters at most**, and **not checked against other dogs**: two dogs may carry the same one. It never identifies a dog here; the dog number does. | `DogEntity.tidyRegistrationNumber`, `REGISTRATION_NUMBER_LENGTH`; `DogService.createDogs`, `editDog`. |
| A14 | **Where it shows without being asked for**: a column in the dog list once one dog has one, and the Grand total points sheet with its special awards underneath. The daily sheets, the Daily score sheet and View scores do not show it; the report builder offers the column for any sheet about dogs. In a CSV file it is a ninth column, or a header such as `registration number`, `reg no` or `registry`. The dog list is still searched by dog number only. | `Dogs.jsx`, `builtin.js` (`top-dogs-overall`), `reports.js` (`appendixSections`), `csv.js`. |
| A15 | **Skip keeps the number.** Until now a skipped number was not saved anywhere; the cross was stored without it and nothing could be shown to anyone afterwards. It is now kept with the cross at its place, without points. Crosses saved before this version have nothing kept: they cannot be found again by the program. | `DogService.writeUnregistered`, `V6__registration_number_and_unregistered_dogs.sql`. |
| A16 | A kept number is **settled by correcting its cross**, and by nothing else: the right number typed over it, the dog registered and the cross saved, the row emptied, or the cross deleted. **Registering the dog later does not score it by itself**: a dog registered on Add dogs has no points from that cross until the cross is opened and saved. Until then it is listed as "registered since, not scored"; opening the cross puts it back at its place with the points of that place, to be checked against the card. | `DogService.checkCross` (a registered number cannot be sent as skipped), `describeCross`, `ScoreEntry.jsx` (`registeredSince`). |
| A17 | A cross may hold **nothing but numbers that are not registered** (a card with one dog on it, and the number unknown). It is saved, listed in View scores and counted in the Day list, and it sets the start time of its day like any first cross. The Judge summary and the hunt summary count crosses from their scores, so such a cross is not in those counts. | `DogService.checkCross`, `removeEmptyCrosses`, `removeScore`. |
| A18 | On the **Judges page** the column is there only while a cross has a number to check, so a tidy hunt sees the page as it was. A cross of a judge who has been removed from the list is shown in the notice above the table. The **sheet** lists every judge unless a judge is asked for in a custom copy, in the order judge, day, time, and asks for the day with "all days" first. | `Judges.jsx`, `builtin.js` (`unregistered-dogs`), `ReportDatasetService.unregisteredDataset`. |
| A19 | **Emptying the row** of a kept number, when the judge says no dog was there, moves the dogs behind it up one place and their proposed points with them; points that were typed in by hand stay. This is what emptying any row of a saved cross does. | `ScoreEntry.jsx`. |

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
| F1 | `editDog` validated the **existing** dog's name instead of the submitted one, so a dog could be renamed to an empty string. | Validates the submitted name; owner is required too, as in the UI. Since 2026-12-31 neither is asked for (Q58): the submitted values are still the ones checked, and the stake is what is left to check. |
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
| F37 | A dog number that was skipped in a cross because it is not registered was **not saved anywhere**: the message "1 dog skipped" was the last anyone saw of it, and the judge could not be asked which cross or which place it was. | The number is kept with its cross and shown to the judge until the cross is corrected (Q44, A15, A16). Schema version 6. |
| F38 | A dog could not carry the number another organization knows it by; it went into the name or was left out. | An optional registration number on the dog, on the Grand total points sheet and as a column for any sheet (Q43). |
| F39 | A dog entered as a One Day Option could not be told from the others, on the screen or on paper. | A box to tick where the dog is entered, a tag in the dog list, and the mark beside the dog on every sheet (Q48, A20 to A22). Schema version 7. |
| F40 | The judges and the dogs could only be printed with their scores (Judge summary; the standings sheets), or by building a custom sheet. | Two built-in sheets without scores, "Judge list" and "Dog list" (Q45, Q47). |
| F41 | Grand total points printed portrait, where its nine or ten columns of names broke onto two lines. | The sheet prints landscape, in the type size it had (Q46, A25). |
| F42 | Endurance on day 3 was 30 percent, and on day 4 40, in every hunt: a hunt run by another percentage could not be scored. | The two percentages are settings of the hunt, on the form where the hunt is created and edited; totals are added in hundredths so any whole percentage stays exact (Q49, A26 to A30). Schema version 8. |
| F43 | A hunt that numbers its all-age dogs even and its derby dogs odd could not have the stake set from the number: ranges cannot say it, so every dog's stake was picked by hand. | Stakes by evens and odds beside the number ranges, either way round, with 0 and 00 both even (Q50, A31 to A34). Schema version 9. |
| F44 | The judges of a hunt were still there in the next one, although Create a hunt and the guide said a new hunt clears them. | A new hunt deletes the judges with the dogs, scores and scratches (Q51, A35). |
| F45 | The Daily score sheet printed 0 for every total of a scratched dog, so what the dog had scored could not be read from the sheet that lists every dog. | The sheet, and All dogs, all days, print what the dog earned, with the scratch beside it; the placings are unchanged (Q52, A36). |
| F46 | The sheets were set in a thin dark grey at a size that was hard to read on paper, every heading had the same pale background, and nothing was boxed as on the sheets the hunts are used to. | Black type a step larger and heavier, headings in colour with one each for Hunting, Trailing, Speed and drive and Endurance, blocks on five sheets, and a Report options page for the size and the colours (Q53, A37 to A40). |
| F47 | A hunt run by the National Rules, with one score kept in any interval of the minutes, could not be scored: the program only knew blocks counted from the start time. | Time scoring is a setting of the hunt, Blocks or Intervals; by intervals each dog's day keeps the crosses that give its highest total, worked out exactly (Q54 to Q56, A41 to A44). |
| F48 | Other minutes on Edit hunt applied to crosses entered from then on. The crosses already saved kept their old block numbers and new crosses of the same day got new ones, so one day could be scored partly by blocks of 5 and partly by blocks of 10, with block numbers that meant two things. | A change of the time scoring, the minutes included, scores every day of every dog again, after a list of what changes and a backup (A45, A46). |
| F49 | The pages called the block length the "scoring interval", the hunts' word for the other way of scoring, and the report builder called the boxes of a sheet "blocks". | Time scoring, Block length or Interval length, "No, block 3" on the Scores page, the Block column of the scores dataset, Boxes in the report builder (A49, A50). |
| F50 | **Installing a newer version over an older one deleted the data folder: the database, the backups, the past hunts and the report options. Since 3.0.0, with every installer.** The program was installed into `%LOCALAPPDATA%\TrackHounds`, the folder it keeps its data in, and jpackage's installer removes the folder of the version it replaces with everything in it. Uninstalling did the same. The guides said the data was kept. Found on 2026-12-26 when the updater's first real run failed; shown on a trial copy. | Built 2026-12-26, to be released as 3.9.2: the program is installed into `%LOCALAPPDATA%\TrackHoundsProgram`; the installer deletes what older versions remember of their folder before it removes them, so they take only their own files, and stops if it cannot; the new version clears the old program's leftovers out of the data folder; the release workflow installs an old release with files in its folder and runs the new installer over it before anything is published (A63 to A65, A68, A69). What was deleted before cannot be brought back. |
| F51 | The updater of 3.9.0 and 3.9.1 could not install: the installer ended with 1603, because the helper had its log open in a folder the installer was removing. A second click left Windows with the new version registered and the old program running. | The helper is written to the temporary folder, works there and keeps no file open; and with F50 fixed the installer no longer removes the folder (A66, A67). |
| F52 | On Add dogs, what the server refused was named by the dog's place in the list that was sent. With an empty row above it, that is another row of the table: the wrong cell was marked, and the message ("Existing dog with matching number.") did not say which row it meant. | The page keeps each dog's row, marks that row's cell and says "Row 4: Existing dog with matching number." |
| F53 | A dialog with a form opened with the focus on its close button, not in the field that asked for it: the fields are made while the dialog is still closed, and the browser then gives the focus to the first thing that takes it. Enter closed the dialog instead of saving the form (Register dog, Add judge, Add award, Change the start time). | `Dialog` gives the focus to the field marked `autoFocus` once it is open. A question without a field (Remove dog?) still opens on its close button, so Enter does not confirm it. |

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
- Scoring the crosses again after a change of the number ranges (`StakeChangeService`) does not know about
  kept numbers that are not registered. In such a cross the dogs behind the number are compared with a
  ladder that leaves it out, so their points look typed in: they are kept and listed for checking, which is
  the safe side, but the list is longer than it need be.
- A cross that holds only numbers that are not registered is not counted on the Judge summary or the hunt
  summary, which count crosses from their scores (A17).
- The registration number is not searched for on the dog list and not compared between dogs (A13, A14).
- A One Day Option dog is not held to one day: scores entered for it on any day count, and nothing warns
  when it is scored on a second day (A20). The mark is not shown on the Home standings or in View scores
  (A22).
- Landscape from the application window is set through the print dialog of the printer; it has not been
  seen on paper from there (see the conversion plan, "Not verified").
- Only the hunt summary prints the endurance percentages. A Daily score sheet from a hunt with 25 percent
  on day 3 does not say so; its figures are right, but a reader who checks them by hand needs the summary
  beside it (A30).
- A change of the endurance percentage on Edit hunt is not asked about first and is not listed anywhere
  afterwards beyond the message of the save (A29).
- The report options stay on the computer they were set on: a backup, a past hunt and an exported hunt
  do not carry them (A39).
- At the Standard size the longest names take two lines on the sheets with four columns of names
  (Grand total points, the daily sheets, the Dog list); Smaller sets them as before (A37).
- The colours and the blocks have been seen on the screen and in the frame a browser prints, not on
  paper and not from the application window (see the conversion plan, "Not verified").
- Only the Daily score sheet and All dogs, all days print what a scratched dog earned; Overall speed
  and drive and Home show it on 0 (A36).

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
  "register dog N now" inline. Done since: Register and Skip on the row (F13), and from 2026-12-13 a
  skipped number is kept with its cross and shown to the judge (F37).
- **A dog number nobody knows, shown to the judge** (2026-12-13): done. The Judges page lists, beside each
  judge, the crosses that hold a number that is not registered, each a link that opens the cross with the
  number back in its row; a notice above the table counts them and links to the sheet "Unregistered dogs
  in crosses" for printing. The score keeper is told where the number went when the cross is saved, and
  View scores marks the cross and the row.
- **Registration numbers** (2026-12-13): done. One more box at the end of each row on Add dogs, on Edit dog
  and in the register-on-the-spot dialog, never required; a ninth column in the CSV file. The dog list
  gets the column once a dog has one.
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
