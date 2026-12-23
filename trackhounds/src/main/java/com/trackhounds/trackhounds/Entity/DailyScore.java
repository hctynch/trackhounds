package com.trackhounds.trackhounds.Entity;

import java.time.Duration;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonManagedReference;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * One dog's scoring for one hunt day: every cross of the day and which of them
 * count. The hunt scores the times of its crosses in one of two ways.
 *
 * <ul>
 * <li><b>Blocks</b>: the day is cut into blocks of the hunt's minutes from its
 * start time (a {@code timeBucket} on each cross) and the dog keeps its highest
 * cross in each block.</li>
 * <li><b>Intervals</b>: the dog keeps one cross in any stretch of the hunt's
 * minutes, wherever it falls, and the crosses kept are the ones that give the
 * highest total ({@link IntervalScoring}).</li>
 * </ul>
 *
 * With 0 minutes every cross counts, either way.
 */
@Entity
@Getter
@Setter
@NoArgsConstructor
public class DailyScore {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  /** Speed and drive for the day: the sum of the counted crosses. */
  private int dailyScore = 0;

  @ManyToOne(optional = false)
  private Days day;

  @ManyToOne
  @JsonBackReference
  private DogEntity dog;

  @OneToMany(mappedBy = "dailyScore", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
  @JsonManagedReference("daily-score-scores")
  private List<Score> scores = new ArrayList<>();

  /**
   * Time of the dog's last crossing of the day, counted or not. Dogs with the
   * same score are placed by it: the later last crossing wins the tie.
   */
  private LocalTime lastCross = LocalTime.of(0, 0);

  /**
   * Points the dog got in that last crossing. When tied dogs were in the same
   * last crossing, the dog that crossed ahead (more points in it) is placed higher.
   */
  private int associatedPoints = 0;

  /** The day was last scored with 0 minutes: every cross counts. */
  private boolean zeroInterval = false;

  /**
   * The minutes this day is scored with by intervals: two kept crosses are at
   * least this far apart. 0 while the day is scored by blocks, whose minutes
   * are in the {@code timeBucket} of each cross.
   */
  @org.hibernate.annotations.ColumnDefault("0")
  private int intervalMinutes = 0;

  public DailyScore(Days day, DogEntity dog) {
    this.day = day;
    this.dog = dog;
  }

  /**
   * Record a cross for this day, scored by blocks, and work out whether it
   * counts.
   *
   * @param score     the cross
   * @param startTime start time of the day
   * @param minutes   length of a block in minutes (0 = every cross counts)
   */
  public void addScore(Score score, LocalTime startTime, int minutes) {
    addScore(score, startTime, minutes, false);
  }

  /**
   * Record a cross for this day and work out which crosses of the day count.
   *
   * @param score       the cross
   * @param startTime   start time of the day
   * @param minutes     length of a block or of an interval in minutes (0 =
   *                    every cross counts)
   * @param byIntervals the hunt scores by intervals instead of by blocks
   */
  public void addScore(Score score, LocalTime startTime, int minutes, boolean byIntervals) {
    score.setDailyScore(this);
    score.setTimeBucket(bucketOf(score, startTime, minutes));
    scores.add(score);
    scoreBy(minutes, byIntervals);
  }

  /**
   * Remove a cross from this day; the remaining crosses are re-evaluated.
   *
   * @param score the cross to remove
   */
  public void removeScore(Score score) {
    scores.remove(score);
    recount();
  }

  /**
   * Decide again which crosses count after the points of one of them were
   * changed in place (a cross scored again when its dogs changed stake), or
   * one was removed. The day stays on the blocks or the interval it has.
   */
  public void recount() {
    for (Score score : scores) {
      score.setCounted(false);
    }
    int total = 0;
    for (Score kept : kept(Score::getTimeBucket, zeroInterval, intervalMinutes)) {
      kept.setCounted(true);
      total += kept.getPoints();
    }
    dailyScore = total;
    // Ties are broken by the dog's last crossing of the day, whether or not that
    // crossing counted: a dog still crossing later in the day wins the tie.
    Score last = null;
    for (Score score : scores) {
      if (score.getTime() == null) {
        continue;
      }
      if (last == null || score.getTime().isAfter(last.getTime())
          || (score.getTime().equals(last.getTime()) && score.getPoints() > last.getPoints())) {
        last = score;
      }
    }
    lastCross = last == null ? LocalTime.of(0, 0) : last.getTime();
    associatedPoints = last == null ? 0 : last.getPoints();
  }

  /**
   * Score every cross of this day again by blocks measured from a new start
   * time. Used when the day's start time is corrected.
   *
   * @param startTime new start time of the day
   * @param minutes   length of a block in minutes
   */
  public void rebucket(LocalTime startTime, int minutes) {
    rebucket(startTime, minutes, false);
  }

  /**
   * Score every cross of this day again: when the day's start time is
   * corrected, and when the hunt goes from blocks to intervals or back or
   * takes other minutes.
   *
   * @param startTime   start time of the day; the blocks are measured from it
   * @param minutes     length of a block or of an interval in minutes
   * @param byIntervals the hunt scores by intervals instead of by blocks
   */
  public void rebucket(LocalTime startTime, int minutes, boolean byIntervals) {
    for (Score score : scores) {
      score.setTimeBucket(bucketOf(score, startTime, minutes));
    }
    scoreBy(minutes, byIntervals);
  }

  /**
   * What the day's speed and drive would be under another time scoring.
   * Nothing is changed: the page shows it before the hunt is saved.
   *
   * @param startTime   start time of the day
   * @param minutes     length of a block or of an interval in minutes
   * @param byIntervals by intervals instead of by blocks
   * @return the sum of the crosses that would count
   */
  public int speedAndDriveUnder(LocalTime startTime, int minutes, boolean byIntervals) {
    int total = 0;
    for (Score score : kept(score -> bucketOf(score, startTime, minutes), minutes == 0, byIntervals ? Math.max(0, minutes) : 0)) {
      total += score.getPoints();
    }
    return total;
  }

  private void scoreBy(int minutes, boolean byIntervals) {
    zeroInterval = minutes == 0;
    intervalMinutes = byIntervals ? Math.max(0, minutes) : 0;
    recount();
  }

  private static int bucketOf(Score score, LocalTime startTime, int minutes) {
    if (minutes <= 0 || startTime == null || score.getTime() == null) {
      return 0;
    }
    return (int) Duration.between(startTime, score.getTime()).toMinutes() / minutes;
  }

  /**
   * The crosses that count.
   *
   * @param block      the block a cross falls into
   * @param everyCross every cross counts (the hunt has 0 minutes)
   * @param apart      by intervals: the minutes two kept crosses are at least
   *                   apart; 0 for blocks
   */
  private List<Score> kept(ToIntFunction<Score> block, boolean everyCross, int apart) {
    if (everyCross) {
      return List.copyOf(scores);
    }
    if (apart > 0) {
      return IntervalScoring.keep(scores, apart);
    }
    Map<Integer, Score> best = new LinkedHashMap<>();
    for (Score score : scores) {
      Score current = best.get(block.applyAsInt(score));
      if (current == null || beats(score, current)) {
        best.put(block.applyAsInt(score), score);
      }
    }
    return List.copyOf(best.values());
  }

  /**
   * Whether a cross takes a block from the one that holds it: the higher cross
   * does, and of two with the same points the later one, as the hunts keep
   * them by hand ("the highest score with the latest time", 2026-12-23). The
   * total is the same either way.
   */
  private static boolean beats(Score score, Score holder) {
    if (score.getPoints() != holder.getPoints()) {
      return score.getPoints() > holder.getPoints();
    }
    if (score.getTime() == null || holder.getTime() == null) {
      return holder.getTime() == null;
    }
    return !score.getTime().isBefore(holder.getTime());
  }

  /** Every cross of the day with its block (read-only view). */
  @JsonIgnore
  public List<TimeBucketScore> getTimeBucketScores() {
    return scores.stream().map(score -> new TimeBucketScore(score.getTimeBucket(), score)).toList();
  }

  /** The counted crosses of the day (read-only view). */
  @JsonIgnore
  public List<HighestScore> getHighestScores() {
    return scores.stream().filter(Score::isCounted).map(score -> new HighestScore(score.getTimeBucket(), score)).toList();
  }
}
