import PropTypes from 'prop-types';
import { useCallback, useEffect, useState } from 'react';
import { LuArchive, LuArchiveRestore, LuFolderInput, LuFolderOpen, LuSave, LuTrash2, LuUsb } from 'react-icons/lu';
import { getAppInfo } from '../config';
import { useHunt } from '../hooks/useHunt';
import { formatSize, formatWhen, huntLine } from '../lib/files';
import DataService from '../services/DataService';
import { ExportHuntDialog, ImportHuntDialog } from './HuntTransfer';
import { Alert, Badge, Button, ConfirmDialog, DataTable, EmptyState, IconButton, PageHeader, Panel, PanelBody, PanelHeader, useToast } from './ui';

/** What a file of a newer TrackHounds says when the mouse rests on its disabled button. */
const NEWER = 'Written by a newer TrackHounds. Update this computer first.';

/** A hunt as stored in a file, for the tables. */
function HuntCell({ hunt, newer = false }) {
  if (!hunt) return <span className="text-ink-faint">Unreadable file</span>;
  return (
    <span className="flex flex-col">
      <span className="flex flex-wrap items-center gap-2">
        <span className="font-medium">{hunt.title || 'Untitled hunt'}</span>
        {newer && <Badge tone="warning">Needs a newer TrackHounds</Badge>}
      </span>
      <span className="text-small text-ink-muted">{huntLine(hunt)}</span>
    </span>
  );
}

HuntCell.propTypes = {
  hunt: PropTypes.shape({ title: PropTypes.string, dates: PropTypes.string, dogs: PropTypes.number, scores: PropTypes.number }),
  newer: PropTypes.bool,
};

/**
 * Moving a hunt to another computer, backups, and the library of past hunts. One hunt lives in the
 * database at a time; every file here is a complete copy of one hunt, so an exported hunt, a backup
 * and an archived hunt are the same kind of file.
 */
