import PropTypes from 'prop-types';
import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { LuClipboardList, LuPencil, LuTrash2, LuTriangleAlert } from 'react-icons/lu';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { useHunt } from '../hooks/useHunt';
import { crossEntries } from '../lib/crosses';
import { huntDays, isDualHunt, isIntervalScoring, scoringMinutes, showsStake, STAKE_VIEWS } from '../lib/hunt';
import { pageCount, pageOf } from '../lib/paging';
import { formatTime } from '../lib/time';
import DogService from '../services/DogService';
import {
  Alert,
  Badge,
  Button,
  ConfirmDialog,
  EmptyState,
  Field,
  Input,
  PageHeader,
  Pagination,
  Panel,
  PanelBody,
  SearchInput,
  SegmentedControl,
  Select,
  STAKE_LABELS,
  StakeBadge,
  useToast,
} from './ui';

const ORDERS = [
  { value: 'time', label: 'By cross time' },
  { value: 'entered', label: 'Last entered first' },
];

/** Crosses drawn at a time. A whole hunt is thousands of rows, which no page stays quick with. */
const PAGE_SIZE = 50;
const PATH = '/score-entry/view';

/** The minute of the day of a time as the server sends it ("07:04:00"). */
const minuteOfDay = (time) => {
  const [hours, minutes] = String(time ?? '').split(':').map(Number);
  return (hours || 0) * 60 + (minutes || 0);
};

/** What the list shows, read from the address: Edit comes back to the same day, page and filters. */
function readView(search) {
  const params = new URLSearchParams(search);
  const day = params.get('day');
  return {
    day: day === 'all' || /^[0-9]+$/.test(day || '') ? day : null,
    judge: /^[0-9]+$/.test(params.get('judge') || '') ? params.get('judge') : '',
    search: params.get('dog') || '',
    stakeView: STAKE_VIEWS.some((option) => option.value === params.get('stake')) ? params.get('stake') : 'ALL',
    order: params.get('order') === 'entered' ? 'entered' : 'time',
    page: Math.max(1, Number.parseInt(params.get('page') || '1', 10) || 1),
  };
}

function writeView({ day, judge, search, stakeView, order, page }) {
  const params = new URLSearchParams();
  if (day) params.set('day', day);
  if (judge.trim()) params.set('judge', judge.trim());
  if (search.trim()) params.set('dog', search.trim());
  if (stakeView !== 'ALL') params.set('stake', stakeView);
  if (order !== 'time') params.set('order', order);
  if (page > 1) params.set('page', String(page));
  const query = params.toString();
  return query ? `?${query}` : '';
}

/**
 * Why a cross does not count in a hunt scored by intervals: the cross or two crosses of the dog,
 * less than the hunt's minutes away, that are kept instead because they give the dog more.
 */
function NotKept({ times, apart }) {
  if (times.length === 0) return <span className="text-ink-faint">No</span>;
  return (
    <span
      className="whitespace-nowrap text-ink-faint"
      title={`Less than ${apart} minutes from the dog's cross${times.length > 1 ? 'es' : ''} at ${times.join(' and ')}, which ${times.length > 1 ? 'are' : 'is'} kept: that gives the dog the higher total.`}
    >
      No, {times.join(' and ')} kept
    </span>
  );
}

NotKept.propTypes = {
  times: PropTypes.arrayOf(PropTypes.string).isRequired,
  apart: PropTypes.number.isRequired,
};

/**
 * The crosses of a day with their dogs grouped under them, the way the judge's card reads, a page
 * at a time. A cross is corrected or deleted as a whole: Edit opens it on the score entry page.
 * A dog number that was skipped because it is not registered is listed at its place in the cross,
 * marked and without points, until the cross is corrected.
 *
 * Only the chosen day is loaded, and only one page of it is drawn. The page opens on the latest day
 * that has crosses; the filters look through every cross of the chosen day.
 */
