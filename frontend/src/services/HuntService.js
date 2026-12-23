import axios from 'axios';
import { API_BASE_URL } from '../config';

class HuntService {
  constructor() {
    this.api = axios.create({
      baseURL: `${API_BASE_URL}/hunt`, // Backend URL running in Docker container
    });
  }

  async getHunt() {
    try {
      const response = await this.api.get();
      return response.data;
    } catch (error) {
      return error;
    }
  }

  async createHunt(huntData) {
    try {
      const response = await this.api.post('', huntData);
      return response.data;
    } catch (error) {
      return error;
    }
  }

  async editHunt(editHunt) {
    try {
      const response = await this.api.put('', editHunt);
      return response.data;
    } catch (error) {
      return error;
    }
  }

  /**
   * What saving the hunt with these values would change in the dogs and crosses already entered,
   * without saving anything: { dogs, crosses, kept }. All three are empty when the stakes stay as
   * they are. On failure the error is returned, as by editHunt.
   */
  async previewStakeChange(editHunt) {
    try {
      const response = await this.api.post('/stake-change', editHunt);
      return response.data;
    } catch (error) {
      return error;
    }
  }

  /**
   * What saving the hunt with another time scoring (blocks or intervals, or other minutes) would do
   * to the days already scored: `dogDays`, the days of dogs that hold crosses, and `changes`, the
   * ones whose speed and drive comes out different. Nothing is changed.
   */
  async previewTimeScoring(editHunt) {
    try {
      const response = await this.api.post('/time-scoring-change', editHunt);
      return response.data;
    } catch (error) {
      return error;
    }
  }
}

export default new HuntService();
