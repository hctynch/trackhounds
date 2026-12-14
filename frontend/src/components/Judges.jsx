import PropTypes from 'prop-types';
import { useEffect, useMemo, useState } from 'react';
import { LuGavel, LuPencil, LuPlus, LuPrinter, LuTrash2, LuTriangleAlert } from 'react-icons/lu';
import { Link } from 'react-router-dom';
import { unregisteredNote } from '../lib/crosses';
import { formatTime } from '../lib/time';
import DogService from '../services/DogService';
import JudgeService from '../services/JudgeService';
import { Alert, Button, ConfirmDialog, DataTable, Dialog, EmptyState, Field, IconButton, Input, PageHeader, Panel, SearchInput, useToast } from './ui';

const emptyJudge = { number: '', memberPin: '', name: '' };
const PATH = '/judges/all';
/** The sheet that lists the same crosses for printing (Reports/builtin.js). */
const UNREGISTERED_SHEET = '/reports/unregistered-dogs';

/**
 * The rows of the server (one per skipped dog number) as crosses per judge: a cross with two
 * numbers that are not registered is one line to look at, not two.
 */
function crossesToCheck(rows) {
  const byJudge = new Map();
  rows.forEach((row) => {
    if (!byJudge.has(row.judgeNumber)) byJudge.set(row.judgeNumber, []);
    const crosses = byJudge.get(row.judgeNumber);
    let cross = crosses.find((entry) => entry.crossId === row.crossId);
    if (!cross) {
      cross = { crossId: row.crossId, day: row.day, time: row.time, judgeNumber: row.judgeNumber, crossDogs: row.crossDogs, dogs: [] };
      crosses.push(cross);
    }
    cross.dogs.push(row);
  });
  return byJudge;
}

/** One cross to look at again: what is wrong with it, linked to the page that corrects it. */
function CrossToCheck({ cross, withJudge = false }) {
  return (
    <li className="flex flex-wrap items-baseline gap-x-2 gap-y-0.5">
      <Link
        to={`/score-entry/view/${cross.crossId}`}
        state={{ from: PATH, fromLabel: 'Back to the judges' }}
        className="inline-flex items-baseline gap-1.5 font-medium text-warning-700 hover:underline"
        title="Open the cross to correct the number, register the dog, or empty the row"
      >
        <LuTriangleAlert size={13} className="translate-y-0.5 shrink-0" aria-hidden />
        <span>
          {withJudge ? `Judge ${cross.judgeNumber}, ` : ''}day {cross.day}, <span className="tabular">{formatTime(cross.time)}</span>: {unregisteredNote(cross.dogs)}
        </span>
      </Link>
      <span className="tabular text-ink-muted">Cross as entered: {cross.crossDogs}</span>
    </li>
  );
}

CrossToCheck.propTypes = {
  cross: PropTypes.shape({
    crossId: PropTypes.number.isRequired,
    day: PropTypes.number,
    time: PropTypes.string,
    judgeNumber: PropTypes.number,
    crossDogs: PropTypes.string,
    dogs: PropTypes.array.isRequired,
  }).isRequired,
  withJudge: PropTypes.bool,
};

/**
 * The judges of the hunt. Next to each judge stand the crosses they reported with a dog number
 * that is not registered: the score keeper skipped the number, so it has no points, and only the
 * judge can say which dog it was. Each line opens the cross to correct it.
 */
