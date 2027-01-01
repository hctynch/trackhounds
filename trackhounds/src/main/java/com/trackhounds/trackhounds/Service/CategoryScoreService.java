package com.trackhounds.trackhounds.Service;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.trackhounds.trackhounds.Dto.CategoryScoreDto;
import com.trackhounds.trackhounds.Dto.DogSummary;
import com.trackhounds.trackhounds.Entity.CategoryScore;
import com.trackhounds.trackhounds.Entity.DogEntity;
import com.trackhounds.trackhounds.Entity.HuntEntity;
import com.trackhounds.trackhounds.Entity.JudgeEntity;
import com.trackhounds.trackhounds.Enums.ScoreCategory;
import com.trackhounds.trackhounds.Exception.TrackHoundsAPIException;
import com.trackhounds.trackhounds.Repository.CategoryScoreRepository;
import com.trackhounds.trackhounds.Repository.DogRepository;
import com.trackhounds.trackhounds.Repository.HuntRepository;
import com.trackhounds.trackhounds.Repository.JudgeRepository;

import lombok.AllArgsConstructor;

/**
 * Hunting and trailing scores. A judge gives one dog points at a time on a
 * day; the entry stands alone (no crossing order, no ladder) and counts in
 * full. Every change brings the dog's grand total up to date.
 */
@Service
@Transactional
@AllArgsConstructor
public class CategoryScoreService {

  private final CategoryScoreRepository categoryScoreRepository;
  private final DogRepository dogRepository;
  private final JudgeRepository judgeRepository;
  private final HuntRepository huntRepository;
  private final DogService dogService;

  /**
   * The scores of a category, the one entered last first: what the entry page
   * lists beside its form, so the last thing typed is on top.
   *
   * @param category hunting or trailing, or null for both
   * @param day      only this day, or null for every day
   * @return one row per score: id, category, day, time, the judge, the dog and
   *         the points
   */
  public List<Map<String, Object>> getScores(ScoreCategory category, Integer day) {
    List<CategoryScore> scores;
    if (category != null && day != null) {
      scores = categoryScoreRepository.findByCategoryAndDayOrderByIdDesc(category, day);
    } else if (category != null) {
      scores = categoryScoreRepository.findByCategoryOrderByIdDesc(category);
    } else {
      scores = new ArrayList<>(categoryScoreRepository.findAll());
      scores.removeIf(score -> day != null && score.getDay() != day);
      scores.sort((a, b) -> Long.compare(b.getId(), a.getId()));
    }
    Map<String, DogSummary> dogs = new HashMap<>();
    for (DogSummary dog : dogRepository.findSummaries()) {
      dogs.put(dog.number(), dog);
    }
    Map<Integer, JudgeEntity> judges = new HashMap<>();
    for (JudgeEntity judge : judgeRepository.findAll()) {
      judges.put(judge.getNumber(), judge);
    }
    List<Map<String, Object>> rows = new ArrayList<>();
    for (CategoryScore score : scores) {
      DogSummary dog = dogs.get(score.getDogNumber());
      JudgeEntity judge = judges.get(score.getJudgeNumber());
      rows.add(describe(score, dog != null, dog == null ? null : dog.name(), dog == null ? null : dog.stake(), dog != null && dog.scratched(),
          judge == null ? null : judge.getName()));
    }
    return rows;
  }

  /**
   * How many scores each day has in each category, for choosing a day.
   *
   * @return one row per category and day that has scores: category, day, scores
   */
  public List<Map<String, Object>> getDayCounts() {
    List<Map<String, Object>> rows = new ArrayList<>();
    for (Object[] row : categoryScoreRepository.countPerCategoryAndDay()) {
      Map<String, Object> entry = new LinkedHashMap<>();
      entry.put("category", row[0]);
      entry.put("day", ((Number) row[1]).intValue());
      entry.put("scores", ((Number) row[2]).longValue());
      rows.add(entry);
    }
    return rows;
  }

  /**
   * Record a hunting or trailing score.
   *
   * @param submitted category, day, time, judge, dog and points as typed
   * @return the score as stored, with the names of the dog and the judge
   * @throws TrackHoundsAPIException with one message per box that is wrong
   */
  public Map<String, Object> createScore(CategoryScoreDto submitted) {
    CategoryScore score = new CategoryScore();
    apply(score, submitted);
    score = categoryScoreRepository.save(score);
    dogService.refreshPoints(score.getDogNumber());
    return describe(score);
  }

  /**
   * Correct a score: any of its values, the category and the dog included.
   * The totals of the dog it was given to, and of the dog it now belongs to,
   * are worked out again.
   *
   * @param id        id of the score
   * @param submitted the corrected values
   * @return the score as stored
   * @throws TrackHoundsAPIException if the score does not exist or a value is
   *                                 refused (the same checks as a new score)
   */
  public Map<String, Object> updateScore(Long id, CategoryScoreDto submitted) {
    CategoryScore score = find(id);
    String previousDog = score.getDogNumber();
    apply(score, submitted);
    score = categoryScoreRepository.save(score);
    dogService.refreshPoints(score.getDogNumber());
    if (previousDog != null && !previousDog.equals(score.getDogNumber())) {
      dogService.refreshPoints(previousDog);
    }
    return describe(score);
  }

