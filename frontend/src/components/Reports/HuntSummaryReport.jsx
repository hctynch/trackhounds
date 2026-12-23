import ReportService from '../../services/ReportService';
import { huntLocation, ladderPreview, timeScoringLabel } from '../../lib/hunt';
import { STAKE_LABELS } from '../ui';
import { dogLabel } from './format';

const stakeLabel = (stake) => STAKE_LABELS[stake] || String(stake || '');

/**
 * The one-page front sheet for the hunt's paperwork: settings, how many dogs and judges took part,
 * what happened each day, the top placings per stake, and the scratches.
 */
const HuntSummaryReport = {
  title: 'Hunt summary',
  description: 'One page with the hunt details and settings, entries, each day at a glance, the top placings, the special awards and the scratches.',

  fetchData: async () => {
    const title = 'Hunt summary';
    try {
      const summary = await ReportService.getHuntSummary();
      if (!summary || !summary.hunt) return { title, data: [] };
      const { hunt, counts = {}, days = [], placings = [], scratches = [], awards = [] } = summary;
      const dual = hunt.stake === 'DUAL';

      const facts = [
        { label: 'Hunt', value: hunt.title },
        { label: 'Dates', value: hunt.dates },
        { label: 'Location', value: huntLocation(hunt) },
        { label: 'President', value: hunt.president },
        { label: 'Master of Hounds', value: hunt.masterOfHounds },
        { label: 'Stake', value: stakeLabel(hunt.stake) },
        { label: 'Days', value: hunt.huntDays },
        // Blocks from each day's start time, or intervals wherever the crosses fall, and the minutes.
        { label: 'Time scoring', value: timeScoringLabel(hunt) },
        {
          label: hunt.packScoring ? 'Points (pack scoring)' : 'Points',
          value: hunt.packScoring
            ? `${ladderPreview(hunt.firstDogPoints, hunt.pointStep, hunt.packMinimumPoints, 6)}: never below ${hunt.packMinimumPoints}`
            : `${hunt.firstDogPoints} for the first dog, ${hunt.pointStep} less each`,
        },
        // The share of a day's speed and drive that endurance adds, for each day of the hunt.
        ...(Array.isArray(hunt.endurancePercents) && hunt.endurancePercents.length > 0
          ? [{ label: 'Endurance', value: hunt.endurancePercents.map((percent, index) => `${index === 0 ? 'Day' : 'day'} ${index + 1} ${percent}%`).join(', ') }]
          : []),
        { label: 'Dogs entered', value: dual ? `${counts.dogs} (${counts.allAgeDogs} all age, ${counts.derbyDogs} derby)` : counts.dogs },
        // Only a hunt that has such dogs says how many.
        ...(counts.oneDayOptionDogs > 0 ? [{ label: 'One Day Option', value: `${counts.oneDayOptionDogs} ${counts.oneDayOptionDogs === 1 ? 'dog' : 'dogs'}` }] : []),
        { label: 'Judges', value: counts.judges },
        { label: 'Crosses recorded', value: `${counts.crosses} (${counts.scores} dog placings)` },
        { label: 'Hunting and trailing', value: `${counts.huntingScores ?? 0} hunting scores, ${counts.trailingScores ?? 0} trailing scores` },
      ];

      const placingsFor = (stake) =>
        placings
          .filter((row) => row.stake === stake)
          .map((row) => [String(row.place), String(row.dogNumber), dogLabel(row), row.owner || '', String(row.totalPoints)]);
      const placingColumns = ['Place', 'Dog', 'Name', 'Owner', 'Total points'];
      const placingSections = dual
        ? [
            { title: 'All age placings', columns: placingColumns, data: placingsFor('ALL_AGE'), emptyText: 'No all age dog has scored yet.' },
            { title: 'Derby placings', columns: placingColumns, data: placingsFor('DERBY'), emptyText: 'No derby dog has scored yet.' },
          ]
        : [{ title: 'Placings', columns: placingColumns, data: placingsFor(hunt.stake), emptyText: 'No dog has scored yet.' }];

      return {
        title,
        facts,
        sections: [
          {
            title: 'Each day',
            columns: ['Day', 'Start time', 'Crosses', 'Dog placings', 'Dogs scored', 'Hunting scores', 'Trailing scores', 'Scratches'],
            data: days.map((day) => [
              String(day.day),
              day.startTime || 'not started',
              String(day.crosses),
              String(day.scores),
              String(day.dogsScored),
              String(day.huntingScores ?? 0),
              String(day.trailingScores ?? 0),
              String(day.scratches),
            ]),
          },
          ...placingSections,
          {
            title: `Special awards (${awards.length})`,
            columns: dual ? ['Award', 'Dog', 'Name', 'Stake', 'Owner', 'Notes'] : ['Award', 'Dog', 'Name', 'Owner', 'Notes'],
            data: awards.map((row) => {
              const name = dogLabel({ dogName: row.dogName || '', scratched: row.scratched, oneDayOption: row.oneDayOption });
              const cells = [row.title || '', String(row.dogNumber ?? ''), name];
              if (dual) cells.push(stakeLabel(row.stake));
              cells.push(row.owner || '', row.notes || '');
              return cells;
            }),
            emptyText: 'No special award has been entered.',
          },
          {
            title: `Scratches (${scratches.length})`,
            columns: ['Day', 'Dog', 'Name', 'Time', 'Judge', 'Reason'],
            // The sheet is about the scratch, so only the One Day Option is marked on the name here.
            data: scratches.map((row) => [String(row.day), String(row.dogNumber), dogLabel({ dogName: row.dogName || '', oneDayOption: row.oneDayOption }), row.time || '', String(row.judgeNumber ?? ''), row.reason || '']),
            emptyText: 'No dog was scratched.',
          },
        ],
        data: [],
      };
    } catch (error) {
      console.error('Error fetching hunt summary:', error);
      return { title, data: [] };
    }
  },
};

export default HuntSummaryReport;
