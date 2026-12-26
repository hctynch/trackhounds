import axios from 'axios';
import { API_BASE_URL } from '../config';

/**
 * The updater. Every call answers with where it stands:
 * { currentVersion, checkAtStart, canInstall, whyNot, installMode, installFolder, downloadPage,
 *   state, checkedAt, later, release, download, problem, result }
 * where state is idle, checking, current, available, downloading, ready or installing. On a
 * failure the server's error body comes back instead ({ message }), which has no state.
 *
 * The server does the asking and the fetching: the application window cannot make HTTPS requests.
 */
class UpdateService {
  constructor() {
    this.api = axios.create({ baseURL: `${API_BASE_URL}/app/update` });
  }

  async call(request) {
    try {
      const response = await request();
      return response.data;
    } catch (error) {
      return error.response?.data ?? { message: error.message || 'The server could not be reached.' };
    }
  }

  /** Where the updater stands. Asks nobody. */
  status() {
    return this.call(() => this.api.get(''));
  }

  /**
   * Ask GitHub for the latest release. `atStart` is the look made once after TrackHounds has
   * started: the server makes it once, not at all when it is switched off, and says nothing when
   * nobody answers.
   */
  check(atStart = false) {
    return this.call(() => this.api.post('/check', null, { params: { atStart }, timeout: 20000 }));
  }

  download() {
    return this.call(() => this.api.post('/download'));
  }

  cancel() {
    return this.call(() => this.api.post('/cancel'));
  }

  /** Backup, installer, restart. The answer arrives just before TrackHounds closes. */
  install() {
    return this.call(() => this.api.post('/install'));
  }

  later() {
    return this.call(() => this.api.post('/later'));
  }

  acknowledge() {
    return this.call(() => this.api.post('/acknowledge'));
  }

  setCheckAtStart(on) {
    return this.call(() => this.api.put('/settings', { checkAtStart: Boolean(on) }));
  }
}

export default new UpdateService();
