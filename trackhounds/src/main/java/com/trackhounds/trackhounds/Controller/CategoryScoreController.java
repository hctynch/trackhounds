package com.trackhounds.trackhounds.Controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.trackhounds.trackhounds.Dto.CategoryScoreDto;
import com.trackhounds.trackhounds.Enums.ScoreCategory;
import com.trackhounds.trackhounds.Exception.TrackHoundsAPIException;
import com.trackhounds.trackhounds.Service.CategoryScoreService;

/**
 * Hunting and trailing scores: single entries of one dog, one judge, a time
 * and the points.
 */
@RestController
@CrossOrigin("*")
@RequestMapping("/category-scores")
public class CategoryScoreController {

  private final CategoryScoreService categoryScoreService;

  public CategoryScoreController(CategoryScoreService categoryScoreService) {
    this.categoryScoreService = categoryScoreService;
  }

  /**
   * The scores entered, the newest first.
   *
   * @param category {@code HUNTING} or {@code TRAILING}; both when left out
   * @param day      only this day; every day when left out
   */
  @GetMapping
  public List<Map<String, Object>> getScores(@RequestParam(value = "category", required = false) String category,
      @RequestParam(value = "day", required = false) Integer day) {
    return categoryScoreService.getScores(categoryOf(category), day);
  }

  /** How many scores each day has in each category: category, day, scores. */
  @GetMapping("/days")
  public List<Map<String, Object>> getDayCounts() {
    return categoryScoreService.getDayCounts();
  }

  /**
   * Record a score:
   * {@code {"category": "HUNTING", "day": 1, "time": "0715", "judgeNumber": 3, "dogNumber": "12", "points": 10}}.
   */
  @PostMapping
  public Map<String, Object> postScore(@RequestBody CategoryScoreDto score) {
    return categoryScoreService.createScore(score);
  }

  /** Correct a score; the body is the same as for a new one. */
  @PutMapping("/{id}")
  public Map<String, Object> putScore(@PathVariable("id") Long id, @RequestBody CategoryScoreDto score) {
    return categoryScoreService.updateScore(id, score);
  }

  /** Remove a score. */
  @DeleteMapping("/{id}")
  public void deleteScore(@PathVariable("id") Long id) {
    categoryScoreService.deleteScore(id);
  }

  private static ScoreCategory categoryOf(String category) {
    if (category == null || category.isBlank()) {
      return null;
    }
    try {
      return ScoreCategory.valueOf(category.trim().toUpperCase());
    } catch (IllegalArgumentException e) {
      throw new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, "Invalid category: " + category,
          Map.of("category", "Choose hunting or trailing."));
    }
  }
}
