# TrackHounds quick start

Everything you do at a hunt, in order. The same steps are on the **Docs and help** page inside
TrackHounds, and the Home page shows a checklist until the hunt is set up.

## Install and open

1. Download `TrackHounds-<version>.exe` from the
   [latest release](https://github.com/hctynch/trackhounds/releases/latest) and run it. If Windows
   warns that the publisher is unknown, choose **More info**, then **Run anyway**.
2. Open TrackHounds from the Desktop or Start menu shortcut. The window opens and a tray icon appears
   next to the clock. Nothing else is needed: no internet, no Docker, no Java to install.
3. Close the window to quit. Everything is saved as you work.
4. When a newer version is out, Home says so (TrackHounds asks GitHub once when it starts, if the
   computer is online). **Download update** fetches it while you work; **Install and restart** then
   saves a backup, closes TrackHounds, installs the new version and starts it again. Nothing is
   downloaded or installed without a click, and **Later** puts the notice away. Do this before a
   hunt, not in the middle of one: a second computer that takes the hunt over needs the same version.

![The Home page](screenshots/home.png)

## Before the hunt

### 1. Create the hunt

Home → **Create a hunt**.

| Setting          | What it means                                                                                 |
| ---------------- | --------------------------------------------------------------------------------------------- |
| Title, dates     | Printed at the top of every report.                                                           |
| City, state      | Where the hunt is held. Printed at the top of every report as the location.                   |
| President, Master of Hounds | Printed on the hunt summary.                                                       |
| Days             | 1 to 4. Reports and the score entry only offer these days.                                    |
| Time scoring     | **Blocks** or **Intervals**, and the minutes (normally 5). **Blocks**: each day is cut into blocks of those minutes from its start time (7:00 to 7:04, 7:05 to 7:09, and so on), and a dog keeps its highest cross in each block. **Intervals**: a dog keeps one cross in any stretch of those minutes, wherever it falls (a cross kept at 7:07 is the only one kept from 7:03 to 7:11), and the program keeps the crosses that give the dog its highest total for the day. Blocks never give a dog less than intervals do. With 0 minutes every cross counts. |
| First-dog points | Points for the first dog in a cross (normally 35).                                            |
| Point step       | How many points fewer each following dog gets (normally 5).                                   |
| Scoring method   | **Standard**: points count down to zero (35, 30, 25, 20, 15, 10, 5, 0). **Pack scoring**: points stop at the minimum (normally 15) and every dog after that also gets it (35, 30, 25, 20, 15, 15, 15). |
| Endurance, day 3 and day 4 | The share of the day's speed and drive that endurance adds on those days, in percent: normally 30 and 40. Days 1 and 2 are 10 and 20 in every hunt. Only the days the hunt has are shown. |
| Stake            | All age, derby, or dual. A dual hunt scores the two stakes as separate crosses.                |
| Stakes by number | Which dog numbers are all age and which are derby, so a dog gets its stake when its number is typed. **Number ranges**: each range starts at a number and runs up to the next. **Evens and odds**: the even numbers are one stake and the odd numbers the other, whichever way round you choose; 0 and 00 are two dogs, and both are even. Either can be corrected after the hunt has started (see Fixing mistakes). |

![Hunt settings](screenshots/hunt-edit.png)

With **Evens and odds** chosen, the panel asks only which way round the two stakes go:

![Stakes by evens and odds](screenshots/stakes-evens-odds.png)

### 2. Add the judges

**Judges** → **Add judge**. Each judge has a number; scores are recorded against it. The member PIN
is only a reference and is never checked. **Reports → Judge list** prints the judges on their own:
number and name, and the PIN where one is entered.

During the hunt the same page shows, beside each judge, the crosses they reported with a dog number
that is not registered, so the judge can be asked about them.

![The judges, with the crosses to check](screenshots/judges.png)

### 3. Register the dogs

**Dogs → Add dogs**. **A dog needs only its number.** The name, sire, dam and owner can be left
empty and filled in later (**Dogs → All dogs**, the pencil on the dog's row), or not at all: the dog
is scored and printed by its number either way. Two ways:

- **Type the rows.** Arrow keys move between cells. Sire and dam suggest names already typed on the
  page, so a litter is quick to enter. The owner at the top applies to every row without one.
- **Import CSV.** Click **Import CSV** and pick a file with the columns
  `number, name, stake, sire, dam, owner, owner town, owner state, registration number, one day option`
  (only the number is needed, so a file of numbers, one to a line, is enough; a header row is
  optional, extra columns are ignored, stake may
  be left blank to use the hunt's number ranges or evens and odds, and the one day option column says `yes` or is left
  empty). **Download template** on the same page saves an example
  file to start from. Rows that cannot be read are listed and skipped; the rest land in the table for
  checking before you save.

Dog numbers are digits only and leading zeros count: **0 and 00 are two different dogs**.

The **registration number**, the last box to type in of each row, is the dog's number with another organization:
letters and digits, as that organization writes it. It is never required; a hunt that does not use
them leaves the column empty. Where dogs have one it is shown in the dog list, printed on **Grand
total points**, and offered as a column in the report builder. It can be added or corrected later on
**All dogs** → edit the dog.

**One Day Option**, the box at the end of each row, is ticked for a dog entered that way. The dog list
shows it beside the name, and every sheet that prints the dog says so: **(One Day Option)** after the
name, or a One Day Option column on the two sheets that list dogs by number alone (Daily score sheet
and All dogs, all days). It is a mark and nothing else: the dog is scored and placed like any other.
It can be ticked or cleared later on **All dogs** → edit the dog.

**Reports → Dog list** prints the dogs entered, in number order, with number, name, sire, dam and
owner and no scores.

![Registering dogs](screenshots/add-dogs.png)

![The dog list, printed](screenshots/report-dog-list.png)

## Each day

### 4. Enter the first cross and set the start time

**Scores → Enter scores**. Pick the day and type the day's start time with the first cross; in a
hunt scored by blocks, every later cross that day falls into a block counted from it. Times can be typed without the colon: `0600`
and `06:00` are the same time, and so are `1300` and `13:00`. If the start time turns out to be wrong, use
**Change start time**: by blocks, the day's crosses are sorted into blocks again and every dog's points
are recalculated. By intervals the start time does not decide which crosses count.

### 5. Enter each cross

Cross time, judge, then the dogs in crossing order. Points fill in from the hunt's scoring (standard or
pack) and can be typed over per dog.

- **Enter moves to the next box**: from the cross time to the judge, then down the dog numbers. On an
  empty dog row it moves to **Save cross**, and Enter there saves. On the last row it adds a row. Tab
  and the arrow keys still work and also reach the points boxes.
- The judge number is kept for the next cross.
- **Last crosses entered**, under the form, lists the three crosses typed in most recently, newest
  first, whatever their day or cross time, each with an **Edit** link.

- A dog that is not registered stops the save with a message: **register it on the spot** or **skip
  it**. Registering asks for nothing: the number is in the cross already, so **Register dog** and
  Enter is enough, and the name and owner can follow later. The other dogs keep their places. A
  skipped number gets no points, but it is kept with the
  cross and shown to its judge on the **Judges** page until the cross is corrected (see *A dog number
  nobody knows* under Fixing mistakes).
- A cross time earlier than that judge's last cross shows a warning, in case the time was mistyped,
  and so does a second cross by the same judge at the same time.

![Entering a cross](screenshots/score-entry.png)

### 6. Enter the hunting and trailing scores

**Scores → Hunting and trailing**. A hunting or a trailing score is a single entry: one dog, the
points, the judge who gave them and the time. Choose **Hunting** or **Trailing** at the top of the
form and the day, then type the time, the judge, the dog and the points.

- **Enter moves to the next box**, and from the points box it saves. The judge is kept for the next
  score.
- As the dog number is typed the page names the dog, and says so when the dog already has a score in
  that category on that day, in case a card is being entered twice.
- The scores of the chosen day are listed beside the form, the one entered last on top. The pencil
  opens a score to correct it (any part of it, also whether it is hunting or trailing); the bin
  deletes it.
- Every score counts in full, whatever its time: blocks and intervals are a rule of crosses only.

![Entering a hunting score](screenshots/hunting-trailing.png)

### 7. Scratch withdrawn dogs

**Scratch sheet** → fill in the dog number, day, time, judge and reason. The list has the faults of
the fault list with their abbreviations (**B** Babbling, **CBO** Crated by Owner, **FA** Failed to
Answer, **FTH** Failed to Hark, **H** Howling, **L** Loafing, **RBT** Running Back Track, **RCT**
Running Covered Tracks, **RDT** Running Dog Tracks, **RTC** Return to Cast, **WD** Withdrawn) and
**Other** with a note for anything else. The sheets print the fault in words. A scratched dog keeps what it scored each day and stays in that day's ranking,
marked **(scratched)**, but it stands on 0 for the hunt and is not placed in the final standings.
The Daily score sheet and All dogs, all days still print what the dog earned, with the scratch beside
it. Removing the scratch gives the dog its totals and its place back.

### 8. End of the day

**Reports → Daily speed and drive** for the day, then **Print**. It ranks the day by speed and drive
only; empty **Number of dogs** to list every dog. Home shows the daily and overall
standings as scores come in; a dog's hunting and trailing of the day are written under its name. In a dual hunt, switch Home between **Both stakes**, **All age** and
**Derby**: each stake is placed on its own, and with both listed together every dog carries its stake tag.

## End of the hunt

### 9. Enter the special awards

**Awards** → **Add award**. Name the award and enter the number of the dog that won it, with an
optional note. **Best Mouth**, **Classiest Hound** and, for after the bench shows, **Best in Show**
and **Best Opposite Sex** are offered as one click each; any other name can be typed. The same
award can go to more than one dog, for instance one per stake. Awards print on the **Special awards**
sheet, on the hunt summary, under the placings on **Grand total points**, and beside the dog's name on
**Overall speed and drive**. The report builder has an **Awards** column for custom dog sheets.

![Special awards](screenshots/awards.png)

### 10. Print the final sheets

| Report                    | What it is                                                                             |
| ------------------------- | -------------------------------------------------------------------------------------- |
| Hunt summary              | One page: hunt details, settings, entries, each day, top placings per stake, special awards, scratches. |
| Grand total points        | The final placings by grand total points (GTP), top 40 unless changed: place, dog, GTP, name, the registration number where dogs have one, sire, dam, owner and the owner's town and state, then the special awards and the judges. President and Master of Hounds are in the header. Prints landscape. |
| Daily score sheet         | Every dog in number order: hunting, trailing, speed and drive and endurance for each day with their totals, the grand total and the scratch. A scratched dog keeps its scores and totals on this sheet, with the scratch beside them. Prints landscape. |
| Overall speed and drive   | Speed and drive totals with the daily breakdown, for all dogs or one stake, with each dog's special awards. |
| All dogs, all days        | Speed and drive and endurance for every dog on every day, with the total it earned, scratched or not (the Daily score sheet is the fuller version). |
| Special awards            | Every award with the dog that won it and its owner.                                    |
| Scratches                 | Every withdrawn dog with the judge and reason.                                         |
| Judge summary             | Crosses and dogs scored by each judge per day, the hunting and trailing scores they gave, the scratches they recorded, and how many dog numbers in their crosses are not registered. |
| Unregistered dogs in crosses | Judge by judge, the crosses that hold a dog number that is not registered: the number, its place, and the cross as it was entered with that number in brackets. The list to go through with the judges. |
| Dog list                  | Every dog entered, in number order: number, name, sire, dam and owner. No scores.       |
| Judge list                | The judges in number order: number and name, and the member PIN when one is entered. No scores. |
| Scores for one dog/judge  | Every cross, and whether it counted, for checking a query.                             |
| Hunting and trailing scores | Every hunting and trailing score with its time, dog, judge and points, for one day or all of them: the list to check against the judges' cards. |
| Custom reports            | Your own sheets from the report builder (**New report**, or **Customise** on any sheet). A sheet can be set in boxes there: a box around every cell, or around the place only. |

![The hunt summary](screenshots/report-hunt-summary.png)

A dog entered as a **One Day Option** is marked on every one of these sheets where it is printed.

The final placings, with the special awards and the judges underneath. The sheet prints with the page
turned sideways (landscape):

![Grand total points](screenshots/report-grand-total-points.png)

Every dog's days side by side, each kind of score under a heading of its own colour. A scratched dog
keeps its scores and its totals here, with the scratch at the end of its row:

![The daily score sheet](screenshots/report-daily-score-sheet.png)

**Reports → Report options** sets how every sheet looks: the size of the text (**Smaller**,
**Standard** or **Larger**) and the colours of the headings, one for the sheet and one each for
Hunting, Trailing, Speed and drive and Endurance. Pick a colour from the row or type a colour code of
your own; the sample sheet underneath follows, and can be printed to see the colours on paper before
they are saved. The options are kept with the application, so they stay when a new hunt is started.

![Report options](screenshots/report-options.png)

### 11. Keep a copy of the data

**Backups** → **Save a backup** writes a copy to the backups folder inside the data folder. Do this at
the end of every day. A backup can be restored from the same page, and a safety copy of the current
data is taken before any restore. For a copy outside this computer, export the hunt to a flash drive
(next step).

A newer TrackHounds is installed by running its installer over the old one. Never uninstall a version
up to 3.9.1 first: that removes its data folder, backups and past hunts with it. The installers
before 3.9.2 removed it even on an upgrade; from 3.9.2 on the data stays.

### 12. Take the hunt to another computer

One person exports, the other imports. The hunt travels as one file.

1. **On the computer that has the hunt**: plug in a flash drive and choose **Export hunt** on Home (or
   **Export this hunt** on Backups). The drive is listed by its name. **Save to this drive** writes the
   hunt into the drive's `TrackHounds` folder, named after the hunt and the time. **Save somewhere
   else** opens the Save window instead, for an external hard disk or any other folder.
2. Take the drive out with Safely Remove Hardware.
3. **On the other computer**: plug the drive in and choose **Import a hunt**, on Home when no hunt is
   open yet and otherwise on Backups. The hunt files on the drive are listed, newest first, each with
   the hunt's name, its dogs and scores and when it was saved. **Choose** one, read what the dialog
   says is in the file and what is open on this computer, then **Open this hunt**. The hunt that was
   open is saved to past hunts first, so nothing is lost. **Choose a file** takes a file from
   anywhere else.

![Exporting a hunt to a flash drive](screenshots/export-hunt.png)

![Importing a hunt](screenshots/import-hunt.png)

- A drive that is plugged in while the dialog is open shows up by itself.
- A file that holds fewer scores than the same hunt open on the computer is called an older copy
  before it is opened. **Keep in past hunts only** files it away without opening it.
- A file written by a newer version of TrackHounds is not opened: update the computer first
  (**Docs and help → Check for updates**, then **Download update** and **Install and restart**;
  it needs an internet connection).

### 13. Start the next hunt

Home → **New hunt**. Leave **Save this hunt to past hunts first** checked: the finished hunt is kept
on the Backups page under past hunts, where it can be opened again later. The new hunt then starts
empty: no dogs, judges, scores, scratches or awards. Report options and your own sheets stay.

## Fixing mistakes

| Mistake                | What to do                                                                                              |
| ---------------------- | ------------------------------------------------------------------------------------------------------- |
| A wrong cross          | **View scores** shows one day at a time, 50 crosses to a page, and opens on the latest day scored: choose the day, or type the dog or judge number, to find the cross. **Edit** on the cross: correct its day, time, judge, dogs or points and save. To take one dog out, empty its row. **Delete** removes the whole cross. Points are recalculated for every dog. |
| A dog number nobody knows | A number in a cross that is not registered and was skipped has no points. **Judges** lists these crosses beside each judge, and **Reports → Unregistered dogs in crosses** prints them. When the judge has said which dog it was, click the cross on the Judges page: it opens with the number back in its row. Type the right number over it, or **Register dog** if the dog only was not registered, or empty the row if no dog was there, and save. The dog gets the points of its place and the cross leaves the list. Registering the dog on Add dogs does not score it: open the cross and save it once. |
| A wrong start time     | **Enter scores → Change start time**. By blocks, the day's crosses are sorted into blocks again from the new time. By intervals only the time changes: the same crosses count. |
| Blocks instead of intervals, or the wrong minutes | Home → **Edit hunt** → choose **Blocks** or **Intervals** under Time scoring, or correct the minutes, and save. Every day of the hunt is scored again: the crosses keep their points, and which of them count is decided again. Before anything is saved you are shown each dog's day whose speed and drive changes, with the figure before and after, and a backup named "before time scoring change" is written first. |
| A wrong dog number     | **All dogs** → edit the dog → change the number. Its scores and scratches move with it.                 |
| Scratched by mistake   | **Scratch sheet** → remove the scratch. The dog's totals and place come back.                           |
| A wrong hunting or trailing score | **Hunting and trailing** → find it in the list of its day (type the dog number in the search) → the pencil corrects it, the bin deletes it. The dog's total is recalculated. |
| Wrong number ranges, or evens and odds the wrong way round | Home → **Edit hunt** → correct the ranges, turn the evens and odds round, or go from one to the other, and save. Every registered dog takes the stake of its number, and in a dual hunt the crosses already saved are scored again on the right ladders. Before anything is saved you are shown which dogs move and which crosses change, and a backup named "before stake change" is written first. Points a judge typed in by hand stay as typed; they are listed afterwards with a link to each cross. Changing the stake of the hunt itself (to or from dual) does the same. |
| Other wrong hunt settings | Home → **Edit hunt**. The first-dog points, point step and scoring method apply to crosses entered from then on; crosses already saved keep their points. The endurance percentage of day 3 or 4 is different: changing it adds the total of every dog up again, and the crosses stay as they were entered. |
| Wrong dog details      | **All dogs** → edit the dog (name, registration number, stake, One Day Option, owner, sire, dam).        |
| Something went badly   | **Backups** → restore the last backup, or the safety copy taken before a restore.                       |
| Need last year's hunt  | **Backups** → past hunts → **Open**. The current hunt is saved to past hunts first.                     |
| A hunt file will not open | **Import a hunt** says the file was written by a newer version: update TrackHounds on this computer (**Docs and help → Check for updates**) and import it again. |
| An update was not installed | Home says why once TrackHounds is back, and the version from before is still there with all its data. **Install and restart** again (the download is kept), or download the installer from the latest release and run it with TrackHounds closed. |
| Imported the wrong file | **Backups** → past hunts → **Open** the hunt that was open before; it was saved there when the file was opened. |

Correcting a cross opens it on the score entry page, filled in as it was saved:

![Editing a cross](screenshots/edit-cross.png)

The crosses that hold a dog number nobody knows, as the sheet for the judges prints them:

![Unregistered dogs in crosses](screenshots/report-unregistered-dogs.png)

Correcting the number ranges says what it will change before it is saved:

![Correcting the number ranges](screenshots/stake-change.png)

Going from blocks to intervals, or back, or to other minutes, does the same: it lists each dog's day
whose speed and drive would change, and nothing is saved until you say so.

![Going from blocks to intervals](screenshots/time-scoring-change.png)

## How points are worked out

- Each cross awards the first dog the first-dog points and every following dog the point step less,
  down to zero. With **pack scoring** the points stop at the hunt's minimum (normally 15) and every
  dog after that also receives the minimum.
- Which crosses count is the hunt's **time scoring**, with its minutes (normally 5).
  - By **blocks**, each day is cut into blocks from its start time: 7:00 to 7:04, 7:05 to 7:09, and
    so on for a start at 7:00. A dog keeps its highest cross in each block, and of two equal ones the
    later. What a dog scored in one block has no bearing on the next: a 35 at 7:04 and a 35 at 7:05
    both count.
  - By **intervals**, a dog keeps one cross in any stretch of those minutes, wherever it falls. A
    cross kept at 7:07 is the only one kept from 7:03 to 7:11, and the next can be kept at 7:12. The
    program keeps the crosses that give the dog its highest total for the day, and that can mean
    dropping a high cross for two lower ones either side of it: with 35 at 7:07, 20 at 7:04 and 20
    at 7:10, the two of 20 are kept, 40 points instead of 35. Of two choices with the same total,
    the one with the later cross is kept.
  - Blocks never give a dog less than intervals do.
  - **View scores** says of every cross that did not count why: the block it lost, or the kept
    crosses it is too close to. The **Scores for one dog** report shows every cross and whether it
    counted.

  ![The scores of a hunt scored by intervals](screenshots/scores-intervals.png)

- **Speed and drive** for a day is the sum of the counted crosses. **Endurance** adds a share of it:
  10 % on day 1, 20 % on day 2, and on days 3 and 4 the percentage the hunt sets (30 % and 40 %
  unless it was changed when the hunt was created, or later on **Edit hunt**). Nothing is rounded:
  455 on day 1 earns 45.5, and 35 at 25 % earns 8.75.
- **Hunting** and **trailing** scores are single scores a judge gives one dog. Every one counts in
  full, whatever its time, and endurance is not taken on them.
- The **grand total** is every day's speed and drive plus endurance, plus the hunting and trailing
  scores. A day is still ranked by its speed and drive only.
- A scratched dog keeps its daily scores, but it stands on 0 for the hunt and is not placed. The
  Daily score sheet and All dogs, all days print what it earned all the same.
- Dogs with the same score are placed by their last crossing: the dog that crossed later wins the tie
  (the later day, then the later time), whether or not that crossing counted. If they were in the same
  last crossing, the dog that crossed ahead in it is placed higher.
- In a dual stake hunt, the all age and derby dogs in one cross are scored as two separate crosses.
