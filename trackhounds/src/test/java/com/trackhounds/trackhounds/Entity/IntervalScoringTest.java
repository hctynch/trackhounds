package com.trackhounds.trackhounds.Entity;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

/**
 * Interval scoring as the hunts told it on 2026-12-23: "a hound can only keep
 * one score in ANY interval of 5 minutes", "you have to make sure the hound
 * gets the highest total possible and that means sometimes you have to throw
 * out one higher score to keep two lower scores", and "the Blocks format will
 * always give a total score that is equal to or higher than the Intervals
 * format".
 */
class IntervalScoringTest {

  private static final Days DAY = new Days(1, LocalTime.of(7, 0));

  private static Score cross(String time, int points) {
    return new Score(points, LocalTime.parse(time), false, 1, "1", 1);
  }

  /** The kept crosses as "time points", in order of time. */
  private static List<String> kept(int minutes, Score... scores) {
    return IntervalScoring.keep(List.of(scores), minutes).stream().map(score -> score.getTime() + " " + score.getPoints()).toList();
  }

  private static int total(List<Score> scores) {
    return scores.stream().mapToInt(Score::getPoints).sum();
  }

  @Test
  void theHoundsOwnExampleDropsTheHighCrossForTheTwoEitherSideOfIt() {
    // "a 35 point score at 7:07 ... a 20 point score at 7:04 and another 20 point score at 7:10 ...
    // 20 plus 20 is more than 35 so that would be the correct way to handle that scenario."
    assertEquals(List.of("07:04 20", "07:10 20"), kept(5, cross("07:07", 35), cross("07:04", 20), cross("07:10", 20)));
    // With the two lower ones worth less than the high one together, the high one stays.
    assertEquals(List.of("07:07 35"), kept(5, cross("07:07", 35), cross("07:04", 20), cross("07:10", 10)));
  }

  @Test
  void aKeptCrossIsTheOnlyOneFromFourMinutesBeforeItToFourMinutesAfter() {
    // "if you keep a 35 point score at 7:07 then that would mean it would be the only score you
    // could keep from 7:03 thru 7:11."
    assertAll(
        () -> assertEquals(List.of("07:07 35"), kept(5, cross("07:07", 35), cross("07:11", 30)), "7:11 is inside"),
        () -> assertEquals(List.of("07:07 35", "07:12 30"), kept(5, cross("07:07", 35), cross("07:12", 30)), "7:12 is the first minute after"),
        () -> assertEquals(List.of("07:07 35"), kept(5, cross("07:03", 30), cross("07:07", 35)), "7:03 is inside"),
        () -> assertEquals(List.of("07:02 30", "07:07 35"), kept(5, cross("07:02", 30), cross("07:07", 35)), "7:02 is the last minute before"),
        () -> assertEquals(List.of("07:00 5", "07:10 5", "07:20 5"), kept(10, cross("07:00", 5), cross("07:10", 5), cross("07:20", 5)),
            "the hunt sets the minutes: ten apart with ten"),
        () -> assertEquals(List.of("07:09 35"), kept(10, cross("07:00", 30), cross("07:09", 35))));
  }

  @Test
  void theIntervalsAreNotCountedFromTheStartOfTheDay() {
    // "The hound could keep a 35 point crossing at 7:04 and also keep a 35 point crossing at 7:05
    // and there is no conflict there under the Blocks format": by intervals it keeps one of them.
    DailyScore day = new DailyScore(DAY, null);
    day.addScore(cross("07:04", 35), LocalTime.of(7, 0), 5, false);
    day.addScore(cross("07:05", 35), LocalTime.of(7, 0), 5, false);
    assertEquals(70, day.getDailyScore(), "by blocks 7:04 and 7:05 are in two blocks");
    assertEquals(35, day.speedAndDriveUnder(LocalTime.of(7, 0), 5, true), "by intervals they are a minute apart");
    day.rebucket(LocalTime.of(7, 0), 5, true);
    assertAll(
        () -> assertEquals(35, day.getDailyScore()),
        () -> assertEquals(5, day.getIntervalMinutes()),
        () -> assertEquals(List.of(false, true), day.getScores().stream().map(Score::isCounted).toList(), "of two equal crosses the later is kept"));
    day.rebucket(LocalTime.of(7, 0), 5, false);
    assertAll("and back on blocks the day is what it was",
        () -> assertEquals(70, day.getDailyScore()),
        () -> assertEquals(0, day.getIntervalMinutes()),
        () -> assertEquals(List.of(true, true), day.getScores().stream().map(Score::isCounted).toList()));
  }

  @Test
  void ofTwoChoicesWithTheSameTotalTheLaterCrossIsKept() {
    assertAll(
        () -> assertEquals(List.of("07:09 35"), kept(5, cross("07:07", 35), cross("07:09", 35))),
        () -> assertEquals(List.of("07:09 35"), kept(5, cross("07:09", 35), cross("07:07", 35)), "whatever order they were entered in"),
        // 20 at 7:00 and 7:08 against 40 at 7:04: both give 40; the choice that ends later is kept.
        () -> assertEquals(List.of("07:00 20", "07:08 20"), kept(5, cross("07:00", 20), cross("07:04", 40), cross("07:08", 20))));
  }

