import PropTypes from 'prop-types';
import { useEffect, useMemo, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useHunt } from '../hooks/useHunt';
import { timeScoringLabel } from '../lib/hunt';
import { formatTime } from '../lib/time';
import DataService from '../services/DataService';
import HuntService from '../services/HuntService.js';
import HuntForm, { emptyHunt } from './HuntForm';
import { Alert, Button, Dialog, PageHeader, STAKE_LABELS, useToast } from './ui';

/** How many rows of a list the confirmation shows before it says "and N more". */
const LISTED = 8;
const plural = (count, one, many = `${one}s`) => `${count} ${count === 1 ? one : many}`;
const crossLabel = (cross) => `Day ${cross.day}, ${formatTime(cross.time)}, judge ${cross.judgeNumber}`;
const payloadIsDual = (payload) => payload?.stake === 'DUAL';
/** The name of the backup saved before the hunt is rewritten, by what is rewritten. */
const backupName = (stakes, times) => (stakes && times ? 'before stake and time scoring change' : times ? 'before time scoring change' : 'before stake change');

/**
 * Typed-in points the last stake change left as they were. Kept for as long as the application is
 * open, so the list is still there after one of its crosses was opened and corrected.
 */
let keptByLastChange = [];

/** A list cut off after a few rows, with the number left out. */
function Shortened({ items, render }) {
  return (
    <ul className="mt-1.5 max-h-44 space-y-1 overflow-y-auto text-small text-ink-muted">
      {items.slice(0, LISTED).map(render)}
      {items.length > LISTED && <li>and {items.length - LISTED} more</li>}
    </ul>
  );
}

Shortened.propTypes = {
  items: PropTypes.array.isRequired,
  render: PropTypes.func.isRequired,
};

/** The crosses that hold a typed-in figure the new stakes would have changed, each with a link to open it. */
function KeptList({ kept }) {
  return (
    <ul className="mt-1.5 space-y-1">
      {kept.map((entry) => (
        <li key={`${entry.crossId}-${entry.dogNumber}`} className="flex flex-wrap items-baseline gap-x-3">
          <span>
            {crossLabel(entry)}: dog {entry.dogNumber} keeps <span className="font-semibold tabular">{entry.points}</span>, the scoring gives{' '}
            <span className="tabular">{entry.proposed}</span>
          </span>
          {entry.crossId && (
            <Link to={`/score-entry/view/${entry.crossId}`} state={{ from: '/hunt/edit' }} className="font-medium underline">
              Open the cross
            </Link>
          )}
        </li>
      ))}
    </ul>
  );
}

KeptList.propTypes = {
  kept: PropTypes.array.isRequired,
};

