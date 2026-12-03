import PropTypes from 'prop-types';
import { useEffect, useRef, useState } from 'react';
import { LuCircleCheck, LuFolderInput, LuFolderOutput, LuUsb } from 'react-icons/lu';
import { useHunt } from '../hooks/useHunt';
import { downloadFile, inDesktopWindow } from '../lib/download';
import { formatSize, formatWhen, huntLine } from '../lib/files';
import DataService from '../services/DataService';
import { Alert, Badge, Button, Dialog, useToast } from './ui';

/** How often the dialogs look for a flash drive while they are open, so one that is plugged in shows up by itself. */
const LOOK_EVERY = 3000;

/**
 * The drives, the hunt files on them and the hunt that is open, asked for when a dialog opens and
 * again every few seconds until it is `settled` (a file is chosen, the export is done). Every
 * opening starts from nothing: what an earlier opening saw may no longer be true.
 */
function useTransfer(open, settled) {
  const [info, setInfo] = useState(null);
  useEffect(() => {
    if (!open) setInfo(null);
  }, [open]);
  const watching = open && !settled;
  useEffect(() => {
    if (!watching) return undefined;
    let cancelled = false;
    const look = () =>
      DataService.getTransfer().then((answer) => {
        if (!cancelled && answer && Array.isArray(answer.drives)) setInfo(answer);
      });
    look();
    const timer = setInterval(look, LOOK_EVERY);
    return () => {
      cancelled = true;
      clearInterval(timer);
    };
  }, [watching]);
  return info;
}

/** A file picker that looks like a button. */
export function FileButton({ label, icon, onFile, disabled = false, variant = 'secondary' }) {
  const ref = useRef(null);
  return (
    <>
      <input
        ref={ref}
        type="file"
        accept=".db,application/octet-stream,application/x-sqlite3,application/vnd.sqlite3"
        className="sr-only"
        tabIndex={-1}
        aria-hidden
        onChange={(event) => {
          const file = event.target.files?.[0];
          event.target.value = '';
          if (file) onFile(file);
        }}
      />
      <Button variant={variant} icon={icon} onClick={() => ref.current?.click()} disabled={disabled}>
        {label}
      </Button>
    </>
  );
}

FileButton.propTypes = {
  label: PropTypes.string.isRequired,
  icon: PropTypes.elementType,
  onFile: PropTypes.func.isRequired,
  disabled: PropTypes.bool,
  variant: PropTypes.string,
};

/** A hunt as a file holds it: its title and what is in it. */
function HuntFacts({ label, hunt, note }) {
  return (
    <div className="rounded-md border border-line bg-sunken px-3.5 py-3">
      <p className="text-small text-ink-muted">{label}</p>
      <p className="mt-0.5 font-semibold text-ink">{hunt?.title || 'Untitled hunt'}</p>
      <p className="text-small text-ink-muted">{huntLine(hunt)}</p>
      {note && <p className="mt-1 text-small text-ink-muted">{note}</p>}
    </div>
  );
}

HuntFacts.propTypes = {
  label: PropTypes.string.isRequired,
  hunt: PropTypes.shape({ title: PropTypes.string, dates: PropTypes.string, dogs: PropTypes.number, scores: PropTypes.number }),
  note: PropTypes.node,
};

/**
 * Export the current hunt: one file with everything in it, saved straight onto a flash drive that
 * is plugged in, or anywhere else through the Save window. The other computer imports that file.
 */
