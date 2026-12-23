package com.trackhounds.trackhounds.Dto;

import java.util.List;

/**
 * What a change of the hunt's time scoring (from blocks to intervals or back,
 * or other minutes) does to the days already scored. Every day of every dog is
 * scored again; the points of the crosses stay as they were entered, and what
 * changes is which of them count.
 *
 * @param dogDays how many days of dogs hold crosses: what is scored again
 * @param changes the days of dogs whose speed and drive comes out different,
 *                by day and then by dog number
 */
public record TimeScoringChange(int dogDays, List<DayChange> changes) {

  /** A change that touches nothing. */
  public static final TimeScoringChange NONE = new TimeScoringChange(0, List.of());

  /**
   * One dog's speed and drive of one day, before and after.
   *
   * @param from the day's speed and drive as it is
   * @param to   what it is under the new time scoring
   */
  public record DayChange(String dogNumber, String dogName, int day, int from, int to) {
  }
}
