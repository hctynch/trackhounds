# TrackHounds 3: conversion to a self-contained desktop application

This document records **why** TrackHounds was converted from a Docker + Electron + MariaDB
application into a single Java + SQLite desktop application, **what** has been done, and **what
the next iterations are**. Keep it up to date: when an iteration finishes, move it to "Done" and
note anything that was learned.

- Status legend: ✅ done · 🔄 in progress · ⏳ planned · 💡 idea / needs a decision
- Last updated: 2026-12-31 (**iteration 24 is built and not released: a dog is entered by its number
  alone, and the scratch sheet offers the faults of the hunts' fault list with Other**; nothing
  changes in the database; 277 tests pass, 84 checks in a browser against the built jar and 5 of
  where the dialogs open, none failed, and the application window drew its 26 pages; its assumptions
  are A70 to A75 in the logic review. Also recorded: the author's installation updated itself from
  3.9.2 to 3.9.3 through the fixed helper, seven seconds from the click to the new version starting,
  as its logs show, so iteration 22 is done. Before that, 2026-12-26: **the live test of the updater failed, and found that every upgrade with
  the installer has deleted the data folder since 3.0**: the program was installed into the folder its
  data is in, and jpackage's installer removes the folder of the version it replaces with everything
  in it. 3.9.2 is released, and its installer kept the files of a released 3.8.0 on GitHub's runner
  before it was published; the author's installation went to it with its data untouched; 3.9.3
  follows with nothing changed, for the author to try an update from a fixed version: the program in
  a folder of its own,
  `%LOCALAPPDATA%\TrackHoundsProgram`, an installer that makes older versions leave what is not
  theirs, a helper that keeps nothing open, and a check in the release workflow that installs an old
  release with files in its folder and runs the new installer over it; 272 tests pass, and a trial
  copy laid out as real installations are kept its hunt through an update by its own updater, a
  second update and an uninstall. See "The live test" and "3.9.2" in iteration 22. Before that:
  iteration 22, an updater in the program, is released as `v3.9.0`, and
  the released jar was started as a last check; `v3.9.1` follows it, with nothing changed, as the
  version for an installed 3.9.0 to find, and the released 3.9.0 finds and downloads it: a
  look for a new version at start-up with a notice on Home, the installer downloaded on a click and
  compared with the SHA-256 GitHub lists, and installed on a second click by a helper once the
  program has closed; 269 tests and 87 browser checks pass, the real application window and a real
  download from GitHub were tried, and the real installer was run by the updater on a trial copy
  of the program under another name, which updated itself in ten seconds; its assumptions are A51 to
  A62 in the logic review. Iteration 23, dog entries by scan, as
  a QR code on an entry form and as a printed list read from a picture, is planned and not built;
  the author's answers of 2026-12-25 are with each. Before that, 2026-12-23: iteration 21, a hunt scored by blocks or by intervals, a setting of the
  hunt called Time scoring, is released as `v3.8.0`, and the released jar was started as a last
  check; schema version 10; its assumptions are A41 to A50 in the logic review. Iteration 20, stakes by evens and odds, a new hunt that starts without
  the judges, a scratched dog's scores on the Daily score sheet, and the look of the sheets with a
  Report options page, is released as `v3.7.0`, and the released jar was started as a last check;
  schema version 9; its assumptions are A31 to A40 in the logic review. Iteration 19, the endurance percentage of days 3 and 4 as a
  setting of the hunt, is released as `v3.6.0`, and the released jar was started as a last check;
  schema version 8; its assumptions are A26 to A30 in the logic review. Iterations 17
  and 18 are released together as `v3.5.0`, and the
  released jar was started as a last check: 17, an optional registration number on the
  dogs and the crosses with an unregistered dog shown to their judges, schema version 6, assumptions
  A13 to A19 in the logic review; 18, a Judge list and a Dog list without scores, Grand total points
  in landscape and the One Day Option mark on dogs, schema version 7, assumptions A20 to A25.
  Before that: iterations 1-3, 5-9 and 11-15 done; 12 is released as `v3.1.0`, 13, rule
  confirmations and the hunt's printed sheets, as `v3.2.0`, 14, long lists, as `v3.2.1`, and 15,
  hunting and trailing scores and the correction of the stake ranges after a hunt has started, as
  `v3.3.0`. 4 is waiting on a second PC and 10 is partly done by decision. 16, the two bench show
  awards and a hunt exported to a flash drive and imported on another computer in one step each, is
  released as `v3.4.0`. Open: what of that path the author did not report on (the import on a
  second computer, the file and Save windows of the application); the assumptions of iterations 15
  and 16 stand as built (A1 to A12 in the logic review);
  printing the landscape sheet from the application window has not been tried on a printer, and the
  upgrade has not been seen on the first hunt's real data)

---

## 1. Goal and constraints

| Requirement                                   | How version 3 meets it                                                                 |
| --------------------------------------------- | -------------------------------------------------------------------------------------- |
| Runs on ordinary Windows machines             | `jpackage` installer / portable zip with a private Java runtime; no prerequisites       |
| No Docker, no database server                 | SQLite file database (`trackhounds.db`) accessed in-process through JDBC + Hibernate   |
| No internet connection required               | A hunt needs none: no telemetry, no CDN assets. Since iteration 22 one question goes out when the program starts, whether a newer version exists; offline it is silent, it can be switched off, and nothing is downloaded without a click |
| Only Java + SQLite at runtime                 | One JVM process: Spring Boot (embedded Tomcat) + SQLite. The UI is static HTML/JS/CSS  |
| One executable / installer at the end         | `TrackHounds-<version>.exe` (installer) and `TrackHounds-<version>-win-portable.zip`   |
| Keep the existing features and scoring rules  | Business logic, entities and the React UI were kept; 62 existing tests still pass      |

## 2. Architecture

### Before (version 2)

```
Electron shell (Node)  ──HTTP──▶  Spring Boot in Docker  ──JDBC──▶  MariaDB in Docker
   React UI (bundled)              (image shipped as .tar)             (volume)
   docker CLI orchestration, electron-updater, GitHub releases with docker tars
```

### After (version 3)

```
TrackHounds.exe (jpackage launcher + private JRE)
└── one JVM process
    ├── Spring Boot: REST API (/dogs, /category-scores, /hunt, /judges, /awards, /reports, /data, /app/info, /app/update, /actuator/health)
    │   └── serves the compiled React UI from the jar at http://127.0.0.1:<port>/
    ├── SQLite database  %LOCALAPPDATA%\TrackHounds\trackhounds.db   (Hibernate community dialect)
    └── Desktop launcher: single-instance lock, system tray icon, application window
                          (JavaFX WebView since iteration 9; Edge/Chrome "app mode" and the
                          default browser as fallbacks)
```

### Key decisions (and why)

1. **Keep Spring Boot.** It is Java, the services/repositories/tests were already written against it, and
   the cost (about 2-3 s start-up, ~200 MB RAM) is acceptable for a desktop tool. Rewriting on a lighter
   stack would have re-implemented working, tested scoring logic for no user-visible benefit.
2. **SQLite through `sqlite-jdbc` + `hibernate-community-dialects`.** The JPA model needed no changes.
   Until iteration 8 the schema was created by Hibernate (`ddl-auto=update`); since then it comes from
   Flyway scripts in `db/migration` and Hibernate only maps to it (`ddl-auto=none`). Hikari's pool is limited to **one
   connection** because SQLite allows a single writer; this serialises requests and avoids "database is
   locked" errors. WAL journal mode and a 10 s busy timeout are set as connection properties.
3. **Keep the React UI instead of rewriting it in Swing/JavaFX.** The UI has ~30 components and the reports
   rely on the browser's print engine (`react-to-print`, CSS `@media print`). A native rewrite is a large,
   risky project that would change nothing for users. The UI is compiled at build time (Maven downloads a
   private Node; developers only need a JDK) and served from the jar, so **Node is not needed at runtime**.
4. **Application window = JavaFX WebView (since iteration 9; Edge/Chrome `--app` mode before).** Edge
   app mode was the first choice because Edge is part of Windows 10/11, gives a chrome-less window,
   supports Tailwind 4 and prints reports properly; JavaFX WebView had been set aside because its WebKit
   lacks `window.print()` and Tailwind 4 support was unproven. Iteration 9 proved both points in JavaFX
   26 (rendering identical, printing through a bridge and the JavaFX print API, checked by the author on
   real sheets), so the window is now owned by the process and needs no browser. The Edge/Chrome and
   default-browser paths remain as automatic fallbacks. WebView2 (JNI) stays rejected for its native
   packaging risk.
5. **Process lifetime is tracked by the pages, not by processes.** Edge on Windows hands the window over to
   a new browser process and exits immediately, and Java cannot read other processes' command lines on
   Windows, so watching the launched process is useless. Instead every UI page keeps a Server-Sent Events
   connection open (`GET /app/events`) and sends a beacon (`POST /app/window-closed`) on `pagehide`. When
   no page has been connected for 6 s the application exits (the grace period covers reloads). Until the
   first page connects the app keeps running. This works with any browser, including the default-browser
   fallback. On shutdown the server pushes a `shutdown` event and the page shows a "closed" notice. The
   tray icon provides Open / Open data folder / About / Quit.
6. **Single instance per data directory** via a file lock (`.trackhounds.lock`) and a published URL
   (`.trackhounds.url`). A second launch opens a window on the running instance and exits.
7. **Port**: 8080 if free (stable, bookmarkable), otherwise any free port; bound to `127.0.0.1` only.
8. **Data directory** (`%LOCALAPPDATA%\TrackHounds`, overridable) holds the database, logs and the browser
   profile so a backup is a single folder copy. **The program is never installed into it** (since 3.9.2:
   `%LOCALAPPDATA%\TrackHoundsProgram`). Up to 3.9.1 it was, without anybody having decided so: it is the
   folder jpackage picks for an installation for one user, and jpackage's installer removes the folder of a
   version it replaces with everything in it. Every upgrade with the installer deleted the data
   (iteration 22, the live test).
9. **Packaging with `jpackage`** (part of the JDK) through `jpackage-maven-plugin`: `app-image` profile
   (portable folder, works on any machine with a JDK) and `win-installer` profile (`.exe`, needs WiX 3.x,
   built in CI). A fixed `winUpgradeUuid` lets new installers upgrade in place. Per-user install: no admin.
   Since 3.9.2 the build adds a step to jpackage's installer template that makes older versions leave
   what is not theirs, and the release workflow tries the installer over an old release with files in its
   folder before it publishes.
10. **An updater of its own, on a click (since iteration 22; "no auto-update" before).** Version 2 used
    `electron-updater`. Version 3.0 to 3.8 updated by hand, with a "check for updates" button since
    iteration 10. From 3.9 the program asks GitHub once at start-up whether a newer version exists and
    says so; the installer is fetched and run only on a click, by the program itself: no updater library,
    the installer jpackage builds is the update. SmartScreen warnings remain on a first install because
    code signing was dropped for cost reasons.
11. **Version 3.0.0** (major bump: different installation and data location). Maven `pom.xml` is the
    single source of the version; the release workflow sets it from the git tag.

### What was removed

`docker-compose.yml`, `init-db.sql`, `.env.example`, both `Dockerfile`s, `trackhounds/compose.yml`,
`frontend/electron/*`, `frontend/docker-resources/*`, Electron cleanup scripts, `DockerStatus` and
`UpdateNotification` components, `spring-boot-starter-data-rest` (unused; it also hijacked `GET /`),
`spring-boot-docker-compose`, `spring-boot-devtools`, the MariaDB driver, the javadoc plugin and the
`jacoco-maven-plugin` dependency entry.

---

## 3. Iterations

### ✅ Iteration 1: backend on SQLite, Docker removed

- Spring Boot 3.5, `sqlite-jdbc`, Hibernate community `SQLiteDialect`, single-connection Hikari pool.
- Data directory resolution (`DataDirectoryEnvironmentPostProcessor`), typed `trackhounds.*` properties.
- Tests run against a throw-away SQLite file under `target/` (no service containers in CI).
- Rolling file log in the data directory (the packaged app has no console).

Learned: the existing entity model (arrays on `HuntEntity`, `LocalTime` columns, `@OrderColumn`) works
unchanged on SQLite; no Hibernate warnings were produced. Nothing forced a schema change.

Learned the hard way: the services (`DogService.createScore` etc.) juggle entities across several
repository calls and rely on **one persistence context per request**; the ordered `DogEntity.scores`
list (`@OrderColumn`) is only written correctly when the owning dog is flushed in the same session as the
new `DailyScore`. With Open-Session-In-View switched off every `GET /dogs` failed with
"Illegal null value for list index". The test suite never caught it because every test is
`@Transactional`. Fix: class-level `@Transactional` on `DogService`, `HuntService` and `JudgeService`
(one transaction per service call, matching the tests) and OSIV left on.

### ✅ Iteration 2: single process, UI bundled, desktop launcher

- Maven builds the React UI (`frontend-maven-plugin`, private Node) and copies `dist/` into the jar.
- `API_BASE_URL` is relative in production (same origin) and `http://localhost:8080` in Vite dev mode.
- Electron and Docker code removed from the UI; `Docs` page rewritten (install, data folder, backups,
  troubleshooting) and shows live data from `GET /app/info`.
- `DesktopLauncher`: tray icon, app-mode window (`BrowserWindow`), shutdown on window close,
  `SingleInstance`, `LaunchOptions` (`--server` / `--headless` for server-only mode).

### ✅ Iteration 3: packaging and release pipeline

- `app-image` and `win-installer` Maven profiles (jpackage), trimmed jlink runtime, app icon,
  license page, per-user install, upgrade UUID, Start-menu and Desktop shortcuts.
- CI: `Build and Test` (Ubuntu, `mvnw verify`, coverage) and `Build and Release` (Windows, tag `v*`,
  uploads installer + portable zip + jar).
- README rewritten for version 3; `frontend/README.md` documents UI development.

Learned: jpackage does not run `java -jar`; it puts the jar on the class path and starts a main class.
For a Spring Boot executable jar that class must be `org.springframework.boot.loader.launch.JarLauncher`
(which reads `Start-Class` from the manifest). With the application class as entry point the JVM dies
before logging starts and, because the launcher has no console, nothing is shown at all.

Also learned: the fat jar must be staged for jpackage *after* `spring-boot:repackage`. Executions run in
plugin declaration order within a phase, which is why `maven-antrun-plugin` (which does the staging copy
in the `app-image` profile) is declared after the Spring Boot plugin. jpackage also marks
`TrackHounds.exe` read-only, which `mvn clean` cannot delete on Windows; a `pre-clean` antrun step clears
the attribute first.

Verification done locally (2026-09-07): full build, 62 tests, jar runs in server mode (all endpoints,
scoring, 20 parallel requests without errors), UI served from the jar, app image produced and started on
this machine (ready in ~5 s, Edge app window connected, closing the window ended the process 7 s later
with no stray browser processes). Single instance verified: a second launch exits within 1 s and adds a
window to the running instance; closing one of two windows keeps the app alive, closing the last one
ends it.
**Still to verify** (needs the first tag / a second PC): the `.exe` installer produced by CI, and a run
on a clean Windows machine without a JDK.

### 🔄 Iteration 4: first release and hardening

Goal: ship `v3.0.0` and make the first-run experience robust.

Done (2026-09-07):

- Start-up failures now show a dialog instead of exiting silently: the packaged launcher has no
  console, so `TrackhoundsApplication.main` catches the failure, closes the splash and shows the root
  cause with a hint (port in use, database cannot be opened, folder not writable) and the log path.
- A branded splash screen (`src/main/jpackage/splash.png`, passed as `-splash:$APPDIR\splash.png` in the
  jpackage launcher options) is shown by the JVM until the server is ready; `DesktopLauncher` closes it.
- `GET /hunt` returns `404` with a message when no hunt exists (it used to return `100 Continue`).
- The ESLint errors were cleared as part of the UI redesign (iteration 5); `npm run lint` passes.

Still to do:

- Push tag `v3.0.0-rc.1`, install the CI-built `.exe` on a machine without Java/Docker, test install →
  use → upgrade → uninstall; confirm data survives the upgrade. **This was never done on an installed
  copy, and the data did not survive**: found on 2026-12-26 (iteration 22, the live test), fixed in 3.9.2,
  and tried by the release workflow at every release since.

Learned from the first tag build (2026-09-07): Windows installers accept only a numeric
`MAJOR[.MINOR[.BUILD]]` version, so jpackage rejected the tag version `3.0.0-rc.1` outright. The build
now derives a numeric `app.version` (`3.0.0`) with `build-helper-maven-plugin:regex-property` while the
jar, the About dialog and `/app/info` keep the full `3.0.0-rc.1`. Two traps worth remembering:

- `app.version` must **not** be declared in `<properties>`. Maven interpolates the whole POM, plugin
  configuration included, before any plugin runs, so a declared property is frozen and `regex-property`
  can never override it. The first attempt at this fix failed exactly that way.
- jpackage names the installer after the numeric version, so a `v3.0.0-rc.1` tag produces
  `TrackHounds-3.0.0.exe`. The release workflow renames it to the full tag version before upload and
  marks tags containing a hyphen as GitHub pre-releases.

Consequence for the upgrade test: an RC and its final release share the Windows version `3.0.0`, so
installing `v3.0.0` over `v3.0.0-rc.1` is a repair rather than an upgrade. Uninstall the RC first, or
test the upgrade path between two versions that differ numerically.
- Handle start-up failure modes with a message instead of a silent exit: port grabbed between the
  free-port check and Tomcat bind, corrupt database file, unwritable data directory.
- Confirm behaviour when Edge is already running with the default profile (app mode uses a separate
  profile, so it should be independent) and when Edge is missing (default-browser fallback + tray Quit).
- Decide whether to keep the `Live Demo` section in README (it was dropped from the in-app docs).
- Open question for the scoring rules: the score entry page starts with an interval of 5 regardless
  of the hunt's point interval, and the same number is used both as the points step between dogs and
  as the length of a scoring interval in minutes (server side, `ScoreDto.interval`; rankings use
  `HuntEntity.huntInterval`). Prefilling the page from the hunt would keep the two consistent, but the
  behaviour was kept as it was until the rule is confirmed.

### ✅ Iteration 5: professional UI redesign

Done 2026-09-07 (deep green). What was built, on top of the plan below:

- One stylesheet (`frontend/src/index.css`): Tailwind 4 `@theme` tokens with the default palette
  removed, so every colour is a token (pine, brass, neutrals, semantic). IBM Plex Sans and Serif are
  bundled from `@fontsource` packages (latin subsets, about 140 KB of fonts). The three legacy
  stylesheets and the inline-style `Button` are gone.
- Primitives in `frontend/src/components/ui/`: `Button`/`IconButton`, `Field`/`Input`/`Select`/`CellInput`,
  `Panel`, `PageHeader`, `DataTable` (aligned numeric columns, tabular figures, sticky header, empty
  states), `Dialog`/`ConfirmDialog` on the native `<dialog>` element, `Toast`, `Alert`, `Badge`/`StakeBadge`,
  `EmptyState`, `SegmentedControl` (a real radio group), `SearchInput`. Icons come from one set (Lucide).
- App shell: the green rail (`components/layout/Sidebar.jsx`) with wordmark, grouped navigation,
  Docs link and the loaded hunt; the content area is a CSS grid (no more `ml-[276px]`). The rail collapses
  to icons below the `lg` breakpoint.
- A shared `HuntProvider` (`hooks/useHunt.jsx`) so the rail and every page agree on the current hunt.
- Every page rebuilt on the primitives. Behavioural changes worth knowing: deleting a dog, judge or
  score asks for confirmation; judges are added/edited in a dialog; create and edit hunt share one
  `HuntForm`; each report has its own route (`/reports/<id>`), so a report can be bookmarked; success and
  failure are reported with toasts and inline alerts instead of `alert()`; a dog can no longer be given
  the `DUAL` stake on the edit page (only hunts are dual).
- Reports print through the shared `@media print` rules in `index.css`; the injected `<style>` element
  is gone. Verified by printing a report to PDF from headless Edge.
- Verification: every page was screenshotted from the built jar with seeded data using headless Edge
  (`docs/screenshots/`), and `npm run lint` reports no errors. One headless artefact to remember: with
  `--virtual-time-budget`, CSS colour transitions are frozen mid-way, so a freshly enabled primary
  button captures as pale green; a longer budget renders it correctly.

Not covered yet: dialogs and toasts were not screenshot-tested (they need interaction); the rail's
collapsed state below 1024 px was not reviewed visually; there is no dark theme.

Original plan for reference:

Goal: make TrackHounds look and feel like a finished product rather than a prototype, without changing
what it does. The scoring logic, the API and the page set stay the same; the visual layer is rebuilt on a
proper foundation. Users are judges and scorekeepers working quickly at a hunt, often on a laptop in a
truck or a clubhouse, so clarity, large touch/click targets and keyboard speed matter more than flourish.

**Where the current UI falls short (audit, 2026-09-07)**

- `index.css` is still the Vite starter sheet: dark `color-scheme`, `#242424` body, centred flex body,
  `h1 { font-size: 3.2em }`. Every page fights it with utility classes, which is why colours look
  inconsistent and why `buttonOverrides.css` exists (a file of `!important` catch-alls, including invalid
  `:contains()` selectors). `Button.jsx` layers inline styles, `!` utilities and a hover-state hook to win
  the same fight. `App.css` still contains the spinning Vite logo animation.
- No design tokens. Colours (`blue-500`, `amber-500`, `purple-500`...), radii and shadows are chosen per
  page, so cards, tables and dialogs differ from screen to screen.
- Layout is hard-coded: a fixed 260 px sidebar and `ml-[276px]` on every page; a `h-[49.25%]` magic
  number in the nav dropdown; nothing adapts to narrower windows or the Edge app window being resized.
- Six different `react-icons` families are mixed (Hi, Io, Fa, Gr, Md, Tb), so icon weight and style vary
  line by line. The sidebar has an empty `<img />` where a logo should be; the app has a dog icon but no
  wordmark or brand colour.
- Typography: `Inter` is named but never bundled, so the app silently falls back to Arial on most PCs.
  As an offline application it cannot load fonts from Google Fonts at runtime.
- Feedback states are ad hoc: success banners, error maps and empty states are styled differently in
  each page; no loading skeletons; dialogs are hand-rolled fixed overlays.

**Design direction (decided 2026-09-07: deep green)**

- Brand: pine green `#1F4D3A` (hover `#173A2C`, tints down to `#E6EEE9`). The green lives in the
  sidebar rail and primary actions; content sits on a light green-grey canvas `#F1F4F2` with white
  panels separated by hairline rules rather than shadows. Ink `#172119`. Brass `#A8782A` is reserved
  for "leading" and "current" states (top dog, selected day) and for keyboard focus rings, so it always
  means "look here". Semantic colours are separate from the brand: success `#2E7D4F`, warning
  `#B5651D`, danger `#B23A3A`. The dog mark stays as the logo; a serif wordmark is added.
- Typography: IBM Plex Sans (UI, tabular figures for scores and times) and IBM Plex Serif (wordmark,
  printed report titles), bundled through `@fontsource` packages so nothing loads from the network.
  Type scale: 28/22/17/15/13 px with 15 px body.
- Density: this is a data-entry tool. Prefer a compact, well-aligned layout with clear grouping over
  large marketing-style cards. Score tables need tabular figures, right-aligned numbers and zebra rows.
- Motion: minimal and purposeful (hover, focus, panel open); respect `prefers-reduced-motion`.
- Light theme only for v3 (matches the printed reports and the current pages); dark mode is an idea
  for later once tokens exist.

**Approach (foundation first, then pages; ship behind the same routes)**

1. **Foundation.** Replace `index.css`/`App.css`/`buttonOverrides.css` with one stylesheet: Tailwind 4
   `@theme` tokens (colours, radii, shadows, spacing, fonts), a sane reset, bundled font, print base.
   Delete the inline-style hacks in `Button.jsx`.
2. **Primitives** in `src/components/ui/`: `Button` (primary/secondary/danger/ghost, sizes, loading),
   `Input`/`Select`/`Field` (label, help text, error text, required marker), `Card`, `Table` (sortable
   header, numeric alignment, empty state, sticky header for long lists), `Dialog` (accessible: focus
   trap, Esc, `aria-modal`), `Toast` for success/error feedback, `EmptyState`, `Badge`, `Stat`.
   Standardise on a single icon set (one `react-icons` family such as Lucide via `react-icons/lu`).
3. **App shell.** Collapsible sidebar with logo/wordmark, active-route highlighting, current hunt name
   and day, and a content area that uses CSS grid instead of `ml-[276px]`; a page header component
   (title, description, actions) shared by every page; responsive down to ~1024 px.
4. **Pages, in order of daily use:** Score Entry (keyboard-first: Tab/Enter flow through dog numbers,
   inline validation, clear cross preview), View Scores, Home dashboard, Dogs (list + add + edit),
   Judges, Scratch Sheet, Reports (report picker + preview), Create/Edit Hunt, Docs.
5. **Reports and printing.** Keep `ReportGenerator`'s print layout working: run every report through
   Edge's print preview after the restyle; use `@media print` in the shared stylesheet instead of the
   injected `<style>` element; consistent report header with logo, hunt title, dates and day.
6. **Hygiene while touching each file:** fix the pre-existing ESLint errors (prop-types, missing keys,
   unused vars) so `npm run lint` passes at the end of the iteration.

**Constraints**

- Fully offline: no CDN fonts, icons or stylesheets; everything is bundled by Vite.
- Do not change API contracts or `HashRouter` routes; the desktop launcher and `AppLifecycle` depend on
  the same origin and paths.
- Printing must remain browser-native (the reason the React UI was kept).
- Accessibility baseline: visible focus rings, labels on every input, contrast AA, dialogs usable by
  keyboard.

**Done when**

- Every page uses the shared shell, primitives and tokens; no page-level hex colours or `!important`.
- The three legacy stylesheets and inline-style hacks are gone; `npm run lint` is clean.
- All reports print correctly from the Edge app window and from a normal browser.
- A screenshot set of every page is added under `docs/screenshots/` and the README uses them.

Suggested sequencing: do this after the first `v3.0.0` installer is confirmed on a clean machine
(iteration 4), so the visual work lands on a stable base and can ship as `v3.1.0`.

### ✅ Iteration 6: logic review and user-flow smoothing

Context from the author (2026-09-10): the original project was not fully fleshed out when it was
created. The scoring logic and the user flows therefore have to be **reviewed and confirmed**, not
carried over on trust, before the data-safety and migration work builds on them.

The working document is [LOGIC_REVIEW.md](LOGIC_REVIEW.md): how scoring works as implemented, the
questions that need a rules decision, the defects fixed, what is still to do, and the flow notes.

Done so far:

- Audit of `DogService`, `DailyScore`, `HuntService`, the controllers and the tests.
- Eight defects fixed without changing any scoring rule: submitted-name validation on edit, duplicate
  dog numbers in a batch, unknown or duplicated dogs in a cross (now rejected instead of silently
  dropped), endurance rounding made identical on server and UI, the day's stored start time made
  authoritative for buckets, un-scratching when a scratch is deleted, entity `equals`/`hashCode`, and a
  copy-paste check in `getCrossInfo`. Covered by `DogServiceReviewTest`.
- The by-day results now include `endurance` and `dayTotal`, so the UI stops recomputing scoring maths.

Decisions: on 2026-09-10 the author answered all fourteen rule and flow questions (see the review, section 2)
and every answer is implemented and tested (interval vs. point step, scratches flagged on reports, per-hunt
day count and first-dog points, scratch day and reason list, growable crosses, register-or-skip for unknown
dogs, correctable start times with re-bucketing). 75 backend tests pass.

Also done (2026-09-11): reads no longer write (`GET /dogs` returned recalculated points and saved them on
every call), daily scores are looked up by day instead of list position (scoring day 4 first no longer
creates empty days 1-3), judge numbers must be positive, the dashboard shows a setup checklist until the
hunt has judges, dogs and a first cross, "New hunt" asks for confirmation naming the current hunt, and
score entry keeps the judge between crosses, lists the day's last three crosses and warns when a cross
time is earlier than that judge's last cross. 78 backend tests pass.

Also done (2026-09-11): the score model is simplified (scores owned by their daily score, interval and
counted flag on the score; the two join tables are gone) and dog numbers are text keys so that "0" and
"00" are different dogs (author's rule). Both are schema changes, so `LegacySchemaMigration` upgrades
release-candidate databases on first start after taking a backup; it is the pattern Flyway can replace in
iteration 8.

Also done (2026-09-11): the last flow notes. Two server-computed reports, a one-page **Hunt summary** and
a **Judge summary** (`ReportService`, `GET /reports/*`); the report sheet can now render fact grids and
several titled sections; **Import CSV** on Add dogs (parser in `frontend/src/lib/csv.js`, template in
`frontend/public/dogs-template.csv`); a dog's **number can be changed** (`PUT /dogs/{number}/number`, key rewritten
in place with its scores and scratches); and a **quick start guide** on the Docs page and in
[QUICK_START.md](QUICK_START.md). 87 backend tests pass.

Next:

- Nothing blocks closing the iteration. Section 5 of the review lists small API rough edges (`400` vs
  `404`, route naming, `Days` not linked to the hunt) to take when the API is next touched (iteration 7).

### ✅ Iteration 7: data safety and hunt management

Done 2026-09-11. One design carries all four bullets: **a hunt is a database file**, so a backup, an
exported hunt and an archived hunt are the same kind of file, and "multiple hunts" is a library of
such files rather than a `hunt_id` on every table (the cheaper model named below; the schema and every
query stay single-hunt).

- `DataService` / `GET|POST /data/**`: backups are written with `VACUUM INTO` while the app runs
  (consistent copy, no close needed) to `<data>/backups/`, or streamed as a download
  (`GET /data/backups/download`). Restore goes through SQLite's **online backup API into the live
  connection** (`SQLiteConnection.getDatabase().restore`), so nothing restarts; the uploaded or chosen
  file is checked (SQLite header, `hunt_entity` and `dogs` tables, a hunt row), upgraded on a temp copy
  by `LegacySchemaMigration` (which now also adds the columns later versions introduced), and the current
  database is saved to `backups/trackhounds-before-restore-*.db` first.
- **Past hunts** live in `<data>/hunts/<title-slug>-<stamp>.db`: save the current hunt, open one
  (the current hunt is archived first), delete, import a file. The "New hunt" dialog offers to save the
  current hunt there before clearing it (checked by default).
- UI: a **Backups** page (`/data`, in the rail) with the backups table, restore from file, past hunts and
  the folder locations; **Open data folder** / **Show log file** buttons on the Docs page and folder
  buttons on the Backups page (`POST /app/open/{data|backups|hunts|log}`, desktop mode only).
- Tests: `DataServiceTest` (backup readable on its own, restore + safety copy + undo, rejects non-
  TrackHounds files without touching anything, upgrades an RC-era file, archive/open/delete/import,
  path traversal refused). 95 backend tests pass.

Not done, by choice: a JSON export format (the database file is the portable format and needs no
second serializer) and `hunt_id` multi-hunt (nothing in the UI needs two hunts open at once).

### ✅ Iteration 8: schema migrations

Why: `ddl-auto=update` is fine while every user starts from an empty file, but it cannot rename or drop
columns and SQLite has limited `ALTER TABLE`, so it had to go before the first schema change reaches users
with data. Done 2026-09-12:

- `flyway-core` (version managed by Boot; SQLite support is part of core) with `V1__baseline.sql`, the
  schema exactly as Hibernate created it for 3.0. `spring.jpa.hibernate.ddl-auto=none`: Hibernate never
  changes the tables again. A schema change is now a `V<n>__*.sql` script; `V1` is never edited.
- `Config/DatabaseMigration` runs before the `EntityManagerFactory` (the hook the legacy migration used)
  and does, in order: the release-candidate rewrite (`LegacySchemaMigration`, now a plain utility), a
  `VACUUM INTO` copy to `backups/trackhounds-before-upgrade-<stamp>.db` when Flyway has something pending
  on an existing database, then `migrate` with `baselineOnMigrate` at version 1. So a 3.0 database (no
  history table) is baselined on its first start, an empty file gets V1, a release-candidate file is
  rewritten and then baselined, and a current file is left alone. Flyway is driven from that class rather
  than through Boot's auto-configuration (`spring.flyway.enabled=false`) because the auto-configuration
  cannot be ordered after the rewrite and the backup.
- Restores (`DataService.prepare`) run the same upgrade on the temporary copy, so a backup or a past hunt
  from any earlier version loads.
- Tests: `DatabaseMigrationTest` (empty file; 3.0 file baselined with one copy taken and none on a second
  run; release-candidate file rewritten then baselined with one copy; reset; URL parsing) and
  `SchemaMatchesEntitiesTest`, which exports the entities' schema with Hibernate into a scratch file and
  compares every table and column, with nullability and defaults, against the database the scripts built.
  The test profile runs the real path: `trackhounds.database.reset-on-start=true` wipes the file, then the
  scripts build it. 101 backend tests pass.

Learned from the first CI run (2026-09-12, after the push): `SchemaMatchesEntitiesTest` compared the
entities with the *shared* test database, and `DataServiceTest` restores a release-candidate file into
that database. Surefire's default run order differs between Windows and Linux, so the test passed here and
failed in CI. Two fixes: the comparison test now builds its own scripts database in a temp file; and the
legacy rewrite showed a real gap, an upgraded release-candidate file kept `not null` on `dog_number` and a
default on the added `time_bucket`, so it was not the V1 shape. `LegacySchemaMigration.rebuildToBaseline`
now recreates every table from `V1__baseline.sql` and copies the rows by column name, and
`DatabaseMigrationTest` asserts that an upgraded old file has exactly the fresh schema. The suite is run in
both orders locally (`-Dsurefire.runOrder=reversealphabetical`) before pushing.

Learned: Hibernate's `validate` cannot be used on SQLite. `SQLiteDialect` declares every identity key as
`integer` (SQLite only auto-numbers an `integer primary key`) while the validator expects `bigint` for a
`Long` id, so it fails on `daily_score.id` in a schema the dialect itself produced. `none` plus the
comparison test is the replacement, and it is the stricter check. Also checked, because the app must stay
offline: Flyway core has no network code; telemetry is a plugin interface whose only implementation in the
community jar is a no-op, and the URLs inside the jar are documentation links in error messages.

### ✅ Iteration 9: window technology review

**Closed 2026-09-12.** The author printed the sheets from the JavaFX window and found no difference
from Edge, which was the last exit criterion. `trackhounds.desktop.window` now defaults to `javafx`; the
Edge/Chrome app-mode and default-browser paths stay as automatic fallbacks (and as the `browser` value)
rather than being deleted, because they cost nothing and keep the app usable on a machine where JavaFX
cannot start. The app image was rebuilt with JavaFX inside (`target/dist/TrackHounds`, about 217 MB on
disk before the installer compresses it; the jar grew by about 47 MB) and starts the JavaFX window from
the bundled runtime. The README and the Docs page describe the new window. The record of the decision
and the spike follows.

Noticed while checking that jar: it carried four stale UI bundles (`index-<hash>.js`) from earlier builds,
because `copy-frontend-dist` only adds files and nothing cleared `target/classes/static` between builds
without `mvn clean`. An antrun step (`clear-ui-output`, `generate-resources` phase) now empties that folder
before the copy, so the jar holds exactly the current bundle.

**Decision (author, 2026-09-12): move the application window to JavaFX WebView** (option 3 below). The
recommendation on the table was to keep Edge app mode and finish its messaging, because the two risks of
WebView are exactly the two things the browser window was kept for: printing (WebKit in JavaFX has no
`window.print()`, so reports go through the JavaFX print API) and Tailwind 4 support in JavaFX's WebKit
build. The author chose the pure-Java window anyway, so the move is done in the order that settles those
two risks first:

1. **Spike, behind a switch.** `trackhounds.desktop.window=javafx|browser` selects the window; the Edge
   path stays as it is until the JavaFX one is proven. `Desktop/JavaFxWindow` opens a `Stage` with a
   `WebView` on the local URL, opens `target=_blank` links in the default browser, and exposes a small JS
   bridge (`window.trackhoundsWindow.print(...)`) that the report sheet calls instead of `window.print()`.
   Printing loads the sheet's HTML and stylesheet into an offscreen `WebEngine` and prints that through
   `PrinterJob`, which mirrors what `react-to-print` does with an iframe, so the print CSS stays as it is.
2. **Rendering check.** Every page of the built UI is captured from inside the JavaFX window (a `WebView`
   snapshot) and compared with the Edge screenshots in `docs/screenshots/`. Things to look at: Tailwind 4
   output (`color-mix()`, `@property`, `@layer`), the native `<dialog>` element, `<input type="time">`
   (desktop WebKit builds may render it as a plain text field), Server-Sent Events and `sendBeacon`.
3. **Print check.** Each report printed from the JavaFX window through a real print dialog, compared with
   the Edge output: page breaks, repeated table headers, fonts. The author does this on a real printer or
   the Windows PDF printer; it cannot be automated without a prompt-free printer.
4. **Exit criteria** for making JavaFX the default and removing the Edge path: every page renders like the
   Edge screenshots, every report prints acceptably, start-up is not slower than app mode, and the
   installer grows by no more than about 60 MB. If a blocker turns up in 2 or 3, the fallback is embedded
   Chromium (JCEF), not a return to this question.

**Spike results (2026-09-12, steps 1 and 2 done, step 3 open):**

- Built as planned: `javafx-controls` and `javafx-web` 26.0.2 from Maven (the platform classifier jars,
  about 47 MB more in the jar, inside the budget), `Desktop/JavaFxWindow`, the
  `trackhounds.desktop.window` switch (default still `browser`), the print bridge, `target=_blank` to the
  system browser, WebKit's console routed to the log, and the capture mode
  (`-Dtrackhounds.desktop.capture=<dir>`). Run it with
  `java -Dtrackhounds.desktop.capture=<dir> -jar trackhounds-3.0.0.jar --trackhounds.desktop.window=javafx`.
- **Rendering: every page matches the Edge screenshots.** Tailwind 4 output (`color-mix()`, `@layer`,
  `@property`), the fonts, badges, tables, segmented controls and the native `<dialog>` all render the
  same in JavaFX 26's WebKit; Server-Sent Events work (the page connects and the launcher sees it).
  Evidence in `docs/screenshots/javafx-home.png` and `javafx-score-entry.png`. Two differences, both fixed
  or accepted: WebKit rejected the Select control's chevron, a raw `<svg>` data URL that a Tailwind
  arbitrary value produced (now a percent-encoded `select-arrow` utility in `index.css`, fine in both
  engines); and `<input type="time">` is a plain text field in JavaFX's WebKit, so the time fields carry
  an `HH:MM` placeholder and the server's time parsing reports a bad entry (Edge ignores the placeholder).
- **Printing, first half: the print document is right.** The capture run also builds the document the
  bridge prints (the sheet's HTML with the app's stylesheet) in a second WebView and saves it
  (`docs/screenshots/javafx-print-document.png`): fonts, rules and zebra rows come through. What is not
  checked yet is the second half, pagination through `WebEngine.print`: repeated table headers and page
  breaks on a multi-page sheet. That needs a real print dialog: start the app with
  `--trackhounds.desktop.window=javafx`, open Reports, print Daily speed and drive and All dogs all days
  to the Windows PDF printer, and compare with the Edge output.
- Start-up: the window shows about one second after the server is ready (the first run unpacks the
  native libraries into `<data>/javafx-cache`). JavaFX logs "Unsupported JavaFX configuration: classes
  were loaded from 'unnamed module'" because the jars sit inside the Spring Boot fat jar; it works.
- Build consequences: JavaFX 26 ships Java 24 class files, so `java.version` is 24 and both workflows
  set up **JDK 25** (LTS), which also becomes the bundled runtime. Developers need JDK 24 or newer. The
  jlink image adds `java.datatransfer`, `jdk.jsobject` and `jdk.xml.dom`.
- Not touched yet: `javafx-media` (pulled in by `javafx-web`, about 1 MB, could be excluded), the
  `browser-profile` folder and the Edge path itself, which stay until the exit criteria are met, and the
  installer size (the app image has not been rebuilt with JavaFX).

Next for this iteration: the author's print check (above); then, if it passes, make `javafx` the
default, remove the Edge/Chrome path and the browser profile, rebuild the app image and confirm the
installer size, update the README's "Start TrackHounds" wording and the troubleshooting section.

Also decided: no Mac or Linux work for now (iteration 10). Options as originally listed, in order of effort:

1. Keep app mode (current). Add a Chrome fallback check and better messaging when neither is present.
2. **Embedded WebView2** via a Java binding (JNI/JNA). Native window, no separate browser process, still
   Chromium (printing works). Risk: native library packaging and WebView2 runtime presence on old
   Windows 10 builds.
3. **JavaFX WebView** window. Pure Java, but printing must be re-implemented with `WebEngine.print` and
   Tailwind 4 CSS support must be verified. Adds ~50 MB to the runtime.
4. **Full JavaFX UI rewrite** (no browser at all). Largest effort; reports would be generated as PDF
   (e.g. OpenPDF) instead of printed from HTML. Only worth it if the browser-based window proves
   unreliable for users.

### ⏳ Iteration 10: distribution extras

- ✅ "Check for updates" button (2026-09-12, reworked 2026-09-14). The Docs page's **Check for updates**
  compares GitHub's latest release tag with the version from `/app/info` (`lib/version.js`, pre-release
  aware) and shows "latest", "version X available" with a link to the release page, or a could-not-reach
  message. It was UI-only at first; a probe of JavaFX 26's WebKit showed that the window cannot make
  **any** HTTPS request (fetch and XMLHttpRequest to GitHub and to example.com fail with "Load failed",
  from a null and from an http origin alike), so the call moved to the server: `GET /app/latest-release`
  asks GitHub with Java's HttpClient, only when the button is clicked. Nothing happens without the click.
  The "Open the download page" link goes through the window bridge (`openExternal`), as every external
  link on the Docs page now does. Iteration 22 built the updater on top of this: the endpoint is
  `/app/update` now, the comparison of versions is the server's, and the look is also made once at
  start-up.