function DataPage() {
  const toast = useToast();
  const { hunt, refresh } = useHunt();
  const [status, setStatus] = useState(null);
  const [backups, setBackups] = useState([]);
  const [hunts, setHunts] = useState([]);
  const [appInfo, setAppInfo] = useState(null);
  const [busy, setBusy] = useState('');
  const [pending, setPending] = useState(null); // { kind, item }
  const [error, setError] = useState('');
  const [exporting, setExporting] = useState(false);
  const [importing, setImporting] = useState(false);

  const load = useCallback(async () => {
    const [nextStatus, nextBackups, nextHunts] = await Promise.all([DataService.getStatus(), DataService.getBackups(), DataService.getHunts()]);
    setStatus(nextStatus && !nextStatus.message ? nextStatus : null);
    setBackups(Array.isArray(nextBackups) ? nextBackups : []);
    setHunts(Array.isArray(nextHunts) ? nextHunts : []);
  }, []);

  useEffect(() => {
    load();
    getAppInfo().then(setAppInfo);
  }, [load]);

  const failed = (result) => {
    if (result && result.message && !result.file && !result.hunt && !result.opened) {
      setError(result.message);
      toast.error(result.message);
      return true;
    }
    return false;
  };

  const run = async (kind, action, success) => {
    setBusy(kind);
    setError('');
    const result = await action();
    setBusy('');
    if (failed(result)) return;
    await Promise.all([load(), refresh()]);
    if (success) toast.success(success(result));
  };

  const confirmPending = async () => {
    const current = pending;
    setPending(null);
    if (!current) return;
    switch (current.kind) {
      case 'restore-backup':
        await run('restore', () => DataService.restoreBackup(current.item.file), (result) => `Restored "${result.hunt?.title}" from the backup.`);
        break;
      case 'delete-backup':
        await run('delete', () => DataService.deleteBackup(current.item.file), () => 'Backup deleted.');
        break;
      case 'open-hunt':
        await run('open', () => DataService.openHunt(current.item.file), (result) => `"${result.hunt?.title}" is now the current hunt.`);
        break;
      case 'delete-hunt':
        await run('delete', () => DataService.deleteHunt(current.item.file), () => 'Past hunt deleted.');
        break;
      default:
        break;
    }
  };

  const openFolder = async (target) => {
    const result = await DataService.openFolder(target);
    if (result?.message && !result.opened) toast.error(result.message);
  };

  const canOpen = Boolean(appInfo?.canOpenFolders);

  const dialog = {
    'restore-backup': {
      title: `Restore "${pending?.item?.hunt?.title || pending?.item?.file}"?`,
      description: `The current hunt is replaced by this backup from ${formatWhen(pending?.item?.savedAt)}. A safety copy of the current data is saved first.`,
      confirmLabel: 'Restore',
    },
    'delete-backup': { title: 'Delete this backup?', description: 'The file is removed from the backups folder. This cannot be undone.', confirmLabel: 'Delete', danger: true },
    'open-hunt': {
      title: `Open "${pending?.item?.hunt?.title || pending?.item?.file}"?`,
      description: hunt
        ? `"${hunt.title}" is saved to past hunts first, then replaced by this hunt.`
        : 'This hunt becomes the current hunt.',
      confirmLabel: 'Open hunt',
    },
    'delete-hunt': {
      title: `Delete "${pending?.item?.hunt?.title || pending?.item?.file}"?`,
      description: 'The saved file is removed. The current hunt is not affected. This cannot be undone.',
      confirmLabel: 'Delete',
      danger: true,
    },
  }[pending?.kind];

  const backupColumns = [
    { key: 'savedAt', header: 'Saved', width: '11rem', render: (row) => <span className="tabular">{formatWhen(row.savedAt)}</span> },
    { key: 'hunt', header: 'Hunt', render: (row) => <HuntCell hunt={row.hunt} newer={row.newer} /> },
    { key: 'size', header: 'Size', numeric: true, width: '6rem', render: (row) => formatSize(row.size) },
    {
      key: 'actions',
      header: '',
      align: 'right',
      width: '6rem',
      render: (row) => (
        <span className="inline-flex gap-1">
          <IconButton
            icon={LuArchiveRestore}
            label={row.newer ? NEWER : `Restore backup from ${formatWhen(row.savedAt)}`}
            onClick={() => setPending({ kind: 'restore-backup', item: row })}
            disabled={!row.readable || row.newer}
          />
          <IconButton icon={LuTrash2} label="Delete backup" tone="danger" onClick={() => setPending({ kind: 'delete-backup', item: row })} />
        </span>
      ),
    },
  ];

  const huntColumns = [
    { key: 'hunt', header: 'Hunt', render: (row) => <HuntCell hunt={row.hunt} newer={row.newer} /> },
    { key: 'savedAt', header: 'Saved', width: '11rem', render: (row) => <span className="tabular">{formatWhen(row.savedAt)}</span> },
    {
      key: 'actions',
      header: '',
      align: 'right',
      width: '9rem',
      render: (row) => (
        <span className="inline-flex items-center gap-1">
          <Button size="sm" onClick={() => setPending({ kind: 'open-hunt', item: row })} disabled={!row.readable || row.newer || busy !== ''} title={row.newer ? NEWER : undefined}>
            Open
          </Button>
          <IconButton icon={LuTrash2} label={`Delete ${row.hunt?.title || row.file}`} tone="danger" onClick={() => setPending({ kind: 'delete-hunt', item: row })} />
        </span>
      ),
    },
  ];

  return (
    <>
      <PageHeader
        title="Backups and past hunts"
        description="Every file here is a complete copy of one hunt. Export a hunt to take it to another computer, save a backup before and after each day, and keep finished hunts in the library."
      />

      {error && <Alert tone="danger" title="That did not work" className="mb-6">{error}</Alert>}

      <Panel className="mb-6">
        <PanelHeader
          title="Move a hunt to another computer"
          description="Export saves the whole hunt as one file, straight onto a flash drive. On the other computer, Import opens it."
          actions={
            <>
              <Button icon={LuFolderInput} onClick={() => setImporting(true)} disabled={busy !== ''}>
                Import a hunt
              </Button>
              <Button variant="primary" icon={LuUsb} onClick={() => setExporting(true)} disabled={!hunt || busy !== ''}>
                Export this hunt
              </Button>
            </>
          }
        />
        <PanelBody>
          <ol className="grid gap-x-8 gap-y-2 text-small text-ink-muted sm:grid-cols-2">
            <li>
              <span className="font-medium text-ink">1. On this computer.</span> Plug in a flash drive and choose Export this hunt. The drive is listed; one click saves the hunt onto it.
            </li>
            <li>
              <span className="font-medium text-ink">2. On the other computer.</span> Plug the drive in and choose Import a hunt. The file is listed with what is in it; one click opens it.
              The hunt that was open there is kept in past hunts.
            </li>
          </ol>
        </PanelBody>
      </Panel>

      <div className="grid gap-6 xl:grid-cols-[minmax(0,3fr)_minmax(0,2fr)]">
        <Panel className="self-start">
          <PanelHeader
            title="Backups"
            description={
              status?.lastBackup ? `Last backup ${formatWhen(status.lastBackup)}. Backups are kept in the data folder.` : 'No backup has been saved yet. Backups are kept in the data folder.'
            }
            actions={
              <Button variant="primary" icon={LuSave} loading={busy === 'backup'} disabled={!hunt} onClick={() => run('backup', () => DataService.createBackup(), () => 'Backup saved.')}>
                Save a backup
              </Button>
            }
          />
          <DataTable
            columns={backupColumns}
            rows={backups}
            rowKey={(row) => row.file}
            empty={<EmptyState compact title="No backups yet" description="Save a backup to keep a copy of the current hunt as it is right now." />}
          />
        </Panel>

        <div className="flex flex-col gap-6">
          <Panel>
            <PanelHeader
              title="Past hunts"
              description="Finished hunts, and whatever was open when another hunt was opened or imported."
              actions={
                <Button variant="primary" icon={LuArchive} loading={busy === 'archive'} disabled={!hunt} onClick={() => run('archive', () => DataService.archiveCurrentHunt(), (result) => `"${result.hunt?.title}" saved to past hunts.`)}>
                  Save current hunt
                </Button>
              }
            />
            <DataTable
              columns={huntColumns}
              rows={hunts}
              rowKey={(row) => row.file}
              empty={<EmptyState compact title="No past hunts" description="Save the current hunt here before starting a new one. A hunt from another computer comes in with Import a hunt." />}
            />
          </Panel>

          <Panel>
            <PanelHeader title="Where the files are" />
            <PanelBody>
              <dl className="grid gap-y-3 text-small">
                {[
                  { label: 'Database', value: status?.databaseFile, size: status?.databaseSize, target: 'data' },
                  { label: 'Backups', value: status?.backupsDir, target: 'backups' },
                  { label: 'Past hunts', value: status?.huntsDir, target: 'hunts' },
                ].map((entry) => (
                  <div key={entry.label} className="flex items-start justify-between gap-3">
                    <div className="min-w-0">
                      <dt className="text-ink-muted">
                        {entry.label}
                        {entry.size ? <span className="ml-2 tabular">{formatSize(entry.size)}</span> : null}
                      </dt>
                      <dd className="break-all font-mono text-[12px]">{entry.value || ''}</dd>
                    </div>
                    {canOpen && <IconButton icon={LuFolderOpen} label={`Open the ${entry.label.toLowerCase()} folder`} onClick={() => openFolder(entry.target)} />}
                  </div>
                ))}
              </dl>
              {!canOpen && <p className="mt-3 text-small text-ink-faint">Folders can be opened from here in the desktop application.</p>}
            </PanelBody>
          </Panel>
        </div>
      </div>

      <ExportHuntDialog open={exporting} onClose={() => setExporting(false)} />
      <ImportHuntDialog open={importing} onClose={() => setImporting(false)} onChanged={load} />

      <ConfirmDialog
        open={Boolean(pending)}
        onClose={() => setPending(null)}
        onConfirm={confirmPending}
        title={dialog?.title || ''}
        description={dialog?.description}
        confirmLabel={dialog?.confirmLabel}
        danger={Boolean(dialog?.danger)}
        busy={busy !== ''}
      />
    </>
  );
}

export default DataPage;
