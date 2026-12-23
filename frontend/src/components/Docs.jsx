import PropTypes from 'prop-types';
import { useEffect, useState } from 'react';
import { LuBug, LuDownload, LuExternalLink, LuFileText, LuFolderOpen, LuLifeBuoy, LuRefreshCw } from 'react-icons/lu';
import { Link } from 'react-router-dom';
import { getAppInfo } from '../config';
import { openExternal } from '../lib/download';
import { fetchLatestRelease } from '../lib/updates';
import { compareVersions } from '../lib/version';
import DataService from '../services/DataService';
import { Button, PageHeader, Panel, PanelBody, PanelHeader, useToast } from './ui';

const RELEASES_URL = 'https://github.com/hctynch/trackhounds/releases/latest';
const ISSUES_URL = 'https://github.com/hctynch/trackhounds/issues';

function ExternalLink({ href, children }) {
  return (
    <a href={href} target="_blank" rel="noopener noreferrer" onClick={(event) => openExternal(event, href)} className="inline-flex items-center gap-1 font-medium text-pine-700 underline-offset-2 hover:underline">
      {children}
      <LuExternalLink size={13} aria-hidden />
    </a>
  );
}

ExternalLink.propTypes = {
  href: PropTypes.string.isRequired,
  children: PropTypes.node,
};

function Code({ children }) {
  return <code className="rounded-sm bg-pine-100 px-1 py-0.5 font-mono text-[13px] text-pine-800">{children}</code>;
}

Code.propTypes = { children: PropTypes.node };

function QuickStartPhase({ title, children }) {
  return (
    <div>
      <p className="mb-1.5 text-small font-semibold text-pine-700">{title}</p>
      <ol className="list-decimal space-y-2 pl-5 text-body">{children}</ol>
    </div>
  );
}

QuickStartPhase.propTypes = { title: PropTypes.string.isRequired, children: PropTypes.node };

