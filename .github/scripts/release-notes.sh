#!/usr/bin/env bash
# Writes the notes of a release to standard output: what is new (the list under "## <version>" in
# docs/WHATS_NEW.md, left out when there is none) and how to download. Used by the release workflow
# and runnable locally:  .github/scripts/release-notes.sh 3.9.0
#
# TrackHounds reads the list under the heading "What is new" for its notice about a new version
# (UpdateService.highlights), so that heading keeps its words.
set -euo pipefail

VERSION="${1:?the version, such as 3.9.0}"
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"

# The lines between "## <version>" and the next "## " heading, without the blank lines around them.
NEW="$(awk -v version="$VERSION" '{ sub(/\r$/, "") } /^## / { inside = ($2 == version); next } inside' "$ROOT/docs/WHATS_NEW.md" | sed -e '/./,$!d')"

echo "## TrackHounds $VERSION"
echo
if [ -n "$NEW" ]; then
  echo "### What is new"
  echo
  echo "$NEW"
  echo
fi
sed "s/@VERSION@/$VERSION/g" <<'EOF'
## [User Guide](https://github.com/hctynch/trackhounds/blob/main/README.md)

### Download Instructions (Windows)

- **Already installed?** TrackHounds 3.9.2 and later update themselves: Home says when a new version is out,
  and **Docs and help → Check for updates** asks at any time.
- **Installer**: download `TrackHounds-@VERSION@.exe` and run it, over an older TrackHounds if there is one.
  Windows SmartScreen may warn that the publisher is unknown: click *More info* then *Run anyway*.
  The installer replaces the program and keeps your data.
- **Coming from 3.9.1 or earlier?** Run this installer over it. Do **not** uninstall the old version first:
  uninstalling a version up to 3.9.1 removes its data folder with the hunt, the backups and the past hunts.
- **Portable**: download `TrackHounds-@VERSION@-win-portable.zip`,
  extract it anywhere and run `TrackHounds\TrackHounds.exe`.

No Docker or Java is required, and no internet connection to run a hunt. Data is stored in `%LOCALAPPDATA%\TrackHounds`.
EOF
