import axios from 'axios';
import { API_BASE_URL } from '../config';

/**
 * Hunting and trailing scores: single entries of one dog, one judge, a time and the points.
 * Every call returns the server's error body (a message, and `fields` per box) on failure.
 */
class CategoryScoreService {
  constructor() {
    this.api = axios.create({ baseURL: `${API_BASE_URL}/category-scores` });
  }

  async call(request) {
    try {
      const response = await request();
      return response.data;
    } catch (error) {
      return error.response?.data ?? { message: error.message || 'The server could not be reached.' };
    }
  }

  /**
   * The scores entered, the one typed last first.
   * @param {Object} [filter]
   * @param {'HUNTING'|'TRAILING'} [filter.category] only this category
   * @param {number} [filter.day] only this day
   */
  getScores({ category, day } = {}) {
    const params = {};
    if (category) params.category = category;
    if (day) params.day = day;
    return this.call(() => this.api.get('', { params }));
  }

  /** How many scores each day has in each category: [{ category, day, scores }]. */
  getDayCounts() {
    return this.call(() => this.api.get('/days'));
  }

  /** Record a score: { category, day, time, judgeNumber, dogNumber, points }. Returns the stored score. */
  createScore(score) {
    return this.call(() => this.api.post('', score));
  }

  updateScore(id, score) {
    return this.call(() => this.api.put(`/${id}`, score));
  }

  deleteScore(id) {
    return this.call(() => this.api.delete(`/${id}`));
  }
}

export default new CategoryScoreService();
