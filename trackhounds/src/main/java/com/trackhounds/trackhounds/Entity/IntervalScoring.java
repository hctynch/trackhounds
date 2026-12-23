package com.trackhounds.trackhounds.Entity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Interval scoring of one dog's day: the dog keeps one cross in any stretch of
 * the hunt's minutes, wherever that stretch falls. With 5 minutes, a cross
 * kept at 7:07 is the only one kept from 7:03 to 7:11; the next can be kept at
 * 7:12. The stretches are not counted from the day's start time, as the blocks
 * are: every kept cross puts the ones close to it out.
 *
 * <p>
 * Which crosses to keep is not decided cross by cross. The dog is given the
 * highest total its crosses allow, and that sometimes means dropping a high
 * cross for two lower ones either side of it: with 35 at 7:07, 20 at 7:04 and
 * 20 at 7:10, the two of 20 are kept (40), not the 35.
 *
 * <p>
 * The answer is exact, not an estimate. The crosses are taken in order of
 * time, and for each one the best total up to it is the higher of two: the
 * best without it, or its points on top of the best of the crosses far enough
 * before it. Working back from the last cross then says which were kept. When
 * two choices give the same total, the later cross is the one kept.
 */
public final class IntervalScoring {

  private IntervalScoring() {
  }

  /**
   * The crosses a dog keeps of one day.
   *
   * @param scores  every cross of the dog that day, in the order they were
   *                entered
   * @param minutes the length of the interval: two kept crosses are at least
   *                this many minutes apart. With 0 or less every cross is kept.
   * @return the kept crosses, in order of time
   */
  public static List<Score> keep(List<Score> scores, int minutes) {
    // In order of time; at the same minute the higher cross last, and of equal ones the one
    // entered last (the sort keeps the order they came in).
    List<Score> ordered = new ArrayList<>(scores);
    ordered.sort(Comparator.comparingInt(IntervalScoring::minuteOf).thenComparingInt(Score::getPoints));
    if (minutes <= 0) {
      return ordered;
    }
    int count = ordered.size();
    // farEnough[i]: how many of the crosses before cross i are at least the interval earlier.
    // They are the first ones in the order, so the number is also where they end.
    int[] farEnough = new int[count];
    // best[i]: the highest total the first i crosses allow.
    int[] best = new int[count + 1];
    int reach = 0;
    for (int i = 0; i < count; i++) {
      int minute = minuteOf(ordered.get(i));
      while (reach < i && minute - minuteOf(ordered.get(reach)) >= minutes) {
        reach++;
      }
      farEnough[i] = reach;
      best[i + 1] = Math.max(best[i], ordered.get(i).getPoints() + best[reach]);
    }
    List<Score> kept = new ArrayList<>();
    int i = count;
    while (i > 0) {
      Score score = ordered.get(i - 1);
      if (score.getPoints() + best[farEnough[i - 1]] >= best[i - 1]) {
        kept.add(score);
        i = farEnough[i - 1];
      } else {
        i--;
      }
    }
    Collections.reverse(kept);
    return kept;
  }

  /**
   * The minute of the day a cross was at. Seconds do not count: the rule is
   * told in minutes of the clock. A cross without a time is taken at midnight.
   */
  static int minuteOf(Score score) {
    return score.getTime() == null ? 0 : score.getTime().toSecondOfDay() / 60;
  }
}