- Code signing: decided 2026-09-12 to **stay unsigned for now**. The SmartScreen workaround stays
  documented in the README. Options priced at the time, for when the budget allows: Azure Trusted Signing
  (about 10 USD a month, identity validation, signs from CI), SignPath Foundation (free for eligible open
  source), or an OV/EV certificate (roughly 200 to 600 USD a year plus a token or cloud HSM).
- macOS `.dmg` / Linux `.deb`: **out of scope** by decision of 2026-09-12 (the launcher keeps its code
  paths, nothing is built or tested for them).
- ✅ Automated smoke test in CI (2026-09-12): `.github/scripts/smoke.sh`, run by `Build and Test` after
  `mvnw verify`, starts the jar with `--server` against an empty folder, checks `/actuator/health`,
  `/app/info`, the UI, the CSV template, `GET /hunt` (404) and `GET /dogs`, confirms the schema scripts were applied, then
  starts it again and confirms the schema is found current with no backup taken. Runs locally too.

### ✅ Iteration 11: stakes made visible, and a report builder

Context from the author (2026-09-12), after using the app: the judge number sat at the right edge of
its input box; on the dashboard and in the score list it was not clear which stake a dog belongs to
("separate scoreboards or tags beside the number or name"); and the reports should let users
compose their own sheets with the columns they want. The first two are done; the third is planned
below and needs the decisions at the end.

Done 2026-09-12:

- **Numeric inputs read like every other field.** The `input-number` utility (used by `Input numeric`)
  right-aligned its text, a table habit that looked wrong in a dialog. It now only sets tabular figures
  and hides the spinner; `CellInput numeric` (the points column of the cross table) adds `text-right`
  itself so it still lines up with its right-aligned header.
- **Stake tags and stake views.** Helpers `isDualHunt`, `showsStake` and `STAKE_VIEWS` in
  `frontend/src/lib/hunt.js`. The rule for a tag: always in a dual hunt; in a single-stake hunt only on a
  dog whose stake differs from the hunt's (registered outside the number ranges), because "All age" on
  every row of an all-age hunt says nothing.
  - Home: a dual hunt gets a "Both stakes / All age / Derby" control above the standings that switches
    both panels to the per-stake rankings (the existing `/dogs/scores/stake/...` and
    `/dogs/scores/day/{d}/stake/...` endpoints, which already carry `stake` in every row). In "Both
    stakes" every dog carries its stake tag next to its name. The setup checklist keys off an unfiltered
    call so a stake view with no scored dogs does not bring the checklist back.
  - Scores: a Name column (name, stake tag, scratched mark) joined from `GET /dogs`, because a score row
    only holds the dog's number, and a Stake filter in dual hunts. The row count line names the stake.
  - Sheets: the four rankings that can list "All dogs" (Daily speed and drive, Overall speed and drive,
    Top dogs overall, Daily top dogs) add a Stake column after the name when the hunt is dual
    (`addStakeColumn` in `Reports/format.js`). Per-stake sheets are unchanged.
- Score entry: the "Last crosses of day N" list tags each dog with its stake (same rule), so the two point
  ladders of a dual cross can be checked at a glance; the dog list is reloaded after every save and
  registration so a dog registered from the cross is tagged at once.
- Add dogs: a **Download template** button beside Import CSV. The template moved from `docs/` to
  `frontend/public/dogs-template.csv` so it ships inside the app and downloads without a connection.
- Verified with `npm run lint` (no errors) and a production build; screenshots of the dual-hunt
  dashboard, score list and score entry from the built jar are in `docs/screenshots/` (`home-dual.png`,
  `scores-dual.png`, `score-entry-dual.png`).

Noticed on the way, left for the builder below:

- "All dogs, all days" hard-codes four day columns whatever `huntDays` says (decision Q6) and its
  column-group borders are index arithmetic on that count, so it cannot take a Stake column either.
- `Reports/TopDogsReport.jsx`, `DogScoresByDayReport.jsx`, `TopDogsByStakeTypeReport.jsx` and
  `TopDogsByDayAndStakeTypeReport.jsx` are no longer in the catalogue; the last three survive only because
  `Reports.jsx` imports their option selectors.

**Done 2026-09-14: two window bugs and the report builder.**

- **Download template did nothing in the JavaFX window.** A probe of the WebKit build showed why: a
  `download` link navigates the window to the file's text (there is no download manager). The window
  bridge grew `saveFile(url, suggestedName)`: a native save dialog, then the window fetches the address
  from the app's own server and writes the file. `lib/download.js` uses it when the bridge exists and a
  plain anchor in a browser. Both downloads (the CSV template, "Download a copy" on Backups) go through it.
- **Update check** moved server-side (see iteration 10).
- **Report builder**, as planned below with the recommended answers to the four decisions: JSON files in
  `<data>/reports/` (a layout belongs to the club, survives "New hunt" and past hunts, is in the folder
  backup); the built-in sheets are definitions (`Reports/builtin.js`), which is what makes "Customise"
  work and removed ten report modules and nine option components; four datasets for now; up and down
  buttons for column order. In detail:
  - `ReportDatasetService`, `GET /reports/datasets/{dogs|scores|scratches|judges}?day=&stake=&limit=&dog=&judge=`:
    flat rows with every column filled in and a column catalogue (key, label, numeric, group). Dogs are
    ranked by `DogService`'s rule overall or for the day (dogs without a score that day come last with no
    place); day columns follow `huntDays`; the selected day's S&D, endurance and total ride along.
  - `ReportLayoutService`, `GET|PUT|DELETE /reports/custom[/{id}]`: one JSON file per layout, validated
    for id, name, dataset and at least one column; unreadable files are skipped and logged.
  - `lib/reports.js` runs a definition in the browser: resolves fixed and asked filters, fetches the
    dataset, drops scratched or placeless dogs when asked, sorts, limits, expands `sdDay*`-style keys to
    the hunt's days, adds the stake column only when a dual hunt prints both stakes (`auto`), marks
    scratched dogs on the name or number, builds header groups from consecutive grouped columns, fills the
    title template (`{name} {hunt} {day} {dayNumber} {stake} {limit} {dogNumber} {judgeNumber}`) and
    prints a dual hunt as two sections when `splitByStake` is on.
  - `ReportGenerator`'s table takes header groups as `{title, start, span}` (the old "first column,
    groups of four, last column" arithmetic is gone) and bold columns; the report page shows Customise on
    built-ins and Edit, Duplicate, Delete on custom sheets; the catalogue has a Custom group and a New
    report button.
  - `ReportBuilder` at `/reports/builder[/{id}]` (`?from=<builtin>` to customise): settings, filters
    with "fixed / ask when opened", column picker with print order, labels, sort, and a live preview that is
    the real sheet with its asked controls.
  - Hunt summary stays hand-written. Tests: `ReportDatasetServiceTest` and `ReportLayoutServiceTest`.

