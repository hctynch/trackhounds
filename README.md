# trackhounds

_By: Hunt Tynch_

---

## **_Tools and Technologies_**

![Java](https://img.shields.io/badge/Java%2025-ED8B00.svg?style=flat&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-6DB33F.svg?style=flat&logo=Spring-Boot&logoColor=white)
![SQLite](https://img.shields.io/badge/SQLite-003B57.svg?style=flat&logo=SQLite&logoColor=white)
![React](https://img.shields.io/badge/React-61DAFB.svg?style=flat&logo=React&logoColor=black)
![Vite](https://img.shields.io/badge/Vite-646CFF.svg?style=flat&logo=Vite&logoColor=white)
![Tailwind](https://img.shields.io/badge/Tailwind%20CSS-06B6D4.svg?style=flat&logo=tailwindcss&logoColor=white)
![Axios](https://img.shields.io/badge/Axios-5A29E4.svg?style=flat&logo=Axios&logoColor=white)
![GitHub Actions](https://img.shields.io/badge/GitHub%20Actions-2088FF.svg?style=flat&logo=GitHub-Actions&logoColor=white)
![jpackage](https://img.shields.io/badge/jpackage-installer-0080ff.svg?style=flat)

---

## Score Tracking Software

TrackHounds is a modern scoring application designed to provide an alternative to outdated scoring software currently used in Master's Foxhunts. It allows users to efficiently manage hunts, track scores, and generate reports.

**TrackHounds 3 is a self-contained Windows desktop application.** Everything (the application, its Java runtime and the SQLite database) is inside the installer. It does not need Docker, an internet connection, or any other software. With an internet connection it can also [update itself](#update).

> Migrating from TrackHounds 2 (the Docker/Electron version)? See [Upgrading from version 2](#upgrading-from-version-2).

![Hunt dashboard with overall and daily standings](docs/screenshots/home.png)

---

## Needed Resources

- [**TrackHounds Installer**](https://github.com/hctynch/trackhounds/releases/latest) (`TrackHounds-<version>.exe` under `Assets`)
  - Or the portable `TrackHounds-<version>-win-portable.zip` if you prefer not to install anything
  - Nothing else: no Docker, no Java, no internet connection

---

## Usage & Help

### Live Demo

- Email me at `tynchhunt@gmail.com` to arrange a demo of TrackHounds

### Issues, Bugs, and Feature Requests

To report issues or request features:

1. Go to the [Issues](https://github.com/hctynch/trackhounds/issues) tab.
2. Click `New Issue` in the top right.
3. Select the appropriate template (e.g., Feature Request, Bug Report).
4. Fill in the template and click `Create`.

---

## User's Guide

New to TrackHounds? [docs/QUICK_START.md](docs/QUICK_START.md) walks through a whole hunt in order, from
creating the hunt to printing the final sheets, and lists what to do when something was entered wrong. The same
guide is on the `Docs and help` page inside the application.

### Install

1. **Download the Installer**

   - Go to the [latest release](https://github.com/hctynch/trackhounds/releases).
   - Under `Assets` download `TrackHounds-<version>.exe`.

2. **Run the Installer**

   - Windows may show _"Windows protected your PC"_ because the installer is not code-signed. Click `More info` and then `Run anyway`.
   - TrackHounds installs for the current user (no administrator password needed) and adds shortcuts to the Desktop and Start menu.
   - The program goes into `%LOCALAPPDATA%\TrackHoundsProgram`. Your data is kept apart from it, in `%LOCALAPPDATA%\TrackHounds`.
   - Later versions arrive from inside TrackHounds: see [Update](#update).

3. **Start TrackHounds**

   - Open TrackHounds from the shortcut. The application window opens and a TrackHounds icon appears in the system tray (next to the clock).
   - The window is TrackHounds' own (no browser involved). Should it fail to open, TrackHounds falls back to Microsoft Edge in "app mode" and then to your default browser; `--trackhounds.desktop.window=browser` forces that.

4. **Close TrackHounds**

   - Close the application window, or right-click the tray icon and choose `Quit TrackHounds`.
   - Data is saved as you work, so nothing is lost when closing.

### Update

From version 3.9.2 on, TrackHounds updates itself. Nothing is downloaded or installed without a click.

> **Coming from 3.9.1 or earlier: read this first.** Those versions were installed into the data folder, and the
> installers of that time removed that folder with everything in it when a newer version replaced an older one: the
> database, the backups and the past hunts. The installer of 3.9.2 and later does not. **Run it over the old version**
> and the data stays where it is. **Do not uninstall a version up to 3.9.1 by hand**: that still removes its data.
> To be on the safe side, copy `%LOCALAPPDATA%\TrackHounds` somewhere else before you start.
>
> 3.9.0 and 3.9.1 already show the notice below, but their updater could not install anything (the installer ended
> with code 1603). With 3.9.2 on offer it can; afterwards start TrackHounds once yourself from its shortcut.

![The notice of a new version on Home](docs/screenshots/update-notice.png)

- **The notice.** When TrackHounds starts on a computer that is online, it asks GitHub once whether a newer version is out,
  and Home says so when one is: what is new, `Download update` and `Later`. `Later` puts the notice away until TrackHounds is
  started again; a small mark stays on `Docs and help`. The question says nothing about the hunt or the computer (GitHub sees
  the internet address it comes from, as every website does). Without internet nothing happens and nothing is said.
- **Switching it off.** `Docs and help` has the box "Look for a new version when TrackHounds starts". Without it TrackHounds
  asks only when `Check for updates` on that page is clicked.
- **Download update** fetches the installer into `updates\` in the data folder while you go on working. A download that
  breaks off goes on from where it stopped. Before the file counts as ready, its size and its SHA-256 are compared with what
  GitHub lists for the release; a file that differs is deleted.
- **Install and restart** saves a backup, closes TrackHounds, runs the installer (a small window with a progress bar, no
  questions) and starts TrackHounds again, which says that it was updated. If the installer fails or is cancelled, the old
  version comes back and says so.
- **During a hunt.** A computer that takes the hunt over by flash drive needs the same version, because an older version
  refuses a hunt file that a newer one has opened. Update both computers, or wait until the hunt is over. The question before
  the install says so when a hunt is open.
- **A portable copy** (the zip) was not put there by the installer, so its new version comes from the download page: the
  notice has `Open the download page` in place of `Download update`.
- **A copy installed in a folder of your own choosing**: the installer is told the folder. If the folder's path has a space
  in it, the installer shows its pages instead and you choose the folder there, as at the first install.
- **By hand**, as before: running a newer installer over the installed copy upgrades it in place and keeps your data.

### Where your data is

Everything TrackHounds stores lives in one folder:

```
%LOCALAPPDATA%\TrackHounds        (for example C:\Users\<you>\AppData\Local\TrackHounds)
├── trackhounds.db                the database (the current hunt: dogs, judges, scores, scratches)
├── backups\                      backups saved from the Backups page (and safety copies taken before a restore or a database upgrade)
├── hunts\                        past hunts saved from the Backups page
├── logs\trackhounds.log          log files, useful when reporting a problem
├── updates\                      the installer of a new version while it waits to be installed; cleared after the update
├── settings.json                 whether TrackHounds looks for a new version when it starts (only there once the box was changed)
├── javafx-cache\                 native libraries of the application window, unpacked on first start
└── browser-profile\              private browser profile, only used when the window falls back to Edge or Chrome
```

- **Backup**: the `Backups` page saves a copy to `backups\` or downloads one to a folder of your choice, while
  TrackHounds is running. Every file is a complete copy of the current hunt.
- **Restore**: choose a backup on the `Backups` page (or upload any TrackHounds `.db` file). The current data is saved
  to `backups\` first, so a restore can be undone.
- **Past hunts**: save a finished hunt to `hunts\` before starting the next one (the `New hunt` dialog offers this), and
  open it again later from the same page. A hunt file from another computer can be imported the same way.
- **Start over**: create a new hunt, or close TrackHounds and delete (or rename) `trackhounds.db`.
- The tray icon menu and the `Docs` page open the data folder; the `Docs` page also opens the log file.
- The program itself is not in this folder. Since 3.9.2 it is in `%LOCALAPPDATA%\TrackHoundsProgram`, and uninstalling
  TrackHounds removes that folder and leaves this one. (Up to 3.9.1 the program was in the data folder, and uninstalling
  removed both.) A 3.9.2 or later that finds the old program's `app` and `runtime` folders in the data folder clears them away.

### Upgrading from version 2

Version 2 stored its data inside a Docker volume; version 3 stores it in `trackhounds.db`. Data is **not** migrated automatically (each hunt normally starts from an empty database anyway). After installing version 3 you can uninstall Docker Desktop and the old TrackHounds 2 application.

---

### Troubleshooting

#### The window did not open

- Right-click the TrackHounds icon in the system tray and choose `Open TrackHounds`.
- Or open the address shown in the `About TrackHounds` tray dialog (normally `http://127.0.0.1:8080/`) in any browser.

#### TrackHounds does not start

- If TrackHounds is already running, starting it again just opens a new window on the running copy.
- Look at `logs\trackhounds.log` in the data folder and attach it to a bug report.
- Re-running the installer repairs the installation without touching your data.

#### An update was not installed

- TrackHounds says why on Home after it has started again, with the code the installer ended with. Nothing is lost: the old
  version is still there, and a backup named `before update to <version>` was written before the installer ran.
- Try `Install and restart` again; the installer is still in `updates\` and is not downloaded twice. `updates\install-update.log`
  says what the helper that runs the installer did.
- Or download `TrackHounds-<version>.exe` from the [latest release](https://github.com/hctynch/trackhounds/releases/latest) and run it
  with TrackHounds closed.
- A download that keeps breaking off: `Check for updates` on `Docs and help`, then `Download again`. It goes on from where it stopped.

### Application Overview

The green rail on the left is the navigation. It always shows which hunt is loaded, and `Docs and help` at the bottom
opens the in-app guide, including where this installation keeps its data.

#### Home

The dashboard for the current hunt: how many dogs and judges are registered, the stake and the time scoring, and the
overall and daily standings (the grand total, and each day ranked by speed and drive). A dual hunt adds a `Both stakes / All age / Derby`
switch, and dogs are tagged with their stake whenever the list mixes stakes. `Edit hunt` and `New hunt` live in the page header.
Creating a new hunt clears the current one: its dogs, judges, scores, scratches and awards. A dog's number gives its
stake, set under `Stakes by number` on the hunt: by **number ranges**, or by **evens and odds**, where the even numbers
are one stake and the odd numbers the other (0 and 00 are two dogs, and both are even). Correcting the ranges on
`Edit hunt` after the hunt has started, or going from ranges to evens and odds or back, moves
every registered dog to the stake of its number and scores the saved crosses again: the page shows which dogs and crosses
change before anything is saved, writes a backup first, and leaves points a judge typed in by hand as they are.
Endurance adds 10 % of a day's speed and drive on day 1 and 20 % on day 2; for days 3 and 4 the hunt sets the
percentage itself (30 and 40 unless changed), when it is created or later on `Edit hunt`, where a change adds the total
of every dog up again.

The hunt also says how the times of the crosses are scored, under `Time scoring`: by **blocks** or by **intervals**,
with the minutes (normally 5).

- **Blocks**: each day is cut into blocks of those minutes from its start time. With 5 minutes and a start at 7:00 the
  blocks are 7:00 to 7:04, 7:05 to 7:09, and so on. A dog keeps its highest cross in each block; of two equal ones, the
  later. A 35 at 7:04 and a 35 at 7:05 both count, because they are in two blocks.
- **Intervals**: a dog keeps one cross in any stretch of those minutes, wherever it falls. A cross kept at 7:07 is the
  only one kept from 7:03 to 7:11; the next can be kept at 7:12. The program keeps the crosses that give the dog its
  highest total for the day, which sometimes means dropping a high cross for two lower ones either side of it: with 35
  at 7:07, 20 at 7:04 and 20 at 7:10, the two of 20 are kept (40), not the 35. The answer is worked out exactly, every
  time a cross of that dog and day is entered, corrected or deleted.

Blocks never give a dog less than intervals do. The choice is made when the hunt is created and can be corrected on
`Edit hunt`, as can the minutes: every day of the hunt is then scored again. The crosses keep the points they were
entered with; which of them count is decided again. The page lists each dog's day whose speed and drive would change
before anything is saved, and writes a backup first.

![The question before a hunt goes from blocks to intervals](docs/screenshots/time-scoring-change.png)

#### Dogs

- **All dogs**: every registered dog with its stake, owner, sire, dam and points, its registration number once
  one dog has one, and a **One Day Option** tag beside the dogs entered that way. Edit or remove a dog from the row;
  removing asks for confirmation. Editing can change the dog's number; its scores and scratches move with it.
- **Add dogs**: register several dogs at once. **A dog needs only its number**: the name, sire, dam and owner can be
  left empty and added later from All dogs, or never. Arrow keys move between cells, and sire and dam suggest names already
  typed on the page. Dogs take their stake from their number, by the hunt's number ranges or its evens and odds. `Import CSV` reads an entry list with the
  columns `number, name, stake, sire, dam, owner, owner town, owner state, registration number, one day option` ([template](frontend/public/dogs-template.csv), also `Download template` on the page) into the table;
  every column but the number may be empty or missing, so a file of numbers, one to a line, is a list of dogs.
  The registration number is the dog's number with another organization: optional, letters and digits as typed. It
  is printed on Grand total points when dogs have one and is a column the report builder offers.
  The box at the end of a row marks the dog as a **One Day Option**: every sheet that prints the dog says so beside
  it. It is a mark only and does not change the scoring.

![Registering dogs](docs/screenshots/add-dogs.png)

#### Judges

The judges of the hunt. Adding and editing happens in a small dialog; scores are recorded against the judge number.
Beside each judge the page lists the crosses they reported with a **dog number that is not registered**: the number was
skipped on score entry and has no points. Each line opens the cross, where the right number is typed over it, the dog
is registered, or the row is emptied. The sheet **Unregistered dogs in crosses** prints the same list for the judges,
and **Judge list** prints the judges on their own, without scores.

![The judges, with the crosses to check](docs/screenshots/judges.png)

#### Scores

- **Enter scores**: one cross at a time. Pick the day, enter the start time (the first cross of the day sets it), the
  cross time and the judge, then the dogs in crossing order. Times can be typed without the colon (0600, 1300). Points
  fill in from the hunt's scoring (standard, or pack scoring with a minimum) and can be changed per dog. Enter moves to
  the next box and the arrow keys move in every direction. The crosses typed in last are listed under the form. A dog
  number that is not registered is registered on the spot or skipped; skipped, it is kept with the cross, without
  points, and shown to its judge on the Judges page.
- **Hunting and trailing**: single scores a judge gives one dog. Choose hunting or trailing and the day, then type the
  time, the judge, the dog and the points; Enter moves from box to box and saves. The scores of the day are listed
  beside the form, where each can be corrected or deleted. Every score counts in full and goes on the dog's grand total.
- **View scores**: the crosses of a day with their dogs grouped under them, 50 to a page, opening on the latest day
  scored. Filterable by day, judge, dog or stake, with whether each score counted. A score that did not count says why:
  by blocks, the block it lost to a higher cross (`No, block 3`); by intervals, the kept cross or two crosses of the dog
  it is too close to (`No, 07:04 and 07:10 kept`). A cross is edited or deleted as a whole, and the list comes back to
  the same day and page afterwards.

![Scores grouped by cross](docs/screenshots/scores.png)

![The scores of a hunt scored by intervals](docs/screenshots/scores-intervals.png)

![Entering a cross](docs/screenshots/score-entry.png)

![Entering a hunting score](docs/screenshots/hunting-trailing.png)

#### Scratch sheet

Dogs taken out of the hunt, with the day, the time, the judge and the reason, and the form to record a new scratch.
The reasons offered are the faults of the hunts' fault list, each with the abbreviation a judge writes on the card:
B Babbling, CBO Crated by Owner, FA Failed to Answer, FTH Failed to Hark, H Howling, L Loafing, RBT Running Back
Track, RCT Running Covered Tracks, RDT Running Dog Tracks, RTC Return to Cast and WD Withdrawn, and **Other** for a
reason of the hunt's own, typed in. None is chosen to begin with. The scratch is kept, shown and printed with the
fault in words. The list is `SCRATCH_FAULTS` in `frontend/src/lib/hunt.js`.

#### Awards

Special awards given to a dog outside the scoring, such as Best Mouth or Classiest Hound, and Best in Show or Best
Opposite Sex from the bench show (these four are one click each): the name of the award, the dog that won it and an
optional note. They print on the Special awards sheet, on the hunt summary and beside the dog
on the final standings; the report builder has an Awards column for custom sheets.

#### Backups

Moving a hunt to another computer, backups and past hunts, all while the application runs.

- **Export** (`Export this hunt` here, `Export hunt` on Home) lists the flash drives that are plugged in and saves the
  whole hunt onto one as a single file; `Save somewhere else` opens the Save window for any other place.
- **Import** (`Import a hunt` here, and on Home when no hunt is open yet) lists the hunt files found on the drive with
  what is in them and opens the one you choose. The hunt that was open is saved to past hunts first. A file written by a
  newer TrackHounds is refused with a message to update.
- `Save a backup` writes a copy to the backups folder, and any backup can be restored (a safety copy is taken first).
- `Save current hunt` keeps a finished hunt in the past-hunts library, from where it can be opened again or deleted.

![Backups and past hunts](docs/screenshots/backups.png)

#### Reports

Printable sheets, grouped into daily, whole-hunt and detail reports and lists: daily speed and drive (one day ranked by speed
and drive only), **Grand total points** (the final placings, top 40 unless changed, with the special awards and the
judges underneath; landscape), the **Daily score sheet** (every dog with hunting, trailing, speed and drive and endurance for each
day, the grand total and the scratch; landscape), overall speed and drive, a one-page hunt summary, scratches, special
awards, a judge summary, the scores of one dog or one judge, the hunting and trailing scores, the unregistered dogs
in crosses, judge by judge, and two lists without scores: the **Dog list** (number, name, sire, dam, owner) and the
**Judge list**. Each report has a
preview with its options and a `Print` button that uses the normal Windows print dialog. A scratched dog keeps its
daily scores but stands on 0 for the hunt and is not placed; the Daily score sheet and All dogs, all days still print
the totals it earned, with the scratch beside them. A dog entered as a One Day Option is marked
beside its name on every sheet.

The sheets are set in black type with headings in colour: Hunting, Trailing, Speed and drive and Endurance each have
a colour of their own, and the hunt is named in a band under the title. Some sheets are set in boxes: a box around
every cell on the Daily score sheet and All dogs, all days, and around the place on Grand total points and the daily
sheets. `Report options` on the Reports page sets the size of the text (Smaller, Standard, Larger) and the five
colours, from a row of colours or a colour code of your own, with a sample sheet that follows as you choose. The
options are kept with the application (`report-style.json` in the data folder) and stay when a new hunt is started.

`New report` opens the **report builder**: choose the rows (dogs, scores, hunting and trailing scores, scratches, judges, awards or unregistered dogs in crosses), tick the columns in
print order, decide which filters are fixed and which are asked when the sheet is opened (day, stake, number of rows,
a dog or a judge), a sort and a title, whether the page is turned sideways, whether the type is smaller and whether the sheet is set in boxes, and watch the sheet in the live preview. Saved reports appear under
`Custom reports` and survive a new hunt. Every built-in sheet has a `Customise` button that opens the builder with
that sheet filled in.

![The report builder](docs/screenshots/report-builder.png)

![Grand total points, the final placings](docs/screenshots/report-grand-total-points.png)

![The daily score sheet](docs/screenshots/report-daily-score-sheet.png)

---

## For Developers

### Prerequisites

- JDK 24 or newer, 25 recommended (includes `jpackage`; the JavaFX window needs Java 24 at least). Nothing else: Maven and Node are downloaded by the build.

### Project layout

```
trackhounds/   Spring Boot application: REST API, SQLite persistence, desktop launcher, packaging
frontend/      React user interface, built by Maven and bundled into the jar
docs/          Conversion plan, roadmap and design notes
.github/       CI (build + tests) and release (installer) workflows
```

### Build and test

```bash
cd trackhounds
./mvnw verify                 # builds the UI, bundles it, runs the tests against SQLite
./mvnw verify -DskipFrontend=true   # backend only (faster; jar has no UI)
```

### Run from source

```bash
cd trackhounds
./mvnw spring-boot:run                                   # desktop mode: tray icon + window
./mvnw spring-boot:run -Dspring-boot.run.arguments=--server   # server only, UI at http://localhost:8080
```

Useful switches (command line `--name=value`, system property `-Dname=value`, or environment variable):

| Setting                       | Environment variable         | Default                     |
| ----------------------------- | ---------------------------- | --------------------------- |
| `trackhounds.data-dir`        | `TRACKHOUNDS_DATA_DIR`       | `%LOCALAPPDATA%\TrackHounds` |
| `trackhounds.port`            | `TRACKHOUNDS_PORT`           | `8080`, else any free port  |
| `trackhounds.desktop.enabled` | `TRACKHOUNDS_DESKTOP_ENABLED` | `true`                     |

### Package the desktop application

```bash
cd trackhounds
./mvnw package -DskipTests -Papp-image               # target/dist/TrackHounds/TrackHounds.exe (portable)
./mvnw package -DskipTests -Papp-image,win-installer # + target/dist/TrackHounds-<version>.exe (needs WiX 3.x)
```

The installer puts the program into `%LOCALAPPDATA%\TrackHoundsProgram` (`app.win.installDir`), never into the data folder:
jpackage's installer removes the folder of the version it replaces with everything in it. For the versions up to 3.9.1,
which were installed into the data folder, the build adds a step to jpackage's installer template that makes them leave
what is not theirs ([keep-user-files.xml](trackhounds/src/main/jpackage/wix/keep-user-files.xml)); the template is taken
out of the JDK that runs the build, and the build stops if the step did not get in.

The `win-installer` profile needs the [WiX Toolset 3.x](https://github.com/wixtoolset/wix3/releases) on the `PATH`
(`candle.exe`/`light.exe`); GitHub's `windows-latest` runners have it preinstalled.

### Release

Before the tag, add the release to [docs/WHATS_NEW.md](docs/WHATS_NEW.md): `## X.Y.Z` and a short list in plain words. Then
push a tag `vX.Y.Z`. The [release workflow](.github/workflows/release.yml) builds the installer and the portable zip on
Windows and attaches them to a GitHub release, with that list in the release's notes under "What is new".

Before it publishes anything, the workflow tries the installer on its throw-away computer
([installer-check.ps1](.github/scripts/installer-check.ps1)): it installs release 3.8.0, puts files into its folder as a hunt
would, runs the new installer over it, and stops the release if a file is gone.

The updater of installed copies depends on three things of a release: GitHub lists it as the latest release (a tag with a
qualifier, such as `v3.9.0-rc.1`, is a pre-release and is not offered), the installer is named `TrackHounds-X.Y.Z.exe`, and
the list of what is new stands under the heading "What is new" in the notes. To try the updater without a release, start a
copy with `--trackhounds.update.feed=<folder or address>` (GitHub's answer as `latest.json`, the installer beside it),
`--trackhounds.update.current-version=<version>` and `--trackhounds.update.assume-installed-at=<folder>`.

### Roadmap

See [docs/CONVERSION_PLAN.md](docs/CONVERSION_PLAN.md) for the design decisions behind version 3 and the planned iterations.
