package com.trackhounds.trackhounds.Dto;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

import com.trackhounds.trackhounds.Entity.CategoryScore;
import com.trackhounds.trackhounds.Enums.ScoreCategory;

/**
 * One dog's hunting and trailing points, added up per day. Every entry counts
 * in full, so a day's figure is simply the sum of what the judges gave.
 */
public final class CategoryPoints {

  /** A dog without a hunting or trailing score. */
  public static final CategoryPoints NONE = new CategoryPoints();

  private final Map<Integer, Integer> hunting = new HashMap<>();
  private final Map<Integer, Integer> trailing = new HashMap<>();

  private CategoryPoints() {
  }

  /**
   * Add the scores up per dog.
   *
   * @param scores hunting and trailing scores, of any number of dogs
   * @return the points of every dog that has at least one score, by dog number
   */
  public static Map<String, CategoryPoints> byDog(Collection<CategoryScore> scores) {
    Map<String, CategoryPoints> byDog = new HashMap<>();
    for (CategoryScore score : scores) {
      if (score.getDogNumber() == null || score.getCategory() == null) {
        continue;
      }
      CategoryPoints points = byDog.computeIfAbsent(score.getDogNumber(), number -> new CategoryPoints());
      (score.getCategory() == ScoreCategory.HUNTING ? points.hunting : points.trailing).merge(score.getDay(), score.getPoints(), Integer::sum);
    }
    return byDog;
  }

  /** Hunting points of one day. */
  public int hunting(int day) {
    return hunting.getOrDefault(day, 0);
  }

  /** Trailing points of one day. */
  public int trailing(int day) {
    return trailing.getOrDefault(day, 0);
  }

  /** Hunting and trailing of one day together: what they add to that day's total. */
  public int day(int day) {
    return hunting(day) + trailing(day);
  }

  /** Hunting points of the whole hunt. */
  public int huntingTotal() {
    return hunting.values().stream().mapToInt(Integer::intValue).sum();
  }

  /** Trailing points of the whole hunt. */
  public int trailingTotal() {
    return trailing.values().stream().mapToInt(Integer::intValue).sum();
  }
}
