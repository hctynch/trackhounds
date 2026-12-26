import PropTypes from 'prop-types';
import { useState } from 'react';
import { LuCircleCheck, LuDownload, LuRefreshCw, LuRotateCw, LuTriangleAlert } from 'react-icons/lu';
import { useHunt } from '../hooks/useHunt';
import { useUpdate } from '../hooks/useUpdate';
import { Alert, Button, Dialog, ExternalLink, Panel, useToast } from './ui';

const megabytes = (bytes) => `${Math.max(1, Math.round((bytes || 0) / (1024 * 1024)))} MB`;

/** Open a page outside the application: through the window's bridge, or in a new tab of a browser. */
function openPage(url) {
  const desktop = typeof window !== 'undefined' ? window.trackhoundsWindow : undefined;
  if (desktop && typeof desktop.openExternal === 'function') {
    desktop.openExternal(url);
  } else {
    window.open(url, '_blank', 'noopener');
  }
}

/** Why a copy that the installer did not put there gets its new version from the download page. */
function whyNotHere(whyNot) {
  return whyNot === 'portable'
    ? 'This copy runs from a portable folder and not from an installation, so the new version comes from the download page.'
    : 'This copy was not put here by the installer, so the new version comes from the download page.';
}

/**
 * The question before an update is installed: what will happen, and what it means while a hunt is
 * open. Once the answer is yes the dialog stays until TrackHounds closes.
 */
function InstallDialog({ open, onClose }) {
  const { status, install } = useUpdate();
  const { hunt } = useHunt();
  const toast = useToast();
  const [starting, setStarting] = useState(false);
  const version = status?.release?.version;
  const closing = status?.state === 'installing';

  const start = async () => {
    setStarting(true);
    const answer = await install();
    setStarting(false);
    if (!answer || answer.state !== 'installing') {
      toast.error(answer?.message || 'The installer could not be started. Nothing was changed.');
      onClose();
    }
  };

  return (
    <Dialog
      open={open}
      onClose={() => {
        if (!starting && !closing) onClose();
      }}
      title={closing ? `Closing to install version ${version}` : `Install version ${version}?`}
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={starting || closing}>
            Not now
          </Button>
          <Button variant="primary" icon={LuRotateCw} onClick={start} loading={starting || closing}>
            Install and restart
          </Button>
        </>
      }
    >
      <div className="space-y-3 text-body text-ink-muted">
        {closing ? (
          <p>TrackHounds is closing. A small window shows the installer at work, and TrackHounds starts again by itself when it is done.</p>
        ) : (
          <>
            <p>
              TrackHounds saves a backup, closes, installs version {version} and starts again. It takes a minute or two, and a small window shows the installer at
              work. Wait until TrackHounds is back before going on.
            </p>
            {hunt && (
              <Alert tone="warning" title={`A hunt is open: ${hunt.title}`}>
                A computer that takes this hunt over by flash drive needs version {version} too: an older version refuses a hunt file that a newer one has
                opened. Update that computer as well, or install after the hunt.
              </Alert>
            )}
            {status?.installMode === 'PAGES' && (
              <Alert tone="info" title="The installer will show its pages">
                This copy is in a folder of its own, {status.installFolder}. Choose that same folder when the installer asks where to install.
              </Alert>
            )}
          </>
        )}
      </div>
    </Dialog>
  );
}

InstallDialog.propTypes = {
  open: PropTypes.bool.isRequired,
  onClose: PropTypes.func.isRequired,
};

/** How far the download is, as a bar and in megabytes. */
function Progress({ received, total }) {
  const percent = total > 0 ? Math.min(100, Math.round((received / total) * 100)) : 0;
  return (
    <div className="mt-2 max-w-md">
      <div className="h-2 overflow-hidden rounded-full bg-pine-100" role="progressbar" aria-valuemin={0} aria-valuemax={100} aria-valuenow={percent}>
        <div className="h-full rounded-full bg-pine-600 transition-[width] duration-300" style={{ width: `${percent}%` }} />
      </div>
      <p className="mt-1 text-small tabular text-ink-muted">
        {megabytes(received)} of {megabytes(total)}
      </p>
    </div>
  );
}

