import PropTypes from 'prop-types';
import { LuExternalLink } from 'react-icons/lu';
import { openExternal } from '../../lib/download';

/**
 * A link that leaves the application. In the application window it is handed to the system
 * browser through the window's bridge; in a browser it opens a new tab.
 */
function ExternalLink({ href, children, className = '' }) {
  return (
    <a
      href={href}
      target="_blank"
      rel="noopener noreferrer"
      onClick={(event) => openExternal(event, href)}
      className={`inline-flex items-center gap-1 font-medium text-pine-700 underline-offset-2 hover:underline ${className}`}
    >
      {children}
      <LuExternalLink size={13} aria-hidden />
    </a>
  );
}

ExternalLink.propTypes = {
  href: PropTypes.string.isRequired,
  children: PropTypes.node,
  className: PropTypes.string,
};

export default ExternalLink;
