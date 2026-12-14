/**
 * The dogs of a cross in crossing order: its scores, and between them the numbers that were skipped
 * when the cross was entered because no dog is registered under them. The server gives both lists
 * with their place in the cross (`position`, counted from 1 over all of them).
 *
 * Each entry carries `unregistered` (true for a skipped number, which has no points) and a `key`
 * that is unique in the cross: a score and a skipped number may have the same id.
 */
export function crossEntries(cross) {
  const scores = (cross?.scores || []).map((score) => ({ ...score, unregistered: false, key: `s${score.id}` }));
  const skipped = (cross?.unregistered || []).map((entry) => ({ ...entry, unregistered: true, key: `u${entry.id}` }));
  return [...scores, ...skipped].sort((a, b) => (a.position ?? 0) - (b.position ?? 0));
}

/** "12", "12 and 15", "12, 15 and 20". */
export function listNumbers(numbers) {
  const list = numbers.map(String);
  if (list.length <= 1) return list.join('');
  return `${list.slice(0, -1).join(', ')} and ${list[list.length - 1]}`;
}

/**
 * What is still to settle about a skipped number, in a few words: nothing is registered under it,
 * or a dog was registered under it afterwards and has no score in this cross yet.
 */
export function unregisteredNote(entries) {
  const unknown = entries.filter((entry) => !entry.registered).map((entry) => entry.dogNumber);
  const since = entries.filter((entry) => entry.registered).map((entry) => entry.dogNumber);
  const parts = [];
  if (unknown.length > 0) parts.push(`${unknown.length === 1 ? 'dog' : 'dogs'} ${listNumbers(unknown)} not registered`);
  if (since.length > 0) parts.push(`${since.length === 1 ? 'dog' : 'dogs'} ${listNumbers(since)} registered since, not scored`);
  return parts.join('; ');
}