  /**
   * Remove a score; the dog's total is worked out again.
   *
   * @param id id of the score
   * @throws TrackHoundsAPIException if the score does not exist
   */
  public void deleteScore(Long id) {
    CategoryScore score = find(id);
    categoryScoreRepository.delete(score);
    dogService.refreshPoints(score.getDogNumber());
  }

  private CategoryScore find(Long id) {
    return categoryScoreRepository.findById(id == null ? -1L : id)
        .orElseThrow(() -> new TrackHoundsAPIException(HttpStatus.NOT_FOUND, "Score does not exist.",
            Map.of("score", "This score no longer exists. It may have been deleted.")));
  }

  /** Check the submitted values and copy them onto the score; nothing is copied when one is refused. */
  private void apply(CategoryScore score, CategoryScoreDto submitted) {
    Map<String, String> errs = new HashMap<>();
    CategoryScoreDto values = submitted == null ? new CategoryScoreDto() : submitted;

    ScoreCategory category = null;
    try {
      category = ScoreCategory.valueOf(values.getCategory() == null ? "" : values.getCategory().trim().toUpperCase());
    } catch (IllegalArgumentException e) {
      errs.put("category", "Choose hunting or trailing.");
    }

    int dayCount = huntRepository.findAll().stream().findFirst().map(HuntEntity::getHuntDays).orElse(HuntService.MAX_DAYS);
    if (values.getDay() == null || values.getDay() < 1 || values.getDay() > dayCount) {
      errs.put("day", String.format("Day must be between 1 and %d.", dayCount));
    }

    LocalTime time = null;
    if (values.getTime() == null || values.getTime().isBlank()) {
      errs.put("time", "Enter the time the judge gave the score.");
    } else {
      try {
        time = DogService.parseTime(values.getTime());
      } catch (IllegalArgumentException e) {
        errs.put("time", "Invalid time. Enter it as 0600 or 06:00.");
      }
    }

    if (values.getJudgeNumber() == null) {
      errs.put("judgeNumber", "Enter the judge's number.");
    } else if (!judgeRepository.existsById(values.getJudgeNumber())) {
      errs.put("judgeNumber", "Judge does not exist.");
    }

    String dogNumber = values.getDogNumber() == null ? "" : values.getDogNumber().trim();
    if (dogNumber.isEmpty()) {
      errs.put("dogNumber", "Enter the dog's number.");
    } else if (!DogEntity.isValidNumber(dogNumber)) {
      errs.put("dogNumber", "Dog numbers are digits only.");
    } else if (!dogRepository.existsById(dogNumber)) {
      errs.put("dogNumber", String.format("Dog %s is not registered in this hunt.", dogNumber));
    }

    if (values.getPoints() == null) {
      errs.put("points", "Enter the points.");
    } else if (values.getPoints() < 0) {
      errs.put("points", "Points cannot be negative.");
    }

    if (!errs.isEmpty()) {
      throw new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, "Invalid Fields", errs);
    }
    score.setCategory(category);
    score.setDay(values.getDay());
    score.setTime(time);
    score.setJudgeNumber(values.getJudgeNumber());
    score.setDogNumber(dogNumber);
    score.setPoints(values.getPoints());
  }

  private Map<String, Object> describe(CategoryScore score) {
    DogEntity dog = dogRepository.findById(score.getDogNumber()).orElse(null);
    JudgeEntity judge = judgeRepository.findById(score.getJudgeNumber()).orElse(null);
    return describe(score, dog != null, dog == null ? null : dog.getName(), dog == null ? null : dog.getStake(), dog != null && dog.isScratched(),
        judge == null ? null : judge.getName());
  }

  /**
   * A score as a row. {@code registered} says whether the number is a dog of
   * the hunt: the name cannot, since a dog may be entered without one.
   */
  private static Map<String, Object> describe(CategoryScore score, boolean registered, String dogName, Object stake, boolean scratched,
      String judgeName) {
    Map<String, Object> row = new LinkedHashMap<>();
    row.put("id", score.getId());
    row.put("category", score.getCategory());
    row.put("day", score.getDay());
    row.put("time", score.getTime());
    row.put("judgeNumber", score.getJudgeNumber());
    row.put("judgeName", judgeName);
    row.put("dogNumber", score.getDogNumber());
    row.put("registered", registered);
    row.put("dogName", dogName);
    row.put("stake", stake);
    row.put("scratched", scratched);
    row.put("points", score.getPoints());
    return row;
  }
}
