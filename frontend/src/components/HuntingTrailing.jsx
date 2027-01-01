import { useEffect, useMemo, useRef, useState } from 'react';
import { LuClipboardList, LuPencil, LuTrash2, LuTriangleAlert } from 'react-icons/lu';
import { Link } from 'react-router-dom';
import { useHunt } from '../hooks/useHunt';
import { dayOptions, huntDays, showsStake } from '../lib/hunt';
import { pageCount, pageOf } from '../lib/paging';
import { TIME_HELP, formatTime, parseTime } from '../lib/time';
import CategoryScoreService from '../services/CategoryScoreService';
import DogService from '../services/DogService';
import JudgeService from '../services/JudgeService';
import {
  Alert,
  Badge,
  Button,
  ConfirmDialog,
  DataTable,
  EmptyState,
  Field,
  IconButton,
  Input,
  PageHeader,
  Pagination,
  Panel,
  PanelBody,
  PanelFooter,
  PanelHeader,
  SearchInput,
  SegmentedControl,
  StakeBadge,
  TimeInput,
  useToast,
} from './ui';

const CATEGORIES = [
  { value: 'HUNTING', label: 'Hunting' },
  { value: 'TRAILING', label: 'Trailing' },
];
const WORD = { HUNTING: 'hunting', TRAILING: 'trailing' };
const TITLE = { HUNTING: 'Hunting', TRAILING: 'Trailing' };

/** Scores drawn at a time; the dog search looks through every score of the chosen day. */
const PAGE_SIZE = 50;
const emptyValues = { time: '', judgeNumber: '', dogNumber: '', points: '' };
/** Where Enter goes from a box: down the card, and from the points it saves. */
const NEXT_BOX = { time: 'judgeNumber', judgeNumber: 'dogNumber', dogNumber: 'points' };

const isDogNumber = (value) => /^[0-9]{1,6}$/.test(value);
const plural = (count, word) => `${count} ${word}${count === 1 ? '' : 's'}`;

/**
 * Hunting and trailing scores. Each is a single entry: a judge gives one dog points at a time on a
 * day. The two categories share this page; the switch at the top of the form says which one is
 * being entered and listed. Every score counts in full and goes on the dog's grand total.
 *
 * The form works from the keyboard like the cross entry: Enter moves from the time to the judge,
 * the dog and the points, and Enter on the points saves. The judge is kept for the next score.
 */