Progress.propTypes = {
  received: PropTypes.number.isRequired,
  total: PropTypes.number.isRequired,
};

/**
 * A newer version and what can be done about it: download, stop, install. Shown on Home as a
 * notice and on the Docs page under Check for updates. `onLater` adds the Later button.
 */
function UpdateOffer({ onLater }) {
  const { status, download, cancel } = useUpdate();
  const toast = useToast();
  const [asking, setAsking] = useState(false);
  const [working, setWorking] = useState(false);
  const { state, release, problem, currentVersion, canInstall, whyNot, downloadPage } = status;
  const version = release?.version;
  const downloadProblem = problem?.stage === 'download' ? problem.message : null;
  const here = canInstall && release?.installer;

  const run = async (action, fallback) => {
    setWorking(true);
    const answer = await action();
    setWorking(false);
    if (!answer || !('state' in answer)) toast.error(answer?.message || fallback);
  };

  let title;
  let body;
  let actions;
  if (state === 'downloading') {
    title = `Downloading version ${version}`;
    body = (
      <>
        <Progress received={status.download?.received ?? 0} total={status.download?.total ?? release?.size ?? 0} />
        <p className="mt-1 text-small text-ink-muted">You can go on working. Nothing is installed until you say so.</p>
      </>
    );
    actions = (
      <Button size="sm" onClick={() => run(cancel, 'The download could not be stopped.')} disabled={working}>
        Stop
      </Button>
    );
  } else if (state === 'ready' || state === 'installing') {
    title = state === 'installing' ? `Closing to install version ${version}` : `Version ${version} is ready to install`;
    body = (
      <p className="mt-0.5 text-small text-ink-muted">
        {state === 'installing'
          ? 'TrackHounds starts again by itself when the installer is done.'
          : 'Installing saves a backup, closes TrackHounds, installs the new version and starts it again. It takes a minute or two.'}
      </p>
    );
    actions = (
      <>
        {onLater && state === 'ready' && (
          <Button size="sm" variant="ghost" onClick={onLater}>
            Later
          </Button>
        )}
        <Button size="sm" variant="primary" icon={LuRotateCw} onClick={() => setAsking(true)} loading={state === 'installing'}>
          Install and restart
        </Button>
      </>
    );
  } else {
    title = `Version ${version} is available`;
    body = (
      <>
        <p className="mt-0.5 text-small text-ink-muted">
          This is version {currentVersion}.{here ? ` The download is about ${megabytes(release.size)}.` : ` ${whyNotHere(whyNot)}`}
        </p>
        {release?.highlights?.length > 0 && (
          <ul className="mt-2 list-disc space-y-0.5 pl-5 text-small text-ink">
            {release.highlights.map((line) => (
              <li key={line}>{line}</li>
            ))}
          </ul>
        )}
        {release?.url && (
          <p className="mt-2 text-small">
            <ExternalLink href={release.url}>What is new in version {version}</ExternalLink>
          </p>
        )}
        {downloadProblem && (
          <p className="mt-2 flex gap-2 text-small text-warning-700">
            <LuTriangleAlert size={16} className="mt-px shrink-0" aria-hidden />
            <span>{downloadProblem}</span>
          </p>
        )}
      </>
    );
    actions = (
      <>
        {onLater && (
          <Button size="sm" variant="ghost" onClick={onLater}>
            Later
          </Button>
        )}
        {here ? (
          <Button size="sm" variant="primary" icon={LuDownload} onClick={() => run(download, 'The download could not be started.')} loading={working}>
            {downloadProblem ? 'Download again' : 'Download update'}
          </Button>
        ) : (
          <Button size="sm" variant="primary" icon={LuDownload} onClick={() => openPage(release?.url || downloadPage)}>
            Open the download page
          </Button>
        )}
      </>
    );
  }

  return (
    <>
      <div className="flex flex-wrap items-start justify-between gap-x-6 gap-y-3">
        <div className="min-w-0 flex-1">
          <p className="text-heading font-semibold text-ink">{title}</p>
          {body}
        </div>
        <div className="flex shrink-0 items-center gap-2">{actions}</div>
      </div>
      <InstallDialog open={asking} onClose={() => setAsking(false)} />
    </>
  );
}