function Judges() {
  const toast = useToast();
  const [judges, setJudges] = useState([]);
  const [unregistered, setUnregistered] = useState([]); // dog numbers skipped in crosses, one row each
  const [search, setSearch] = useState('');
  const [loading, setLoading] = useState(true);
  const [editor, setEditor] = useState(null); // { mode: 'add' | 'edit', values }
  const [errors, setErrors] = useState({});
  const [saving, setSaving] = useState(false);
  const [pendingDelete, setPendingDelete] = useState(null);
  const [deleting, setDeleting] = useState(false);

  const load = async () => {
    const [data, toCheck] = await Promise.all([JudgeService.getJudges(), DogService.getUnregisteredDogs()]);
    setJudges(Array.isArray(data) ? data : []);
    setUnregistered(Array.isArray(toCheck) ? toCheck : []);
    setLoading(false);
  };

  useEffect(() => {
    load();
  }, []);

  const visible = useMemo(
    () => (search ? judges.filter((judge) => judge.number.toString().includes(search.trim())) : judges),
    [judges, search],
  );

  const toCheck = useMemo(() => crossesToCheck(unregistered), [unregistered]);
  const crossCount = useMemo(() => Array.from(toCheck.values()).reduce((total, crosses) => total + crosses.length, 0), [toCheck]);
  // Crosses of a judge number that is no longer in the list: they still need settling.
  const withoutJudge = useMemo(
    () =>
      Array.from(toCheck.entries())
        .filter(([number]) => !judges.some((judge) => judge.number === number))
        .flatMap(([, crosses]) => crosses),
    [toCheck, judges],
  );

  const openAdd = () => {
    setErrors({});
    setEditor({ mode: 'add', values: emptyJudge });
  };
  const openEdit = (judge) => {
    setErrors({});
    setEditor({ mode: 'edit', values: { ...judge, memberPin: judge.memberPin || '' } });
  };
  const closeEditor = () => setEditor(null);
  const setValue = (field) => (event) => {
    setEditor((current) => ({ ...current, values: { ...current.values, [field]: event.target.value } }));
    setErrors((current) => {
      const next = { ...current };
      delete next[field];
      return next;
    });
  };

  const save = async (event) => {
    event.preventDefault();
    const { mode, values } = editor;
    const found = {};
    if (!values.name.trim()) found.name = 'Enter the judge’s name.';
    if (!values.number || Number(values.number) <= 0) found.number = 'Enter a judge number greater than 0.';
    if (mode === 'add' && judges.some((judge) => judge.number === Number(values.number))) found.number = 'That judge number is already taken.';
    setErrors(found);
    if (Object.keys(found).length > 0) return;

    setSaving(true);
    const payload = { number: Number(values.number), memberPin: values.memberPin, name: values.name.trim() };
    const result = mode === 'add' ? await JudgeService.createJudge(payload) : await JudgeService.editJudge(payload);
    setSaving(false);
    if (result instanceof Error) {
      setErrors(result.response?.data?.fields || { name: 'The judge could not be saved.' });
      return;
    }
    await load();
    toast.success(mode === 'add' ? `Judge ${payload.number} added.` : `Judge ${payload.number} updated.`);
    closeEditor();
  };

  const confirmDelete = async () => {
    setDeleting(true);
    const result = await JudgeService.deleteJudge(pendingDelete.number);
    setDeleting(false);
    if (result instanceof Error) {
      toast.error(`Judge ${pendingDelete.number} could not be removed.`);
      return;
    }
    setJudges((current) => current.filter((judge) => judge.number !== pendingDelete.number));
    toast.success(`Judge ${pendingDelete.number} removed.`);
    setPendingDelete(null);
  };

  const columns = [
    { key: 'number', header: 'Judge', numeric: true, width: '5rem', cellClassName: 'font-semibold' },
    { key: 'name', header: 'Name', render: (judge) => <span className="font-medium">{judge.name}</span> },
    { key: 'memberPin', header: 'Member PIN', render: (judge) => judge.memberPin || <span className="text-ink-faint">none</span> },
    // Only there when a cross has a number to check, so the page of a tidy hunt is as it always was.
    ...(unregistered.length > 0
      ? [
          {
            key: 'toCheck',
            header: 'Crosses with an unregistered dog',
            cellClassName: 'text-small',
            render: (judge) => {
              const crosses = toCheck.get(judge.number) || [];
              if (crosses.length === 0) return <span className="text-ink-faint">none</span>;
              return (
                <ul className="flex flex-col gap-1.5">
                  {crosses.map((cross) => (
                    <CrossToCheck key={cross.crossId} cross={cross} />
                  ))}
                </ul>
              );
            },
          },
        ]
      : []),
    {
      key: 'actions',
      header: '',
      align: 'right',
      width: '5.5rem',
      render: (judge) => (
        <div className="flex justify-end gap-1">
          <IconButton icon={LuPencil} label={`Edit judge ${judge.number}`} onClick={() => openEdit(judge)} />
          <IconButton icon={LuTrash2} label={`Remove judge ${judge.number}`} tone="danger" onClick={() => setPendingDelete(judge)} />
        </div>
      ),
    },
  ];

  return (
    <>
      <PageHeader
        title="Judges"
        description={loading ? 'Loading' : `${judges.length} in this hunt${search ? `, ${visible.length} shown` : ''}`}
        actions={
          <>
            <SearchInput value={search} onChange={setSearch} placeholder="Find by judge number" className="w-56" />
            <Button variant="primary" icon={LuPlus} onClick={openAdd}>
              Add judge
            </Button>
          </>
        }
      />

      {unregistered.length > 0 && (
        <Alert
          tone="warning"
          title={`${unregistered.length} dog ${unregistered.length === 1 ? 'number' : 'numbers'} in ${crossCount} ${crossCount === 1 ? 'cross' : 'crosses'} to check with the judges`}
          className="mb-6"
        >
          <p>
            These numbers were skipped when the cross was entered because no dog is registered under them, so they have no points. Ask the judge which dog it was, then open the cross
            and type the right number, register the dog, or empty the row. A cross leaves this page when it is saved without the number.
          </p>
          {withoutJudge.length > 0 && (
            <ul className="mt-2 flex flex-col gap-1.5">
              {withoutJudge.map((cross) => (
                <CrossToCheck key={cross.crossId} cross={cross} withJudge />
              ))}
            </ul>
          )}
          <p className="mt-2">
            <Link to={UNREGISTERED_SHEET} className="inline-flex items-center gap-1.5 font-medium underline">
              <LuPrinter size={14} aria-hidden />
              Print the list for the judges
            </Link>
          </p>
        </Alert>
      )}

      <Panel>
        <DataTable
          columns={columns}
          rows={visible}
          rowKey={(judge) => judge.number}
          empty={
            loading ? (
              <p className="text-center text-small text-ink-muted">Loading judges</p>
            ) : search ? (
              <EmptyState compact title={`No judge number contains "${search}"`} description="Check the number or clear the search." />
            ) : (
              <EmptyState
                icon={LuGavel}
                title="No judges yet"
                description="Scores are recorded against a judge number, so add the judges before entering scores."
                action={
                  <Button variant="primary" icon={LuPlus} onClick={openAdd}>
                    Add judge
                  </Button>
                }
              />
            )
          }
        />
      </Panel>

      <Dialog
        open={Boolean(editor)}
        onClose={closeEditor}
        title={editor?.mode === 'edit' ? `Edit judge ${editor.values.number}` : 'Add judge'}
        size="sm"
        footer={
          <>
            <Button variant="secondary" onClick={closeEditor} disabled={saving}>
              Cancel
            </Button>
            <Button variant="primary" type="submit" form="judge-form" loading={saving}>
              {editor?.mode === 'edit' ? 'Save changes' : 'Add judge'}
            </Button>
          </>
        }
      >
        {editor && (
          <form id="judge-form" onSubmit={save} noValidate className="flex flex-col gap-4">
            <Field label="Judge number" required error={errors.number} hint={editor.mode === 'edit' ? 'Numbers cannot be changed.' : undefined}>
              {({ id, invalid }) => (
                <Input
                  id={id}
                  type="number"
                  numeric
                  min={1}
                  invalid={invalid}
                  value={editor.values.number}
                  onChange={setValue('number')}
                  disabled={editor.mode === 'edit'}
                  autoFocus={editor.mode === 'add'}
                />
              )}
            </Field>
            <Field label="Name" required error={errors.name}>
              {({ id, invalid }) => <Input id={id} invalid={invalid} value={editor.values.name} onChange={setValue('name')} autoFocus={editor.mode === 'edit'} />}
            </Field>
            <Field label="Member PIN" hint="Optional." error={errors.memberPin}>
              {({ id, invalid }) => <Input id={id} invalid={invalid} value={editor.values.memberPin} onChange={setValue('memberPin')} />}
            </Field>
          </form>
        )}
      </Dialog>

      <ConfirmDialog
        open={Boolean(pendingDelete)}
        onClose={() => setPendingDelete(null)}
        onConfirm={confirmDelete}
        busy={deleting}
        danger
        title={pendingDelete ? `Remove judge ${pendingDelete.number}?` : ''}
        description={pendingDelete ? `${pendingDelete.name} is removed from the hunt. Scores already entered under this number stay.` : ''}
        confirmLabel="Remove judge"
      />
    </>
  );
}

export default Judges;
