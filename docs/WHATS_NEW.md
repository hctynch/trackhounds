# What is new

What changed for the people who use TrackHounds, release by release, the newest first.

When a release is built, the list under its version here goes into the release's notes on GitHub,
under the heading "What is new". TrackHounds shows that list in its notice about a new version. So
before a tag is pushed, add `## <version>` and a short list in plain words: what somebody at the
score table can now do, not how it was built.

## 3.9.3

- Nothing changes at the score table. This version is here to try the updater on an installed 3.9.2: the notice, the download, the install, and TrackHounds coming back by itself.

## 3.9.2

- **Installing a new version no longer deletes the hunt.** Every version up to 3.9.1 was installed into the folder that also holds the data, and a newer installer run over it removed that folder with everything in it: the database, the backups and the past hunts. From 3.9.2 the program has a folder of its own, and its installer leaves what an older version has in its folder. Run the 3.9.2 installer over the old version. Do not uninstall the old version first: that still removes its data.
- The updater of 3.9.0 and 3.9.1 could not install anything (the installer ended with code 1603). With this version it can. After updating from 3.9.0 or 3.9.1, start TrackHounds once yourself from its shortcut; from 3.9.2 on it starts again by itself.
- To be on the safe side before installing over 3.9.1 or earlier, copy the folder `%LOCALAPPDATA%\TrackHounds` somewhere else first.

## 3.9.1

- Nothing changes at the score table. This version is here so that TrackHounds 3.9.0 has an update to find: it is the first version to arrive through the updater.

## 3.9.0

- **Updates from inside TrackHounds.** When a newer version is out, Home says so. One click downloads it and another installs it: TrackHounds saves a backup, closes, installs the new version and starts again.
- TrackHounds now asks GitHub once, when it starts, whether there is a newer version. Nothing about the hunt or the computer is sent, and without internet nothing happens. It can be switched off under Docs and help.

## 3.8.0

- **Blocks or intervals.** A hunt can score its times by blocks, as before, or by intervals, where a dog keeps one score in any stretch of the interval's minutes. It is a setting of the hunt called Time scoring.

## 3.7.0

- **Stakes by evens and odds**, beside the number ranges.
- A new hunt starts without the judges of the hunt before.
- A scratched dog keeps its scores on the Daily score sheet, with the note that it is scratched.
- **Report options**: the size of the text and the colours of the headings of the printed sheets.

## 3.6.0

- The endurance percentage of days 3 and 4 is a setting of the hunt.

## 3.5.0

- An optional **registration number** for each dog, shown in the dog list and on Grand total points.
- A cross with a number that is not registered is kept and shown to its judge on the Judges page.
- A **Judge list** and a **Dog list** without scores, Grand total points in landscape, and the **One Day Option** mark on dogs.
