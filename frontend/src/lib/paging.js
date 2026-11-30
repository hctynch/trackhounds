// Long lists are drawn a page at a time. These two functions are the whole rule, shared by the
// pages and by the Pagination control.

/** How many pages a list of `total` rows has, never less than one. */
export function pageCount(total, pageSize) {
  return Math.max(1, Math.ceil(total / pageSize));
}

/**
 * The rows of one page. A page number past the end gives the last page, so a list that got
 * shorter (a filter, a deleted row) never shows an empty page.
 */
export function pageOf(rows, page, pageSize) {
  const current = Math.min(Math.max(1, page), pageCount(rows.length, pageSize));
  return rows.slice((current - 1) * pageSize, current * pageSize);
}
