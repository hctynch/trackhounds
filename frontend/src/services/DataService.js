import axios from 'axios';
import { API_BASE_URL } from '../config';

/** Backups, restores and past hunts. Every call returns the server's error body on failure. */
class DataService {
  constructor() {
    this.api = axios.create({ baseURL: `${API_BASE_URL}/data` });
  }

  async call(request) {
    try {
      const response = await request();
      return response.data;
    } catch (error) {
      return error.response?.data ?? { message: error.message || 'The server could not be reached.' };
    }
  }

  getStatus() {
    return this.call(() => this.api.get(''));
  }

  getBackups() {
    return this.call(() => this.api.get('/backups'));
  }

  /**
   * Save a backup. A label ("before stake change") goes into the file name, so the copy says what
   * it was taken before.
   */
  createBackup(label) {
    return this.call(() => this.api.post('/backups', null, label ? { params: { label } } : undefined));
  }

  /** The address the browser downloads a fresh copy from. */
  downloadUrl() {
    return `${API_BASE_URL}/data/backups/download`;
  }

  restoreBackup(fileName) {
    return this.call(() => this.api.post(`/backups/${encodeURIComponent(fileName)}/restore`));
  }

  deleteBackup(fileName) {
    return this.call(() => this.api.delete(`/backups/${encodeURIComponent(fileName)}`));
  }

  restore(file) {
    const form = new FormData();
    form.append('file', file);
    return this.call(() => this.api.post('/restore', form));
  }

  getHunts() {
    return this.call(() => this.api.get('/hunts'));
  }

  archiveCurrentHunt() {
    return this.call(() => this.api.post('/hunts'));
  }

  importHunt(file) {
    const form = new FormData();
    form.append('file', file);
    return this.call(() => this.api.post('/hunts/import', form));
  }

  openHunt(fileName) {
    return this.call(() => this.api.post(`/hunts/${encodeURIComponent(fileName)}/open`));
  }

  deleteHunt(fileName) {
    return this.call(() => this.api.delete(`/hunts/${encodeURIComponent(fileName)}`));
  }

  /**
   * What the export and import dialogs show: { drives, files, current, exportName }. The flash
   * drives plugged in, the hunt files found on them (newest first), the hunt that is open, and
   * the name an exported file gets.
   */
  getTransfer() {
    return this.call(() => this.api.get('/transfer'));
  }

  /** Save the current hunt onto a flash drive; `drive` is its id from getTransfer. Returns the file written. */
  exportToDrive(drive) {
    return this.call(() => this.api.post('/transfer/export', null, { params: { drive } }));
  }

  /** What a chosen file holds (the hunt in it, whether a newer TrackHounds wrote it), without opening it. */
  inspectFile(file) {
    const form = new FormData();
    form.append('file', file);
    return this.call(() => this.api.post('/transfer/inspect', form));
  }

  /** Make a chosen file the current hunt; the hunt that is open goes to past hunts first. */
  openFile(file) {
    const form = new FormData();
    form.append('file', file);
    return this.call(() => this.api.post('/transfer/open', form));
  }

  /** The same for a file found on a flash drive; `path` is as getTransfer listed it. */
  openFromDrive(path) {
    return this.call(() => this.api.post('/transfer/open', null, { params: { path } }));
  }

  /** Add a file found on a flash drive to past hunts without opening it. */
  keepFromDrive(path) {
    return this.call(() => this.api.post('/transfer/keep', null, { params: { path } }));
  }

  /** Ask the desktop application to open a folder (data, backups, hunts) or the log file. */
  async openFolder(target) {
    try {
      const response = await axios.post(`${API_BASE_URL}/app/open/${target}`);
      return response.data;
    } catch (error) {
      return error.response?.data ?? { message: error.message };
    }
  }
}

export default new DataService();