UpdateOffer.propTypes = {
  onLater: PropTypes.func,
};

const OFFERED = ['available', 'downloading', 'ready', 'installing'];

/**
 * The notice on Home: what came of the last update, and a newer version when there is one.
 * Later puts the offer away until TrackHounds is started again; a download that is running and
 * the note about the last update are shown regardless.
 */
export function UpdateNotice() {
  const { status, later, acknowledge } = useUpdate();
  if (!status) return null;
  const { state, result, later: putAway, downloadPage } = status;
  const offered = OFFERED.includes(state) && status.release && (!putAway || state === 'downloading' || state === 'installing');
  if (!result && !offered) return null;

  return (
    <div className="mb-6 flex flex-col gap-3">
      {result && (
        <Alert tone={result.outcome === 'updated' ? 'success' : 'warning'} title={result.outcome === 'updated' ? `TrackHounds is now version ${result.version}` : `Version ${result.version} was not installed`}>
          <div className="flex flex-wrap items-start justify-between gap-x-6 gap-y-2">
            <p className="min-w-0 flex-1">
              {result.outcome === 'updated' ? (
                <>The update from version {result.from} is installed. The database was backed up before it; the copy is on the Backups page.</>
              ) : (
                <>
                  {result.message} TrackHounds is still version {result.from} and nothing was lost. Try again, or install it by hand from the{' '}
                  <ExternalLink href={downloadPage}>download page</ExternalLink>.
                </>
              )}
            </p>
            <Button size="sm" onClick={acknowledge}>
              OK
            </Button>
          </div>
        </Alert>
      )}
      {offered && (
        <Panel className="px-5 py-4" aria-label="A new version of TrackHounds">
          <div className="flex gap-3.5">
            <span className="mt-0.5 flex size-9 shrink-0 items-center justify-center rounded-md bg-pine-100 text-pine-700">
              {state === 'ready' ? <LuCircleCheck size={18} aria-hidden /> : <LuDownload size={18} aria-hidden />}
            </span>
            <div className="min-w-0 flex-1">
              <UpdateOffer onLater={later} />
            </div>
          </div>
        </Panel>
      )}
    </div>
  );
}

/**
 * The updater on the Docs page: Check for updates, what it found, and the switch for the look at
 * start-up.
 */
export function UpdatePanel() {
  const { status, checking, check, setCheckAtStart } = useUpdate();
  const toast = useToast();
  const state = status?.state;
  const release = status?.release;
  const atWork = state === 'downloading' || state === 'installing';
  const checkProblem = status?.problem?.stage === 'check' ? status.problem.message : null;

  const toggle = async (event) => {
    const answer = await setCheckAtStart(event.target.checked);
    if (!answer || !('state' in answer)) toast.error(answer?.message || 'The setting could not be saved.');
  };

  return (
    <div className="mt-2 space-y-3">
      <div className="flex flex-wrap items-center gap-3">
        <Button size="sm" icon={LuRefreshCw} loading={checking} disabled={!status || atWork} onClick={check}>
          Check for updates
        </Button>
        {!checking && state === 'current' && release && (
          <span className="text-success-700">
            {release.version === status.currentVersion
              ? `This is the latest version (${status.currentVersion}).`
              : `This is version ${status.currentVersion}; the latest release is ${release.version}.`}
          </span>
        )}
        {!checking && checkProblem && <span className="text-warning-700">{checkProblem}</span>}
      </div>
      {status && OFFERED.includes(state) && release && (
        <div className="rounded-md border border-line bg-sunken px-3.5 py-3">
          <UpdateOffer />
        </div>
      )}
      <label className="flex items-start gap-2 text-ink">
        <input
          type="checkbox"
          className="mt-0.5 size-4 cursor-pointer accent-pine-700"
          checked={status?.checkAtStart ?? true}
          disabled={!status}
          onChange={toggle}
        />
        <span>
          Look for a new version when TrackHounds starts
          <span className="block text-ink-muted">Switched off, TrackHounds asks only when Check for updates is clicked.</span>
        </span>
      </label>
    </div>
  );
}