**Plan: the report builder** (as written before the work; kept for the reasoning)

Goal: a scorekeeper composes a printable sheet from the hunt's data without code: what the rows are,
which columns in which order, the filters, a name. The sheet then lives in the Reports catalogue and
prints like the built-in ones. The built-in sheets stay, and most of them become definitions over the
same machinery so there is one code path to keep correct.

1. **Datasets (the rows).** Four, each served by the backend as flat rows with every column filled in,
   so the UI never recomputes scoring maths (the rule since F4):
   - `dogs`: one row per registered dog: place, number, name, stake, owner, sire, dam, scratched,
     speed and drive per day, endurance per day, day total per day, overall speed and drive, overall
     endurance, overall total, last cross day and time. Ranked by the server's rule (points, then the
     tie-break) either overall or for one day, so "top N" keeps the tie-break order.
   - `scores`: one row per dog placing in a cross: day, time, judge number and name, dog number and name,
     stake, owner, points, counted, interval number.
   - `scratches`: day, dog number and name, stake, owner, time, judge number and name, reason.
   - `judges`: number, name, member PIN, crosses and dogs scored per day and in total, scratches
     recorded (what `getJudgeSummary` already returns).
   Endpoint `GET /reports/datasets/{dogs|scores|scratches|judges}?day=&stake=&limit=` in `ReportService`;
   the parameters are the filters that need the server (a day's ranking, top N in tie-break order), the
   rest is filtered in the browser. Day columns follow `huntDays`. `ReportServiceTest` covers each dataset,
   the day count and the dual-stake ranking.
2. **Definition (what is saved).**
   ```json
   {
     "id": "club-daily-sheet", "name": "Club daily sheet", "dataset": "dogs",
     "columns": [{ "key": "place" }, { "key": "dayTotal", "label": "Total" }, { "key": "number" },
                 { "key": "name" }, { "key": "stake" }, { "key": "owner" }],
     "filters": { "day": "ask", "stake": "ask", "limit": 10, "includeScratched": true, "splitByStake": false },
     "sort": { "key": "rank" },
     "title": "Day {day} placings, {stake}"
   }
   ```
   A filter is a fixed value or `"ask"`, in which case the sheet shows that control when it is opened
   (day, stake, number of dogs), exactly like today's option rows. `splitByStake` prints a dual hunt as
   two sections (all age, then derby) with the sheet's existing section support. Column labels can be
   renamed. Sort defaults to the dataset's natural order (ranking for dogs, day and time for scores) and
   can be any column.
3. **Storage.** One JSON file per definition in `<data>/reports/`, through `GET|PUT|DELETE
   /reports/custom[/{id}]`. A hunt is a database file (iteration 7) but a sheet layout belongs to the
   club, not to a hunt: it must survive "New hunt" and opening a past hunt, and it is inside the one-folder
   backup. Export and import of a definition file (share a layout with another club) then costs nothing.
4. **UI.** The catalogue gets a "Custom" group with the saved sheets and a "New report" entry; each custom
   sheet has Edit, Duplicate and Delete. Routes `/reports/builder` and `/reports/builder/{id}`; printing
   stays at `/reports/{id}`. The builder has three parts: settings (name, dataset, each filter with a
   "fixed / ask when opening" choice, sort, split by stake), a column picker (the dataset's columns as a
   checkbox list in print order, move up and down, optional label) and a live preview rendered by the
   unchanged `ReportGenerator` from the current hunt's data. No drag and drop in the first cut. Every
   built-in sheet gets a "Customise" action that opens the builder pre-filled, so users start from
   something that already looks right.
5. **Built-ins as definitions (second step).** Daily speed and drive, Overall speed and drive, Top dogs
   overall, Daily top dogs, All dogs all days, Scratches, Judge summary, Scores for one dog and Scores by
   one judge are each one dataset plus columns plus filters. They move into a read-only list of
   definitions (`Reports/builtin.js`); the ten report modules and the nine selector components go. Hunt
   summary stays hand-written (facts plus sections from several datasets). The column-group header of
   All dogs all days becomes a `group` attribute on columns so the border maths stops depending on
   exactly four days.

Sequence: (a) datasets and tests; (b) definition model, storage endpoints, tests; (c) builder page and
catalogue group; (d) built-ins as definitions, old modules deleted; (e) docs, screenshots, a Quick start
row.

Done when: a scorekeeper can build "Day N placings with owner and stake, top 15, ask for the day"
without code, print it, and find it again after restarting the app and after opening a past hunt; every
built-in sheet prints as it does today; day columns follow the hunt's day count everywhere.

Decisions taken 2026-09-14 (the recommended option in each case):

1. Storage: JSON files in the data folder (recommended, above) or a table in the hunt database, where a
   layout would travel with a past-hunt file and be lost on "New hunt" unless copied.
2. Re-express the built-in sheets as definitions (recommended: it is what makes "Customise" possible and
   removes ten near-identical modules) or keep them as code and only add custom sheets beside them.
3. Are four datasets enough for the first version? A `crosses` dataset (one row per cross with its dogs in
   order, the judge's card transcribed) is the likely fifth.
4. Column reordering with up and down buttons first; drag and drop only if that proves too slow to use.

### ✅ Iteration 12: notes from the first test hunt

Context from the author (2026-11-24): the application was used at a first test hunt and the notes that
came back are in [FIRST_NOTES.md](FIRST_NOTES.md): five groups, all implemented here. The rule
questions they raise, and the assumptions made where the notes do not say, are in
[LOGIC_REVIEW.md](LOGIC_REVIEW.md) (decisions Q16 to Q30). The assumptions were put to the author the
same day and every one was confirmed as built; the one addition is where the awards print (Q29).

Done 2026-11-24:

- **Hunt details (note 1).** `HuntEntity` gains `city`, `state`, `president` and `masterOfHounds`
  (free text, stored trimmed, empty stored as nothing). The hunt form has the four fields; the location
  ("City, State") is printed in the header of every sheet and shown on Home and in the rail; president
  and Master of Hounds are on Home and on the hunt summary.
- **Pack scoring (note 2).** A hunt setting, `packScoring` with `packMinimumPoints` (default 15),
  chosen on the hunt form with a description that uses the hunt's own numbers ("35, 30, 25, 20, 15, 15,
  15"). The ladder is `max(lowest, firstDogPoints - pointStep * position)` and lives in one place,
  `DogService.ladderPoints`, used by `getCrossInfo`, which is what proposes the points on the score
  entry page; in a dual hunt each stake keeps its own ladder. Standard scoring is the same formula with
  a lowest of zero, so the eighth dog of a cross is now proposed 0 points instead of -5, which the save
  refused. The setting only proposes: a judge's figure can still be typed over, and crosses already
  saved are not touched when it is changed.
- **Times without the colon (note 3.1).** `0600`, `600`, `6:00` and `06:00` are the same time
  everywhere a time is typed (cross time, start time, change start time, scratch time). The fields are
  text boxes (`TimeInput`, read with `lib/time.js`) that rewrite a readable time as `HH:MM` when left;
  the server reads the same forms (`DogService.parseTime`), so the rule does not depend on the page.
  This also retires the old limitation that the JavaFX window had no time picker: there is none in any
  window now.
- **Enter moves to the next box (note 3.2).** On score entry Enter goes from the cross time to the
  judge and then down the dog numbers; the points fill in by themselves and are skipped (Tab and the
  arrow keys still reach them). Enter on an empty dog row moves to Save cross, Enter there saves, and on
  the last row it adds a row. A whole cross is typed without the mouse.
- **The last cross entered (note 3.3).** The panel under the form is now "Last crosses entered": the
  three crosses typed in most recently, newest first, whatever their day or cross time, each with an
  Edit link. It used to list the selected day's crosses by cross time, so a card entered late never
  showed up.
- **Crosses grouped and editable (note 4).** A cross is now a row of its own (`crosses`: day, time,
  judge) and every score carries its `cross_id` and its place in the cross (`cross_position`).
  - `GET /dogs/crosses[?day=]`, `GET|PUT|DELETE /dogs/crosses/{id}`. A correction replaces the scores
    of the cross under the same id (`DogService.updateCross`): it is checked exactly like a new cross
    before anything changes, and every affected dog's points are recalculated.
  - View scores lists every cross with its dogs under it (place, dog, name, stake tag, points, counted)
    with Edit and Delete on the cross, filters for day, judge, stake and dog number, and an order switch
    (by cross time, or last entered first). Edit opens the cross on the score entry page
    (`/score-entry/view/{id}`) filled in as it was saved; Delete removes the whole cross.
  - Deleting a single score from the list is gone from the UI (the endpoint stays): take a dog out by
    editing the cross and emptying its row. This replaces decision Q12 ("delete and re-enter").
- **Special awards (note 5).** `award` (title, dog number, notes), `GET|POST /awards`,
  `PUT|DELETE /awards/{id}`, and an **Awards** page in the rail: the award's name (Best Mouth and
  Classiest Hound are offered, any name can be typed), the dog's number (the dog's name appears as it is
  typed) and an optional note. For printing there is an `awards` dataset in the report builder, a
  built-in **Special awards** sheet and a section on the hunt summary. Awards follow a dog that is
  renumbered, go when the dog is deleted, and a new hunt starts without them.
- **Schema: `V2__first_hunt_notes.sql`**, the first real Flyway script after the baseline. It adds the
  hunt columns, `crosses`, the two score columns and `award`, and turns existing scores into crosses
  (one per day, judge and time, numbered in the order of entry). An existing database is copied to
  `backups/trackhounds-before-upgrade-*.db` first, as designed in iteration 8.

Fixed on the way (details in the logic review, F21 to F25):

- The proposed points of a row were frozen the first time the server answered, so a number retyped
  (or, in a dual hunt, a dog of the other stake) kept the points of what was there before, and changing
  First dog points did nothing for rows already filled. Proposed and typed-in points are now kept apart.
- A cross saved from the keyboard faster than the proposal came back was saved with the page's own
  estimate. The save now asks for a fresh proposal for exactly the dogs being saved.
- Messages the server gives per dog were shown on the wrong row when a row above was empty or skipped.
- A dog whose only cross of a day was deleted still counted as scored that day (place and 0 points on
  the daily sheets).
- Two crosses by one judge at the same minute were counted as one on the judge and hunt summaries.

Verification:

- 139 backend tests pass (`CrossServiceTest`, `AwardServiceTest`, `AwardControllerTest` and additions
  to the hunt, report, controller and migration tests), including `SchemaMatchesEntitiesTest` against
  V2 and a migration test that builds a 3.0 database with scores and checks the crosses it gets.
  `npm run lint` reports no errors.
- From the built jar, against a seeded hunt in a scratch data folder: every changed page screenshotted
  with headless Edge (single-stake and dual), and a keyboard-driven run through the DevTools protocol
  with real key events: 29 checks covering the Enter flow, `0731` becoming `07:31`, rows added by
  Enter, pack scoring past the minimum, the unregistered-dog stop and skip, correcting and deleting a
  cross, adding an award and a scratch with `1045`. All passed.
- The same pages captured from the JavaFX window (`-Dtrackhounds.desktop.capture`, which now also
  visits the award and edit-cross pages) render like the Edge ones. The keyboard flow itself was not
  driven inside the JavaFX window; it uses the same key events as the arrow-key navigation that was
  already there.
- A copy of this machine's installed database (version 1, no hunt in it) upgraded to version 2 on start
  with the backup taken.
- `docs/screenshots/`: home, hunt-edit, score-entry, scores and report-hunt-summary retaken, and
  awards and edit-cross added. The other pictures there still show the interface of earlier iterations.

Learned:

- A plain `./mvnw compile` runs `npm ci`, which empties `frontend/node_modules` first. Once in this
  session that failed half-way (`ENOTEMPTY` on a folder, with VS Code open on the project) and left
  `node_modules` incomplete; `npm ci` in `frontend/` repaired it, and the full `./mvnw verify` at the end
  of the session went through. For backend-only work use `-DskipFrontend=true` (cheat sheet), which
  skips the UI install and build altogether.
- The test that stands in for "a database written by 3.0" used to build the current schema and drop the
  history table. That stops being a 3.0 database the moment a V2 exists; it is now built from the
  tables of `V1__baseline.sql`.
- Hibernate gives a bulk `delete` a table alias, which SQLite's `DELETE` syntax may not take, so the
  one bulk delete here (crosses left without a score) is native SQL, like the renumbering.

Confirmed by the author (2026-11-24), twelve questions, all answered:

- As built: the pack minimum as a hunt setting (15), separate ladders per stake in a dual hunt, pack
  scoring changing nothing but the points of a cross, 0 points from the eighth dog under standard
  scoring, dogs moving up when one is taken out of a saved cross, Enter skipping the points boxes,
  crosses corrected and deleted as a whole, the last three crosses entered on any day, and president and
  Master of Hounds on the hunt summary only.
- To add: the awards also print next to the dog on the final standings and are a column the report
  builder can use (Q29).
- The first test hunt's data is on another computer; the author brings a copy for the upgrade check.

Done since (2026-11-24):

- The work above was committed and pushed by the author (`4493aa6`).
- **Awards in two more places (Q29).** The `dogs` dataset has an `awards` column: a dog's award titles
  on one line ("Best Mouth, Classiest Hound"), nothing for a dog without one. That makes it a column the
  report builder offers for any dog sheet. Overall speed and drive and Top dogs overall carry it right
  after the name with a new column option, `whenFilled`: the column is left out while no row on the
  sheet has a value, so the standings printed before the awards are decided look exactly as before. The
  builder shows the option as a toggle on each column in print order (the crossed-out eye), so a club can
  use it on its own sheets or switch it off. Checked by `ReportDatasetServiceTest` (140 backend tests
  pass) and, from the jar, by 15 browser checks: the column present with awards and absent without on
  both sheets, the daily sheet unchanged, and the builder offering, toggling and printing it.
- `npm ci` inside the Maven build failed a second time with `ENOTEMPTY` (two of the three full builds
  of the day), again leaving `frontend/node_modules` incomplete until `npm ci` was run by hand. The jar
  for the awards check was therefore built the other way: `npm run build`, `frontend/dist` copied into
  `target/classes/static`, then `./mvnw verify -DskipFrontend=true`. See the parking lot.

Noticed: `docs/samples/README.md` describes `sample-hunt.db`, but `.gitignore` has `*.db`, so the file
was never committed and is not in the repository.

Released as `v3.1.0` (2026-11-24):

- The author tried the build in the real window and found it good, and asked for the release.
- `main` was pushed; Build and Test passed on Ubuntu for both commits of the iteration (`4493aa6`,
  `acf5677`), smoke script included.
- The tag is `v3.1.0`, a full release by the author's choice (the other options were a release
  candidate first, or `v3.0.2`). The latest release before it was `v3.0.1`, so the installer upgrades
  an installed copy in place, and installed copies are offered it by Check for updates.

Still open after the release:

- **The upgrade has not been seen on the first hunt's real data.** That check was planned before the
  release and was not run: the data is on the hunt computer and no copy was brought over. It rests on
  the migration test (a 3.0 database with scores turned into crosses) and on this machine's empty
  installed database. The first start of 3.1.0 on the hunt computer writes
  `backups/trackhounds-before-upgrade-<stamp>.db` before it changes anything; keep that file until the
  crosses on View scores have been compared with the judges' cards and the standings with the printed
  sheets. If something is wrong, that file is the hunt as 3.0.1 left it.
- The install test on a machine without Java (iteration 4) is as open as before.

### ✅ Iteration 13: rule confirmations after the release

Context from the author (2026-11-30): two updates are needed. The first is the tie-break; the second is
a PDF of the three sheets printed at every hunt, to be implemented where they do not exist yet.

Done 2026-11-30, **the tie-break** (decisions Q31 and Q32 in [LOGIC_REVIEW.md](LOGIC_REVIEW.md)):

- The rule, as confirmed: dogs with the same score are placed by the last crossing of the day. The
  application already placed tied dogs by the later last cross (later day, then later time), so the order
  only changes in the cases below.
- **The very last crossing decides, counted or not** (Q31). The stored last crossing of a dog's day used
  to be its last *counted* crossing; a later crossing that did not count, because the dog had a higher
  one in the same scoring interval, was ignored, and the dog lost ties it should have won.
  `DailyScore.recount` now takes the last crossing of the day from every crossing.
- **Same last crossing: the dog that crossed ahead** (Q32), then the lower dog number so the order is
  the same on every print. Places are not shared.
- A day left without crossings (its cross deleted, or moved to another day) no longer counts as a day
  the dog crossed on when the whole hunt is ranked.
- The rule now lives in one place, `DogService.RANKING`, used by all four rankings; it was written out
  four times before.
- **Schema version 3**, `V3__tie_break_by_last_crossing.sql`: data only, no table or column changes. It
  recomputes the stored last crossing of every dog's day from its scores, so hunts scored before the
  change are placed by the new rule too. As with every pending script, the database is copied to
  `backups/trackhounds-before-upgrade-*.db` first.
- The report builder's "Last cross day" and "Last cross time" columns show the same crossing the
  tie-break uses, so a club can print it beside the standings if it wants the reason on paper.
- Verification: 149 backend tests pass (`TieBreakTest`, eight cases: the confirmed example on all four
  rankings and within a stake, the tie going back when the late cross is deleted, later day before later
  time, same crossing, everything equal, an emptied day, and more points always first; plus a migration
  test that upgrades a hunt scored under the old rule). The earlier tie-break tests pass unchanged.

Done 2026-11-30, **the hunt's printed sheets** (decisions Q33 to Q38 in the logic review):

The three sheets and what they are here:

| Printed sheet | In TrackHounds |
| ------------- | -------------- |
| Top 40 Grand Total Points | **Grand total points**: the built-in that was "Top dogs overall" (same id, so links and saved copies still work), brought in line with the printed one |
| Daily Score Sheet | **Daily score sheet**: new |
| Rank by Speed and Drive only | **Daily speed and drive**: existed; its number of dogs can now be emptied to list every dog |

- **Two scoring rules read off the sheets and confirmed.** Endurance keeps its half points (Q33): 455 on
  day 1 earns 45.5, where the application cut it to 45. And a scratched dog keeps its daily scores but
  has 0 for every total of the hunt and is not placed (Q34), where the application kept it in the final
  standings by an earlier decision. Totals are added in tenths of a point and divided once, so no
  rounding can creep in and equal totals stay exactly equal for the tie-break; a scratch leaves what
  the dog earned on record, so taking the scratch back restores it.