function EditHunt() {
  const navigate = useNavigate();
  const { hunt, loading, refresh } = useHunt();
  const toast = useToast();
  // A change of stakes or of the time scoring waiting to be confirmed: the hunt as it will be
  // saved, what the stakes change (`change`) and what the time scoring changes (`times`).
  const [pending, setPending] = useState(null);
  const [applying, setApplying] = useState(false);
  const [applyError, setApplyError] = useState('');
  const [kept, setKept] = useState(keptByLastChange);

  useEffect(() => {
    if (!loading && !hunt) navigate('/');
  }, [hunt, loading, navigate]);

  const initial = useMemo(
    () =>
      hunt
        ? {
            title: hunt.title || '',
            dates: hunt.dates || '',
            city: hunt.city || '',
            state: hunt.state || '',
            president: hunt.president || '',
            masterOfHounds: hunt.masterOfHounds || '',
            huntInterval: hunt.huntInterval ?? 0,
            intervalScoring: Boolean(hunt.intervalScoring),
            pointStep: hunt.pointStep ?? 5,
            firstDogPoints: hunt.firstDogPoints ?? 35,
            packScoring: Boolean(hunt.packScoring),
            packMinimumPoints: hunt.packMinimumPoints ?? 15,
            endurancePercentDay3: hunt.endurancePercentDay3 ?? emptyHunt.endurancePercentDay3,
            endurancePercentDay4: hunt.endurancePercentDay4 ?? emptyHunt.endurancePercentDay4,
            huntDays: hunt.huntDays ?? 4,
            stake: hunt.stake || 'ALL_AGE',
            stakeTypeRange: hunt.stakeTypeRange || emptyHunt.stakeTypeRange,
            stakeRange: hunt.stakeRange || emptyHunt.stakeRange,
            stakesByEvenOdd: Boolean(hunt.stakesByEvenOdd),
            evenNumbersDerby: Boolean(hunt.evenNumbersDerby),
          }
        : emptyHunt,
    [hunt],
  );

  const fieldErrors = (failure) => failure.response?.data?.fields || { title: 'The changes could not be saved. Check the log for details.' };

  const rememberKept = (list) => {
    keptByLastChange = list;
    setKept(list);
  };

  /** Save the hunt and say what happened. Returns the field errors when the server refuses it. */
  const save = async (payload, change, times) => {
    // Endurance is worked out from the days' speed and drive, so a new percentage moves the totals of dogs already scored.
    const enduranceChanged =
      payload.endurancePercentDay3 !== (hunt.endurancePercentDay3 ?? emptyHunt.endurancePercentDay3) ||
      payload.endurancePercentDay4 !== (hunt.endurancePercentDay4 ?? emptyHunt.endurancePercentDay4);
    const data = await HuntService.editHunt(payload);
    if (data instanceof Error) return fieldErrors(data);
    await refresh();
    const moved = change?.dogs?.length || 0;
    const rescored = change?.crosses?.length || 0;
    const stillTyped = change?.kept || [];
    const done = [];
    if (moved + rescored > 0) done.push(`${plural(moved, 'dog')} changed stake and ${plural(rescored, 'cross', 'crosses')} ${rescored === 1 ? 'was' : 'were'} scored again`);
    if (times) {
      const differ = times.changes?.length || 0;
      done.push(
        `every day was scored again by ${timeScoringLabel(payload).toLowerCase()}, and ${
          differ > 0 ? `the speed and drive changed in ${differ} of the ${times.dogDays} dogs' days` : 'no speed and drive changed'
        }`,
      );
    }
    if (enduranceChanged) done.push('the total of every dog was added up again with the new endurance');
    toast.success(done.length > 0 ? `Hunt updated: ${done.join('; ')}.` : 'Hunt updated.');
    if (change) rememberKept(stillTyped);
    // With typed-in figures to look at, the page stays open on their list, at the top of the page.
    if (stillTyped.length === 0) navigate('/');
    else window.scrollTo({ top: 0 });
    return null;
  };

  const handleSubmit = async (payload) => {
    // What the new stakes would do to the dogs and crosses already entered. Nothing is saved yet.
    const change = await HuntService.previewStakeChange(payload);
    if (change instanceof Error) return fieldErrors(change);
    const touches = (change.dogs?.length || 0) + (change.crosses?.length || 0) + (change.kept?.length || 0) > 0;
    // And what another time scoring (blocks or intervals, or other minutes) would do to the days
    // already scored. Asked only when it changes; a hunt without crosses has nothing to score again.
    const timesChanged = payload.intervalScoring !== Boolean(hunt.intervalScoring) || payload.huntInterval !== (hunt.huntInterval ?? 0);
    let times = null;
    if (timesChanged) {
      const preview = await HuntService.previewTimeScoring(payload);
      if (preview instanceof Error) return fieldErrors(preview);
      if (preview.dogDays > 0) times = preview;
    }
    if (!touches && !times) return save(payload, null, null);
    setApplyError('');
    setPending({ payload, change: touches ? change : null, times });
    return null;
  };

  const confirmChange = async () => {
    const { payload, change, times } = pending;
    setApplying(true);
    setApplyError('');
    // A copy of the hunt as it is, before dogs, crosses or days are rewritten.
    const stakesRewrite = Boolean(change) && change.dogs.length + change.crosses.length > 0;
    if (stakesRewrite || times) {
      const backup = await DataService.createBackup(backupName(stakesRewrite, Boolean(times)));
      if (!backup || !backup.file) {
        setApplying(false);
        setApplyError(`${backup?.message || 'The backup could not be saved.'} Nothing was changed.`);
        return;
      }
    }
    const errors = await save(payload, change, times);
    setApplying(false);
    if (errors) {
      setApplyError(Object.values(errors).join(' '));
      return;
    }
    setPending(null);
  };

  if (!hunt) return null;

  const change = pending?.change;
  const dogs = change?.dogs || [];
  const crosses = change?.crosses || [];
  const typed = change?.kept || [];
  const times = pending?.times;
  const dayChanges = times?.changes || [];
  const stakesRewrite = dogs.length + crosses.length > 0;

  return (
    <>
      <PageHeader backTo="/" backLabel="Home" title="Edit hunt" description="Changes apply to the current hunt only." />

      {kept.length > 0 && (
        <Alert tone="warning" title={`${plural(kept.length, 'typed-in figure')} kept by the last stake change`} className="mb-6">
          <p>
            These points were typed over the proposed ones, so they were left as typed although the dog&apos;s place on its ladder changed. Open each cross and correct
            the figure if it should follow the new stakes.
          </p>
          <KeptList kept={kept} />
          <button type="button" onClick={() => rememberKept([])} className="mt-2 font-medium underline">
            Done, hide this list
          </button>
        </Alert>
      )}

      <HuntForm
        initial={initial}
        title="Hunt details"
        description="Shown on every screen and printed report"
        submitLabel="Save changes"
        onSubmit={handleSubmit}
        onCancel={() => navigate('/')}
        rangesNote="Changing the ranges, or going from ranges to evens and odds or back, after dogs are registered moves every dog to the stake of its number, and the crosses already saved are scored again for the new stakes. Changing the stake of the hunt scores them again too. What changes is shown before anything is saved."
        timeScoringNote="Blocks never give a dog less than intervals do. Going from one to the other, or changing the minutes, after crosses are entered scores every day of the hunt again: the crosses keep their points, and which of them count is decided again. What changes is shown before anything is saved."
      />

      <Dialog
        open={Boolean(pending)}
        onClose={() => (applying ? undefined : setPending(null))}
        size="lg"
        title={change && times ? 'Change the stakes and the time scoring of this hunt?' : times ? 'Change the time scoring of this hunt?' : 'Change the stakes of this hunt?'}
        description={
          change && times
            ? 'The dogs and crosses already entered are brought in line with the new stakes, and every day is scored again.'
            : times
              ? 'Every day already scored is scored again. The crosses keep the points they were entered with.'
              : 'The dogs and crosses already entered are brought in line with the new stakes.'
        }
        footer={
          <>
            <Button variant="secondary" onClick={() => setPending(null)} disabled={applying}>
              Cancel
            </Button>
            <Button variant="primary" onClick={confirmChange} loading={applying}>
              {times ? (stakesRewrite ? 'Change both and save' : 'Score again and save') : stakesRewrite ? 'Change stakes and save' : 'Save changes'}
            </Button>
          </>
        }
      >
        {pending && (
          <div className="flex flex-col gap-4 text-body">
            {applyError && <Alert tone="danger">{applyError}</Alert>}
            {change && (
            <div>
              <p className="font-medium">
                {dogs.length > 0 ? `${plural(dogs.length, 'dog moves', 'dogs move')} to another stake` : 'No dog changes stake'}
              </p>
              {dogs.length > 0 && (
                <Shortened
                  items={dogs}
                  render={(dog) => (
                    <li key={dog.number}>
                      <span className="font-semibold tabular text-ink">{dog.number}</span> {dog.name}: {STAKE_LABELS[dog.from] || dog.from} to{' '}
                      <span className="text-ink">{STAKE_LABELS[dog.to] || dog.to}</span>
                    </li>
                  )}
                />
              )}
            </div>
            )}
            {change && (
            <div>
              <p className="font-medium">
                {crosses.length > 0 ? `${plural(crosses.length, 'saved cross is', 'saved crosses are')} scored again` : 'No saved cross changes'}
              </p>
              {crosses.length > 0 ? (
                <Shortened
                  items={crosses}
                  render={(cross) => (
                    <li key={cross.crossId ?? crossLabel(cross)}>
                      <span className="text-ink">{crossLabel(cross)}</span>:{' '}
                      <span className="tabular">{cross.points.map((point) => `dog ${point.dogNumber} ${point.from} to ${point.to}`).join(', ')}</span>
                    </li>
                  )}
                />
              ) : (
                <p className="mt-1 text-small text-ink-muted">
                  {payloadIsDual(pending.payload)
                    ? 'No cross holds proposed points that depend on these dogs.'
                    : 'This hunt has one ladder for every dog, so points do not depend on the stake.'}
                </p>
              )}
            </div>
            )}
            {typed.length > 0 && (
              <Alert tone="warning" title={`${plural(typed.length, 'typed-in figure is', 'typed-in figures are')} kept`}>
                <p>Points a judge typed over the proposal stay as typed. They are listed on this page after saving, with a link to each cross.</p>
                <Shortened
                  items={typed}
                  render={(entry) => (
                    <li key={`${entry.crossId}-${entry.dogNumber}`} className="text-warning-700">
                      {crossLabel(entry)}: dog {entry.dogNumber} keeps {entry.points}, the scoring gives {entry.proposed}
                    </li>
                  )}
                />
              </Alert>
            )}
            {times && (
              <div>
                <p className="font-medium">
                  {timeScoringLabel(hunt)} become {timeScoringLabel(pending.payload).toLowerCase()}
                </p>
                <p className="mt-1 text-small text-ink-muted">
                  Each dog&apos;s day is scored again, {times.dogDays} in all.{' '}
                  {dayChanges.length > 0 ? `In ${dayChanges.length} of them the speed and drive changes:` : 'In none of them does the speed and drive change.'}
                  {change ? ' The figures are worked out on the points as they are now, before the stakes change them.' : ''}
                </p>
                {dayChanges.length > 0 && (
                  <Shortened
                    items={dayChanges}
                    render={(entry) => (
                      <li key={`${entry.day}-${entry.dogNumber}`}>
                        <span className="text-ink">Day {entry.day}</span>, dog <span className="font-semibold tabular text-ink">{entry.dogNumber}</span> {entry.dogName}: speed and
                        drive <span className="tabular">{entry.from}</span> to <span className="tabular text-ink">{entry.to}</span>
                      </li>
                    )}
                  />
                )}
              </div>
            )}
            {(stakesRewrite || times) && (
              <p className="text-small text-ink-muted">
                Standings are recalculated. A backup of the hunt as it is now is saved first, named &quot;{backupName(stakesRewrite, Boolean(times))}&quot; on the Backups
                page, so the change can be undone.
              </p>
            )}
          </div>
        )}
      </Dialog>
    </>
  );
}

export default EditHunt;
