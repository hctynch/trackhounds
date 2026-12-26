import PropTypes from 'prop-types';
import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import UpdateService from '../services/UpdateService';

const UpdateContext = createContext(null);

/** While the updater is at work the page asks how far it is. */
const AT_WORK = ['checking', 'downloading', 'installing'];
/** How long after the page is up the look for a new version is asked for. */
const LOOK_AFTER_MS = 4000;
const ASK_EVERY_MS = 700;

/**
 * Where the updater stands, shared by the notice on Home, the mark in the rail and the Docs page.
 *
 * A few seconds after the page is up it asks the server for the look at start-up. The server
 * decides whether GitHub is asked: once in the life of the program, and not at all when the
 * look is switched off. Downloading and installing only ever follow a click.
 */
export function UpdateProvider({ children }) {
  const [status, setStatus] = useState(null);
  const [checking, setChecking] = useState(false);

  // An answer without a state is an error body: the last known status stays.
  const take = useCallback((answer) => {
    if (answer && typeof answer === 'object' && 'state' in answer) setStatus(answer);
    return answer;
  }, []);

  useEffect(() => {
    let gone = false;
    UpdateService.status().then((answer) => {
      if (!gone) take(answer);
    });
    const timer = setTimeout(() => {
      UpdateService.check(true).then((answer) => {
        if (!gone) take(answer);
      });
    }, LOOK_AFTER_MS);
    return () => {
      gone = true;
      clearTimeout(timer);
    };
  }, [take]);

  const state = status?.state;
  useEffect(() => {
    if (!AT_WORK.includes(state)) return undefined;
    const timer = setInterval(() => {
      UpdateService.status().then(take);
    }, ASK_EVERY_MS);
    return () => clearInterval(timer);
  }, [state, take]);

  const check = useCallback(async () => {
    setChecking(true);
    try {
      return take(await UpdateService.check(false));
    } finally {
      setChecking(false);
    }
  }, [take]);

  const value = useMemo(
    () => ({
      status,
      checking: checking || state === 'checking',
      check,
      download: async () => take(await UpdateService.download()),
      cancel: async () => take(await UpdateService.cancel()),
      install: async () => take(await UpdateService.install()),
      later: async () => take(await UpdateService.later()),
      acknowledge: async () => take(await UpdateService.acknowledge()),
      setCheckAtStart: async (on) => take(await UpdateService.setCheckAtStart(on)),
    }),
    [status, checking, state, check, take],
  );

  return <UpdateContext.Provider value={value}>{children}</UpdateContext.Provider>;
}

UpdateProvider.propTypes = {
  children: PropTypes.node,
};

export function useUpdate() {
  const context = useContext(UpdateContext);
  if (!context) {
    throw new Error('useUpdate must be used inside UpdateProvider');
  }
  return context;
}