- **Daily score sheet.** Every dog in number order with four headed groups, Hunting, Trailing, Speed and
  drive and Endurance, each with its days and a total, then the grand total and the scratch ("Injured
  (3) 06:25"). Hunting and trailing are placeholders (Q35): the author does not have their formula yet,
  so the columns print 0 for every hunt and nothing can be entered. The sheet is wide: it is set in
  smaller type and prints landscape, from a browser (`@page`) and from the JavaFX window (the bridge
  turns the page when the sheet says `data-orientation="landscape"`).
- **Grand total points.** Place, Dog #, GTP, name, sire, dam, owner and the owner's town and state; 40
  dogs unless changed; only placed dogs; the special awards as rows under the placings; the judges at
  the end; President and Master of Hounds in the header. The printed sheet's ID number and grade were
  not wanted.
- **Report builder.** What the two sheets needed is available to custom sheets: a column can sit under a
  shared heading (`group`), a sheet can start with its own answers (`defaults`), and four options are
  ticked on the builder: officials in the header, awards under the table, judges at the end, landscape.
  The `dogs` dataset gained the hunting and trailing columns, `scratch`, and the owner's town and state.
- **Owner town and state** on a dog (Q37): Add dogs (the owner typed at the top brings its town and
  state to every row without an owner of its own), Edit dog, the dog list, the CSV import (two optional
  columns) and its template.
- **Schema version 4**, `V4__half_points_and_owner_town.sql`: `dogs.points` becomes a decimal column and
  every dog's points are worked out again from its days with the half points kept; `owner_town` and
  `owner_state` are added. Backup first, as always.

Verification of the sheets:

- 155 backend tests pass. `PrintedSheetTest` reproduces figures of the printed sheets (dog 1: 455, 730,
  970 gives endurance 45.5, 146, 291 and a grand total of 2637.5; dog 13's 190.5 on day 3; the scratched
  dogs' zero totals). The older tests were brought in line with the two rules one by one; a migration
  test upgrades a hunt stored with whole points.
- From the built jar, fifteen dogs of the printed sheets were entered through the API: the twelve grand
  totals and their order match the printed Top 40 exactly, and the three scratched dogs stand on 0. A
  browser run of 24 checks covered the three sheets, the dog list, Home and registering dogs with a town
  and state. The pages were also captured from the JavaFX window, where they render the same.
- The tests exposed two faults in the first attempt before anything else saw them: a conditional
  expression that turned every whole number into a decimal, and the hunt summary dropping every placing
  once totals stopped being whole numbers. Both are fixed.
- Upgrade from the release: a hunt was scored and a dog scratched with the published `v3.1.0` jar, then
  the same data folder was opened with this build. Both scripts applied ("now at version v4"), the
  backup `trackhounds-before-upgrade-*.db` was written, the stored totals gained their half points (38
  became 38.5, 60 became 60.5) and the scratched dog went from second place on 60 to unplaced on 0.
- `docs/screenshots/`: `report-grand-total-points.png` and `report-daily-score-sheet.png` are new, and
  `add-dogs.png`, `dogs.png` and `reports.png` were retaken for the owner's town and state and the
  renamed sheets. All from the built jar with a made-up three day hunt. The quick start and the README
  show the two sheets.

Not verified: **printing the Daily score sheet from the JavaFX window on a real printer.** The page is
turned through the JavaFX print API before the print dialog opens; whether the dialog shows landscape and
the sheet fits the page has to be tried by hand, as in iteration 9.

Kept out of the repository: the printed sheets carry real owners, kennels and towns, and the repository
is public, so the tests and screenshots use the sheets' numbers with made-up names.

Released as `v3.2.0` (2026-11-30):

- The author asked for the push and the release once the work was reported. The iteration is one
  commit, `2e5ebca`; Build and Test passed on it before the tag was pushed.
- The tag is `v3.2.0` (new sheets, two rule changes, schema versions 3 and 4), the number proposed in
  this plan; the author asked for a release without naming another. Build and Release published the
  installer `TrackHounds-3.2.0.exe`, the portable zip and the jar. The installer upgrades an installed
  3.1.0 in place, and installed copies are offered it by Check for updates.

Still open after the release:

- **Printing the Daily score sheet from the application window** has not been tried on a printer (see
  "Not verified" above). If the dialog does not open on landscape, choosing landscape there is the
  way round until it is fixed.
- **The upgrade has not been seen on the first hunt's real data**, as after 3.1.0. The first start of
  3.2.0 writes `backups/trackhounds-before-upgrade-<stamp>.db` before it changes anything. After it,
  totals carry half points and scratched dogs stand on 0 and are not placed, so the standings of an
  earlier hunt will differ from a sheet printed by 3.1.0 in exactly those two ways and in ties.
- **Hunting and trailing** print 0 until the author has their formula (Q35).
- Left as they were, for the author to say if they should change: the awards under the placings are in
  alphabetical order, "Overall speed and drive" is ordered by grand total, and "All dogs, all days" is
  kept beside the Daily score sheet.

After the release (2026-11-30), **a hunt file to test with**, asked for by the author:

- `docs/samples/sample-hunt.db`: a made-up all age hunt scored on all three days, written by the
  installed 3.2.0 through its own API: 48 dogs with owner towns, 8 judges, 688 crosses, three
  scratches (one on each day), three awards, 45 placed dogs so the top 40 cuts off, and two dogs (301
  and 302) tied on purpose so both tie-break rules can be seen. [samples/README.md](samples/README.md)
  says what is in it and how to load it.
- The file is not in the repository (`*.db` is ignored, which is also why the earlier sample hunt
  never reached it). `docs/samples/make-sample-hunt.mjs` builds it again, the same hunt on every run.
- Checked: the file was restored into a second, empty copy of 3.2.0 and the standings, the daily
  rankings, the crosses, the scratches and the awards came back identical.
- Found while checking: **an older version opens a newer file without a warning.** 3.1.0 restored the
  3.2.0 file, started again on it (Flyway only logs that the schema is newer than it knows) and showed
  it by its own rules: whole-point totals and scratched dogs still placed. Nothing is lost, and 3.2.0
  shows the file correctly again, but someone taking a backup to a computer that was not updated would
  see different standings and no reason why. See the parking lot.

### ✅ Iteration 14: long lists

Context from the author (2026-11-30), after loading the sample hunt: looking at the crossings started to
lag because there are so many; should the application page its lists, the dogs for instance, instead of
loading the whole hunt?

Measured first, with the sample hunt (688 crosses, 48 dogs) in the released 3.2.0:

| | 3.2.0 | This build |
| --- | --- | --- |
| Server, every cross of the hunt | 0.12 s, 572 KB | 0.02 s, 572 KB |
| Server, the crosses of one day | 0.09 s, 190 KB | 0.01 s, 192 KB |
| View scores as it opens | 4,140 table rows, 45,700 elements, a page 170,000 px tall | 300 rows, 3,500 elements |
| View scores ready (Edge; and slowed four times) | 0.5 s; 2.3 s | 0.15 s; 0.55 s |
| One digit typed in its dog search (slowed four times) | page frozen 0.4 to 0.8 s | 0.1 s |
| Dog list download | 535 KB (11 KB a dog: every score of every dog) | 10 KB |
| Enter scores, after every saved cross | 572 KB, every cross of the hunt | 1.7 KB, the last three |

So the lag was the page drawing every row at once, not the server; and two downloads grew with the hunt
without showing yet. Decided with the author (asked, recommended option first): View scores one day at a
time with 50 crosses to a page; the dog list without scores and 100 dogs to a page; Enter scores asks
only for the last few crosses; build all three.

Done 2026-11-30:

- **View scores** shows one day, 50 crosses to a page, with Previous and Next above and below the list.
  It opens on the latest day that has crosses; the Day list carries the number of crosses of each day
  ("Day 2 (232)") and still offers every day. Only the chosen day is loaded. The dog number, judge and
  stake filters look through the whole chosen day, not the open page, and start again at page 1. The
  address carries day, page and filters (`#/score-entry/view?day=2&page=3`), so Edit, Save, Cancel and
  Delete come back to the place the list was left at.
- **The dog list** loads dogs without their scores and shows 100 to a page; the search looks through
  every dog; Edit dog comes back to the same page. A hunt of up to 100 dogs looks as before.
- **Enter scores** asks for the three crosses entered last and for the chosen judge's crosses of the
  chosen day (for its two warnings), instead of every cross of the hunt after every save.
- **Awards** names dogs from the list without scores. View scores and Awards also stopped asking twice
  when the application is opened on them.
- **Server.** `GET /dogs/crosses` takes `day`, `judge` and `recent` and reads only the crosses asked
  for; `GET /dogs/crosses/days` counts the crosses per day; `GET /dogs/list` is the dog list without
  scores. These lists are read as plain rows (`DogSummary`, `CrossScore`), not as entities: a dog or a
  score entity brings every score of that dog with it, which is what made a list of 48 dogs 535 KB.
  `GET /dogs` is unchanged for whoever reads it. Scores are fetched by cross in batches of 500 ids.
- **Not paged, on purpose:** the printed sheets and the report builder's preview. Paper has to carry
  every row, and a sheet is opened to be printed, not searched.
- `frontend/src/lib/paging.js` and the `Pagination` control are what a further long list would use.

Also found and fixed: **the start page could be served stale to a browser.** The checks showed a blank
page: the browser had kept `index.html` of the installed 3.2.0 from an earlier run on the same port and
was told "not modified" by this build, because the jar the installer unpacks carries its build time as
local time, here five hours in the future. The UI is now sent with `Cache-Control: no-store`. An
installed copy was never exposed: the desktop window gets a new port on every start and keeps no cache
between runs. It could bite a developer, or a server-mode user on a fixed port after going back a
version.

Verification:

- 161 backend tests pass (six new: crosses by day and by judge give the very rows of the full list, the
  crosses entered last, crosses per day, a day of 1,003 crosses read in batches without losing a dog at
  a batch border, the dog list without scores, and the endpoints).
- From the built jar with the sample hunt restored, 32 browser checks: the day the page opens on, the
  counts in the Day list, 50 crosses drawn, the pager, what the page asks the server for, the dog
  search across the whole day, every day in 14 pages, Edit and Cancel returning to day 2 page 3, a
  delete keeping the page and correcting the counts; the dog list at 48 and at 198 dogs, its search
  across pages and its return from Edit dog; Enter scores' two requests and both of its warnings; Awards.
- The pages were captured from the JavaFX window on the same data: View scores and Enter scores render
  as in Edge.
- `docs/screenshots/scores.png` retaken.

Not measured: the speed in the JavaFX window itself. The capture mode photographs pages but does not
time them; the figures above are from Edge, at full speed and slowed four times. The page now holds a
thirteenth of the elements it did, so the window gains at least as much, but the author's own look at
it with the sample hunt is the real check.

Committed as `b6aeb09` and released as `v3.2.1` (the tag is on that commit; 3.2.1 is the version
installed on the author's machine on 2026-12-01).

### ✅ Iteration 15: hunting and trailing, and correcting the stakes

Context from the author (2026-12-01): "There is 2 more things we need to work on." The hunting and
trailing scores are known now: single entries the scorer types for a dog with a points box, given by
a judge at a time, for both categories, possibly on one page with a switch between the two. And the
stake ranges assigned at the beginning of a hunt need a way to be changed after the hunt has started,
with the program going back over the dogs' stakes and the scoring of every cross those dogs are in, in
case the scorer made a mistake with the ranges.

Four rule questions were asked before anything was built and answered at once (Q39 to Q42 in the
[logic review](LOGIC_REVIEW.md)): hunting and trailing count in the grand total and endurance stays
on speed and drive; every entry counts, whatever its time; when the ranges change every dog follows
them, a stake picked by hand included; and points a judge typed in by hand stay as typed when a cross
is scored again.

Done 2026-12-01, **hunting and trailing**:

- **A score is one row**: category, day, time, judge, dog, points (`CategoryScore`, table
  `category_score`). No crossing order, no ladder, no interval. **Schema version 5**,
  `V5__hunting_and_trailing_scores.sql`: the new table only; no existing figure changes, and the
  database is copied to `backups/` first as with every script.
- **One page for both**, Scores → Hunting and trailing. The form has the switch (Hunting, Trailing)
  and the day at the top, then time, judge, dog and points. Enter moves from box to box and saves
  from the points; the judge is kept for the next score, as on the cross entry. The page names the
  dog and the judge as their numbers are typed, warns about a dog that is not registered or is
  scratched, and says when the dog already has a score in that category on that day. Beside the form
  are the scores of the chosen category and day, the one entered last on top, 50 to a page, with a
  dog search; the pencil opens a score in the form (every part can be corrected, the category
  too), the bin deletes it after asking.
- **The totals.** A dog's points are its days of speed and drive plus endurance, plus its hunting and
  trailing points (`DogService.calculateTotalPoints`); every change of a score brings the dog's total
  up to date. A day is still ranked by speed and drive only. A scratched dog keeps its hunting and
  trailing of each day and has 0 for their totals, like its other totals.
- **Where they show.** The Daily score sheet prints the real figures in the columns that read 0 until
  now. New built-in sheet **Hunting and trailing scores** (every score with time, dog, judge and
  points, for one day or all) on a new dataset the report builder can also use. The Judge summary
  counts the hunting and trailing scores of each judge, the hunt summary counts them for the hunt
  and per day. On Home the overall standings include them, and in the daily standings a dog's
  hunting and trailing of the day are written under its name.
- **They go where the dog goes**: a corrected dog number takes them along, a removed dog takes them
  with it, a new hunt starts without them.
- `GET/POST /category-scores`, `PUT/DELETE /category-scores/{id}`, `GET /category-scores/days`.

Done 2026-12-01, **correcting the stakes of a hunt that is under way**:

- **What changes.** When Edit hunt is saved with other number ranges, every registered dog takes the
  stake its number has under the new ranges (a number below the first range keeps its stake), and
  every saved cross is compared as a whole: the points the scoring proposed for its dogs under the
  old stakes, and under the new ones. Where they differ the points are replaced, the dog's day is
  counted again (the highest cross of each interval, the day's speed and drive, the points that
  break a tie) and its total is worked out again. Only a dual hunt has points that depend on the
  stake; in a hunt of one stake only the dogs change. This replaces Q8 ("the ranges do not change
  registered dogs").
- **Typed-in points are kept.** A cross stores only its points, so "typed in" is read off them: a
  figure equal to the old proposal was proposed and follows; any other figure stays. A kept figure
  that differs from the new proposal is listed.
- **The page asks first.** Save changes sends the hunt to `POST /hunt/stake-change`, which answers
  what saving would do without doing it. With something in the answer a dialog lists the dogs that
  move, the crosses that are scored again with each dog's points before and after, and the typed-in
  figures that are kept. On confirming, a backup named `trackhounds-before-stake-change-<time>.db`
  is saved and then the hunt. Afterwards the kept figures stay listed on Edit hunt, each with a link
  that opens its cross, until the list is dismissed.
- Changing the stake of the hunt itself (to or from dual) scores the saved crosses again by the same
  code; this was not asked for in so many words and is assumption A5 in the logic review.
- `StakeChangeService`; `HuntEntity.stakeForNumber`; `DailyScore.recount()`;
  `DogService.proposedPoints` (the ladders of a saved cross, tested against what the entry page is
  given); `DataService.backup(label)`.

Learned:

- **A backup cannot be taken in the request that changes the data.** The pool has one connection,
  and with open-in-view a request that has touched JPA keeps that connection until it ends, so
  `VACUUM INTO` from the same request would wait for itself until the pool gives up. The Backups
  endpoints never mix the two, which is why this had not shown. The page therefore asks for the
  backup in a request of its own, before the save. `PUT /hunt` alone (a script) changes the stakes
  without a backup.
- The first layout of Home's daily standings gave hunting and trailing two columns; with them the
  table no longer fitted its panel and the Total was cut off. They are a line under the dog's name
  now, shown only for dogs that have some.
- The message that confirms a save sits over the bottom right corner for four seconds, where the
  forms have their Save button. A scripted click landed on it; a person waits it out. See the
  parking lot.

Verification:

- 185 backend tests pass, 24 of them new: hunting and trailing (entry, refusals box by box, totals,
  every entry counting inside one interval, the day's ranking, corrections, scratches, renumbering,
  the sheets), the stake change (dogs and crosses, the preview changing nothing, typed-in points,
  the counted cross of an interval changing, hand-picked stakes, a number below the ranges, one
  stake, making a hunt dual and back, the ladder of the saved crosses, the proposal agreeing with
  the entry page), the endpoints as the page uses them, and the labelled backup.
- From the built jar with the sample hunt (now with 169 hunting and trailing scores), 43 browser
  checks: a score typed with the keyboard only, the list, the warnings, a refused dog and a refused
  time, trailing on another day, a correction, a deletion, the totals after each, the Daily score
  sheet adding up, the new sheet listing every score, the Judge summary, the hunt summary and Home.
- From the built jar with a dual hunt set up with the wrong ranges (24 dogs, 60 crosses, a few
  typed-in figures), 28 browser checks. What the change must do was worked out in the check script
  on its own (the two ladders, the intervals, endurance) and compared with what the application
  did: 8 dogs moved, 46 of the 60 crosses were scored again, 4 typed-in figures were kept, all 60
  crosses and all 24 totals as expected, in every interval exactly the highest cross counted.
  Cancel changed nothing; the backup, restored, gave back the hunt exactly as it was entered.
- Upgrade: the sample hunt was scored with the installed 3.2.1, then its data folder was opened with
  this build. The backup was written, the schema went from 4 to 5, and the dog list, the standings,
  all 688 crosses and every row of the Daily score sheet came back identical; a hunting score
  entered afterwards went on the dog's total.
- The pages were captured from the JavaFX window: the new page, the new sheet and Home render as in
  Edge.
- `docs/screenshots/`: `hunting-trailing.png` and `stake-change.png` are new; `home.png`,
  `hunt-edit.png`, `reports.png`, `report-daily-score-sheet.png` and `report-hunt-summary.png`
  were retaken. `score-entry.png`, `scores.png` and `edit-cross.png` still show the Scores menu
  without the new entry.
- The jar for these checks was packaged without `npm ci` (see the parking lot): the UI was built
  with `npm run build`, copied to `target/classes/static`, and Maven run with `-DskipFrontend=true`.
  CI does the whole build.

Not verified:

- **The author's own try.** Typing a judge's card of hunting and trailing scores at speed, and
  correcting ranges on a real hunt, in the application window.
- **The confirmation dialog in the JavaFX window.** The capture mode photographs pages and cannot
  press buttons; the dialog was driven in Edge only. It is the same dialog element as every other
  confirmation, which the window has shown since iteration 9.
- **The size of real hunting and trailing scores.** The sample gives 5 to 20 points a score; the
  author knows the real range. Nothing depends on it.

Samples for trying it (`docs/samples`, the `.db` files are not in the repository):

- `make-sample-hunt.mjs` now also enters hunting and trailing scores, drawn after every cross so
  the crosses are the ones of the earlier sample. The tied pair has none and is still tied, now in
  places 30 and 31. On this machine the new file is `sample-hunt-hunting-trailing.db`;
  `sample-hunt.db` is still the one written by 3.2.0, which the installed 3.2.1 shows correctly.
- `make-dual-hunt.mjs` and `dual-hunt.db`: the dual hunt with the wrong ranges used for the checks
  above. Changing its second range from 100 to 50 moves 8 dogs and scores 46 crosses again.

The author's answer to the summary of this work, the same day: "Looks good to me lets push the
changes and get a new release out". The assumptions A1 to A8 were in that summary and none was
changed; they stand as built. The release is `v3.3.0`, the number proposed there: a new kind of
score, a rule replaced (Q8) and schema version 5. A hunt file written by it shows without its
hunting and trailing scores in 3.2.1 and earlier.

Released as `v3.3.0` (2026-12-01):

- The iteration is one commit, `c50388a`; Build and Test passed on it before the tag was pushed.
- Build and Release published the installer `TrackHounds-3.3.0.exe`, the portable zip and the jar,
  and GitHub lists it as the latest release, which is what Check for updates in an installed copy
  looks at. The installer is built with the same upgrade id as every one before it; installing it
  over 3.2.1 was not tried here.
- The released jar was downloaded and started on a data folder written by 3.2.1: it reports 3.3.0,
  its page bundle holds the new page, the confirmation and the new sheet, and it answers the new
  endpoints. The checks of the iteration had been made with a jar whose UI was built without
  `npm ci`; this one came out of the whole build.

Still open after the release:

- **The author's own use of both** in the application window: a judge's card of hunting and
  trailing scores typed at speed, and a correction of the ranges on a real hunt.
- **The assumptions A1 to A8.** Any of them can be turned round; A8 (a stake changed by hand on Edit
  dog does not score the dog's crosses again) is in the parking lot as the next step of the same work.
- **The first start of 3.3.0 on a hunt** adds the table for the hunting and trailing scores and writes
  `backups/trackhounds-before-upgrade-<stamp>.db` before it does. Nothing else in the hunt changes:
  the standings of a hunt scored with 3.2.1 came back identical.
- On the author's machine `docs/samples/sample-hunt.db` is still the file written by 3.2.0; the
  sample with hunting and trailing scores is `sample-hunt-hunting-trailing.db` beside it, and
  `dual-hunt.db` is the hunt for trying the correction of the ranges.

### ✅ Iteration 16: bench show awards, and a hunt from one computer to another

Context from the author (2026-12-03): "Two more things to work on." Two more default awards like
Best Mouth and the other one, so they can be picked instead of typed: Best in Show and Best Opposite
Sex, given out after the bench shows. And the backup or export feature made more streamlined, "so one
person can export their hunt and save it directly to a flash drive and then another person can
import this hunt. We already have the existing backup feature we just need to make it a little more
user friendly."

Done 2026-12-03, **awards**:

- The Add award dialog offers four names as one click each: Best Mouth, Classiest Hound, Best in Show
  and Best Opposite Sex (`AWARD_SUGGESTIONS` in `lib/hunt.js`). Any other name can still be typed,
  and names a hunt has used are offered after the four, as before.

Done 2026-12-03, **export and import**. What there was: Download a copy opened a Save window that had
to be steered to the drive and said nothing when it was done; on the other computer there were two
ways in, Restore from a file and Import a hunt file, of which the second still needed an Open. Now:

- **Export**, on Home (Export hunt) and at the top of the Backups page (Export this hunt). The dialog
  lists the flash drives that are plugged in, with the room left on each; **Save to this drive**
  writes the hunt into the drive's `TrackHounds` folder as `<hunt title> <date> <time>.db` and then
  says where it went, what is in the file and what to do on the other computer. A drive plugged in
  while the dialog is open shows up by itself (the dialog looks every three seconds). **Save
  somewhere else** opens the Save window for anything that is not a flash drive.
- **Import**, on Home when no hunt is open yet (the first thing a second computer sees) and at the
  top of the Backups page. The dialog lists the hunt files found on the plugged-in drives, newest
  first, each with the hunt's name, dates, dogs and scores and when it was saved; **Choose a file**
  takes one from anywhere else. Choosing a file changes nothing yet: the dialog shows what is in the
  file beside what is open on this computer. **Open this hunt** then makes it the current hunt; the
  hunt that was open is saved to past hunts first. **Keep in past hunts only** files it away
  without opening it.
- **An older copy is pointed out.** The same hunt with fewer scores in the file than are open here
  gets a warning with both figures before it is opened.
- **A file from a newer TrackHounds is refused**, in the dialog and by the server on every way in
  (import, open, restore): it is listed with "Needs a newer TrackHounds" and cannot be opened until
  this computer is updated. This was in the parking lot since a 3.2.0 file was shown by 3.1.0's rules
  without a word; two computers exchanging files is where it would bite. It protects from this
  version onwards; starting the application on a database that is already newer is still not caught.
- **Three buttons are gone**, their jobs done by the two new ones: Download a copy (Export, Save
  somewhere else), Restore from a file and Import a hunt file (Import, with its two buttons).
- Smaller things on the way: a hunt opened on a new installation no longer leaves a safety copy of
  the empty database behind ("Unreadable file" in the Backups list); a refused file leaves nothing
  behind, where opening used to archive the current hunt before looking at the file; a downloaded
  copy has the same readable name as on a flash drive in a browser too; and the Save window of the
  application says "Saved to ..." when the file is written, where it said nothing.

How it is built:

- `FlashDrives` asks Windows which drive letters are removable (`volume:isRemovable` of the file
  store, which is what USB sticks and memory cards are; an external hard disk is a fixed drive and
  is not listed). All letters together get two seconds to answer and one that does not is left
  alone for a minute, so a mapped network drive that is away cannot hold the dialog up.
- The export is written on this computer and copied to the drive whole, in rollback-journal mode: one
  file, with nothing beside it. To see what a file on a drive holds it is copied here and read here,
  and the answer is remembered until the file changes: nothing is opened on the drive.
- `GET /data/transfer` (drives, files on them, the hunt that is open, the name an export gets),
  `POST /data/transfer/export`, `/inspect`, `/open`, `/keep`. Only files that were listed can be
  named by path.
- `trackhounds.transfer.drives=<folder>` makes a folder stand in for a flash drive, for trying this
  without one and for the tests; `trackhounds.transfer.detect-drives=false` switches the real
  drives off.

Learned:

- **A dialog that is opened again must not start from what it showed last time.** The first check
  run chose a file within a moment of reopening the import dialog and got no older-copy warning: the
  dialog still held the earlier opening's picture of the hunt that was open. Each opening now starts
  from nothing.
- A file name sent with a download is the server's, not the page's: the browser saved
  `trackhounds-<slug>-<stamp>.db` whatever name the page asked for.

Verification:

- 191 backend tests pass, 6 of them new: export onto a drive (the folder, the name with characters
  Windows refuses, one plain file, a second export not overwriting the first, a file that is no hunt
  not listed), a file from a drive opened with the open hunt kept, a chosen file looked at before it
  is opened and a refused file leaving nothing behind, a new installation left without empty copies,
  a file from a newer version refused on all five ways in, and the endpoints as the pages use them.
- From the built jar, two servers as two computers (the sample hunt on one, a new installation on
  the other) sharing a folder as the flash drive, 55 browser checks: export from Home with the
  drive plugged in while the dialog was open; import on the new installation; everything the hunt
  holds identical on both (hunt, 48 dogs, 688 crosses, 169 hunting and trailing scores, scratches,
  awards, judges, standings); scoring on the second, export, import back on the first with the open
  hunt kept; the older-copy warning; keep without opening; a chosen file; a file that is no hunt; a
  newer file; the drive taken out with the dialog open; and both new awards given through the page.
  Four more for Save somewhere else in a browser: the file, its name and that it is a hunt.
- The Backups page and Home were captured from the JavaFX window and render as in Edge.
- `docs/screenshots/`: `export-hunt.png` and `import-hunt.png` are new; `backups.png`, `home.png`
  and `awards.png` were retaken.

Not verified:

- **A real flash drive: answered by the author the same day.** This computer had none during the
  checks (two fixed disks and a mapped drive, which the detection correctly leaves out), so the list
  of drives was exercised with a folder standing in. The author then plugged one in: "It seems to
  be working it detected the flash drive I plugged in." Whether the export onto it and an import on
  another computer were also done was not said. If some other stick is not listed, Save somewhere
  else and Choose a file do the job.
- **The dialogs in the application window.** They were driven in Edge. The window's own parts of
  the path, the file window behind Choose a file and the Save window with its new "Saved to"
  message, need a try by hand.

Told what was still untried by hand (the import on a second computer, the application's own file
and Save windows) and that a word would commit, push and release it as `v3.4.0`, the author
answered: "Everything looks good to me". The release is `v3.4.0`: new dialogs and buttons, no rule
or data change (the schema version stays 5).

Released as `v3.4.0` (2026-12-03):

- The iteration is one commit, `c3b9b25`; Build and Test passed on it before the tag was pushed.
- Build and Release published the installer `TrackHounds-3.4.0.exe`, the portable zip and the jar,
  and GitHub lists it as the latest release, which is what Check for updates looks at.
- The released jar was downloaded and started on a hunt with a folder standing in for a flash
  drive: it reports 3.4.0, its page bundle holds the two dialogs and the new award names, it lists
  the drive and the hunt files on it, and an export through it wrote one plain file that it then
  listed.

Still open after the release:

- **What the author did not report on**: importing on a second computer, and the application's own
  file window (Choose a file) and Save window (Save somewhere else, with its "Saved to" message).
  A flash drive being detected is confirmed.
- **Both computers need 3.4.0 for the two dialogs**, and the importing one must not be older than the
  exporting one. A computer on 3.3.0 or earlier still opens a file through its Restore from a file,
  and has no way to refuse one written by a later version.
- The assumptions A9 to A12 (import opens and replaces, newer files refused, where the export is
  written, what counts as an older copy) and A1 to A8 of iteration 15.

### ✅ Iteration 17: registration numbers, and unregistered dogs shown to the judges

Context from the author (2026-12-13): "We need to make a few updates." A registration number on the
dogs, optional, because other organizations use one and not every hunt does: "some string of letters
and numbers", to "show next to the dogs if entered", "show on the GTP report if it is entered and be
an option to add to reports". And the warning the score entry person gets for a dog that is not
registered should reach the judge too: "They'd also like the cross to show next to the judges if it
has a dog that isn't registered that way the judge can easily see it and correct it if possible.
This would probably be easiest to show on the judges page and possibly a judge report with crosses
that had dogs that weren't registered."

Done 2026-12-13, **registration number**:

- One more box for each dog, never required: the last column on Add dogs (so a hunt that does not
  use it tabs through a row as before), a field on Edit dog and in the register-on-the-spot dialog
  of the score entry page, and a ninth column in the CSV file (or a header such as
  `registration number`, `reg no` or `registry`). The template that downloads has the column.
- Kept as typed, without the spaces around it, 40 characters at most. Two dogs may carry the same
  one; the dog number stays what identifies a dog.
- **Shown with the dogs**: the dog list gets a Registration no. column once one dog has one.
- **On Grand total points** after the name, as "Reg. no.", when a dog on the sheet has one, and in
  the special awards underneath when an award dog has one. A hunt without them prints as before.
- **For any sheet**: a Registration no. column in the report builder for dogs, scores, hunting and
  trailing scores, scratches and awards.

Done 2026-12-13, **unregistered dogs shown to the judges**. What there was: a number without a dog
stopped the save; the score keeper registered the dog on the spot or pressed Skip, and a skipped
number was then gone: saved nowhere, shown to nobody. Now:

- **Skip keeps the number with the cross**, at its place, without points. The dogs behind it keep
  their places and points, as they did. The message that confirms the save says where the number
  went: "Dog 99 is not registered: it is kept with the cross, without points, and listed for judge
  3 on the Judges page."
- **The Judges page** shows, beside each judge, the crosses they reported with such a number: the
  day, the time, the number, and the cross as it was entered with the number in brackets
  ("43, [99], 66"). A notice above the table counts them and links to the sheet. The column and the
  notice are only there while something is to check.
- **Each line opens the cross** on the Edit cross page with the number back in its row, still
  skipped, and the way back leading to the Judges page. The right number typed over it, the dog
  registered from the row, or the row emptied, and Save: the dog has the points of its place and
  the cross has left the list.
- **A sheet for the judges**, "Unregistered dogs in crosses" under Details: judge, name, day, time,
  the number, its place, the cross as entered and the status, for one day or all of them. The
  **Judge summary** gets a count per judge when there is one.
- **View scores** marks the cross ("1 not registered") and lists the number at its place with the
  reason it has no points; the dog search finds it. **Last crosses entered** shows it too.
- **A dog registered afterwards** (on Add dogs, or by correcting another dog's number) is not scored
  by that alone: the cross is listed as "registered since, not scored" until it is opened and saved.
  Opening it puts the dog back at its place with the points of that place, under a notice that says
  so.
- **A cross of nothing but such a number** can be saved: a card with one dog on it and the number
  unknown no longer has to be left out.
- Crosses saved before this version kept nothing, so nothing about them can be shown.

How it is built:

- Schema version 6 (`V6__registration_number_and_unregistered_dogs.sql`):
  `dogs.registration_number`, and the table `unregistered_dog` (cross, place among all the dogs of
  the cross from 0, number). No data is changed by the upgrade.
- The cross that the page sends has two more lists, `unregisteredNumbers` and
  `unregisteredPositions`, beside the scored dogs. The server checks them like dog numbers (digits,
  once in the cross) and refuses one that is registered: a registered dog is scored, not set aside.
- A cross answers with `scores` as before and `unregistered` beside it; `position` runs over both.
  Everything that read `scores` keeps working without knowing about the second list.
- `GET /dogs/crosses/unregistered` is the list of the Judges page; the dataset `unregistered` is
  the sheet; `unregisteredDogs` is the count on the judge summary.
- A cross is deleted with its last score only when it holds no kept number either
  (`removeEmptyCrosses`, `removeScore`).
- On the way: the sheets print times as 07:10, where the detail sheets (scores of a dog or a judge,
  hunting and trailing, scratches) printed 07:10:00; the message that stopped a save for an
  unknown number goes when the number is skipped, where it stayed until the next save; and a stake
  badge ("All age") no longer breaks in two when a table gets narrow.
- A rough edge: with the Registration no. column, the dog list at the default window width (1440)
  has less room, and an owner with town and state, or a long sire or dam, takes two lines where it
  took one. A wider window puts them back on one. Hunts without registration numbers see no change.

Verification:

- 208 backend tests pass, 17 of them new: the registration number stored as typed, optional, too
  long refused, changed and removed, in the dog list and in the five datasets; a skipped number kept
  at its place with nobody's points changed; the list judge by judge; correcting, registering later,
  a cross of only such a number, a place beyond the cross, deleting the cross or the last scored
  dog, a new hunt; what is refused (a registered number, a number twice, not a number, no place);
  the count on the judge summary; the endpoints as the pages use them; and the upgrade to version 6
  of a file with a dog and a score in it.
- From the built jar, on the sample hunt (48 dogs, 688 crosses) in a copy put back to schema version
  5 and upgraded at start-up (backup written, nothing lost), 73 browser checks: the registration
  number through Edit dog, Add dogs, the CSV file with and without a header and the register
  dialog, in the dog list and on Grand total points with its awards, absent from a daily sheet and
  offered in the builder; three crosses with unknown numbers typed and skipped (one of them holding
  nothing else, one holding two); the Judges page, View scores, the sheet and the judge summary;
  and each cross settled a different way from the Judges page: the right number typed over it, the
  dog registered elsewhere and the cross saved, the dog registered from the row and the other row
  emptied. Afterwards the page and the sheet were empty again and no other dog's points had moved.
  All 73 were run again on the last build.
- `docs/screenshots/`: `judges.png` and `report-unregistered-dogs.png` are new; `add-dogs.png` and
  `dogs.png` were retaken with the registration number. They come from a smaller demo hunt than the
  older pictures (the same 14 dogs, fewer crosses), so the points in `dogs.png` are lower than on
  the Home picture. `report-grand-total-points.png` was left as it was, a hunt without registration
  numbers (iteration 18 retook it).

Not verified:

- **A file written by the released 3.4.0.** The schema-5 file of the check was made from a current
  one by taking version 6 back out of it. The upgrade script only adds a column and a table.
- **The pages in the application window.** They were driven in Edge. The new parts use nothing the
  window has not shown before (a table column, a notice, links).
- **The sheet on paper**, and a GTP sheet with long registration numbers on a printer: 40
  characters are allowed, and a column that wide takes its room from the names.

Not committed at the end of the iteration: the author had the summary with the assumptions (A13 to
A19 in the logic review), and iteration 18 followed before a word on it, in the same working tree.
The two go out together (see there).

### ✅ Iteration 18: lists without scores, Grand total points in landscape, the One Day Option

Context from the author (2026-12-13, after the summary of iteration 17): "Ok a few other things. They
want a default report to just print the judge lists without the scores just the judge information.
There is also a request to have the GTP report print in Landscape instead of portrait. Add a report
to just print all the dogs only the number, name, sire, dam, and owner. We also need a field to
check beside a dog being entered that says they are a "One Day Option" if they are marked as a "One
Day Option" it should show on the reports where that dog is printed."

Done 2026-12-13:

- **Judge list**, a built-in sheet: the judges in number order with number and name, and the member
  PIN in a third column once one judge has one. Every judge is on it, whether they have recorded
  anything or not. Nothing to choose before printing.
- **Dog list**, a built-in sheet: every dog in number order with exactly Dog #, Name, Sire, Dam and
  Owner. Scratched dogs are on it and marked. It asks for the stake, so a dual hunt can print one
  list for each.
- Both stand in a new group **Lists** on the Reports page, under Daily, so the page keeps its four
  columns.
- **Grand total points prints landscape.** The page is turned; the type keeps the size of the other
  sheets (the Daily score sheet, the other landscape sheet, keeps its smaller type). The page of the
  sheet says "Prints landscape". Measured on the sample hunt at Letter width: in portrait 35 of the
  40 rows broke onto two lines, in landscape 10.
- The report builder has two boxes where it had one, **Print landscape** and **Smaller type**, since
  the two are no longer the same thing. A custom sheet saved as wide before this keeps both.
- **One Day Option**, a box to tick for each dog: the last column on Add dogs (reached with the arrow
  keys, ticked with the space bar), a box on Edit dog and in the register-on-the-spot dialog of the
  score entry page, and a tenth column in the CSV file (`yes`, `y`, `x`, `1`, `true`; empty or `no`
  for the others; anything else is reported with its line and the row is not imported). The
  template that downloads has the column. The dog list shows a tag beside the name.
- **On the sheets**: "(One Day Option)" after the dog's name, on every built-in sheet and every
  custom one that prints the dog, without the sheet asking for it, the way "(scratched)" is. The two
  sheets that list dogs by number alone (Daily score sheet; All dogs, all days) get a One Day Option
  column instead, there only when a dog on the sheet is one. "Scores for one dog", which names its
  dog only in the title, carries the mark there. The hunt summary counts them among its facts and
  marks them in the placings, the awards and the scratches. The builder offers the column; a sheet
  that has it is not marked on the name a second time.
- **It is a mark and nothing else** (assumption A20): the dog is scored and placed like any other,
  and nothing holds it to one day.

How it is built:

- Schema version 7 (`V7__one_day_option.sql`): `dogs.one_day_option`, not null, 0 for every dog
  there is. A script of its own and not a line added to version 6, so that a working copy the build
  of iteration 17 has opened still starts.
- The standings, the awards, the hunt summary and the five datasets with dogs in them (`dogs`,
  `scores`, `categoryScores`, `scratches`, `awards`) carry `oneDayOption`; the mark is put on by the
  sheet runner (`toCells` in `lib/reports.js`) and by `dogLabel` in `Reports/format.js`, in one place
  each.
- A sheet definition has `landscape` and `compact` apart. `compact` left out means what `landscape`
  says, which is what every sheet saved before this meant.
- The two lists are definitions in `Reports/builtin.js` over datasets that were there; no server
  code is theirs.
- Add dogs gave a little width of the number, town and state boxes to the new column: the table
  still fits the default window (1440) without scrolling sideways.
- Rough edges: in the dog list at the default width, with the Registration no. column shown, the tag
  stands under the name and not beside it. The mark is not shown on Home, View scores, the scratch
  sheet page or the Awards page: the request named the entry and the reports.

Verification:

- 214 backend tests pass, 6 of them new: the box ticked at entry, changed later and kept through a
  change of number; two dogs with the same crosses, one marked, with the same points and places; the
  column in every dataset with dogs and not in the judges'; the count and the marks of the hunt
  summary; the endpoints as the pages use them; and the upgrade to version 7 of a file with dogs in
  it, none of them marked afterwards.
- From the built jar, on the sample hunt (48 dogs, 688 crosses) in a copy put back to schema version
  5 and upgraded at start-up through 6 to 7 (backup written, nothing lost), 70 browser checks: the
  two lists and their group; Grand total points landscape in the usual type with the placings as
  before, the Daily score sheet as it was, the Dog list portrait; the builder's two boxes for the
  three cases; the box on Add dogs with the keys, on Edit dog, in the register dialog and through
  the CSV file with and without a header and with a cell that is neither yes nor no; the tag in the
  dog list; every placing and every total of the hunt identical before and after dogs were marked;
  and the mark on ten sheets, the hunt summary and a custom sheet.
- Printing: the document that Print sends for Grand total points carries
  `@page { size: landscape }`, and a PDF printed from it by Edge has a page wider than it is tall.
  The Dog list prints portrait.
- The 73 checks of iteration 17 were run again on this build and pass: 143 in all.
- `docs/screenshots/`: `report-dog-list.png` is new; `add-dogs.png`, `dogs.png`, `reports.png`,
  `judges.png`, `report-unregistered-dogs.png` and `report-grand-total-points.png` were retaken from
  the 14-dog demo hunt, the last of them now landscape with registration numbers and two One Day
  Option dogs.

Not verified:

- **A file written by the released 3.4.0** (as in iteration 17: the schema-5 file of the check was
  made from a current one). Version 7 adds one column.
- **The application window.** The pages and the landscape print were driven in Edge. In the window
  the page is turned by the print bridge, from the same attribute of the sheet that turns the Daily
  score sheet; Grand total points was not printed from the window.
- **The sheets on paper.**

Told what was built, what was not tried (the application window, paper, a file written by the
released 3.4.0) and the assumptions (A20 to A25 in the logic review, after A13 to A19 of iteration
17), the author answered: "Lets push it out and make the release". Iterations 17 and 18 go out
together as `v3.5.0`: new fields, pages and sheets; schema version 7. The assumptions stand as
built.

Released as `v3.5.0` (2026-12-13):

- The two iterations are one commit, `19d297b`; Build and Test passed on it before the tag was
  pushed.
- Build and Release published the installer `TrackHounds-3.5.0.exe`, the portable zip and the jar,
  and GitHub lists it as the latest release, which is what Check for updates looks at.
- The released jar was downloaded and started (2026-12-19, the session of the release having ended
  before this step). It reports 3.5.0. On a copy of the sample hunt put back to schema version 5 it
  wrote a backup and applied versions 6 and 7, and the 48 dogs answer with the two new fields. A
  file that the build of this working tree had upgraded was accepted with nothing pending, so the
  scripts of the release and of the working tree are the same to Flyway. Its page bundle holds the
  two lists, the One Day Option, the sheet of unregistered dogs and the landscape note of Grand
  total points, and the template that downloads has the tenth column.

Still open after the release:

- **The application window and paper**: the pages and the landscape print of Grand total points
  were driven in Edge and not printed from the window or on a printer.
- **A file written by the released 3.4.0** has not been opened by 3.5.0; the file of the check was
  made from a current one.
- The assumptions A13 to A25. The one most likely to need a word is A20: the One Day Option is a
  mark and changes no score.

### ✅ Iteration 19: the endurance percentage of days 3 and 4

Context from the author (2026-12-19, after `v3.5.0`): "We've had one more request for the program. We
need to be able to adjust the endurance percentage on day 3, instead of the default 30% we need to be
able to set it at the beginning of the hunt. It may be a good idea to have it for day 3 and 4."

What there was: endurance added ten percent of a day's speed and drive per day number, in every
hunt, and nothing could change it.

Done 2026-12-19:

- **Two settings of the hunt**, "Day 3 endurance (%)" and "Day 4 endurance (%)", in the Scoring
  panel of the hunt form: on Create a hunt, where they are meant to be set, and on Edit hunt. A
  hunt that sets nothing has 30 and 40, as every hunt had. Whole numbers from 0 to 100.
- **Days 1 and 2 stay at 10 and 20 percent** and are not settings (assumption A26).
- **The form shows the box of a day only when the hunt has that day**: a three day hunt has one box,
  a two day hunt none, and a day that is not shown keeps its number. A sentence above the boxes says
  what endurance adds on each day of this hunt and follows what is typed ("10% on day 1, 20% on day
  2 and 25% on day 3").
- **Nothing is rounded**, as before: at 30 percent every result ended in a half or a tenth, at 25 a
  day can earn quarters, so a day's endurance and a total can show two decimals (35 points earn
  8.75; a total of 2365.25).
- **Changed after the hunt has started**, on Edit hunt, the total of every dog is added up again in
  the same step, scratched dogs included. The crosses and each day's speed and drive stay as they
  were entered. The message of the save says so, and typing the old number back gives the old totals
  exactly. Nothing is asked first and no backup is written (assumption A29).
- **Where it is seen**: the hunt summary states the percentage of every day of the hunt among its
  facts; Home names the percentage of the day above the daily standings ("The total adds endurance,
  25% on day 3, ..."). The other sheets keep their headings.
- The guides (in the application, `QUICK_START.md`, the README) describe the setting and the rule.

How it is built:

- Schema version 8 (`V8__endurance_percent_of_days_3_and_4.sql`): `endurance_percent_day3` and
  `endurance_percent_day4` on `hunt_entity`, 30 and 40 for every hunt there is. No total is changed
  by the upgrade.
- `HuntEntity.endurancePercent(day)` is the one place that knows the rule. The totals
  (`DogService.calculateTotalPoints`), the standings of a day (`getDogScoresByDay`) and the sheets
  (`ReportDatasetService.dogRows`) ask it; the hunt summary sends `endurancePercents`, one number per
  day of the hunt.
- Sums are in hundredths of a point where they were in tenths (`enduranceHundredths(speedAndDrive,
  percent)`, `pointsFromHundredths`), so any whole percentage is exact. A total that was a whole
  number of tenths is stored as the same decimal as before.
- `HuntService.editHunt` calls `DogService.refreshAllPoints` when one of the two numbers changed,
  after the stake change if there is one, so a save that corrects the ranges and the percentage at
  once ends in totals that agree.
- A hunt sent without the two numbers (an older script) gets 30 and 40.

Verification:

- 221 backend tests pass, 7 of them new: the usual percentages and others set at creation, as the
  pages send and receive them; four days scored at 10, 20, 25 and 50 percent with the totals, the
  standings of a day and the sheets agreeing to the hundredth; a change that adds every dog up
  again, a scratched dog and hunting points included, and back to exactly what it was; a stake
  change and a new percentage in one save; what is refused (below 0, above 100) on creating and on
  editing; the percentages on the hunt summary for three and for four days; and the upgrade to
  version 8 of a file with a hunt in it.
- From the built jar, on a copy of the sample hunt (48 dogs, 688 crosses, three days) that **the
  released 3.5.0 had upgraded and served**: its totals were taken from the released jar first, then
  this build started on the same file, wrote a backup and applied version 8. Every total, every
  day of endurance and every placing is what 3.5.0 showed.
- 62 browser checks on that copy and on an empty one: the boxes for one, two, three and four days;
  101, 12.5, -5 and an empty box refused under the box, and 101 refused by the server; 25 percent on
  day 3 saved from Edit hunt, after which the endurance of day 3 is exactly a quarter of its speed
  and drive for all 48 dogs, days 1 and 2 are untouched, each total is lower by five percent of the
  dog's day 3 and by nothing else, and the stored points of the three scratched dogs follow while
  they stand on 0; the same figures on Home, the hunt summary, the Daily score sheet and Grand total
  points; a fourth day added at 50 percent with a cross scored on it; day 3 set back to 30 with
  every total exactly what it was; a save of another setting that says nothing about totals; and a
  hunt created at 35 percent on day 3 whose first crosses are scored at it.
- The 143 checks of iterations 17 and 18 were run again on copies upgraded from schema version 5
  through 6, 7 and 8, and pass: 205 in all. The 50 of the sample hunt were run once more on the
  last build.
- With 25 percent on day 3 the Daily score sheet and Grand total points keep their width on the
  screen, and no row of either takes a second line for its two decimals.
- `docs/screenshots/`: `hunt-edit.png` is retaken with a four day hunt, so both boxes show;
  `home.png` and `report-hunt-summary.png` are retaken from the sample hunt with the new sentence
  and the new fact. `home-dual.png` and `javafx-home.png` still show the sentence as it was.

Not verified:

- **The application window.** The form and the pages were driven in Edge. The new parts are number
  boxes and text, which the window has shown before.
- **A club's own sheet at another percentage.** The figures were checked against the rule as asked
  for (a share of the day's speed and drive), not against paperwork of a hunt scored that way. If
  such a hunt rounds its endurance, the totals here would differ by the fractions (A28).
- **Paper**: a sheet with two decimals has not been printed.

Told what was built, the assumptions (A26 to A30 in the logic review: days 1 and 2 fixed, nothing
rounded, whole percentages, a later change without a question) and what was not tried (the
application window, paper, a club's own sheet at another percentage), the author answered:
"everything looks good to me lets push it and make the release". The release is `v3.6.0`: a new
setting of the hunt, schema version 8. The assumptions stand as built.

Released as `v3.6.0` (2026-12-19):

- The iteration is one commit, `5415d31`; Build and Test passed on it before the tag was pushed.
- Build and Release published the installer `TrackHounds-3.6.0.exe`, the portable zip and the jar,
  and GitHub lists it as the latest release, which is what Check for updates looks at.
- The released jar was downloaded and started the same day. It reports 3.6.0. On a copy of the
  sample hunt as the released 3.5.0 had left it (schema version 7) it wrote a backup and applied
  version 8; the hunt answers with 30 and 40 percent, and all 48 totals and placings are the ones
  3.5.0 showed for that file. The hunt summary states 10, 20 and 30 percent. Through the released
  server day 3 was set to 25 percent: the leader's total went from 2392.5 to 2365.25; 101 percent
  was refused; set back to 30, the total was 2392.5 again. A file that the build of this working
  tree had upgraded was accepted with nothing pending, so the scripts of the release and of the
  working tree are the same to Flyway. Its page bundle holds the two boxes, the sentence of the
  form, the message of a save that moves totals and the sentence of Home.

Still open after the release:

- **The application window and paper**: the form and the pages were driven in Edge, and a sheet
  with two decimals has not been printed. The released installer and portable zip were not
  started, only the jar.
- **A club's own sheet at another percentage** has not been compared with the totals here.
- The assumptions A26 to A30. The one most likely to need a word is A28: nothing is rounded, so a
  total can end in two decimals.

### ✅ Iteration 20: evens and odds, the judges of a new hunt, a scratched dog's scores, the look of the sheets

Context from the author (2026-12-23, after `v3.6.0`): four notes in [NEW_NOTES.md](NEW_NOTES.md) and,
as the example for the last of them, the sheets of a hunt as the old program prints them (Top 40
Grand Total Points, Daily Score Sheet, Rank by Speed and Drive only). "Using the new notes markdown
file and the example pdf I give you, make the changes."

1. An option "Evens and odds" beside the stake ranges: all age the even numbers and derby the odd
   ones, or the other way round. 0 and 00 are different numbers, and both are even.
2. At the start of a hunt the judges list should clear like the other information.
3. On the Daily score sheet a scratched dog should show its score instead of 0, with the indication
   that it is scratched.
4. The text of the reports: darker and slightly bigger; more colour, with the headings Hunting,
   Trailing, Speed and drive and Endurance in colours that can be changed in the report options;
   and on some reports the text in blocks, as on the example.

What there was: a dog's number gave its stake through four ranges only. A new hunt deleted the dogs,
scores and scratches and kept the judges, although the pages said it cleared them. The Daily score
sheet printed 0 for every total of a scratched dog (Q34, read from the same kind of sheet on
2026-11-30). The sheets were set in the dark green-grey of the pages at 13 pixels, 11 on the wide
ones, with one pale background for every heading and a rule under each row.

Done 2026-12-23:

- **Stakes by evens and odds.** The panel of the hunt form is now "Stakes by number", with a switch
  "Number ranges | Evens and odds". On evens and odds it asks only which way round: the stake of
  the even numbers and the stake of the odd numbers, and choosing one sets the other. A number
  counts by its value, so 0 and 00, which stay two dogs, are both even, and the form says so. The
  ranges are kept while the hunt goes by evens and odds, so switching back finds them.
- The rule is used **everywhere a number gives a stake**: the rows of Add dogs, the CSV import for
  rows without a stake, the register-on-the-spot dialog of a cross (which says "From the hunt's
  evens and odds."), and the ladder an unregistered number takes in a cross of a dual hunt.
- **Going from ranges to evens and odds, turning them round, or going back, after dogs are
  registered**, is a correction of the stakes like a change of the ranges (iteration 15): the page
  shows which dogs move and which crosses are scored again before anything is saved, a backup
  "before stake change" is written, and points a judge typed in stay as typed.
- **A new hunt starts without the judges** of the hunt it replaces. The warning on Create a hunt
  names them. Judges typed in before the first hunt of an installation exists are kept.
- **A scratched dog keeps its scores on the Daily score sheet**: the totals for hunting, trailing,
  speed and drive and endurance and the grand total are what the dog earned, and the Scratch column
  beside them says that it is out, why, on which day and when. **All dogs, all days**, the shorter
  version of the sheet, prints the earned total too. The placings are untouched: Grand total points
  does not list the dog, and the other sheets and Home show it on 0 (Q34 stands).
- **The look of every sheet**: black type in a medium weight, a step larger (14 pixels where it was
  13, 12 where it was 11, the title 24); the figure a sheet is about in bold. A heading over a group
  of columns is a band of colour with the columns under it in a light shade of it: Hunting green,
  Trailing brass, Speed and drive blue, Endurance red. Plain column headings are a shade of the
  sheet's own colour. Under the title the hunt, its dates and place (and the officials, or the day
  and its start time) stand as blocks of a label over its value in a band.
- **Blocks.** Every cell in a box on the Daily score sheet and All dogs, all days; the place in a
  box on Grand total points, Daily speed and drive and Daily top dogs, and the name of each award in
  one under the placings. The other sheets keep a rule under each row. The report builder has a
  "Blocks" choice for a custom sheet.
- **Report options**, a page reached from the Reports page: the text size (Smaller, which is the
  size the sheets had; Standard; Larger) and five colours, one for the sheet and one each for
  Hunting, Trailing, Speed and drive and Endurance. A colour is picked from a row of twelve or typed
  as a code; a heading takes white or black text, whichever reads better on it. A sample of the
  Daily score sheet under the form follows every change before it is saved and can be printed.
  "Usual look" goes back. The options belong to the installation: they stay through a new hunt.
- The guides (in the application, `QUICK_START.md`, the README) describe all four, and the
  pictures of the sheets, the hunt form and the Reports page are retaken.

How it is built:

- Schema version 9 (`V9__stakes_by_evens_and_odds.sql`): `stakes_by_even_odd` and
  `even_numbers_derby` on `hunt_entity`, both off for every hunt there is. No dog changes stake by
  the upgrade.
- `HuntEntity.stakeForNumber` is the one place that knows how a number gives a stake, on the server;
  `stakeForNumber` in `lib/hunt.js` is its twin for the pages. `HuntEntity.numbersStakesLike` tells
  `StakeChangeService` whether a saved hunt gives numbers their stakes as before, so a change of the
  way, or of its direction, starts the same preview and the same scoring-again as a change of the
  ranges.
- `HuntService.clearOldHunt` deletes the judges.
- The dataset `dogs` has five more columns, what a dog earned whether or not it stands:
  `earnedHuntingTotal`, `earnedTrailingTotal`, `earnedSpeedAndDrive`, `earnedEndurance`,
  `earnedTotal`. The standing columns are unchanged, so every other sheet and every saved custom
  sheet prints what it printed.
- `ReportStyleService` keeps the options in `report-style.json` beside the database
  (`GET` and `PUT /reports/style`): a text size and five colours as `#rrggbb`. A wrong value is
  refused with the field named and nothing is saved; a file that cannot be read gives the usual look.
- `lib/reportStyle.js` works the colours out (a tint, black or white text by contrast, the sizes) and
  `ReportGenerator.jsx` writes them onto the sheet as plain values, because the application window
  prints the sheet from its own HTML. The print rules keep the colours without the "background
  graphics" box of a print dialog (`print-color-adjust: exact`). `hooks/useReportStyle.js` loads the
  options once and hands a saved change to every sheet that is opened next.
- `blocks` on a sheet definition is `cells` or `first`; it is saved with a custom sheet.
- The cells of a sheet are a little closer together and the lines of a table a little tighter than
  before, so the larger type costs no pages (measured below).
- The capture run of the application window (`-Dtrackhounds.desktop.capture`) also photographs the
  Report options page.

Verification:

- 235 backend tests pass, 14 of them new: odd and even numbers either way round with 0, 00 and 007;
  the two settings as the pages send and receive them; a hunt with registered dogs and a dual cross
  taken from ranges to evens and odds (the dogs move, the cross is scored again, the ranges are
  kept), turned round, and back; ranges changed under evens and odds, which change nothing; the
  ladder of an unregistered number; a new hunt without the judges of the one it replaces; the
  earned totals of scratched dogs on the hunt's own printed sheet, with their standing still 0 and
  no place; the report options (the usual look, a save and what is read back, what is refused, a
  file that cannot be read or is partly wrong, through a new hunt, and the two endpoints); and the
  upgrade to version 9 of a file with a hunt in it.
- From the built jar, on a copy of the sample hunt (48 dogs, three days, three of them scratched)
  that **the released 3.6.0 had upgraded and served**: a backup was written and version 9 applied;
  the hunt is on its ranges and every dog has the stake it had.
- 84 new browser checks on that copy: the three scratched dogs on the Daily score sheet with every
  figure (dog 54: 60, 6 and 66 with "Injured (1) 08:10"; dog 180: 15, 20, 845, 154.5 and 1034.5)
  and on All dogs, all days, while Grand total points places none of them; the type, the weight,
  the four heading colours with their shades, the blocks and the band of each kind of sheet; what a
  click on Print hands to the printer (the colours written on the sheet, the page turned); the
  Report options page (a size, a colour from the row, half a code that holds the save back, a
  yellow of our own that gets black text, the save, the file in the data folder, the next sheet and
  a reloaded one, a size and a colour the server refuses, the usual look again); blocks in the
  builder, saved with a sheet; the hunt form on evens and odds either way round; the hunt made dual
  by evens and odds with the question first (24 dogs with odd numbers move), then 0, 00, 7 and 012
  entered on Add dogs (0 and 00 two dogs, both even), a dog registered from a cross, the direction
  turned round (all 52 dogs move), and back to the ranges and one stake, after which the 48 dogs of
  the sample have the totals and places they started with; a new hunt created on evens and odds,
  after which there are no judges, dogs, scratches or awards, the Judges page is empty, the report
  options and the custom sheet are still there, and an unregistered 4 and 5 in a cross put the dogs
  behind them on the right ladders.
- The 205 checks of iterations 17 to 19 were run again on copies upgraded to version 9 and pass,
  after two of them were told the new type sizes: 289 in all, on the last build.
- **On paper, as far as a PDF goes.** The frame a browser prints was made into a PDF with the
  background box of the print dialog off, and looked at: the colours and the blocks are there, the
  heading repeats on every page, the page is turned. Printed to Letter from the sample hunt, Grand
  total points with its awards and judges is three pages and the Daily score sheet of 48 dogs two,
  at Smaller, Standard and Larger alike, which is what the released 3.6.0 prints. At Standard 9 of
  the 40 rows of Grand total points have a name on two lines (3.6.0: none; Smaller: none).
- **The application window**: its capture run photographed all 25 pages on the same data. The
  sheets have their colours, blocks and band there, the Report options page shows its rows of
  colours and its sample, and the document the window hands to the printer for a daily sheet has
  the band, the boxed places and the shaded headings.
- `docs/screenshots/`: `report-daily-score-sheet.png`, `report-grand-total-points.png`,
  `report-hunt-summary.png`, `report-dog-list.png`, `report-unregistered-dogs.png`, `reports.png`
  and `hunt-edit.png` are retaken; `report-options.png` and `stakes-evens-odds.png` are new.
  `report-all-dogs.png`, `report-overall-speed-and-drive.png` and the three `javafx-*.png`, which
  no guide shows, still have the old look.

Not verified:

- **Paper.** No sheet was printed on a printer: not the colours on a colour printer, not how the
  shades come out in black and white, and not from the application window, whose printing goes
  through the printer's own dialog.
- **The colours a club picks.** A light colour gets black text and a dark one white; a colour in
  between was not looked at on paper.
- **The Report options page in the application window** was photographed, not clicked.
- **The example's own figures.** The hunt of the example was not typed in; its sheets were the model
  for the look and for what a scratched dog shows.

Seen on the example and left alone: the old program prints the grand total on its Top 40 sheet as a
whole number (2536.5 as 2536, 2793.5 as 2794). TrackHounds prints the exact total, as decided on
2026-11-30 (Q33). Listed to the author as a question.

Told what was built, the assumptions (A31 to A40 in the logic review; named: the earned total on All
dogs, all days too, a long name on two lines sooner at the Standard size, no choice to keep the
judges, a change of the stake rule handled like a change of the ranges, the report options kept per
computer), what was not tried (a printer, printing from the application window, the Report options
page clicked in the window) and the question of whole numbers on the Top 40 sheet, the author
answered: "It looks good to me, go ahead." The release is `v3.7.0`: schema version 9. The
assumptions stand as built. The whole numbers were not taken up, so the totals print exactly, as
before.

Released as `v3.7.0` (2026-12-23):

- The iteration is one commit, `d0bb451`; Build and Test passed on it before the tag was pushed.
- Build and Release published the installer `TrackHounds-3.7.0.exe`, the portable zip and the jar,
  and GitHub lists it as the latest release, which is what Check for updates looks at.
- The released jar was downloaded and started the same day. It reports 3.7.0. On a copy of the
  sample hunt as the released 3.6.0 had left it (schema version 8) it wrote a backup and applied
  version 9; the hunt is on its number ranges, every dog has the stake it had, the 8 judges are
  there, and all 48 totals and placings are the ones 3.5.0 and 3.6.0 showed for that file. The
  three scratched dogs stand on 0 with what they earned beside it (66, 516 and 1034.5). The report
  options answer with the usual look; a size and a colour were saved and are in
  `report-style.json`, and a colour that is not a code was refused. Through the released server
  the hunt was made dual by evens and odds: every dog with an even number is all age and every dog
  with an odd number derby; set back to its ranges and one stake, every total, place and stake is
  what it started with. A new hunt created on evens and odds left no judges and no dogs, and the
  report options were still what was saved. A file that the build of this working tree had
  upgraded was accepted with nothing pending, so the scripts of the release and of the working
  tree are the same to Flyway. Its page bundle holds the switch of the hunt form, the sentence
  about 0 and 00, the Report options page, the blocks of the builder and the warning that names
  the judges; its stylesheet holds the print rule that keeps the colours.

Still open after the release:

- **Paper**: no sheet of this version has been printed on a printer, in colour or in black and
  white, and not from the application window. The released installer and portable zip were not
  started, only the jar.
- **Whole numbers on the Top 40 sheet**, as the old program prints them: asked, not answered.
- The assumptions A31 to A40. The ones most likely to need a word: the longest names take two lines
  at the Standard size (A37), only two sheets print what a scratched dog earned (A36), and the
  report options stay on the computer they were set on (A39).

### ✅ Iteration 21: blocks and intervals

Context from the author (2026-12-23, the day `v3.7.0` was released), with a note from the hunts given
word for word: "Currently the scoring we have would be considered block scoring, but this is another
note we received where they'd like to introduce interval scoring. I am not sure the best approach for
this scoring method, possibly an AI algorithm that maximizes the score. ... we may need to also update
our wording in the program to make it clear what is using Block scoring and what is using interval
scoring."

The note, in short. Both are "scoring options for the times", decided "when the computer operator is
setting up the new hunt".

- **Blocks**, what the old program did: "the intervals are predetermined by the cast time and they are
  the same for each hound. If cast is at 7:00 then the first block is (7:00 - 7:04). Each hound gets to
  keep his highest score with the latest time during that block." A 35 at 7:04 and a 35 at 7:05 both
  count. "The Blocks format will always give a total score that is equal to or higher than the
  Intervals format."
- **Intervals**, "the old school National Rules way": "a hound can only keep one score in ANY interval
  of 5 minutes". A kept score at 7:07 "would be the only score you could keep from 7:03 thru 7:11".
  "You have to make sure the hound gets the highest total possible and that means sometimes you have
  to throw out one higher score to keep two lower scores": 35 at 7:07 with 20 at 7:04 and 20 at 7:10
  keeps the two of 20.

Done:

- **The rule.** `IntervalScoring.keep` gives the crosses a dog keeps of one day. No AI and no search
  that could stop short of the best: it is the textbook way to choose the best set of things that must
  not overlap, and its answer is exact. The crosses are taken in order of time; for each, the best
  total up to it is the higher of the best without it, and its points on top of the best of the
  crosses at least the minutes before it. Working back from the last cross says which were kept. Of
  two choices with the same total the later cross is kept.
- **A setting of the hunt.** `HuntEntity.intervalScoring`, off for every hunt there is (schema
  version 10, `V10__interval_scoring.sql`). The hunt form has **Time scoring**, Blocks or Intervals,
  with the minutes under it, called Block length or Interval length by the choice, and one sentence
  that says in the hunt's own minutes, with times on the clock, what the choice does.
- **Scoring a day.** `DailyScore` remembers the minutes it is scored with by intervals
  (`interval_minutes`, 0 for blocks) and decides again which crosses count whenever one is entered,
  corrected or deleted. By blocks nothing changes but one mark: of two equal crosses in a block the
  later is the one that counts, as the note says, where it was the one entered first.
- **Changing it on a hunt under way.** On Edit hunt, going from blocks to intervals or back, or to
  other minutes, scores every day of every dog again (`DogService.rescoreTimes`). The crosses keep
  their points. Before anything is saved the page asks, with a list of each dog's day whose speed and
  drive changes and the figure before and after (`POST /hunt/time-scoring-change`), and a backup
  named "before time scoring change" is written first. Changed together with the stakes, there is one
  question and one backup for both. This replaces the minutes applying "to crosses entered from then
  on", which could leave one day scored partly by old blocks and partly by new ones.
- **The words.** "Scoring interval" is gone from the pages and the sheets: Home and the hunt summary
  say Time scoring with "Blocks of 5 min" or "Intervals of 5 min"; Enter scores reminds of the rule in
  one sentence; the start time dialog says that by intervals the start time decides nothing. On the
  Scores page a cross that does not count says why: "No, block 3" by blocks, and by intervals the
  kept crosses it is too close to, "No, 07:04 and 07:10 kept". The Block column of the scores dataset
  (it was called Interval) is empty by intervals. The report builder's "Blocks", the boxes around the
  text of a sheet, is called **Boxes**, so that the word means one thing.
- Guides: README, quick start (the setting, the two rules with the note's examples, the mistake
  "blocks instead of intervals"), the guide in the application, the sample hunt's notes. Pictures
  retaken where the words changed (Home, hunt settings, Enter scores, a cross being corrected, Scores,
  the hunt summary, the report builder) and two new ones: the question before a hunt goes to
  intervals, and the Scores page of a hunt scored by intervals. `home-dual.png` and the three
  `javafx-*.png` were not retaken and say Scoring interval.

Decisions and assumptions are in [LOGIC_REVIEW.md](LOGIC_REVIEW.md): Q54 to Q56, A41 to A50, F47 to F49.

Verification (2026-12-23, from the built jar):

- `./mvnw -o verify`: **251 tests, 0 failures** (235 before). New: `IntervalScoringTest` (8: the
  note's examples; ties; and 3000 made-up days on which the total is compared with every possible
  choice tried one by one, the kept crosses are far enough apart, every cross left out is near a kept
  one, and blocks give as much or more), `IntervalScoringHuntTest` (7: a hunt created either way,
  crosses entered, deleted and corrected, a hunt taken to intervals and back with the preview, other
  minutes, the start time, the datasets), one more in `DatabaseMigrationTest`. Its three checks of
  the current version read the version as text, where "9" sorts after "10"; they read it as a number
  now, as the application always did. Lint: 0 errors.
- Browser checks against the jar, each set on a pristine copy of the sample hunt as 3.6.0 left it
  (schema version 8, upgraded on start): **361 passed, 0 failed** (28, 45, 70, 50, 12 and 84 of the
  earlier sets, and 72 new ones).
  - After the upgrade the hunt is on blocks of 10 minutes, and the speed and drive of all 140 dogs'
    days is what the blocks give, worked out apart from the program.
  - Taken to intervals on Edit hunt: the question lists the 121 days that change, the same 121 with
    the same figures as worked out apart from the program by another method; Cancel changes nothing
    and writes no backup; saving writes the backup first. Afterwards every one of the 140 days has the
    highest total there is, its kept crosses are ten minutes apart or more, every cross left out is
    near a kept one, no dog has more than by blocks, the crosses kept their points, times and judges,
    hunting and trailing are as they were, and the three scratched dogs still stand on 0.
  - Back to blocks: every total, place and day of all 48 dogs is what 3.7.0 showed. 176 marks moved to
    a later equal cross in the same block.
  - A new hunt created by intervals of 5 minutes with the note's example: 35, then 35, then 40 as the
    three crosses are entered; the Scores page says "No, 07:04 and 07:10 kept" beside the 35; a cross
    deleted and entered again; stakes and time scoring changed in one save; other minutes.
- A file as 3.7.0 left it (schema version 9) is backed up and upgraded to version 10 on start, the
  hunt on blocks.
- The application window (JavaFX) photographed all 25 pages of a scratch copy; the hunt form shows
  Time scoring with Blocks, Intervals and the block length.

Not verified:

- **A real hunt scored by intervals by hand** has not been compared with the program. The rule is
  checked against the note's own examples and against every possible choice on made-up days; a sheet
  from a hunt figured by the National Rules would be the proof that the note was read as it is meant,
  above all the edge of the interval (7:07 and 7:12 both kept, 7:07 and 7:11 not).
- In the application window the pages were photographed, not clicked: the question on Edit hunt was
  answered in a browser only.
- Nothing was printed. The sheets changed in one line, Time scoring on the hunt summary.

Told what was built, why it takes no AI, the assumptions (A41 to A50 in the logic review; named: at
5 minutes 7:07 and 7:12 are both kept, the later of two equal crosses is the one kept, in blocks
too, other minutes score the whole hunt again, Boxes in the report builder), what was not tried (a
hunt figured by hand by the National Rules, the question on Edit hunt clicked in the application
window, paper, the installer) and that 3.4.0 to 3.7.0 refuse a file this version has opened, the
author asked how the scores of an interval hunt are worked out. The answer was the rule and one day
of five crosses taken through it (20 at 7:04, 35 at 7:07, 20 at 7:10, 30 at 7:13, 15 at 7:16: 65 by
intervals of 5 minutes, from the 35 and the 30, where blocks give 100). The author then answered:
"lets push the changes and make the release". The release is `v3.8.0`: schema version 10. The
assumptions stand as built.

Released as `v3.8.0` (2026-12-23):

- The iteration is one commit, `2e7e3ea`; Build and Test passed on it before the tag was pushed.
- Build and Release published the installer `TrackHounds-3.8.0.exe`, the portable zip and the jar,
  and GitHub lists it as the latest release, which is what Check for updates looks at.
- The check of the released jar was written while Build and Test ran and tried on the jar of the
  working tree first, so that a failure afterwards would be the release's and not the check's.
- The released jar was downloaded and started the same day: 32 checks, none failed. It reports
  3.8.0.
  - On a copy of the sample hunt as the released 3.6.0 had left it (schema version 8) it wrote a
    backup and applied versions 9 and 10. The hunt is on blocks of 10 minutes, all 48 totals and
    placings are the ones 3.5.0 to 3.7.0 showed for that file, the three scratched dogs stand on 0
    with what they earned beside it, the 8 judges are there, and the speed and drive of all 140
    dogs' days is what the blocks give, worked out apart from the program.
  - Through the released server that hunt was taken to intervals. Asked first, it answered 140 days
    of which 121 change, each with the best figure there is and none higher than by blocks, and
    asking changed nothing. Saved, every one of the 140 days has the highest total there is, the
    kept crosses of a day are 10 minutes apart or more, the 3451 scores kept their points and
    times, no dog has more than by blocks, hunting and trailing are as they were and the scratched
    dogs stand on 0. Set back to blocks, every total and place of all 48 dogs is what it was.
  - A new hunt was created by intervals of 5 minutes and one dog given the crosses of the note one
    by one: 35, 35, then 40. With the two more that were shown to the author, 30 at 7:13 and 15 at
    7:16, the day is 65, from the 35 at 7:07 and the 30 at 7:13.
  - A copy as the released 3.7.0 had left it (schema version 9) was backed up and taken to version
    10, on blocks, with the same 48 totals and placings.
  - A file that the build of the working tree had upgraded and scored by intervals was accepted with
    nothing pending, so the scripts of the release and of the working tree are the same to Flyway,
    and it reads as intervals of 10 minutes with every day at the highest total there is.
  - Its page bundle holds Time scoring with the block length and the interval length, the question
    before the time scoring changes and the boxes of the builder; the words Scoring interval are
    not in it.

Still open after the release:

- **A hunt figured by hand by the National Rules** has not been compared with the program. Above
  all the edge of the interval (A42: at 5 minutes 7:07 and 7:12 are both kept) and which of two
  equal choices is kept (A44: the later cross) are read from the note, not seen on a sheet.
- **The application window**: the question on Edit hunt and the reasons on the Scores page were
  clicked in a browser only. The released installer and portable zip were not started, only the
  jar. Nothing of this version has been printed.
- The assumptions A41 to A50. The ones most likely to need a word: the later of two equal crosses
  is the one marked as counted in blocks too (A44), other minutes score the whole hunt again
  (A46), and the report builder says Boxes where it said Blocks (A50).

### ✅ Iteration 22: an updater in the program

Built 2026-12-25 and 26.

Context from the author (2026-12-25): "I also wonder if we should build an updater into the program
itself because currently you have to manually go to the github link download the newest release and
then install it." After the plan: "Lets work on iteration 22".

Decided (author, 2026-12-25, asked with the choice "only when clicked, as now" beside it):
**TrackHounds looks for a new version when it starts and shows a notice. Nothing is downloaded or
installed without a click.** This takes back key decision 10 ("No auto-update") and the words "no
update checks" in the table of section 1, which are reworded.

What was found before building:

- **The installer can be run without its pages.** `TrackHounds-<version>.exe` is jpackage's wrapper:
  it unpacks `main.msi` and runs `msiexec /i main.msi` followed by whatever arguments it was started
  with (read in OpenJDK's `MsiWrapper.cpp`). So `/passive` gives a progress bar and no questions.
- **A folder with a space in its path cannot be named to it.** The wrapper puts quotation marks
  round the whole of an argument that holds a space (`Executor.cpp`), which is not how Windows
  Installer takes `INSTALLDIR="..."`. So the folder is only named when it has to be and can be.
- **No administrator is asked.** On the author's computer Windows Installer has TrackHounds
  registered for the user account, not the computer, and the files are in
  `%LOCALAPPDATA%\TrackHounds`, which is also the data folder. The installer owns `TrackHounds.exe`,
  `app\` and `runtime\` there; the database, the backups, the past hunts and the logs are not its
  files.
- **The program has to close first.** It keeps its jar (115 MB) and its runtime open, and those are
  what the installer replaces.
- **GitHub lists each file of a release with its size and a SHA-256** (since June 2025), in the
  answer the update check already read.
- **The window cannot fetch anything itself** (iteration 10), so the server downloads.
- **A leftover on the author's computer:** Windows Installer still has a TrackHounds 3.0.0 of
  2026-09-12 registered beside 3.8.0, for the same folder. Its files are gone and every version
  between was replaced as it should be. Left alone; why it stayed is not known.

Done:

- **The notice on Home.** Four seconds after a page is up it asks the server for the look at
  start-up; the server asks GitHub once in the life of the program, however many windows or reloads
  there are. With a newer version Home shows a panel above the hunt: "Version 3.9.0 is available",
  which version this is, the size of the download, what is new, a link to the release,
  **Download update** and **Later**. Without an answer nothing is shown and nothing is said.
- **Later** puts the panel away until TrackHounds is started again. A small brass mark stays on
  Docs and help in the rail, and that page goes on offering the version.
- **Docs and help**, Installing and updating: **Check for updates** asks at any time and says what
  went wrong when nobody answers; what it found is offered under it; and a box, "Look for a new
  version when TrackHounds starts", on unless turned off, kept in `settings.json` in the data folder.
- **Download update** fetches the installer into `<data folder>\updates` in the background. The
  page shows a bar with the megabytes and a **Stop** button, and the work goes on meanwhile. A
  download that breaks off keeps what arrived, says so, and **Download again** asks for the rest
  only. A download that stands still for a minute is given up the same way. Before the file counts,
  its size and SHA-256 are compared with what GitHub lists; a file that differs is deleted and the
  page says so.
- **Install and restart** is a second click, with a question first: what will happen, and, when a
  hunt is open, that a computer taking the hunt over by flash drive needs the same version. Then a
  backup "before update to 3.9.0" is written, a helper is started, and TrackHounds closes. The helper
  waits for the program to end, runs the installer, writes down the code it ended with and starts
  TrackHounds again.
- **The new version says once that it was updated**, and from which version; the installer and the
  notes are cleared away. **When the installer fails or is cancelled, the version from before comes
  back** and says why, with the installer's code; the download is kept and offered again.
- **How the installer is run** follows the folder: in the folder it picks by itself, `/passive` and
  nothing else, the path every update by hand has taken; in a folder of the user's choosing,
  `/passive INSTALLDIR=<folder>`; in such a folder with a space in its path, with its pages showing,
  and the question says to choose the same folder.
- **A copy the installer did not put there** (the portable folder, a jar) gets the notice with
  **Open the download page** in place of the download, and a sentence that says why.
- **What is new** in the notice comes from `docs/WHATS_NEW.md`, a new file with a short list for each
  release in plain words. The release workflow puts the list of the tag's version into the release's
  notes under "What is new" (`.github/scripts/release-notes.sh`), and the updater reads it from there.
- The guides (README, quick start, the guide in the application) describe the updater, the data
  folder's two new entries and what to do when an update was not installed.

How it is built:

- `UpdateService` holds where the updater stands (idle, checking, current, available, downloading,
  ready, installing) for every page, and does the asking, the fetching and the comparing with
  Java's own HTTP client. `UpdateController` is `/app/update`: `GET` for the state, `POST /check`
  (`?atStart=true` for the look at start-up), `/download`, `/cancel`, `/install`, `/later`,
  `/acknowledge`, and `PUT /settings`. `GET /app/latest-release` and the version comparison in the
  page are gone; the comparison is the server's (`compareVersions`), with the same rules.
- From GitHub's answer only the file named `TrackHounds-<version>.exe` is taken, from the project's
  own downloads, and only with a size and a SHA-256 listed. The release page linked to has to be the
  project's.
- `InstalledCopy` knows an installed copy by the packaged launcher (`-Dtrackhounds.launcher=jpackage`
  and the path the launcher names) and by Windows listing its folder as an install location
  (`reg query ... /s /f <folder> /d` over the uninstall entries of the user and of the computer).
- The helper is a batch file, `updates\install-update.cmd`, written at each install. It holds no
  path: the process to wait for, the installer, the mode, the folder, the program and the result
  file are its arguments. It calls Windows' own tools by their whole path. Its output is
  `updates\install-update.log`.
- What came of an install is read at the next start from `updates\pending-update.json` (from, to)
  and `updates\update-result.txt` (the installer's code, or `not-closed`). That the running version
  is the one that was to be installed is what counts as updated.
- `DesktopLauncher.shutdown(reason)` tells the pages why the program closes; with
  `update:<version>` the notice of a browser window says that TrackHounds comes back by itself.
- The pages: `hooks/useUpdate.jsx` (one state for the notice, the mark and the Docs page, asked for
  again every 0.7 s while the updater is at work), `components/Update.jsx` (the notice, the offer,
  the question before the install), `services/UpdateService.js`, the mark in `Sidebar.jsx`.
  `ExternalLink` moved to `components/ui`.
- Three switches for trying it, as `--trackhounds.transfer.drives` is for the flash drives:
  `--trackhounds.update.feed` (a folder or an address that answers as GitHub does),
  `--trackhounds.update.current-version` and `--trackhounds.update.assume-installed-at`.
- No schema change. A root `.gitattributes` keeps `*.sh` on Unix line ends, because the release
  workflow runs the notes script with bash on Windows.

Found by the tests on the way:

- **The helper took TrackHounds for closed while it ran**, on a computer where another program's
  `find` comes before Windows' own on the PATH (Git's, on the author's computer): `tasklist | find`
  ran the wrong `find`. The helper calls `tasklist.exe`, `find.exe` and `ping.exe` by their whole
  path under `%SystemRoot%\System32`, and `InstalledCopy` calls `reg.exe` the same way.

Decisions and assumptions are in [LOGIC_REVIEW.md](LOGIC_REVIEW.md): Q57, A51 to A62.

Verification (2026-12-26, from the built jar):

- `./mvnw -o package`: **269 tests, 0 failures** (251 before). New: `UpdateServiceTest` (18), with a
  made-up release in a folder and, where the way a download goes wrong matters, a small server on
  the same computer: the comparison of versions; what is new read from the notes; GitHub's answer
  with the installer at another address, without a SHA-256, with a release page outside the project;
  newer, the same and older; the look at start-up made once, silent, and not made when switched
  off; what a click says when nobody answers; a download compared and an older installer cleared
  away; a file that is not the one listed, deleted; a download cut off and taken up from the same
  byte; one stopped and one that stands still; a copy the installer did not put there; the install
  (backup, note, helper and its arguments, the program told to close, a second click refused); how
  the installer is run for each kind of folder; what makes a copy an installed one; what the next
  start says for an update that worked, was cancelled, never started or changed nothing; and the
  endpoints as the pages use them. On Windows one test runs the helper itself: it waits for a
  process, runs a stand-in for the installer and writes down its code. Lint: 0 errors.
- **In a browser against the jar, 87 checks, none failed**, with a made-up release 3.9.0 served on
  the same computer and two small programs standing in for the installer and for `TrackHounds.exe`,
  which note how they were called. On the sample hunt (48 dogs), in folders with spaces in their
  names, and with Git's `find` ahead of Windows' on the PATH:
  - the notice on Home four seconds after the page is up, with the version, the size, what is new
    and the link; the mark in the rail; GitHub asked once, and not again by a reload or a second
    window; Later, through a reload, with the mark staying and the Docs page still offering;
  - on the Docs page the box saved to `settings.json` and back; Check for updates asking again; a
    download cut after 3 MB, kept, and taken up from that byte; the megabytes and Stop while it
    runs; ready, with the installer whole in the updates folder;
  - the question before the install with the hunt named, Not now, then yes: TrackHounds closed
    1.6 seconds after the click, the helper waited for it, ran the installer once with `/passive`
    and nothing else, wrote down its code and started the program again; a backup "before update to
    3.9.0" was there; the next start as 3.9.0 said that it was updated and from which version, the
    installer and the notes were gone, OK took the note away for good, and the hunt was as it was;
  - a copy in a folder of its own: the installer handed `/passive INSTALLDIR=<folder>`; an installer
    ending with 1602: the program started again all the same, said that the update was not
    installed and why, and offered the kept download again without fetching it; a folder with a
    space: the question says that the installer will show its pages, and it was run with no
    arguments;
  - a copy the installer did not put there: the notice with Open the download page and the reason,
    a download refused; nobody answering: nothing shown at start-up, the reason on a click; the
    look switched off: GitHub not asked at start-up, through a restart; a release listed with a
    wrong SHA-256: the file deleted, the page saying so, nothing left to run.
- **The real application window** (JavaFX, started as the desktop application on a scratch folder):
  14 checks, none failed. The window's own page asked for the look at start-up, and the newer
  version was found with GitHub asked once and by nothing else. With the download and the install
  asked for through the server, the desktop application closed by itself through its launcher, the
  helper waited for it, ran the installer once with `/passive` and started the program again, and
  the lock of the data folder was free. The capture run of the window photographed all 26 pages
  with a newer version on offer: the notice on Home and the mark in the rail are drawn as in Edge.
- **GitHub itself**, with the jar taking itself for the 3.0.0 it is built as and a scratch folder:
  10 checks, none failed. The latest release is 3.8.0, listed with its installer of 149,160,448
  bytes and a SHA-256. The download was stopped after 24.6 MB, taken up again, and GitHub sent the
  rest only; the file matched the SHA-256. It was deleted afterwards, and nothing was installed. The
  notes of 3.8.0 have no list of what is new, so its notice would show the link alone.
- **The real installer, run by the updater**, after the author's word ("Yes, with a trial copy"):
  two installers of the program were built under another name, TrackHoundsTrial, with an upgrade
  identity of their own, as versions 3.8.90 and 3.8.91, so that Windows keeps them apart from
  TrackHounds; the trial ran on a scratch data folder handed over in the environment. Two runs, 25
  checks each, none failed:
  - in the folder the installer picks itself: the installer of 3.8.90 run with `/passive` ended
    with 0; the installed program started, its window asked for the look at start-up and found
    3.8.91; **Windows and the launcher made it an installed copy**, to be updated without a folder
    named; the installer of 138 MB was downloaded and matched its SHA-256; on install the program
    closed by itself, the installer ran without a question, and **the new version was running 9.9
    seconds after the click**, as another process on the same data folder. It said that it was
    updated and from which version; Windows had one version installed, 3.8.91, in the same folder,
    with the new jar and not the old one; the backup was there; the helper's log read "TrackHounds
    has closed after 2 s" and "The installer ended with code 0".
  - in a folder of its own without a space: the same, with `INSTALLDIR=<folder>` handed to the
    installer at the first install and by the helper at the update, and the new version in that
    same folder, 10.3 seconds after the click.
  - Neither SmartScreen nor Windows Defender stepped in at any point. The installer the program
    fetched came from this computer, not from GitHub; nothing about how the file is written differs.
  - Afterwards the trial was uninstalled, its folder, its shortcuts and its entries with Windows
    were gone, and the installed TrackHounds 3.8.0 and its data folder were as before: no file of
    it was written during the whole iteration.
- The smoke test of the jar (`.github/scripts/smoke.sh`, which now also asks for the updater's
  state): passes.
- `docs/screenshots/update-notice.png` is new, from the sample hunt.

Not verified:

- **The whole of it in one piece, from GitHub to a running new version.** Each half is seen: a real
  download from GitHub into a scratch folder, and a real install of a file fetched from this
  computer. The first update that does both is the one after 3.9.0.
- **An installer that fails or is cancelled for real.** What the helper and the next start do with
  the installer's code is checked with the stand-in (1602); a real installer was not made to fail.
- **A folder of the user's own with a space in its path**, where the installer shows its pages:
  checked with the stand-in only, since its pages need clicking.
- **A slow or metered line.** The downloads here ran on this computer or over a fast connection
  (149 MB from GitHub in 8 seconds).
- **In the application window the notice was photographed, not clicked**: the download and the
  install were asked for through the server while the window was open.
- **Another computer.** Everything here ran on the author's computer. A user name with a space or
  with other than plain letters in it is covered by the tests and the stand-in trial (folders with
  spaces), not by a real install.
- **The release workflow's new step** runs on GitHub when a tag is pushed. The script it calls was
  run here for 3.9.0, for an earlier version and for a version without a list.
- **The leftover 3.0.0 registration** on the author's computer, and what a `/passive` run does with
  it.

Told what was built, how it was checked, what was not seen (the whole chain in one piece from GitHub
to a running new version, a real installer that fails, a folder with a space, another computer, the
release workflow's new step) and the assumptions (A51 to A62; named: the notes of what is new, the
warning during a hunt in place of holding the install back, two clicks, Later with the mark
staying), the author answered: "Can we do a live test and push make release 3.9 and then pushed out
a 3.9.1 as a test?" The release is `v3.9.0`: a new feature, no change to the database. A `v3.9.1`
follows it at once and changes nothing at the score table: it is there so that an installed 3.9.0
has something to find, download and install, which is the whole chain in one piece. The assumptions
stand as built; A52, the warning during a hunt, was not spoken to.

Not built: the update by flash drive (point 6 of the plan).

Released as `v3.9.0` (2026-12-26):

- The iteration is one commit, `724a959`; Build and Test passed on it before the tag was pushed. It
  runs on Linux, where the 18 new tests ran for the first time (the one that runs the helper is for
  Windows and is left out there).
- Build and Release published the installer `TrackHounds-3.9.0.exe`, the portable zip and the jar,
  and GitHub lists it as the latest release. The new step of the workflow did its work: the notes
  of the release open with "What is new" and the two lines of `docs/WHATS_NEW.md`. GitHub lists the
  installer with its size and a SHA-256, in the project's own downloads, which is what the updater
  takes.
- The released jar was downloaded and started the same day: 14 checks, none failed. It reports
  3.9.0. On a copy of the sample hunt it wrote a backup and brought the file up to date, the 48 dogs
  answer, and every total is what the build of the working tree shows for the same file. Its pages
  hold the updater. Nothing is asked before a page or a click asks; asked, GitHub says that this is
  the latest version.
- 3.9.0 is the last version that has to be installed by hand.

`v3.9.1`, the live test of the updater (2026-12-26), asked for by the author with the release
("pushed out a 3.9.1 as a test"):

- It changes nothing in the program. Its commit adds its line to `docs/WHATS_NEW.md` and this
  record, so that the notice has something to say.
- What it is for: an installed 3.9.0 finds it when it starts, and two clicks download and install
  it. That is the first time the whole chain runs in one piece, from GitHub's answer to a running
  new version, and with the installer as GitHub's build made it.
- Released the same day: its commit is `05d692f`, Build and Test passed on it before the tag, and
  Build and Release published the three files. GitHub lists it as the latest release, with its line
  of what is new at the head of its notes. Its jar was downloaded and started: 14 checks, none
  failed, the same as for 3.9.0.
- **The released 3.9.0 finds it.** The jar of 3.9.0 from GitHub, started on a scratch folder and
  asked to check, was offered 3.9.1 with the line of what is new read from the real notes; taken
  for an installed copy in a scratch folder, it downloaded the installer of 3.9.1 from GitHub,
  149,201,408 bytes, and the file matched the SHA-256 GitHub lists. It was deleted afterwards and
  not installed. 18 checks, none failed.
- **The live test was made the same night and failed**: see the next section.

#### The live test, and what it found (2026-12-26)

The author installed 3.9.0 by hand over 3.8.0, started it, was offered 3.9.1, and clicked Download
update and Install and restart: "i'm getting installer error code 1603, and it isn't updating. It is
downloading the latest release but there is an issue uninstalling the old and installing the new."

What Windows Installer's own record and the files on the author's computer showed:

- **The update failed on the helper's own log.** "Error 1306. Another application has exclusive
  access to the file ...\TrackHounds\updates\install-update.log". The installer jpackage builds
  removes the folder of the version it replaces **with everything in it** (a `RemoveFolderEx` on the
  install folder, in every TrackHounds installer back to 3.0.0). The helper had its log open in
  `updates`, inside that folder, so the removal stopped there and the installation was rolled back
  with 1603. A second click then ended with 0 in one second without changing the program: Windows
  had 3.9.1 registered, while the launcher's settings still named the jar of 3.9.0 (after a rolled
  back removal the installer takes files of the same name for changed by the user and keeps them).
- **The trial copy of the day before had not shown it**, because its data was in a scratch folder
  apart from the program: the one thing in which it differed from a real installation, where the
  two were the same folder.
- **The larger finding: every upgrade with the installer has deleted the data, since 3.0.** The data
  folder, `%LOCALAPPDATA%\TrackHounds`, was also the folder jpackage installs into for one user. On
  the author's computer the database was a new file seconds after each of the two installer runs of
  that night (22:55 for 3.8.0, 00:23 for 3.9.0), and the backups and past hunts that were there on
  2026-12-01 were gone. Tried on a trial copy laid out as released, with a database, a backup, a past
  hunt and the report options in its folder: after the next version's installer **all four were
  gone**. "Your data is kept" in the README, the release notes and the guide was not true of an
  upgrade with the installer. Iteration 4 had "confirm data survives the upgrade" as still to do; it
  was never done on an installed copy, only with jars on scratch folders.
- On the author's computer nothing of value was lost that night: the database was an empty one,
  and the failed update was rolled back, so the open log protected the folder it stood in.
- The author's installed copy is left in between: Windows has 3.9.1 registered, the program is
  3.9.0. Nothing was done to it.

#### 3.9.2: the program in a folder of its own

Built 2026-12-26 after the live test.

Done:

- **The program is installed into `%LOCALAPPDATA%\TrackHoundsProgram`**, apart from the data, which
  stays in `%LOCALAPPDATA%\TrackHounds` as documented. Whatever the installer removes of a version
  from now on is the program's own folder. An uninstall leaves the data.
- **The installer makes older versions leave what is not theirs.** Each installed version remembers
  its folder for the removal in the registry (a value `RM_RF...` under
  `HKCU\Software\Hunt Tynch\TrackHounds\<version>`). Before the new installer removes the older
  versions it deletes those values, and an older version then removes only its own files. If a value
  cannot be deleted the installation stops before anything is removed: no upgrade rather than a
  deleted hunt. So 3.9.2 can be run over any version back to 3.0.0 and the data stays.
- **The new version clears the old program out of the data folder.** The installer does not always
  take all of the old version with it: jpackage gives the same file the same identity in every
  program it packages, so Windows keeps a file "another program uses" (on the author's computer an
  entry of 3.0.0 that was never cleared, 3.9.1, and an unrelated program packaged the same way).
  About 105 MB of Java runtime stay in the data folder then. At start-up a program that runs from
  its own folder removes `runtime`, `app` and the old launcher from the data folder, and only when
  they are recognisably the program: a Java runtime, an `app` folder with nothing but what the
  installer puts there, the launcher by its name.
- **The helper stands in nobody's way.** It is written to the temporary folder and works there, its
  output is thrown away, and it appends each line of its log and closes the file again. It is told
  where the program is after an update that moves it, and starts it there.
- **A copy whose data folder is inside its program's folder is updated without a folder being
  named**, so the installer puts the program into its own folder and the two come apart.
- **The updater of 3.9.0 and 3.9.1 works with the 3.9.2 installer**: nothing is removed from the
  folder their helper has its log in. Their helper then looks for the program at the old place and
  starts nothing; the user starts TrackHounds once from its shortcut. From 3.9.2 on it comes back by
  itself.
- **The release workflow tries the installer before it publishes** (`installer-check.ps1`): release
  3.8.0 is installed on GitHub's throw-away computer, files are put into its folder as a hunt would,
  the new installer is run over it, and the release stops if a file is gone, if the program is not
  in its own folder, or if an uninstall takes the files.
- The guides say where the program is, that an upgrade keeps the data from 3.9.2 on, and that a
  version up to 3.9.1 must never be uninstalled to make room for a newer one. `docs/WHATS_NEW.md`
  has the three lines of 3.9.2, the first of which is the deleted data.

How it is built:

- `pom.xml`: `app.win.installDir` is `${app.name}Program`, one level under `%LOCALAPPDATA%` (with two
  levels the installer does not link for an installation for one user: jpackage writes no removal
  for the folder in between, ICE64).
- `src/main/jpackage/wix/keep-user-files.xml` holds the installer's step: a plain "run a program
  and check its code" action of Windows Installer (PowerShell removing the `RM_RF*` values and
  ending with the number left), scheduled before `RemoveExistingProducts`. The build takes jpackage's
  own `main.wxs` out of the JDK that runs it (`jimage extract`), puts these lines in before
  `</Product>`, hands the result to jpackage as a resource, and stops if the lines are not in. No
  copy of the JDK's template is kept in the repository. The lines use nothing of a WiX extension, so
  they build with WiX 3, which GitHub's runner has, and with WiX 6, which the author's computer also
  has and which jpackage of JDK 25 prefers when both are on the PATH.
- `InstalledCopy`: the usual folder is `%LOCALAPPDATA%\<name>Program`; `mode` names no folder for a
  copy there, or for one that has the data folder inside its own.
- `OldProgramFiles` clears the data folder at start-up. `UpdateService`: the helper script v2,
  `helperFile()` in the temporary folder, the helper's command line with the log and the usual
  launcher, and the old helper script removed after an update.

Verification (2026-12-26). Everything with installers was done on trial copies under another name,
TrackHoundsTrial, built with the JDK and the toolset of the release (Temurin 25.0.5, WiX 3): the old
one from the code of 3.9.1, the fixed ones from the working tree.

- **The defect, shown**: a copy as released with a database, the report options, a backup and a
  past hunt in its folder, replaced by an installer as released: all four gone.
- **The remedy, shown by hand first**: the same, with the old version's `RM_RF` value deleted before
  the installer ran: all four still there.
- `./mvnw -o package`: **272 tests, 0 failures** (269 before). New: `OldProgramFilesTest` (3: the old
  program removed and the data untouched; a program that runs from the data folder left alone;
  folders named `runtime` or `app` that are somebody's own left alone). `UpdateServiceTest` follows
  the new folder, the data-inside-the-program rule, the helper in the temporary folder, its own log
  written line by line and movable while it waits, and the start of a program that was moved.
- **A real layout, end to end, 27 checks, none failed**: the old version installed as released, with
  the sample hunt, a backup, a past hunt and the report options in its folder, updated itself through
  its own updater with the fixed installer: **the installer ended with 0, not 1603**, although the
  old helper had its log open in the folder; one version installed, in the program's own folder;
  **the hunt, the backup, the past hunt and the report options still there**. Started from its own
  folder, the fixed version said that it was updated, showed every total of the hunt as before, and
  cleared 109 MB of the old program out of the data folder and nothing else. It then updated itself
  to a newer fixed version through the new helper in 10.2 seconds. Uninstalled, its folder was gone
  and the data folder untouched.
- **The release workflow's check, run here against the trial copy, 11 checks each**: passes as the
  updater runs installers (`/passive`), with no window at all (`/qn`, as on GitHub's runner), and
  with the installer built by WiX 6. **Against an installer as released it fails**, naming the five
  files that are gone, and ends with 1.
- The author's own TrackHounds was not touched by any of this: the same two entries with Windows
  and the same database file as after the live test.

Not verified:

- **The real program under its real name.** Every trial was a copy under another name, because the
  author's installation must not be replaced without a word. The first real run is the author's own
  computer, and GitHub's runner when 3.9.2 is built (the check installs the released 3.8.0 there and
  runs the new installer over it).
- **A computer with nothing else on it.** Here the old program's runtime always stayed in the data
  folder until the new version cleared it, because Windows counts other programs as users of the same
  files. On a computer with one TrackHounds and nothing else packaged that way the installer should
  take all of the old version itself; that was reasoned from the installer's log, not seen.
- **The installer's pages.** The trials ran the installers without pages; the step runs in the part
  of the installation that is the same with them.
- **A console window that flashes** for a moment when the installer runs its step: expected, since
  the step starts PowerShell; whether and how long it shows was not looked at.
- **What the installer does beside the leftover 3.0.0 entry** on the author's computer.

Told what the live test found (the helper's open log, and that every upgrade with the installer
deleted the data), what was built, how it was tried and in what the trials differ from the real
thing (a copy under another name, a computer with other programs on it, installers run without their
pages), the two things a user would notice (a console window that may flash, and a start by hand
after an update from 3.9.0 or 3.9.1), and the three things to decide (the release, the author's own
installation, what the hunts are told), the author answered: "release it". The release is `v3.9.2`.

Still the author's:

- **What the hunts are told.** Anybody who installed a newer version over an older one has lost what
  was in the data folder at that time, backups and past hunts included, unless it was exported or
  copied elsewhere. 3.9.2 is the first installer that is safe to run over a hunt.
- **The author's own installation**, which is in between two versions: with 3.9.2 on offer its
  updater should take it; otherwise the 3.9.2 installer run by hand.

Released as `v3.9.2` (2026-12-26):

- The fix is one commit, `2627dee`; Build and Test passed on it before the tag was pushed.
- **Build and Release tried the installer before it published, and the installer passed.** On
  GitHub's runner the released 3.8.0 was installed, files were put into its folder as a hunt would,
  and the installer of 3.9.2 was run over it; the step "Check that the installer keeps the user's
  files" ended well, in 37 seconds. It is the first run with the program under its real name and
  with both installers as GitHub builds them. Only the outcome of the step was read: the lines it
  printed are in the run's log, which needs a sign-in.
- It then published the installer `TrackHounds-3.9.2.exe`, the portable zip and the jar. GitHub lists
  it as the latest release, with the three lines of what is new at the head of its notes, the
  deleted data first, and the warning not to uninstall a version up to 3.9.1.
- The released jar was downloaded and started: 14 checks, none failed. It reports 3.9.2, opens the
  sample hunt with every total as the working tree shows it, and is told by GitHub that it is the
  latest version.
- **The released 3.9.0 is offered 3.9.2.** Started from its jar on a scratch folder, it showed the
  three lines read from the real notes and downloaded the installer of 3.9.2, 149,213,696 bytes,
  which matched the SHA-256 GitHub lists. It was deleted afterwards and not installed. 18 checks,
  none failed.

Still open after the release:

- **The author's own installation**: Windows has 3.9.1 registered there and the program is 3.9.0.
  Its notice should offer 3.9.2; after Install and restart TrackHounds has to be started once by
  hand (A67). It is the first update of a real installation through the updater.
- **What the hunts are told**, and **the older releases on GitHub**: 3.0.1 to 3.9.1 are still there
  with installers that delete the data on an upgrade and notes that say the data is kept.
- Not seen: the installer with its pages, the console window that may flash, a computer with
  nothing else on it, any computer but the author's and GitHub's runner.

The author's installation taken to 3.9.2, as its logs show it (2026-12-26, read when the author asked
for a 3.9.3 to test with):

- Started again, the 3.9.0 program was offered 3.9.2, cleared the downloaded 3.9.1 away, downloaded
  3.9.2 and had it installed. **The installer ended with 0, Windows had 3.9.2 installed in
  `%LOCALAPPDATA%\TrackHoundsProgram`, and nothing in the data folder was touched**: the database is
  the file of 00:23, and the five backups are there. It is the first run of the fixed installer over
  a real installation.
- **Then the old helper started the old program again, and that said the update was not installed.**
  Not as A67 had it: the old launcher was still in the data folder, kept by Windows as a file
  another program uses (the entry of 3.0.0 that was never cleared), so the helper of 3.9.0 found
  something to start. The message was wrong; the new version was installed. Where the installer takes
  the old launcher with it, the old helper starts nothing. Either way TrackHounds has to be started
  from its shortcut once, which leads to the new program. Only a 3.9.0 or 3.9.1 can meet this, and
  those were on offer for an hour and a half.
- Started from its own folder two minutes later, after the installer had been run once more, 3.9.2
  cleared the old program out of the data folder (the runtime, 210 files and 109 MB; the app folder,
  4 files and 110 MB; the launcher) and found itself the latest version. Nothing else was removed.
- Windows still lists the 3.0.0 of 2026-09-12 beside 3.9.2. The old helper's script and log are
  still in `updates`; they are cleared after the next update.

`v3.9.3`, a second version to test with (2026-12-26), asked for by the author: "Push a quick 3.9.3
so I can run a test".

- It changes nothing in the program: its line in `docs/WHATS_NEW.md` and this record.
- What it is for: the first update of a real installation from a fixed version, through the new
  helper. An installed 3.9.2 is to find it, download it, install it and come back by itself as 3.9.3.
- Released the same day: its commit is `36214f1`, Build and Test passed on it before the tag, and
  Build and Release tried its installer over the released 3.8.0 on the runner again (the step ended
  well, in 35 seconds) and published the three files. GitHub lists it as the latest release. Its jar
  was downloaded and started: 14 checks, none failed.
- **The released 3.9.2 is offered 3.9.3.** Started from its jar on a scratch folder, it showed the
  line of what is new from the real notes and downloaded the installer of 3.9.3, 149,213,696 bytes,
  which matched the SHA-256 GitHub lists. It was deleted afterwards and not installed. 18 checks,
  none failed.

**The author's test, 3.9.2 to 3.9.3 on the installed copy, as its logs show it** (run 2026-12-26 at
01:55; read on 2026-12-31, the author has not reported on it in words):

- 3.9.2 found 3.9.3, downloaded the installer (149,213,696 bytes, three seconds) and found it to
  match its SHA-256. On Install and restart it wrote the backup "before update to 3.9.3" and started
  the helper. The helper's own log: "Waiting for TrackHounds, process 21920, to close. TrackHounds
  has closed after 2 s. Starting the installer, mode USUAL_FOLDER. The installer ended with code 0."
  Windows' log has 3.9.3 installed with status 0 at 01:56:05, and at 01:56:06 the program started
  again by itself as 3.9.3 from `%LOCALAPPDATA%\TrackHoundsProgram`: **seven seconds from the click
  to the new version starting.** It then said "TrackHounds was updated from 3.9.2 to 3.9.3", removed
  the downloaded installer and found itself the latest version.
- The data folder was not touched by it: the database is the file of 00:23, the logs are there.
  **It is the first update of a real installation from a fixed version through the new helper, and
  it went as built.** Windows lists 3.9.3, and still the 3.0.0 of 2026-09-12 beside it.
- **The backups folder is empty, and no update did that.** Found empty on 2026-12-31 and looked
  into: the log has seven lines "Backup … deleted" between 01:56:25 and 01:56:30, one a second, the
  newest first, twenty seconds after 3.9.3 had started. That line is written in one place,
  `DataService.deleteBackup`, which only the Delete button of the Backups page calls; nothing in
  the program removes a backup by itself. They were the seven "before update" copies of the test
  night, written between 00:30 and 01:55.

With that the iteration is done. Left open, and the author's to decide: what the hunts are told about
data lost to earlier installers, and the releases 3.0.1 to 3.9.1 that are still on GitHub. Not seen:
the installer with its pages, a computer with nothing else on it, any computer but the author's and
GitHub's runner.

### ⏳ Iteration 23: dog entries by scan

Planned 2026-12-25. Nothing is built.

Context from the author (2026-12-25): "One future request is the ability to "scan" in dog entries. I
use the term scan loosely because we would need to decide what this means, I doubt we could easily
connect to an external camera so we'd have to figure out how to do this."

Decided (author, 2026-12-25, four questions in one dialog):

- **How entries reach the score keeper today:** handwritten entry forms, and typed or printed lists.
- **The two ways taken:** a QR code on an entry form, and a printed list read from a picture. Not
  taken: picking returning dogs from past hunts, and an online AI reader for handwriting.
- **The dog's number is on the entry already.** It is not given out by the score keeper.
- What follows from the three, and has to be said plainly: **a form filled in by hand is read by
  neither way.** It is typed, as now. The form with the code is what takes the place of the
  handwritten form, hunt by hunt, as owners take to it.

What was found before planning:

- **No camera in the window.** The JavaFX window's WebKit gives a page no camera. A camera library
  for Java brings native code for each kind of computer, the kind of packaging risk WebView2 was
  turned down for in iteration 9. The author's computer has neither a camera nor a scanner to try
  one with. So "scan" is one of two things: a handheld scanner that types what it reads, or a
  picture file chosen in a file window, which the window can already do (CSV import, hunt import).
- **Windows reads printed text itself.** Windows 10 and 11 carry a text recognizer
  (`Windows.Media.Ocr`), reached from Java by running PowerShell, with nothing installed and nothing
  sent anywhere. Tried on the author's computer on the picture of the Dog list sheet
  (`docs/screenshots/report-dog-list.png`, 14 dogs with number, name, sire, dam and owner): every
  word right, in 0.2 seconds, each with its place on the page. That was a clean picture taken from
  the screen. A photo of paper will be worse, and it does not read handwriting.
- **A QR code needs no native code either.** Reading one out of a picture is plain Java (ZXing,
  about half a megabyte); drawing one is a small script shipped with the pages.
- **Add dogs already has the way in.** A CSV file becomes rows in the grid, the rows that could not
  be read are listed, and nothing is saved before the score keeper has looked. Both ways put their
  rows there.

Plan, part A, **the entry form with a code**:

1. **The form** is one page in one file that needs no server and no internet: the owner types owner,
   town and state once, then each dog (number, name, stake, sire, dam, registration number, One Day
   Option), and the page prints an entry form with a QR code on it that holds the same rows. The
   same file can stand on a public address for owners to open and be sent round by a club; what is
   typed stays in the owner's browser. It can also save the rows as a CSV file in the columns Import
   CSV reads today, for an entry that comes by email.
2. **The code** holds a mark for the format, the owner once and a line for each dog, in capital
   letters and digits only, so that a scanner types it right whatever the keyboard is set to, with a
   check sum so that a code read wrong is refused and not half taken. A long entry prints two codes,
   "1 of 2".
3. **At the table**, Add dogs gets **Scan entry**:
   - with a handheld scanner: a USB scanner for QR codes (about 30 to 50 dollars) plugs in as a
     keyboard and types the code into the box, from paper or from a phone's screen;
   - without one: a picture of the form (JPG or PNG) is chosen, and the server finds the code in it.
   Either way the dogs appear as rows in the grid, as from a CSV file: a number that is registered
   already or twice in the grid is marked, a dog without a stake gets it from its number by the
   hunt's rule, and Save is the score keeper's.

Plan, part B, **a printed list from a picture**:

1. Add dogs gets **Read a list from a picture**: a JPG or PNG is chosen, Windows' recognizer reads
   it, and the words are put back into lines by their place on the page (the recognizer answers
   column by column, as the trial showed).
2. A heading row named as the CSV import knows them (number, name, sire, dam, owner, ...) decides the
   columns. Without one the score keeper says which column is what, over the first lines as read.
3. The rows go into the grid marked as read from a picture, with their count, to be read over
   against the sheet. The recognizer gives no measure of how sure it is, so no single cell can be
   pointed at. A dog number that is not digits is refused as in a CSV file.
4. Limits to say on the page: typed or printed text; a straight, sharp, evenly lit picture, best
   from a flatbed scanner; no handwriting. Where the recognizer is missing the button says so.

Order: part A first, then part B. Neither changes the database.

To settle before or while building:

- **A scanner in the hand.** One has to be bought and tried: what it sends at the end of a code, how
  it does with a long one.
- **How many dogs go into one code** that a phone photo and a cheap scanner still read. Reckoned at
  15 to 20 with sire and dam; not tried.
- **A real entry form and a real typed list** from a hunt, to see which boxes the form needs and how
  the lists are laid out, and a photo of a printed list through the recognizer. They stay out of the
  repository; the tests use made-up names.
- **Where owners get the form:** a public page, a file the club sends, or both. Not yet asked.
- **PDF files** (a list that came by email): reading them needs a library that draws the page first.
  Pictures first.

### 🔄 Iteration 24: a dog by its number alone, and the fault list on the scratch sheet

Context from the author (2026-12-31), with a picture of the hunts' sheet "Fault List Abb.": "We've got
two new requests. The first one is to make it where the only requirement for a dog entry is the
number when they are being added. The second is to replace the options in the Scratch drop down list
with the ones provided in this picture, also leave the other option in case some hunts have other
scratches."

Built 2026-12-31, and to be released the same day as `v3.10.0`, the number proposed with the summary
of the work, at the author's word: "Lets commit and release". Nothing changes in the database
(schema version 10). `docs/WHATS_NEW.md` has its list under 3.10.0.

Done, the dogs:

- **Add dogs.** A row is a dog as soon as it has a number. "Row 3: fill in every field or clear the
  row." is gone; a row with something in it and no number says "Row 3: enter the dog's number, or
  clear the row.", and only its number cell is marked. The Number heading carries the mark of a field
  that must be filled in, and the panel says that a dog needs only its number. The owner typed at the
  top still goes to every row without one.
- **The server.** `DogService.createDogs` and `editDog` ask for no name. A name is kept without the
  spaces around it, and as an empty text when there is none (never as nothing, so every page can tell
  a dog without a name from a number no dog has). The number and the stake are asked for as before;
  the page proposes the stake from the number and always sends one.
- **CSV.** Every column but the number may be empty or missing: a file of numbers, one to a line, is
  a list of dogs. "Line 4: needs both a number and a name." is gone; a line with a name and no number
  says "Line 4: Belle has no dog number." A heading that names the number column and not the name
  column is a heading now, as long as it has no number in it. The template has a line with a number
  alone.
- **Registered from a cross.** The dialog on Enter scores asked for a name and an owner. It asks for
  nothing: Register dog, or Enter, adds the dog with the number it has in the cross.
- **Edit dog.** Name and owner were required. Neither is: a dog entered by its number can be opened
  and saved with whatever is known of it, and a name can be taken off again.
- **A dog without a name on the pages.** Scores, Hunting and trailing and Awards took a row without a
  name for a number that is not registered. The server now says whether the number is a dog of the
  hunt (`registered` on a score of a cross, a hunting or trailing score, an award), and the pages go
  by that. Typed into the forms of Hunting and trailing and Awards, such a number is answered with
  "Registered, no name entered". The question before a dog is removed names it by its number. On the
  lists and the sheets the name is empty; nothing is printed in its place.
- What Add dogs is told by the server (a number that is taken, one that is not digits) is named by
  the row of the table, "Row 4: Existing dog with matching number.", and marks that row's cell. It
  went by the dog's place in the list that was sent, which is another row once a row above is empty
  (F52).

Done, the scratch sheet:

- **The list.** `SCRATCH_FAULTS` in `frontend/src/lib/hunt.js`, in the order of the fault list: B
  Babbling, CBO Crated by Owner, FA Failed to Answer, FTH Failed to Hark, H Howling, L Loafing, RBT
  Running Back Track, RCT Running Covered Tracks, RDT Running Dog Tracks, RTC Return to Cast, WD
  Withdrawn; then Other, which opens the box for a reason of the hunt's own as before. Injured,
  Withdrawn by owner, Not found and Disqualified are no longer offered.
- **Shown with the abbreviation, kept in words.** The list reads "RBT – Running Back Track"; the
  scratch is kept, listed and printed as "Running Back Track", and the Scratch column of the Daily
  score sheet prints "Running Back Track (1) 08:15" (Q38 had the reasons printed in words).
- **No fault is chosen to begin with.** The list starts at "Choose the fault", and a scratch without
  a choice is not recorded: "Choose why the dog was scratched." The first reason of the list used to
  stand there and was recorded whenever nobody changed it.
- **Scratches recorded before keep their reasons.** Nothing is rewritten.
- The sample hunt's three scratches are Loafing, Withdrawn and Running Back Track
  (`docs/samples/make-sample-hunt.mjs`), and the page speaks of dogs taken out of the hunt, since
  Withdrawn is now one reason among others.

Found on the way and fixed: **a dialog with a form opened with the focus on its close button**, so
Enter closed it instead of saving (F53). It showed on the Register dog dialog, which now has nothing
that must be typed. `Dialog` gives the focus to the field that asks for it; a question without a
field, such as Remove dog, still opens on its close button.

Guides: README, quick start, the guide in the application, the sample hunt's notes.
`docs/screenshots/add-dogs.png` is retaken with two dogs entered by number alone, and
`scratch-sheet.png`, which was from iteration 6 and is shown in no guide, with the list as it is now.

Decisions and assumptions are in [LOGIC_REVIEW.md](LOGIC_REVIEW.md): Q58, Q59, A70 to A75, F52, F53.

Verification (2026-12-31, from the built jar):

- `./mvnw -o package -DskipFrontend=true`, the UI built before it with `npm run build`: **277 tests,
  0 failures** (272 before). New: `DogNumberOnlyTest` (5: a dog entered with its number and nothing
  else, as the page sends it and as another program would; the number and the stake still asked for,
  no name; what was left out added later and taken off again; such a dog scored, given a hunting
  score and an award and reported as registered without a name; scratched and printed). Changed: the
  test of F1 in `DogServiceReviewTest`, which had an empty name refused. ESLint: no errors.
- **In a browser, 84 checks, none failed** (headless Edge against the jar, on the sample hunt built
  through the API in a scratch folder; nothing asked GitHub). Add dogs with rows typed: a number
  alone saved, a row without a number held back, the server's refusals named by their row, the owner
  at the top, an empty table. CSV files: numbers under a heading, no heading, a heading without a
  name column, a first line "7,Dog", the template. Edit dog: an owner added to a dog without a name,
  a name taken off, the question before removing. Enter scores: two numbers nobody has registered
  from the cross, one by the button and one by Enter alone, and the cross saved with their points (33
  and 27.5). Scores, Hunting and trailing and Awards with such a dog. The scratch sheet: the thirteen
  choices word for word, nothing chosen at first, no scratch without a choice, a fault, Other with
  and without its text, a scratch with a reason of the old list. The sheets: Scratches, the Scratch
  column of the Daily score sheet, the Dog list with a dog that has nothing but its number.
- **Where the dialogs open, 5 checks, none failed**: Add judge in the number, Edit judge in the
  name, Add award in the award, Change the start time in the new time, and Remove dog on its close
  button.
- **The application window** drew its 26 pages from this jar on the data the checks left
  (`-Dtrackhounds.desktop.capture`); the dog list and the scratch sheet were looked at.
- Not tried: the dialogs' focus and Enter in the application window (checked in Edge only); whether
  a letter typed into the closed list of faults jumps to a fault there; a printer.

To release: commit, push, wait for Build and Test, tag `v3.10.0`.

### 💡 Ideas / parking lot

- The updater, if the author says more about it: the update carried by flash drive (the installer put
  beside an exported hunt, and Import on a computer with an older version offering to install it),
  for computers at a hunt without internet; holding the install back while a hunt is open in place
  of the warning; Check for updates in the tray menu; the notes of the releases before 3.9.0 given
  their list of what is new.

- Dog entries, if the author says more about them: the two ways not taken on 2026-12-25, returning
  dogs picked from the past hunts on the computer by name or registration number, and an online
  reader for handwritten forms (needs internet at the table and a paid account).

- Blocks and intervals, if the author says more about them: a sheet of one dog's day cross by cross,
  with the crosses it kept and what put each of the others out, for a handler who asks; the hunt
  figured both ways side by side before the choice is made (the question on Edit hunt lists every
  day that changes, not the placings); the choice by stake or by day.

- The sheets, if the author says more about them: whole numbers on Grand total points as on the old
  sheet; what a scratched dog earned on Overall speed and drive too, or on Home; blocks as a report
  option for every sheet at once; the report options carried by a backup and an exported hunt; a
  choice in the New hunt dialog to keep the judges.

- Endurance, if the author says more about it: boxes for days 1 and 2 as well; the percentage in
  the heading of the endurance columns of the Daily score sheet; a question and a backup before a
  change that moves totals, as the stake change has.

- One Day Option, if the author says more about it: a rule for such a dog (the day it runs; left out
  of the placings of the whole hunt, or placed apart) and the mark on Home, View scores and the
  Awards page. A choice of which judges go on the Judge list, should one be wanted for a day.

- Let the scoring-again of a stake change (`StakeChangeService`) know the kept numbers of a cross, so
  the dogs behind one are not listed as typed in. Count a cross that holds only kept numbers on the
  judge summary and the hunt summary. Find a dog by its registration number on the dog list.

- Score a dog's crosses again when its stake is changed by hand on Edit dog (assumption A8 of iteration
  15): the same code as for the ranges, with the same question first.
- The message that confirms a save covers the bottom right corner of the window for four seconds,
  which is where Save and Cancel are on the long forms. Move the messages to the top right, or make
  them let clicks through.

- Refuse a database that is newer than the application **at start-up** too. On import, open and
  restore it is refused since iteration 16; an installed copy that is put back to an older version on
  the same data folder still starts on the newer database and shows it by the old rules.
- Two computers scoring the same hunt cannot be merged: an imported file replaces what is open. If
  hunts are ever scored on two computers at once, that is its own piece of work.

- The Maven build runs `npm ci` every time, which deletes `frontend/node_modules` before reinstalling
  it. On this Windows machine that fails now and then (`ENOTEMPTY`, most likely another program holding
  a file in the folder) and leaves the folder broken. CI needs `npm ci`; a developer build does not.
  Options: run `npm ci` only when `CI` is set and `npm install` otherwise, or skip the install when
  `node_modules` is newer than `package-lock.json`.

- Replace `int[]`/`StakeType[]` columns on `HuntEntity` with explicit columns for readability of the
  database file in external tools.
- `LocalTime` columns: consider storing ISO strings (`HH:mm:ss`) via an `AttributeConverter` so the
  database is readable in a SQLite browser.
- Retire Gson (`GsonUtil`) in favour of the Jackson mapper Spring already provides.
- Reduce start-up time (Spring AOT / CDS archive via `-XX:SharedArchiveFile`).

---

## 4. Build, run, package (cheat sheet)

```bash
cd trackhounds
./mvnw verify                                  # UI + backend + tests
./mvnw test -DskipFrontend=true                # backend tests only: no npm ci, no UI build
./mvnw spring-boot:run                         # desktop mode from source
./mvnw spring-boot:run -Dspring-boot.run.arguments=--server   # server only (UI dev with `npm run dev`)
./mvnw package -DskipTests -Papp-image         # target/dist/TrackHounds/TrackHounds.exe
./mvnw package -DskipTests -Papp-image,win-installer   # + target/dist/TrackHounds-<version>.exe (WiX)
git tag v3.9.2 && git push origin v3.9.2       # CI builds, tries the installer over 3.8.0 and publishes (add the version to docs/WHATS_NEW.md first)
```

Runtime switches: `--server`, `--trackhounds.data-dir=<dir>`, `--trackhounds.port=<port>`,
`--trackhounds.desktop.enabled=false`, `--trackhounds.desktop.window=javafx|browser`,
`--trackhounds.transfer.drives=<folder>` (a folder offered as if it were a flash drive),
`--trackhounds.update.feed=<folder or address>` (asked for the latest release in place of GitHub: GitHub's
answer as `latest.json` with the installer beside it), `--trackhounds.update.current-version=<version>` (the
version the copy takes itself for) and `--trackhounds.update.assume-installed-at=<folder>` (taken for the
folder the copy is installed in), the three for trying the updater (also as system
properties or `TRACKHOUNDS_*` environment variables); `-Dtrackhounds.desktop.capture=<dir>` saves a PNG of
every page from the JavaFX window and quits.

## 5. Known limitations

- **Installing a newer version over 3.9.1 or earlier with an installer older than 3.9.2 deletes the
  data folder**, and so does uninstalling a version up to 3.9.1. The installer of 3.9.2 and later keeps
  it. Hunts lost that way cannot be brought back by the program: the backups were in the same folder.
- After an update from 3.9.0 or 3.9.1 through their own updater, TrackHounds has to be started once by
  hand: their helper looks for the program in the old place.
- Unsigned installer: SmartScreen shows a warning on first run.
- The updater needs an internet connection and a copy that the installer put on the computer. The
  portable folder is sent to the download page. The first version that has the updater (3.9.0) still
  has to be installed by hand.
- An update is not held back while a hunt is open: the question before it warns that a second
  computer needs the same version, and leaves the choice.
- A copy installed in a folder of the user's own whose path has a space in it is updated with the
  installer's pages showing, and the folder has to be chosen there again.
- The application window is a JavaFX WebView and needs no browser. Only if JavaFX cannot start (which
  has not been seen on Windows) does the UI open in Edge or Chrome app mode, or in the default browser,
  where the app is closed from the tray icon.
- Time fields are plain text boxes in every window (there is no time picker): a time is typed as
  `0600` or `06:00` and a badly formed one is reported before the cross is saved.
- One writer at a time (SQLite): fine for a single operator; not designed for several scorers entering
  data at once from different computers.
- Data from version 2 (Docker volume) is not migrated.
- Export lists the drives Windows calls removable (USB sticks, memory cards). An external hard disk
  is not listed; Save somewhere else reaches it.
- Importing a hunt replaces the hunt that is open (which goes to past hunts). The scoring of two
  computers is not merged.
- A hunt file that holds hunting and trailing scores (schema version 5) can be opened by 3.2.1 and
  earlier, which show it without those scores and without a warning. Update before loading it.
- A hunt file this version has opened (schema version 10) is refused by 3.4.0 to 3.7.0 until
  that computer is updated, so a hunt scored by intervals is never shown by blocks there. 3.3.0 and earlier open it without a warning and show it without the
  registration numbers, without the One Day Option marks and without the kept numbers of crosses; a
  cross that holds only such a number is an empty cross there. They also work endurance out at 30
  and 40 percent whatever the hunt has set, so their sheets of a hunt with another percentage are
  wrong. Update before loading it.
- Endurance can be set for days 3 and 4 only, in whole percent. Days 1 and 2 are 10 and 20 percent
  in every hunt.
- Blocks or intervals is one choice for the whole hunt: a hunt cannot score one day or one stake by
  blocks and another by intervals.
- The report options (text size and colours) are kept on the computer they were set on. A backup, a
  past hunt and an exported hunt do not carry them.
- At the Standard text size the longest names take two lines on the sheets with several columns of
  names. Smaller sets them as before.
- A One Day Option is a mark on the dog. Nothing is scored differently for it and nothing holds the
  dog to one day.
- A database that this version has opened (schema version 2 or later) should not go back to an installed 3.0.0.
  Not tried, but by the code the old version would still start and the crosses it saves would have no
  row in `crosses`, so they would be missing from View scores afterwards.