function Docs() {
  const toast = useToast();
  const [appInfo, setAppInfo] = useState(null);
  const [update, setUpdate] = useState({ state: 'idle' }); // idle | checking | latest | newer | failed

  // Only on a click: GitHub is asked for the latest release and its tag is compared with this build.
  const checkForUpdates = async () => {
    setUpdate({ state: 'checking' });
    try {
      const latest = await fetchLatestRelease();
      const comparison = compareVersions(latest.version, appInfo?.version);
      if (comparison === null) {
        setUpdate({ state: 'failed', message: `The latest release is ${latest.version}; this version could not be compared with it.` });
      } else if (comparison > 0) {
        setUpdate({ state: 'newer', version: latest.version, url: latest.url });
      } else {
        setUpdate({ state: 'latest', version: latest.version });
      }
    } catch {
      setUpdate({ state: 'failed', message: 'GitHub could not be reached. Check the internet connection and try again.' });
    }
  };

  const openFolder = async (target) => {
    const result = await DataService.openFolder(target);
    if (result?.message && !result.opened) toast.error(result.message);
  };

  useEffect(() => {
    let cancelled = false;
    getAppInfo().then((info) => {
      if (!cancelled) setAppInfo(info);
    });
    return () => {
      cancelled = true;
    };
  }, []);

  const dataDir = appInfo?.dataDir || '%LOCALAPPDATA%\\TrackHounds';

  return (
    <>
      <PageHeader
        title="Docs and help"
        description="A quick start for running a hunt, how scoring works, where the data lives, and what to do when something goes wrong."
        meta={appInfo ? <span className="text-small text-ink-muted">Version {appInfo.version}</span> : null}
      />

      <div className="grid gap-6 xl:grid-cols-[minmax(0,3fr)_minmax(0,2fr)]">
        <div className="flex flex-col gap-6">
          <Panel>
            <PanelHeader title="Quick start" description="The whole hunt in order. The Home page checklist tracks the setup steps." />
            <PanelBody className="space-y-5">
              <QuickStartPhase title="Before the hunt">
                <li>
                  <span className="font-medium">Create the hunt</span> from Home: title, dates, city and state, president and Master of Hounds, number of days (1 to 4), the time scoring (blocks or intervals, and the minutes), first-dog points, point step, standard or pack scoring, the endurance percentage of days 3 and 4 (normally 30 and 40), and stake. Under Stakes by number, a dog&apos;s number can give its stake: by number ranges, or by evens and odds, where the even numbers are one stake and the odd numbers the other (0 and 00 are two dogs, and both are even).
                </li>
                <li>
                  <span className="font-medium">Add the judges</span> with their numbers. The member PIN is only a reference. The Judge list under Reports prints the judges on their own.
                </li>
                <li>
                  <span className="font-medium">Register the dogs</span> on Add dogs. Type them in rows (arrow keys move between cells, sire and dam suggest names already typed) or use Import CSV with the columns <Code>number, name, stake, sire, dam, owner, owner town, owner state, registration number, one day option</Code> (the last four are optional). Leading zeros count: 0 and 00 are different dogs. The registration number is the dog&apos;s number with another organization, letters and digits as that organization writes it; leave it empty when the hunt does not use them. Where dogs have one it is shown in the dog list and printed on the Grand total points sheet. Tick One Day Option, the box at the end of the row, for a dog entered that way: every sheet that prints the dog says so beside it, and the scoring is not changed by it. The Dog list under Reports prints the dogs entered with number, name, sire, dam and owner.
                </li>
              </QuickStartPhase>
              <QuickStartPhase title="Each day">
                <li>
                  <span className="font-medium">Set the start time</span> with the first cross of the day on Enter scores. In a hunt scored by blocks, every later cross that day falls into a block counted from it.
                </li>
                <li>
                  <span className="font-medium">Enter each cross</span>: day, cross time, judge, then the dogs in crossing order. Times can be typed without the colon (<Code>0600</Code>, <Code>1300</Code>). Enter moves to the next box: from the time to the judge, then down the dog numbers; on an empty dog row it moves to Save cross, and Enter there saves. Points fill in from the hunt&apos;s scoring and can be typed over. A dog number that is not registered can be registered on the spot or skipped, and the other dogs keep their places. A skipped number gets no points, but it stays with the cross: the{' '}
                  <Link to="/judges/all" className="font-medium text-pine-700 hover:underline">
                    Judges
                  </Link>{' '}
                  page shows the cross next to its judge until it is corrected. The crosses typed in last are listed under the form.
                </li>
                <li>
                  <span className="font-medium">Enter the hunting and trailing scores</span> on{' '}
                  <Link to="/score-entry/hunting-trailing" className="font-medium text-pine-700 hover:underline">
                    Hunting and trailing
                  </Link>
                  : choose Hunting or Trailing and the day, then type the time, the judge, the dog and the points. Each is a single score for one dog; Enter moves from box to box and saves from the points, and the judge is kept for the next one. The scores of the chosen day are listed beside the form, the last one entered on top, where each can be corrected or deleted.
                </li>
                <li>
                  <span className="font-medium">Scratch</span> any dog withdrawn from the hunt on the scratch sheet, with the day, time, judge and reason.
                </li>
                <li>
                  <span className="font-medium">Print Daily speed and drive</span> from Reports at the end of the day. Home shows the standings as scores come in.
                </li>
              </QuickStartPhase>
              <QuickStartPhase title="End of the hunt">
                <li>
                  <span className="font-medium">Enter the special awards</span> on the <Link to="/awards" className="font-medium text-pine-700 hover:underline">Awards</Link> page: the name of the award and the number of the dog that won it. Best Mouth, Classiest Hound and, from the bench show, Best in Show and Best Opposite Sex are one click each; any other name can be typed.
                </li>
                <li>
                  <span className="font-medium">Print the final sheets</span>: Hunt summary (one page with the hunt details, settings, entries, placings, special awards and scratches), Grand total points (the final placings, top 40 unless changed, with the special awards and the judges underneath; it prints landscape), Daily score sheet (every dog with hunting, trailing, speed and drive and endurance for each day, the grand total and the scratch; a scratched dog keeps its scores and totals on this sheet, with the scratch beside them; it prints landscape), Overall speed and drive, Special awards, Scratches and Judge summary. Daily speed and drive ranks one day by speed and drive only; empty its number of dogs to list every dog. The report builder has an Awards column, a Registration no. column and a One Day Option column for your own sheets, says for each sheet whether the page is turned sideways, and can set a sheet in boxes: a box around every cell, or around the place only.
                </li>
                <li>
                  <span className="font-medium">Set how the sheets look</span> with{' '}
                  <Link to="/reports/options" className="font-medium text-pine-700 hover:underline">
                    Report options
                  </Link>{' '}
                  on the Reports page: the size of the text (Smaller, Standard or Larger) and the colours of the headings, one for the sheet and one each for Hunting, Trailing, Speed and drive and Endurance. Pick a colour from the row or type the code of your own; a sample sheet shows the result before it is saved. The options are kept with the application, so they stay when a new hunt is started.
                </li>
                <li>
                  <span className="font-medium">Save a backup</span> on the <Link to="/data" className="font-medium text-pine-700 hover:underline">Backups</Link> page at the end of each day. The same page keeps finished hunts as past hunts, so a hunt can be opened again later.
                </li>
                <li>
                  <span className="font-medium">Take the hunt to another computer</span> on a flash drive. Plug the drive in and choose Export hunt on Home (or Export this hunt on Backups): the drive is listed, and one click saves the whole hunt onto it as one file. On the other computer, plug the drive in and choose Import a hunt, on Home when no hunt is open yet and otherwise on Backups: the file is listed with what is in it, and one click opens it. The hunt that was open there is saved to past hunts first.
                </li>
                <li>
                  <span className="font-medium">Start the next hunt</span> with New hunt on Home. It clears the dogs, judges, scores and scratches of the current one, so print first. Report options and your own sheets stay.
                </li>
              </QuickStartPhase>
            </PanelBody>
          </Panel>

          <Panel>
            <PanelHeader title="Fixing mistakes" />
            <PanelBody>
              <dl className="grid gap-x-6 gap-y-3 text-body sm:grid-cols-[auto_1fr]">
                <dt className="font-medium">A wrong cross</dt>
                <dd className="text-ink-muted">
                  View scores lists the crosses of one day with their dogs, 50 to a page, and opens on the latest day scored; choose the day, or type the dog or judge number, to find the cross. Choose Edit on the cross to correct its day, time, judge, dogs or points; to take one dog out, empty its row. Delete removes the whole cross. Every dog&apos;s points are recalculated.
                </dd>
                <dt className="font-medium">A dog number nobody knows</dt>
                <dd className="text-ink-muted">
                  A number in a cross that is not registered and was skipped has no points. The Judges page lists these crosses next to each judge, and Reports has the sheet Unregistered dogs in crosses to print and go through with them: the number, its place, and the cross as it was entered with that number in brackets. When the judge has said which dog it was, open the cross from the Judges page and type the right number over it, register the dog, or empty the row if no dog was there; then save. The dog gets the points of its place and the cross leaves the list. Registering the dog elsewhere does not score it: the cross has to be opened and saved once.
                </dd>
                <dt className="font-medium">A wrong hunting or trailing score</dt>
                <dd className="text-ink-muted">
                  On Hunting and trailing, find the score in the list of its day (type the dog number in the search) and use the pencil to correct any part of it, also whether it is hunting or trailing, or the bin to delete it. The dog&apos;s total is recalculated.
                </dd>
                <dt className="font-medium">A wrong start time</dt>
                <dd className="text-ink-muted">Use Change start time on Enter scores. By blocks, the day&apos;s crosses are sorted into blocks again from the new time. By intervals the start time does not decide which crosses count, so only the time changes.</dd>
                <dt className="font-medium">A wrong dog number</dt>
                <dd className="text-ink-muted">Open the dog from All dogs and change its number. Its scores and scratches move with it.</dd>
                <dt className="font-medium">Scratched by mistake</dt>
                <dd className="text-ink-muted">Remove the scratch on the scratch sheet. The dog gets its totals and its place back, unless another scratch remains.</dd>
                <dt className="font-medium">A hunt file that will not open</dt>
                <dd className="text-ink-muted">
                  When Import a hunt says the file was written by a newer version of TrackHounds, update this computer (Check for updates on this page) and import it again. A file that is called an older copy holds fewer scores than the same hunt open here: check which computer was scored on last before opening it. Whatever is replaced is in past hunts on the Backups page.
                </dd>
                <dt className="font-medium">Wrong number ranges</dt>
                <dd className="text-ink-muted">
                  Edit hunt on Home and correct the ranges. Every registered dog takes the stake of its number, and in a dual stake the crosses already saved are scored again on the right ladders. Before anything is saved you are shown which dogs move and which crosses change, and a backup named &quot;before stake change&quot; is written. Points a judge typed in by hand stay as typed; they are listed afterwards with a link to each cross. The same happens when the stake of the hunt itself is changed, and when the hunt goes from number ranges to evens and odds or back.
                </dd>
                <dt className="font-medium">Other wrong hunt settings</dt>
                <dd className="text-ink-muted">Edit hunt on Home. The first-dog points, point step and scoring method apply to crosses entered from then on; crosses already saved keep their points. The time scoring is different: going from blocks to intervals or back, or changing the minutes, scores every day of the hunt again. The crosses keep their points and which of them count is decided again; the page shows what changes first, and a backup is saved before anything is rewritten. The endurance percentage of day 3 or 4 is different too: changing it adds the total of every dog up again, and the crosses stay as they were entered.</dd>
              </dl>
            </PanelBody>
          </Panel>

          <Panel>
            <PanelHeader title="How scoring works" />
            <PanelBody className="space-y-3 text-body">
              <p>
                Each cross awards the first dog the first-dog points and every following dog the point step less (normally 5 points), down to zero. With pack scoring, chosen when the hunt is created, the points stop at the hunt&apos;s minimum instead and every dog after that also receives it: 35, 30, 25, 20, 15, 15, 15. Separately, the hunt scores the times of the crosses in one of two ways, chosen when it is created. By blocks, each day is cut into blocks of the hunt&apos;s minutes from its start time (with 5 minutes and a start at 7:00: 7:00 to 7:04, 7:05 to 7:09, and so on), and a dog keeps its highest cross in each block; of two equal ones, the later. By intervals, a dog keeps one cross in any stretch of those minutes, wherever it falls: a cross kept at 7:07 is the only one kept from 7:03 to 7:11. The program keeps the crosses that give the dog its highest total for the day, which can mean dropping a high cross for two lower ones either side of it: with 35 at 7:07, 20 at 7:04 and 20 at 7:10, the two of 20 are kept. Blocks never give a dog less than intervals do. The Scores page says of every cross that does not count which block it lost, or which kept crosses it is too close to. A scratched dog keeps what it scored each day and stays in that day&apos;s ranking, but it stands on 0 for the hunt and is not placed in the final standings. The Daily score sheet and All dogs, all days still print what the dog earned, with the scratch beside it.
              </p>
              <p>
                Daily standings show speed and drive (the counted points for the day) and endurance, which adds a share of the day&apos;s speed and drive: 10% on day 1, 20% on day 2, and on days 3 and 4 the percentage the hunt sets, 30% and 40% unless it was changed when the hunt was created or on Edit hunt. Nothing is rounded: 455 on day 1 earns 45.5, and 35 at 25% earns 8.75. Hunting and trailing are single scores a judge gives one dog: every one counts in full, whatever its time, and endurance is not taken on them. The grand total adds every day together: speed and drive, endurance, hunting and trailing. Dogs with the same score are placed by their last crossing: the dog that crossed later wins the tie, whether or not that crossing counted, and in the same last crossing the dog that crossed ahead is placed higher.
              </p>
              <p>In a dual stake, all-age and derby dogs are scored as two separate crosses even when they cross together.</p>
            </PanelBody>
          </Panel>

          <Panel>
            <PanelHeader title="Troubleshooting" />
            <PanelBody className="space-y-5">
              <div>
                <p className="flex items-center gap-2 font-medium">
                  <LuBug size={16} className="text-ink-muted" aria-hidden />
                  The window did not open
                </p>
                <ul className="mt-1.5 list-disc space-y-1 pl-5 text-small text-ink-muted">
                  <li>Right-click the TrackHounds icon in the system tray (next to the clock) and choose Open TrackHounds.</li>
                  <li>TrackHounds has its own window. If that window cannot open, the page is shown with Microsoft Edge or, without Edge, in the default browser; the tray icon then closes TrackHounds.</li>
                  <li>Any browser on this computer can open the address shown under This installation.</li>
                </ul>
              </div>
              <div>
                <p className="flex items-center gap-2 font-medium">
                  <LuBug size={16} className="text-ink-muted" aria-hidden />
                  TrackHounds does not start
                </p>
                <ul className="mt-1.5 list-disc space-y-1 pl-5 text-small text-ink-muted">
                  <li>If it is already running, starting it again opens another window on the running copy.</li>
                  <li>
                    Check the newest file in the <Code>logs</Code> folder inside the data folder and attach it when reporting a problem.
                  </li>
                  <li>Running the installer again repairs the installation and keeps your data.</li>
                </ul>
              </div>
              <div>
                <p className="flex items-center gap-2 font-medium">
                  <LuBug size={16} className="text-ink-muted" aria-hidden />
                  Starting over with an empty database
                </p>
                <p className="mt-1.5 text-small text-ink-muted">
                  Close TrackHounds, then rename or delete <Code>trackhounds.db</Code> in the data folder. An empty database is created on the next start. Creating a new hunt inside the application has the same effect for hunt data.
                </p>
              </div>
            </PanelBody>
          </Panel>
        </div>

        <div className="flex flex-col gap-6">
          <Panel>
            <PanelHeader title="This installation" />
            <PanelBody className="space-y-4">
              <dl className="grid grid-cols-[auto_1fr] gap-x-4 gap-y-2 text-small">
                <dt className="text-ink-muted">Version</dt>
                <dd className="font-medium">{appInfo?.version ?? 'Loading'}</dd>
                <dt className="text-ink-muted">Address</dt>
                <dd className="font-medium tabular">{typeof window !== 'undefined' ? window.location.origin : ''}</dd>
                <dt className="text-ink-muted">Data folder</dt>
                <dd className="break-all font-mono text-[13px]">{dataDir}</dd>
              </dl>
              {appInfo?.canOpenFolders && (
                <div className="flex flex-wrap gap-2">
                  <Button size="sm" icon={LuFolderOpen} onClick={() => openFolder('data')}>
                    Open data folder
                  </Button>
                  <Button size="sm" icon={LuFileText} onClick={() => openFolder('log')}>
                    Show log file
                  </Button>
                </div>
              )}
              <div className="flex gap-3 rounded-md bg-brass-100 px-3.5 py-3 text-small text-brass-700">
                <LuFolderOpen size={18} className="mt-px shrink-0" aria-hidden />
                <div>
                  <p className="font-medium">Back up without closing TrackHounds</p>
                  <p className="mt-0.5">
                    All hunt data lives in <Code>trackhounds.db</Code> inside the data folder. The <Link to="/data" className="font-medium underline">Backups</Link> page saves and restores copies while TrackHounds runs, exports a hunt to a flash drive, imports one from it, and keeps past hunts.
                  </p>
                </div>
              </div>
            </PanelBody>
          </Panel>

          <Panel>
            <PanelHeader title="Installing and updating" />
            <PanelBody className="space-y-4 text-small">
              <div className="flex gap-3">
                <LuDownload size={18} className="mt-px shrink-0 text-ink-muted" aria-hidden />
                <div>
                  <p className="font-medium text-ink">Install</p>
                  <p className="mt-0.5 text-ink-muted">
                    Download <Code>TrackHounds-&lt;version&gt;.exe</Code> from the <ExternalLink href={RELEASES_URL}>latest release</ExternalLink> and run it. Windows may warn that the publisher is unknown: choose More info, then Run anyway. Nothing else is needed, not Docker, Java or an internet connection.
                  </p>
                </div>
              </div>
              <div className="flex gap-3">
                <LuRefreshCw size={18} className="mt-px shrink-0 text-ink-muted" aria-hidden />
                <div>
                  <p className="font-medium text-ink">Update</p>
                  <p className="mt-0.5 text-ink-muted">
                    Run the newer installer over the existing installation. Your data is kept. TrackHounds never checks for updates on its own; the button below asks GitHub only when you click it.
                  </p>
                  <div className="mt-2 flex flex-wrap items-center gap-3">
                    <Button size="sm" icon={LuRefreshCw} loading={update.state === 'checking'} disabled={!appInfo} onClick={checkForUpdates}>
                      Check for updates
                    </Button>
                    {update.state === 'latest' && <span className="text-success-700">This is the latest version ({update.version}).</span>}
                    {update.state === 'newer' && (
                      <span className="text-ink">
                        Version {update.version} is available. <ExternalLink href={update.url}>Open the download page</ExternalLink>
                      </span>
                    )}
                    {update.state === 'failed' && <span className="text-warning-700">{update.message}</span>}
                  </div>
                </div>
              </div>
            </PanelBody>
          </Panel>

          <Panel>
            <PanelHeader title="Support" />
            <PanelBody className="space-y-3 text-small">
              <div className="flex gap-3">
                <LuLifeBuoy size={18} className="mt-px shrink-0 text-ink-muted" aria-hidden />
                <p className="text-ink-muted">
                  Report a problem or ask for a feature on the <ExternalLink href={ISSUES_URL}>issues page</ExternalLink>, or email{' '}
                  <a href="mailto:tynchhunt@gmail.com" className="font-medium text-pine-700 hover:underline">
                    tynchhunt@gmail.com
                  </a>
                  .
                </p>
              </div>
            </PanelBody>
          </Panel>
        </div>
      </div>
    </>
  );
}

export default Docs;
