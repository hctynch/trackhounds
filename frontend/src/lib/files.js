/** How files are described on the pages that list them: their size and when they were saved. */

/** "184 KB" or "1.2 MB"; empty when the size is not known. */
export function formatSize(bytes) {
  if (!bytes && bytes !== 0) return '';
  if (bytes < 1024 * 1024) return `${Math.max(1, Math.round(bytes / 1024))} KB`;
  if (bytes < 1024 * 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  return `${(bytes / (1024 * 1024 * 1024)).toFixed(1)} GB`;
}

/** A saved-at time as the computer writes dates: "Dec 3, 2026, 2:05 PM". Accepts an ISO string or milliseconds. */
export function formatWhen(when) {
  if (!when && when !== 0) return '';
  const date = new Date(when);
  return Number.isNaN(date.getTime()) ? String(when) : date.toLocaleString([], { dateStyle: 'medium', timeStyle: 'short' });
}

/** What a hunt file holds, on one line: "March 14 to 16, 2026 · 48 dogs · 3451 scores". */
export function huntLine(hunt) {
  if (!hunt) return '';
  const parts = [];
  if (hunt.dates) parts.push(hunt.dates);
  if (hunt.dogs !== undefined) parts.push(`${hunt.dogs} ${hunt.dogs === 1 ? 'dog' : 'dogs'}`);
  if (hunt.scores !== undefined) parts.push(`${hunt.scores} ${hunt.scores === 1 ? 'score' : 'scores'}`);
  return parts.join(' · ');
}
