# Sample data for testing

Files here are for trying TrackHounds with realistic data. Nothing in the application depends on them.
Every name in them is made up.

| File                    | What it is                                                                                                                         |
| ----------------------- | ---------------------------------------------------------------------------------------------------------------------------------- |
| `sample-hunt.db`        | A complete hunt file, written by TrackHounds 3.2.0: "Piedmont Spring Trial", scored on all three days. Not kept in the repository (`*.db` is ignored): make it with the script below. |
| `make-sample-hunt.mjs`  | The script that builds `sample-hunt.db` through the application's own API.                                                          |
| `club-daily-sheet.json` | A saved report layout for the report builder: day placings with owner and stake, top 15, asking for the day and stake when opened.   |

## What is in the hunt

- An all age hunt of three days with pack scoring (35 down to 15), a ten minute scoring interval, and
  the president, master of hounds, city and state filled in. Every day starts at 06:30.
- 48 dogs from 12 owners, each with sire, dam and the owner's town and state; 8 judges.
- 688 crosses, between 228 and 232 a day, of two to eight dogs. Every dog still in the hunt scores on
  every day.
- **45 dogs are placed**, so **Grand total points** stops at 40 and can be opened up to all of them.
  Over half of the totals carry a half point.
- **Three scratches**: dog 54 on day 1 at 08:10 (injured, after a few crosses), dog 115 before the start
  of day 2 (withdrawn by owner), and dog 180 on day 3 at 09:40 (not found). They keep their daily scores
  and stand on 0 for the hunt.
- **Three special awards**: Best Mouth (27), Classiest Hound (97) and Sportsmanship (154).
- **A tie to try the tie-break on, dogs 301 and 302.** Both score 390 on every day and finish on 1404.
  On days 1 and 2 their last crossing is the same cross, at 10:22, with 302 ahead: 302 is placed first.
  On day 3 dog 301 crosses once more at 10:26, in the same scoring interval, for fewer points than it
  already has there, so the cross does not count. It is still 301's last crossing, so 301 is placed
  first on day 3 and in the final standings (places 29 and 30).

## Loading the hunt

The file is the same kind of file the Backups page writes, so it loads the same way:

1. Open TrackHounds → **Backups** → **Import a hunt file** and pick `sample-hunt.db`. It appears under **Past hunts**.
2. Press **Open** on it. The hunt you had open, if any, is saved to past hunts first.

Or restore it directly with **Choose a file to restore** on the same page (a safety copy of the current data is taken first).

Load it with TrackHounds 3.2.0 or later. An older version opens the file too, without a warning, but
shows it by its own rules (3.1.0 drops the half points and keeps the scratched dogs in the standings),
so it is no use for checking the current sheets.

## Loading the report layout

Copy `club-daily-sheet.json` into the `reports` folder inside the data folder (`%LOCALAPPDATA%\TrackHounds\reports\`, created when the first custom report is saved) and reopen Reports. It shows under **Custom reports**.

## Remaking the sample

Start the application as a server on an empty folder, then run the script against it. The same hunt
comes out on every run; the second argument is the number of days (2 to 6).

```bash
java -jar trackhounds/target/trackhounds-3.0.0.jar --server --trackhounds.port=8097 --trackhounds.data-dir=/tmp/sample-data
node docs/samples/make-sample-hunt.mjs http://127.0.0.1:8097 3 docs/samples/sample-hunt.db
```

Remake it after a release that changes the database, so the file carries the current layout. Any backup
written by the Backups page can replace it.