  @Test
  void twoCrossesAtTheSameMinuteAreOneInterval() {
    assertAll(
        () -> assertEquals(List.of("07:07 35"), kept(5, cross("07:07", 20), cross("07:07", 35))),
        () -> assertEquals(List.of("07:07 35"), kept(5, cross("07:07", 35), cross("07:07", 20))),
        () -> assertEquals(1, IntervalScoring.keep(List.of(cross("07:07", 35), cross("07:07", 35)), 5).size()));
  }

  @Test
  void withNoMinutesEveryCrossIsKept() {
    assertEquals(List.of("07:07 20", "07:07 35", "07:08 5"), kept(0, cross("07:07", 35), cross("07:08", 5), cross("07:07", 20)));
    assertEquals(List.of(), IntervalScoring.keep(List.of(), 5));
  }

  @Test
  void inABlockTheHigherCrossIsKeptAndOfEqualOnesTheLater() {
    // "Each hound gets to keep his highest score with the latest time during that block."
    DailyScore day = new DailyScore(DAY, null);
    day.addScore(cross("07:03", 30), LocalTime.of(7, 0), 5);
    day.addScore(cross("07:01", 30), LocalTime.of(7, 0), 5);
    day.addScore(cross("07:02", 25), LocalTime.of(7, 0), 5);
    assertAll(
        () -> assertEquals(30, day.getDailyScore()),
        () -> assertEquals(List.of(true, false, false), day.getScores().stream().map(Score::isCounted).toList(), "7:03 is the later of the two of 30"));
    day.addScore(cross("07:04", 30), LocalTime.of(7, 0), 5);
    assertEquals(List.of(false, false, false, true), day.getScores().stream().map(Score::isCounted).toList());
    day.addScore(cross("07:00", 35), LocalTime.of(7, 0), 5);
    assertEquals(List.of(false, false, false, false, true), day.getScores().stream().map(Score::isCounted).toList(), "a higher cross wins whatever its time");
  }

  /** Every way of keeping some of the crosses, tried one by one: the highest total that keeps them far enough apart. */
  private static int highestByTryingEverything(List<Score> scores, int minutes) {
    int best = 0;
    for (int choice = 0; choice < (1 << scores.size()); choice++) {
      int total = 0;
      boolean allowed = true;
      for (int i = 0; i < scores.size() && allowed; i++) {
        if ((choice & (1 << i)) == 0) {
          continue;
        }
        total += scores.get(i).getPoints();
        for (int j = 0; j < i; j++) {
          if ((choice & (1 << j)) != 0 && Math.abs(IntervalScoring.minuteOf(scores.get(i)) - IntervalScoring.minuteOf(scores.get(j))) < minutes) {
            allowed = false;
          }
        }
      }
      if (allowed) {
        best = Math.max(best, total);
      }
    }
    return best;
  }

  @Test
  void theTotalIsTheHighestThereIsAndNeverMoreThanByBlocks() {
    Random random = new Random(20261223);
    LocalTime start = LocalTime.of(7, 0);
    for (int round = 0; round < 3000; round++) {
      int minutes = 1 + random.nextInt(10);
      int crosses = random.nextInt(13);
      List<Score> scores = new ArrayList<>();
      DailyScore day = new DailyScore(DAY, null);
      for (int i = 0; i < crosses; i++) {
        // Crowded on purpose: at most 45 minutes of day, so most crosses have others close by.
        Score score = new Score(5 * random.nextInt(8), start.plusMinutes(random.nextInt(45)), false, 1, "1", 1);
        scores.add(score);
        day.addScore(score, start, minutes, true);
      }
      List<Score> kept = IntervalScoring.keep(scores, minutes);
      String what = "round " + round + ", " + minutes + " minutes: " + scores.stream().map(score -> score.getTime() + " " + score.getPoints()).toList();
      assertEquals(highestByTryingEverything(scores, minutes), total(kept), what);
      for (int i = 1; i < kept.size(); i++) {
        assertTrue(IntervalScoring.minuteOf(kept.get(i)) - IntervalScoring.minuteOf(kept.get(i - 1)) >= minutes, "kept crosses are far enough apart, " + what);
      }
      assertEquals(total(kept), day.getDailyScore(), "the day adds up the kept crosses, " + what);
      assertEquals(kept.size(), day.getScores().stream().filter(Score::isCounted).count(), what);
      // Every cross that is not kept is close to one that is: nothing is thrown out for no reason.
      for (Score score : scores) {
        if (!kept.contains(score)) {
          assertTrue(kept.stream().anyMatch(other -> Math.abs(IntervalScoring.minuteOf(other) - IntervalScoring.minuteOf(score)) < minutes), "a dropped cross is near a kept one, " + what);
        }
      }
      assertTrue(day.speedAndDriveUnder(start, minutes, false) >= day.getDailyScore(), "blocks give as much or more, " + what);
    }
  }
}