export function ExportHuntDialog({ open, onClose }) {
  const { hunt } = useHunt();
  const [saved, setSaved] = useState(null);
  const [saving, setSaving] = useState('');
  const [error, setError] = useState('');
  const info = useTransfer(open, Boolean(saved));

  // Every opening starts from the list of drives.
  useEffect(() => {
    if (open) {
      setSaved(null);
      setSaving('');
      setError('');
    }
  }, [open]);

  const saveTo = async (drive) => {
    setSaving(drive.id);
    setError('');
    const result = await DataService.exportToDrive(drive.id);
    setSaving('');
    if (!result || !result.path) {
      setError(result?.message || `The hunt could not be saved to ${drive.name}.`);
      return;
    }
    setSaved(result);
  };

  const saveElsewhere = () => {
    // The Save window of the application (or the browser's download) takes over from here.
    downloadFile(DataService.downloadUrl(), info?.exportName || 'TrackHounds hunt.db');
    onClose();
  };

  const drives = info?.drives || [];

  return (
    <Dialog
      open={open}
      onClose={() => (saving ? undefined : onClose())}
      title={saved ? 'The hunt is exported' : `Export "${hunt?.title || 'this hunt'}"`}
      description={
        saved ? undefined : 'The whole hunt goes into one file: dogs, judges, scores, scratches and awards. The other computer opens it with Import a hunt.'
      }
      footer={
        saved ? (
          <Button variant="primary" onClick={onClose}>
            Done
          </Button>
        ) : (
          <Button variant="secondary" onClick={onClose} disabled={Boolean(saving)}>
            Cancel
          </Button>
        )
      }
    >
      {saved ? (
        <div className="flex flex-col gap-3 text-body">
          <div className="flex items-start gap-3">
            <LuCircleCheck size={22} className="mt-0.5 shrink-0 text-success-600" aria-hidden />
            <div className="min-w-0">
              <p className="font-medium">Saved to {saved.drive}</p>
              <p className="break-words font-mono text-[12px] text-ink-muted">{saved.path}</p>
            </div>
          </div>
          <HuntFacts label="In the file" hunt={saved.hunt} />
          <ol className="list-decimal space-y-1 pl-5 text-small text-ink-muted">
            <li>Take the drive out with Safely Remove Hardware, so Windows has finished writing to it.</li>
            <li>On the other computer, plug it in, open TrackHounds and choose Import a hunt. The file is offered there by itself.</li>
          </ol>
        </div>
      ) : (
        <div className="flex flex-col gap-4 text-body">
          {error && <Alert tone="danger">{error}</Alert>}
          <div>
            <p className="text-small font-medium text-ink-muted">To a flash drive</p>
            {drives.length > 0 ? (
              <ul className="mt-1.5 divide-y divide-line rounded-md border border-line">
                {drives.map((drive) => (
                  <li key={drive.id} className="flex items-center gap-3 px-3.5 py-2.5">
                    <LuUsb size={18} className="shrink-0 text-ink-muted" aria-hidden />
                    <span className="min-w-0 flex-1">
                      <span className="block truncate font-medium">{drive.name}</span>
                      <span className="block text-small text-ink-muted">{formatSize(drive.free)} free</span>
                    </span>
                    <Button variant="primary" size="sm" loading={saving === drive.id} disabled={Boolean(saving) && saving !== drive.id} onClick={() => saveTo(drive)}>
                      Save to this drive
                    </Button>
                  </li>
                ))}
              </ul>
            ) : (
              <p className="mt-1.5 rounded-md border border-dashed border-line-strong px-3.5 py-3 text-small text-ink-muted" aria-live="polite">
                {info ? 'No flash drive is plugged in. Plug one in and it shows up here by itself.' : 'Looking for flash drives'}
              </p>
            )}
          </div>
          <div className="flex flex-wrap items-center gap-3 border-t border-line pt-4">
            <Button icon={LuFolderOutput} onClick={saveElsewhere} disabled={Boolean(saving)}>
              Save somewhere else
            </Button>
            <p className="min-w-[12rem] flex-1 text-small text-ink-muted">
              {inDesktopWindow()
                ? 'Opens the Save window, for an external hard disk or any other folder.'
                : 'Downloads the file, to move it yourself.'}
            </p>
          </div>
        </div>
      )}
    </Dialog>
  );
}

ExportHuntDialog.propTypes = {
  open: PropTypes.bool.isRequired,
  onClose: PropTypes.func.isRequired,
};