function HuntingTrailing() {
  const toast = useToast();
  const { hunt, loading: huntLoading } = useHunt();
  const huntExists = Boolean(hunt);
  const [category, setCategory] = useState('HUNTING');
  const [day, setDay] = useState(1);
  const [values, setValues] = useState(emptyValues);
  const [editing, setEditing] = useState(null); // the saved score being corrected
  const [errors, setErrors] = useState({});
  const [saving, setSaving] = useState(false);
  const [scores, setScores] = useState([]); // the chosen category on the chosen day, newest first
  const [counts, setCounts] = useState([]);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState('');
  const [dogsByNumber, setDogsByNumber] = useState(null); // null until the dogs are known
  const [judgesByNumber, setJudgesByNumber] = useState(null);
  const [search, setSearch] = useState('');
  const [page, setPage] = useState(1);
  const [lastSavedId, setLastSavedId] = useState(null);
  const [pendingDelete, setPendingDelete] = useState(null);
  const [deleting, setDeleting] = useState(false);
  const [refreshTick, setRefreshTick] = useState(0);
  const inputRefs = useRef({});

  // A day the hunt does not have (the hunt was shortened) falls back to its last day.
  useEffect(() => {
    const days = huntDays(hunt);
    if (hunt && !days.includes(day)) setDay(days[days.length - 1]);
  }, [hunt, day]);

  // The names behind the numbers, once the hunt is known.
  useEffect(() => {
    if (huntLoading || !huntExists) return undefined;
    let cancelled = false;
    Promise.all([DogService.getDogList(), JudgeService.getJudges()]).then(([dogs, judges]) => {
      if (cancelled) return;
      const byNumber = {};
      (Array.isArray(dogs) ? dogs : []).forEach((dog) => {
        byNumber[String(dog.number)] = dog;
      });
      setDogsByNumber(byNumber);
      const judgeNames = {};
      (Array.isArray(judges) ? judges : []).forEach((judge) => {
        judgeNames[String(judge.number)] = judge;
      });
      setJudgesByNumber(judgeNames);
    });
    return () => {
      cancelled = true;
    };
  }, [huntLoading, huntExists, hunt]);

  // The list follows the form: the chosen category on the chosen day.
  useEffect(() => {
    if (huntLoading) return undefined;
    if (!huntExists) {
      setLoading(false);
      return undefined;
    }
    let cancelled = false;
    setLoading(true);
    Promise.all([CategoryScoreService.getScores({ category, day }), CategoryScoreService.getDayCounts()]).then(([list, perDay]) => {
      if (cancelled) return;
      if (Array.isArray(list)) {
        setScores(list);
        setLoadError('');
      } else {
        setScores([]);
        setLoadError(list?.message || 'The scores could not be loaded.');
      }
      setCounts(Array.isArray(perDay) ? perDay : []);
      setLoading(false);
    });
    return () => {
      cancelled = true;
    };
  }, [huntLoading, huntExists, category, day, refreshTick]);

  const word = WORD[category];
  const countOf = (which, onDay) => counts.find((entry) => entry.category === which && entry.day === onDay)?.scores ?? 0;

  const set = (field) => (value) => {
    setValues((current) => ({ ...current, [field]: value }));
    setErrors((current) => {
      if (!current[field] && !current.general) return current;
      const next = { ...current };
      delete next[field];
      delete next.general;
      return next;
    });
  };

  const focusBox = (field) => {
    const target = inputRefs.current[field];
    if (!target) return;
    target.focus();
    if (typeof target.select === 'function') target.select();
  };
  const setRef = (field) => (el) => {
    inputRefs.current[field] = el;
  };
  // Enter moves down the card; on the points box it is left alone and saves the form.
  const onEnter = (field) => (event) => {
    if (event.key !== 'Enter' || event.shiftKey || event.altKey || event.ctrlKey || event.metaKey || !NEXT_BOX[field]) return;
    event.preventDefault();
    focusBox(NEXT_BOX[field]);
  };

  // What the page knows about the numbers as they are typed.
  const typedDog = values.dogNumber.trim();
  const dog = dogsByNumber && typedDog ? dogsByNumber[typedDog] : null;
  const dogUnknown = Boolean(dogsByNumber && typedDog && isDogNumber(typedDog) && !dog);
  const typedJudge = values.judgeNumber.trim();
  const judge = judgesByNumber && typedJudge ? judgesByNumber[String(Number(typedJudge))] : null;
  const judgeUnknown = Boolean(judgesByNumber && typedJudge && !judge);
  // What this dog already has in this category today: a score entered twice shows up here.
  const already = useMemo(
    () => (typedDog ? scores.filter((score) => String(score.dogNumber) === typedDog && score.id !== editing?.id) : []),
    [scores, typedDog, editing],
  );

  const startAgain = ({ keepJudge }) => {
    setValues((current) => ({ ...emptyValues, judgeNumber: keepJudge ? current.judgeNumber : '' }));
    setEditing(null);
    setErrors({});
    setTimeout(() => focusBox('time'), 0);
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (!huntExists || saving) return;
    const found = {};
    const time = parseTime(values.time);
    if (!time) found.time = values.time.trim() ? TIME_HELP : 'Enter the time the judge gave the score.';
    if (!typedJudge) found.judgeNumber = "Enter the judge's number.";
    if (!typedDog) found.dogNumber = "Enter the dog's number.";
    else if (!isDogNumber(typedDog)) found.dogNumber = 'Dog numbers are digits only, for example 12 or 007.';
    else if (dogUnknown) found.dogNumber = `Dog ${typedDog} is not registered in this hunt.`;
    const points = values.points === '' ? null : Number(values.points);
    if (points === null) found.points = 'Enter the points.';
    else if (!Number.isInteger(points) || points < 0) found.points = 'Points are a whole number, 0 or more.';
    if (Object.keys(found).length > 0) {
      setErrors(found);
      focusBox(['time', 'judgeNumber', 'dogNumber', 'points'].find((field) => found[field]));
      return;
    }

    setSaving(true);
    const score = { category, day, time, judgeNumber: Number(typedJudge), dogNumber: typedDog, points };
    const result = editing ? await CategoryScoreService.updateScore(editing.id, score) : await CategoryScoreService.createScore(score);
    setSaving(false);
    if (!result || !result.id) {
      const fields = result?.fields || {};
      const shown = {};
      const general = [];
      Object.entries(fields).forEach(([key, message]) => {
        if (['time', 'judgeNumber', 'dogNumber', 'points'].includes(key)) shown[key] = message;
        else general.push(message);
      });
      if (general.length > 0 || Object.keys(shown).length === 0) shown.general = general.join(' ') || result?.message || 'The score could not be saved.';
      setErrors(shown);
      focusBox(['time', 'judgeNumber', 'dogNumber', 'points'].find((field) => shown[field]) || 'time');
      return;
    }
    toast.success(
      `${TITLE[category]} score ${editing ? 'corrected' : 'saved'}: dog ${result.dogNumber}${result.dogName ? `, ${result.dogName}` : ''}, ${plural(result.points, 'point')} at ${formatTime(result.time)} on day ${result.day}.`,
    );
    setLastSavedId(result.id);
    setSearch('');
    setPage(1);
    setRefreshTick((tick) => tick + 1);
    // The judge is kept: a judge's card usually holds several scores.
    startAgain({ keepJudge: true });
  };

  const openEdit = (score) => {
    setEditing(score);
    setValues({ time: formatTime(score.time), judgeNumber: String(score.judgeNumber), dogNumber: String(score.dogNumber), points: String(score.points) });
    setErrors({});
    setTimeout(() => focusBox('points'), 0);
  };

  const confirmDelete = async () => {
    setDeleting(true);
    const result = await CategoryScoreService.deleteScore(pendingDelete.id);
    setDeleting(false);
    if (result && result.message) {
      toast.error(result.message);
      return;
    }
    toast.success(`${TITLE[pendingDelete.category]} score of dog ${pendingDelete.dogNumber} at ${formatTime(pendingDelete.time)} deleted. Its total is recalculated.`);
    if (editing?.id === pendingDelete.id) startAgain({ keepJudge: true });
    setPendingDelete(null);
    setRefreshTick((tick) => tick + 1);
  };

  const needle = search.trim();
  const visible = useMemo(() => (needle ? scores.filter((score) => String(score.dogNumber).includes(needle)) : scores), [scores, needle]);
  const shown = pageOf(visible, page, PAGE_SIZE);
  const currentPage = Math.min(page, pageCount(visible.length, PAGE_SIZE));
  const pointsListed = visible.reduce((sum, score) => sum + score.points, 0);

  const columns = [
    { key: 'time', header: 'Time', width: '5rem', cellClassName: 'tabular font-medium', render: (score) => formatTime(score.time) },
    { key: 'dogNumber', header: 'Dog', numeric: true, width: '4.5rem', cellClassName: 'font-semibold' },
    {
      key: 'dogName',
      header: 'Name',
      // By the dog, not by its name: a dog may have been entered with its number alone.
      render: (score) =>
        score.registered ? (
          <span className="inline-flex flex-wrap items-center gap-2">
            <span>{score.dogName}</span>
            {showsStake(hunt, score.stake) && <StakeBadge stake={score.stake} />}
            {score.scratched && <Badge tone="warning">Scratched</Badge>}
            {score.id === lastSavedId && <Badge tone="brass">Last entered</Badge>}
          </span>
        ) : (
          <span className="text-ink-faint">Not registered</span>
        ),
    },
    {
      key: 'judgeNumber',
      header: 'Judge',
      render: (score) => (
        <span>
          <span className="tabular">{score.judgeNumber}</span>
          {score.judgeName ? <span className="text-ink-muted">, {score.judgeName}</span> : null}
        </span>
      ),
    },
    { key: 'points', header: 'Points', numeric: true, width: '5rem', cellClassName: 'font-semibold' },
    {
      key: 'actions',
      header: '',
      align: 'right',
      width: '5.5rem',
      render: (score) => (
        <div className="flex justify-end gap-1">
          <IconButton icon={LuPencil} label={`Correct the ${WORD[score.category]} score of dog ${score.dogNumber} at ${formatTime(score.time)}`} onClick={() => openEdit(score)} />
          <IconButton
            icon={LuTrash2}
            label={`Delete the ${WORD[score.category]} score of dog ${score.dogNumber} at ${formatTime(score.time)}`}
            tone="danger"
            onClick={() => setPendingDelete(score)}
          />
        </div>
      ),
    },
  ];

  const dogHint = dog ? (
    <span className="inline-flex flex-wrap items-center gap-x-2 gap-y-1">
      {dog.name ? <span className="text-ink">{dog.name}</span> : <span>Registered, no name entered</span>}
      {showsStake(hunt, dog.stake) && <StakeBadge stake={dog.stake} />}
      {dog.scratched && (
        <span className="inline-flex items-center gap-1 text-warning-700">
          <LuTriangleAlert size={14} aria-hidden />
          Scratched
        </span>
      )}
      {already.length > 0 && (
        <span className="text-warning-700">
          Already has {plural(already.length, `${word} score`)} on day {day}: {already.map((score) => `${score.points} at ${formatTime(score.time)}`).join(', ')}.
        </span>
      )}
    </span>
  ) : dogUnknown ? (
    <span className="text-warning-700">
      Dog {typedDog} is not registered.{' '}
      <Link to="/dogs/add" className="font-medium underline">
        Add dogs
      </Link>
    </span>
  ) : undefined;

  return (
    <>
      <PageHeader
        title="Hunting and trailing"
        description="Single scores a judge gives one dog: the dog, the points, the judge and the time. Every score counts in full and goes on the dog's grand total."
        actions={
          <SearchInput
            value={search}
            onChange={(value) => {
              setSearch(value);
              setPage(1);
            }}
            placeholder="Find by dog number"
            className="w-56"
          />
        }
      />

      {!huntLoading && !huntExists && (
        <Alert tone="warning" title="No hunt loaded" className="mb-6">
          <Link to="/hunt/create" className="font-medium underline">
            Create a hunt
          </Link>{' '}
          before entering scores.
        </Alert>
      )}
      {loadError && <Alert tone="danger" title={loadError} className="mb-6" />}

      <div className="grid gap-6 lg:grid-cols-[minmax(280px,340px)_minmax(0,1fr)]">
        <form onSubmit={handleSubmit} noValidate className="self-start">
          <Panel>
            <PanelHeader title={editing ? `Correct this ${word} score` : `Enter a ${word} score`} />
            <PanelBody className="flex flex-col gap-4">
              {errors.general && <Alert tone="danger">{errors.general}</Alert>}
              <Field label="Score">
                <SegmentedControl label="Hunting or trailing" options={CATEGORIES} value={category} onChange={setCategory} />
              </Field>
              <Field label="Day" hint={`Day ${day}: ${plural(countOf('HUNTING', day), 'hunting score')}, ${plural(countOf('TRAILING', day), 'trailing score')}.`}>
                <SegmentedControl label="Day" options={dayOptions(hunt)} value={day} onChange={setDay} />
              </Field>
              <div className="grid grid-cols-2 gap-3">
                <Field label="Time" required error={errors.time} hint={errors.time ? undefined : '0600 or 06:00'}>
                  {({ id, invalid }) => (
                    <TimeInput id={id} invalid={invalid} value={values.time} onChange={set('time')} onKeyDown={onEnter('time')} ref={setRef('time')} autoFocus />
                  )}
                </Field>
                <Field
                  label="Judge number"
                  required
                  error={errors.judgeNumber}
                  hint={judge ? <span className="text-ink">{judge.name}</span> : judgeUnknown ? <span className="text-warning-700">No judge {typedJudge}.</span> : undefined}
                >
                  {({ id, invalid }) => (
                    <Input
                      id={id}
                      type="number"
                      numeric
                      min={1}
                      invalid={invalid}
                      value={values.judgeNumber}
                      onChange={(event) => set('judgeNumber')(event.target.value)}
                      onKeyDown={onEnter('judgeNumber')}
                      ref={setRef('judgeNumber')}
                    />
                  )}
                </Field>
              </div>
              <div className="grid grid-cols-2 gap-3">
                <Field label="Dog number" required error={errors.dogNumber}>
                  {({ id, invalid }) => (
                    <Input
                      id={id}
                      type="text"
                      inputMode="numeric"
                      invalid={invalid}
                      value={values.dogNumber}
                      onChange={(event) => set('dogNumber')(event.target.value)}
                      onKeyDown={onEnter('dogNumber')}
                      ref={setRef('dogNumber')}
                      className="tabular"
                    />
                  )}
                </Field>
                <Field label="Points" required error={errors.points}>
                  {({ id, invalid }) => (
                    <Input
                      id={id}
                      type="number"
                      numeric
                      min={0}
                      step={1}
                      invalid={invalid}
                      value={values.points}
                      onChange={(event) => set('points')(event.target.value)}
                      ref={setRef('points')}
                    />
                  )}
                </Field>
              </div>
              {dogHint && (
                <p className="-mt-2 text-small text-ink-muted" aria-live="polite">
                  {dogHint}
                </p>
              )}
              <p className="text-small text-ink-muted">
                Enter moves to the next box and saves from the points. The judge is kept for the next score.
              </p>
            </PanelBody>
            <PanelFooter>
              {editing ? (
                <Button variant="secondary" onClick={() => startAgain({ keepJudge: true })} disabled={saving}>
                  Cancel
                </Button>
              ) : (
                <Button variant="secondary" onClick={() => startAgain({ keepJudge: false })} disabled={saving}>
                  Clear
                </Button>
              )}
              <Button variant="primary" type="submit" loading={saving} disabled={!huntExists}>
                {editing ? 'Save changes' : `Save ${word} score`}
              </Button>
            </PanelFooter>
          </Panel>
        </form>

        <Panel className="self-start">
          <PanelHeader
            title={`${TITLE[category]} scores, day ${day}`}
            description={
              loading
                ? 'Loading'
                : `${plural(visible.length, 'score')}, ${plural(pointsListed, 'point')}${needle ? `, dog ${needle}` : ''}. The score entered last is on top.`
            }
            actions={
              <Link to="/reports/hunting-and-trailing-scores" className="text-small font-medium text-pine-700 hover:underline">
                Print the scores
              </Link>
            }
          />
          <DataTable
            columns={columns}
            rows={shown}
            rowKey={(score) => score.id}
            rowClassName={(score) => (score.id === editing?.id ? 'bg-pine-50' : score.id === lastSavedId ? 'bg-brass-100/40' : '')}
            empty={
              loading ? (
                <p className="text-center text-small text-ink-muted">Loading scores</p>
              ) : needle ? (
                <EmptyState compact title={`No ${word} score on day ${day} for a dog number containing "${needle}"`} />
              ) : (
                <EmptyState
                  icon={LuClipboardList}
                  title={`No ${word} scores on day ${day}`}
                  description={`Enter one with the form: the time, the judge, the dog and the points. ${TITLE[category === 'HUNTING' ? 'TRAILING' : 'HUNTING']} scores are entered here too, with the switch at the top of the form.`}
                />
              )
            }
          />
          {visible.length > PAGE_SIZE && (
            <div className="border-t border-line px-4 py-2.5">
              <Pagination page={currentPage} pageSize={PAGE_SIZE} total={visible.length} onChange={setPage} noun="scores" />
            </div>
          )}
        </Panel>
      </div>

      <ConfirmDialog
        open={Boolean(pendingDelete)}
        onClose={() => setPendingDelete(null)}
        onConfirm={confirmDelete}
        busy={deleting}
        danger
        title={`Delete this ${pendingDelete ? WORD[pendingDelete.category] : ''} score?`}
        description={
          pendingDelete
            ? `Day ${pendingDelete.day}, ${formatTime(pendingDelete.time)}, judge ${pendingDelete.judgeNumber}: ${plural(pendingDelete.points, 'point')} for dog ${pendingDelete.dogNumber}${
                pendingDelete.dogName ? `, ${pendingDelete.dogName}` : ''
              }. The dog's total is recalculated.`
            : ''
        }
        confirmLabel="Delete score"
      />
    </>
  );
}

export default HuntingTrailing;