function ViewScores() {
  const toast = useToast();
  const navigate = useNavigate();
  const location = useLocation();
  const { hunt, loading: huntLoading } = useHunt();
  const dual = isDualHunt(hunt);
  const initial = useRef(readView(location.search)).current;
  const [search, setSearch] = useState(initial.search);
  const [day, setDay] = useState(initial.day); // null until the days with crosses are known
  const [judge, setJudge] = useState(initial.judge);
  const [stakeView, setStakeView] = useState(initial.stakeView);
  const [order, setOrder] = useState(initial.order);
  const [page, setPage] = useState(initial.page);
  const [dayCounts, setDayCounts] = useState(null); // crosses per day, null while loading
  const [crosses, setCrosses] = useState([]); // the crosses of the chosen day
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [pendingDelete, setPendingDelete] = useState(null);
  const [deleting, setDeleting] = useState(false);
  const listRef = useRef(null);
  const turned = useRef(false);

  // Which days have crosses: the page opens on the latest of them. Asked once the hunt is known,
  // so opening the application on this page does not ask twice.
  useEffect(() => {
    if (huntLoading) return undefined;
    let cancelled = false;
    DogService.getCrossDays().then((rows) => {
      if (cancelled) return;
      const counts = Array.isArray(rows) ? rows : [];
      setDayCounts(counts);
      setDay((current) => current ?? (counts.length > 0 ? String(counts[counts.length - 1].day) : 'all'));
    });
    return () => {
      cancelled = true;
    };
  }, [hunt, huntLoading]);

  // The crosses of the chosen day, or of the whole hunt when every day is asked for.
  useEffect(() => {
    if (huntLoading || day === null) return undefined;
    let cancelled = false;
    setLoading(true);
    setCrosses([]);
    DogService.getCrosses(day === 'all' ? {} : { day: Number(day) }).then((response) => {
      if (cancelled) return;
      if (Array.isArray(response)) {
        setCrosses(response);
        setError('');
      } else {
        setError(response?.message || 'The scores could not be loaded.');
      }
      setLoading(false);
    });
    return () => {
      cancelled = true;
    };
  }, [day, hunt, huntLoading]);

  useEffect(() => {
    if (!dual) setStakeView('ALL');
  }, [dual]);

  // The address follows the list, so the list is found again as it was left.
  const query = day === null ? location.search : writeView({ day, judge, search, stakeView, order, page });
  useEffect(() => {
    if (query !== location.search) navigate({ pathname: PATH, search: query }, { replace: true });
  }, [query, location.search, navigate]);

  // A changed filter starts again at the first page.
  const filter = (setter) => (value) => {
    setter(value);
    setPage(1);
  };
  const turnTo = (next) => {
    turned.current = true;
    setPage(next);
  };
  useEffect(() => {
    if (!turned.current) return;
    turned.current = false;
    listRef.current?.scrollIntoView({ block: 'start' });
  }, [page]);

  const confirmDelete = async () => {
    setDeleting(true);
    const response = await DogService.removeCross(pendingDelete.id);
    setDeleting(false);
    if (response) {
      toast.error(response.message || 'The cross could not be deleted.');
      return;
    }
    setCrosses((current) => current.filter((cross) => cross.id !== pendingDelete.id));
    setDayCounts((current) =>
      (current || []).map((entry) => (entry.day === pendingDelete.day ? { ...entry, crosses: entry.crosses - 1 } : entry)).filter((entry) => entry.crosses > 0),
    );
    toast.success(`Cross at ${formatTime(pendingDelete.time)} on day ${pendingDelete.day} deleted. Standings are recalculated.`);
    setPendingDelete(null);
  };

  // By intervals a cross that does not count is close to one or two of the dog's that are kept.
  // The kept crosses of each dog and day, so every cross left out can name the ones kept instead.
  const byIntervals = isIntervalScoring(hunt);
  const apart = scoringMinutes(hunt);
  const keptTimes = useMemo(() => {
    const kept = new Map();
    if (!byIntervals) return kept;
    crosses.forEach((cross) =>
      cross.scores.forEach((score) => {
        if (!score.counted) return;
        const key = `${cross.day}|${score.dogNumber}`;
        if (!kept.has(key)) kept.set(key, []);
        kept.get(key).push(cross.time);
      }),
    );
    return kept;
  }, [crosses, byIntervals]);
  const keptInstead = (cross, score) => {
    const at = minuteOfDay(cross.time);
    return (keptTimes.get(`${cross.day}|${score.dogNumber}`) || [])
      .filter((time) => Math.abs(minuteOfDay(time) - at) < apart)
      .sort((a, b) => minuteOfDay(a) - minuteOfDay(b))
      .map(formatTime);
  };

  const needle = search.trim();
  const matchesSearch = useCallback((score) => Boolean(needle) && String(score.dogNumber ?? '').includes(needle), [needle]);

  // A cross is listed when it passes every filter; with a stake chosen only that stake's dogs are
  // shown in it (their ladder), while a dog search shows the whole cross the dog was in. A number
  // that is not registered has no stake: it is listed with all dogs, and found by the dog search.
  const visible = useMemo(() => {
    const judgeNumber = judge.trim();
    const listed = crosses
      .filter((cross) => !judgeNumber || String(cross.judgeNumber) === judgeNumber)
      .map((cross) => (stakeView === 'ALL' ? cross : { ...cross, scores: cross.scores.filter((score) => score.stake === stakeView), unregistered: [] }))
      .map((cross) => ({ ...cross, entries: crossEntries(cross) }))
      .filter((cross) => cross.entries.length > 0)
      .filter((cross) => !needle || cross.entries.some(matchesSearch));
    return order === 'entered' ? [...listed].sort((a, b) => b.id - a.id) : listed;
  }, [crosses, judge, stakeView, needle, matchesSearch, order]);

  const shown = pageOf(visible, page, PAGE_SIZE);
  const paged = visible.length > PAGE_SIZE;
  const currentPage = Math.min(page, pageCount(visible.length, PAGE_SIZE));

  const countOf = (value) => (dayCounts || []).find((entry) => String(entry.day) === value)?.crosses ?? 0;
  const totalCrosses = (dayCounts || []).reduce((sum, entry) => sum + entry.crosses, 0);
  const dayOptions = [
    ...huntDays(hunt).map((d) => ({ value: String(d), label: dayCounts ? `Day ${d} (${countOf(String(d))})` : `Day ${d}` })),
    { value: 'all', label: dayCounts ? `All days (${totalCrosses})` : 'All days' },
  ];
  // A day of an earlier address that the hunt no longer has is still offered, so the list says what it shows.
  if (day && day !== 'all' && !dayOptions.some((option) => option.value === day)) dayOptions.unshift({ value: day, label: `Day ${day} (${countOf(day)})` });

  const scoreCount = visible.reduce((total, cross) => total + cross.scores.length, 0);
  const filtered = judge.trim() !== '' || needle !== '' || stakeView !== 'ALL';
  const summary = loading
    ? 'Loading'
    : `${visible.length} ${visible.length === 1 ? 'cross' : 'crosses'}, ${scoreCount} ${scoreCount === 1 ? 'score' : 'scores'}${day && day !== 'all' ? `, day ${day}` : ''}${
        judge.trim() ? `, judge ${judge.trim()}` : ''
      }${stakeView !== 'ALL' ? `, ${STAKE_LABELS[stakeView].toLowerCase()}` : ''}${needle ? `, dog ${needle}` : ''}`;

  const pager = paged ? <Pagination page={currentPage} pageSize={PAGE_SIZE} total={visible.length} onChange={turnTo} noun="crosses" /> : null;
  const cell = 'px-4 py-2 align-middle';

  return (
    <>
      <PageHeader
        title="Scores"
        description={`The crosses recorded in this hunt, a day at a time, with their dogs in crossing order. ${byIntervals ? `This hunt is scored by intervals: a dog keeps one cross in any ${apart} minutes, the ones that give its highest total.` : 'A counted score is the dog\u2019s highest in its block.'} Edit opens a cross to correct its time, judge, dogs or points.`}
        actions={<SearchInput value={search} onChange={filter(setSearch)} placeholder="Find by dog number" className="w-56" />}
      />

      {error && <Alert tone="danger" title={error} className="mb-6" />}

      <Panel className="mb-6">
        <PanelBody className="flex flex-wrap items-end gap-4">
          <Field label="Day" className="w-40">
            {({ id }) => (
              <Select id={id} value={day ?? ''} onChange={(event) => filter(setDay)(event.target.value)} disabled={day === null}>
                {day === null && <option value="">Loading</option>}
                {dayOptions.map((option) => (
                  <option key={option.value} value={option.value}>
                    {option.label}
                  </option>
                ))}
              </Select>
            )}
          </Field>
          <Field label="Judge number" className="w-36">
            {({ id }) => <Input id={id} type="number" numeric min={1} value={judge} onChange={(event) => filter(setJudge)(event.target.value)} placeholder="Every judge" />}
          </Field>
          {dual && (
            <Field label="Stake" className="w-40">
              {({ id }) => (
                <Select id={id} value={stakeView} onChange={(event) => filter(setStakeView)(event.target.value)}>
                  {STAKE_VIEWS.map((option) => (
                    <option key={option.value} value={option.value}>
                      {option.label}
                    </option>
                  ))}
                </Select>
              )}
            </Field>
          )}
          <Field label="Order">
            <SegmentedControl label="Order" options={ORDERS} value={order} onChange={filter(setOrder)} />
          </Field>
          <p className="ml-auto pb-2 text-small text-ink-muted">{summary}</p>
        </PanelBody>
      </Panel>

      <Panel ref={listRef} className="scroll-mt-4">
        {visible.length === 0 ? (
          <div className="px-4 py-10">
            {loading || day === null ? (
              <p className="text-center text-small text-ink-muted">Loading scores</p>
            ) : filtered ? (
              <EmptyState compact title="No crosses match" description="Change the day, judge, stake or dog number." />
            ) : totalCrosses > 0 ? (
              <EmptyState compact title={`No crosses on day ${day}`} description="Choose another day, or every day." />
            ) : (
              <EmptyState
                icon={LuClipboardList}
                title="No scores recorded"
                description="Crosses entered on the scoring page appear here."
                action={
                  <Link to="/score-entry/enter" className="text-small font-medium text-pine-700 hover:underline">
                    Enter scores
                  </Link>
                }
              />
            )}
          </div>
        ) : (
          <>
            {pager && <div className="border-b border-line px-4 py-2.5">{pager}</div>}
            <div className="w-full overflow-x-auto">
              <table className="w-full border-collapse text-body">
                <thead>
                  <tr className="border-b border-line-strong text-small font-medium text-ink-muted">
                    <th scope="col" className="w-14 px-4 py-2.5 text-right font-medium">
                      Place
                    </th>
                    <th scope="col" className="w-20 px-4 py-2.5 text-right font-medium">
                      Dog
                    </th>
                    <th scope="col" className="px-4 py-2.5 text-left font-medium">
                      Name
                    </th>
                    <th scope="col" className="w-24 px-4 py-2.5 text-right font-medium">
                      Points
                    </th>
                    <th scope="col" className={`${byIntervals ? 'w-64' : 'w-40'} px-4 py-2.5 text-left font-medium`}>
                      Counted
                    </th>
                  </tr>
                </thead>
                {shown.map((cross) => (
                  <tbody key={cross.id} className="border-b border-line-strong last:border-b-0">
                    <tr className="bg-sunken">
                      <th scope="rowgroup" colSpan={5} className="px-4 py-2 text-left font-normal">
                        <div className="flex flex-wrap items-center gap-x-5 gap-y-1">
                          <span className="font-semibold text-ink">Day {cross.day}</span>
                          <span className="tabular font-semibold text-ink">{formatTime(cross.time)}</span>
                          <span className="text-ink">
                            Judge {cross.judgeNumber}
                            {cross.judgeName ? <span className="text-ink-muted">, {cross.judgeName}</span> : null}
                          </span>
                          <span className="text-small text-ink-muted">
                            {cross.entries.length} {cross.entries.length === 1 ? 'dog' : 'dogs'}
                            {stakeView !== 'ALL' ? `, ${STAKE_LABELS[stakeView].toLowerCase()} only` : ''}
                          </span>
                          {cross.unregistered?.length > 0 && (
                            <Badge tone="warning">
                              {cross.unregistered.length} not registered
                            </Badge>
                          )}
                          <span className="ml-auto flex items-center gap-2">
                            <Button size="sm" icon={LuPencil} onClick={() => navigate(`${PATH}/${cross.id}`, { state: { from: `${PATH}${query}` } })}>
                              Edit
                            </Button>
                            <Button size="sm" variant="danger" icon={LuTrash2} onClick={() => setPendingDelete(cross)} aria-label={`Delete the cross at ${formatTime(cross.time)} on day ${cross.day}`}>
                              Delete
                            </Button>
                          </span>
                        </div>
                      </th>
                    </tr>
                    {cross.entries.map((score) =>
                      score.unregistered ? (
                        <tr key={score.key} className={`border-t border-line ${matchesSearch(score) ? 'bg-brass-100/50' : ''}`}>
                          <td className={`${cell} text-right font-serif text-[15px] text-ink-faint tabular`}>{score.position}</td>
                          <td className={`${cell} text-right font-semibold tabular`}>{score.dogNumber}</td>
                          <td className={cell} colSpan={3}>
                            <span className="inline-flex flex-wrap items-center gap-x-2 gap-y-1 text-warning-700">
                              <LuTriangleAlert size={14} aria-hidden />
                              {score.registered ? (
                                <span>
                                  Registered since{score.dogName ? ` as ${score.dogName}` : ''}, not scored in this cross. Edit the cross and save it to give the dog its points.
                                </span>
                              ) : (
                                <span>Not registered: skipped when the cross was entered, no points. Edit the cross once the judge has said which dog it was.</span>
                              )}
                            </span>
                          </td>
                        </tr>
                      ) : (
                      <tr key={score.key} className={`border-t border-line ${matchesSearch(score) ? 'bg-brass-100/50' : ''} ${score.counted ? '' : 'text-ink-muted'}`}>
                        <td className={`${cell} text-right font-serif text-[15px] text-ink-faint tabular`}>{score.position}</td>
                        <td className={`${cell} text-right font-semibold tabular`}>{score.dogNumber}</td>
                        <td className={cell}>
                          {score.registered ? (
                            <span className="inline-flex items-center gap-2">
                              <span>{score.dogName}</span>
                              {showsStake(hunt, score.stake) && (stakeView === 'ALL' || score.stake !== stakeView) && <StakeBadge stake={score.stake} />}
                              {score.scratched && <Badge tone="warning">Scratched</Badge>}
                            </span>
                          ) : (
                            <span className="text-ink-faint">Not registered</span>
                          )}
                        </td>
                        <td className={`${cell} text-right font-semibold tabular`}>{score.points}</td>
                        <td className={cell}>
                          {score.counted ? (
                            <span className="text-success-700">Yes</span>
                          ) : byIntervals ? (
                            <NotKept times={keptInstead(cross, score)} apart={apart} />
                          ) : (
                            <span className="text-ink-faint" title="A higher cross of this dog in the same block counts instead.">
                              No, block {score.interval}
                            </span>
                          )}
                        </td>
                      </tr>
                      ),
                    )}
                  </tbody>
                ))}
              </table>
            </div>
            {pager && <div className="border-t border-line px-4 py-2.5">{pager}</div>}
          </>
        )}
      </Panel>

      <ConfirmDialog
        open={Boolean(pendingDelete)}
        onClose={() => setPendingDelete(null)}
        onConfirm={confirmDelete}
        busy={deleting}
        danger
        title="Delete this cross?"
        description={
          pendingDelete
            ? `Day ${pendingDelete.day}, ${formatTime(pendingDelete.time)}, judge ${pendingDelete.judgeNumber}: ${
                crosses.find((cross) => cross.id === pendingDelete.id)?.scores.length ?? pendingDelete.scores.length
              } dog scores are removed and the standings are recalculated. To take one dog out, edit the cross instead.`
            : ''
        }
        confirmLabel="Delete cross"
      />
    </>
  );
}

export default ViewScores;