/**
 * Import a hunt from a file: the hunt files on a plugged-in flash drive are offered by themselves,
 * any other file can be chosen. The dialog says what is in the file and what happens to the hunt
 * that is open (it goes to past hunts) before anything is replaced.
 */
export function ImportHuntDialog({ open, onClose, onChanged }) {
  const toast = useToast();
  const { refresh } = useHunt();
  // The file that was picked: { path } from a drive or { upload } chosen by hand, with what it holds.
  const [choice, setChoice] = useState(null);
  const [busy, setBusy] = useState('');
  const [error, setError] = useState('');
  const info = useTransfer(open, Boolean(choice));

  useEffect(() => {
    if (open) {
      setChoice(null);
      setBusy('');
      setError('');
    }
  }, [open]);

  const chooseUpload = async (file) => {
    setBusy('look');
    setError('');
    const details = await DataService.inspectFile(file);
    setBusy('');
    if (!details || !details.hunt) {
      setError(details?.message || `${file.name} could not be read.`);
      return;
    }
    setChoice({ upload: file, file: file.name, hunt: details.hunt, newer: Boolean(details.newer), savedAt: file.lastModified, where: 'the file you chose' });
  };

  const chooseFromDrive = (file) => {
    setError('');
    setChoice({ path: file.path, file: file.file, hunt: file.hunt, newer: Boolean(file.newer), savedAt: file.savedAt, where: file.drive });
  };

  const finish = async (kind, result, failure) => {
    setBusy('');
    const ok = kind === 'open' ? Boolean(result?.hunt && result?.restoredFrom) : Boolean(result?.file);
    if (!ok) {
      setError(result?.message || failure);
      return;
    }
    await refresh();
    const title = result.hunt?.title || choice.hunt?.title || 'The hunt';
    if (kind === 'open') {
      const before = result.archivedCurrent?.hunt?.title;
      toast.success(`"${title}" is now the current hunt.${before ? ` "${before}" was saved to past hunts.` : ''}`);
    } else {
      toast.success(`"${title}" was added to past hunts.`);
    }
    if (onChanged) onChanged(kind, result);
    onClose();
  };

  const openChoice = async () => {
    setBusy('open');
    setError('');
    const result = choice.path ? await DataService.openFromDrive(choice.path) : await DataService.openFile(choice.upload);
    await finish('open', result, 'The hunt could not be opened.');
  };

  const keepChoice = async () => {
    setBusy('keep');
    setError('');
    const result = choice.path ? await DataService.keepFromDrive(choice.path) : await DataService.importHunt(choice.upload);
    await finish('keep', result, 'The hunt could not be added to past hunts.');
  };

  const current = info?.current || null;
  const files = info?.files || [];
  const drives = info?.drives || [];
  // The same hunt with less in the file than is open here: most likely an older copy.
  const olderCopy = choice && current && choice.hunt?.title === current.title && (choice.hunt?.scores ?? 0) < (current.scores ?? 0);

  return (
    <Dialog
      open={open}
      onClose={() => (busy ? undefined : onClose())}
      size="lg"
      title={choice ? `Open "${choice.hunt?.title || 'this hunt'}"?` : 'Import a hunt'}
      description={
        choice ? undefined : 'Open a hunt that was exported on another computer. The hunt that is open here is saved to past hunts first, so nothing is lost.'
      }
      footer={
        choice ? (
          <>
            <Button variant="secondary" onClick={() => setChoice(null)} disabled={Boolean(busy)} className="mr-auto">
              Back
            </Button>
            <Button variant="secondary" onClick={keepChoice} loading={busy === 'keep'} disabled={choice.newer || (Boolean(busy) && busy !== 'keep')} title="Add the file to past hunts and leave the hunt that is open as it is">
              Keep in past hunts only
            </Button>
            <Button variant="primary" onClick={openChoice} loading={busy === 'open'} disabled={choice.newer || (Boolean(busy) && busy !== 'open')}>
              Open this hunt
            </Button>
          </>
        ) : (
          <Button variant="secondary" onClick={onClose} disabled={Boolean(busy)}>
            Cancel
          </Button>
        )
      }
    >
      {choice ? (
        <div className="flex flex-col gap-3 text-body">
          {error && <Alert tone="danger">{error}</Alert>}
          <div className="grid gap-3 sm:grid-cols-2">
            <HuntFacts
              label="In the file"
              hunt={choice.hunt}
              note={
                <>
                  Saved {formatWhen(choice.savedAt)}, on {choice.where}
                  <span className="mt-0.5 block break-words font-mono text-[12px]">{choice.file}</span>
                </>
              }
            />
            {current ? (
              <HuntFacts label="Open on this computer now" hunt={current} note="Saved to past hunts before it is replaced." />
            ) : (
              <div className="rounded-md border border-dashed border-line-strong px-3.5 py-3 text-small text-ink-muted">No hunt is open on this computer yet.</div>
            )}
          </div>
          {choice.newer && (
            <Alert tone="danger" title="This file was written by a newer version of TrackHounds">
              Update TrackHounds on this computer first (Docs and help has Check for updates), then import the file again. Opened here it would be shown by older rules.
            </Alert>
          )}
          {olderCopy && !choice.newer && (
            <Alert tone="warning" title="This looks like an older copy of the hunt that is open">
              The file has {choice.hunt.scores} scores; the hunt open here has {current.scores}. Opening it puts the hunt back to what the file holds. What is open now stays in past
              hunts.
            </Alert>
          )}
        </div>
      ) : (
        <div className="flex flex-col gap-4 text-body">
          {error && <Alert tone="danger">{error}</Alert>}
          <div>
            <p className="text-small font-medium text-ink-muted">Hunt files on a flash drive</p>
            {files.length > 0 ? (
              <ul className="mt-1.5 max-h-72 divide-y divide-line overflow-y-auto rounded-md border border-line">
                {files.map((file) => (
                  <li key={file.path} className="flex items-center gap-3 px-3.5 py-2.5">
                    <LuUsb size={18} className="shrink-0 text-ink-muted" aria-hidden />
                    <span className="min-w-0 flex-1">
                      <span className="flex flex-wrap items-center gap-2">
                        <span className="font-medium">{file.hunt?.title || 'Untitled hunt'}</span>
                        {file.newer && <Badge tone="warning">Needs a newer TrackHounds</Badge>}
                      </span>
                      <span className="block text-small text-ink-muted">{huntLine(file.hunt)}</span>
                      <span className="block text-small text-ink-muted">
                        Saved {formatWhen(file.savedAt)}, on {file.drive}
                      </span>
                    </span>
                    <Button variant="primary" size="sm" onClick={() => chooseFromDrive(file)} disabled={Boolean(busy)} aria-label={`Choose ${file.hunt?.title || file.file}, saved ${formatWhen(file.savedAt)}`}>
                      Choose
                    </Button>
                  </li>
                ))}
              </ul>
            ) : (
              <p className="mt-1.5 rounded-md border border-dashed border-line-strong px-3.5 py-3 text-small text-ink-muted" aria-live="polite">
                {!info
                  ? 'Looking for flash drives'
                  : drives.length > 0
                    ? `No hunt file on ${drives.map((drive) => drive.name).join(' or ')}. Export the hunt onto it on the other computer, or choose the file yourself.`
                    : 'No flash drive is plugged in. Plug in the drive the hunt was exported to and it shows up here by itself.'}
              </p>
            )}
          </div>
          <div className="flex flex-wrap items-center gap-3 border-t border-line pt-4">
            <FileButton label="Choose a file" icon={LuFolderInput} onFile={chooseUpload} disabled={Boolean(busy)} />
            <p className="min-w-[12rem] flex-1 text-small text-ink-muted">A hunt file from any other folder or drive, or a backup.</p>
          </div>
        </div>
      )}
    </Dialog>
  );
}

ImportHuntDialog.propTypes = {
  open: PropTypes.bool.isRequired,
  onClose: PropTypes.func.isRequired,
  onChanged: PropTypes.func,
};
