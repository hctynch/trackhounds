import PropTypes from 'prop-types';
import { LuChevronLeft, LuChevronRight } from 'react-icons/lu';
import { pageCount } from '../../lib/paging';
import Button from './Button';

/**
 * Previous and Next for a long list, with the rows shown and the page. Long lists are drawn a page
 * at a time: the pages stay quick however long the hunt gets.
 */
function Pagination({ page, pageSize, total, onChange, noun = 'rows', className = '' }) {
  const pages = pageCount(total, pageSize);
  const current = Math.min(Math.max(1, page), pages);
  const first = total === 0 ? 0 : (current - 1) * pageSize + 1;
  const last = Math.min(total, current * pageSize);
  return (
    <nav aria-label={`Pages of ${noun}`} className={`flex flex-wrap items-center justify-between gap-x-4 gap-y-2 ${className}`}>
      <p className="text-small text-ink-muted tabular" aria-live="polite">
        {first} to {last} of {total} {noun}
      </p>
      <div className="flex items-center gap-2">
        <Button size="sm" icon={LuChevronLeft} disabled={current <= 1} onClick={() => onChange(current - 1)}>
          Previous
        </Button>
        <span className="min-w-24 text-center text-small text-ink-muted tabular">
          Page {current} of {pages}
        </span>
        <Button size="sm" disabled={current >= pages} onClick={() => onChange(current + 1)}>
          Next
          <LuChevronRight size={16} aria-hidden />
        </Button>
      </div>
    </nav>
  );
}

Pagination.propTypes = {
  page: PropTypes.number.isRequired,
  pageSize: PropTypes.number.isRequired,
  total: PropTypes.number.isRequired,
  onChange: PropTypes.func.isRequired,
  noun: PropTypes.string,
  className: PropTypes.string,
};

export default Pagination;
