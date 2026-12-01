package com.trackhounds.trackhounds.Dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * A hunting or trailing score as the entry page sends it. Everything arrives
 * as typed, so a missing or unreadable value is answered with a message for
 * its own box instead of a refused request.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CategoryScoreDto {

  /** {@code HUNTING} or {@code TRAILING}. */
  private String category;

  /** Hunt day. */
  private Integer day;

  /** Time the judge gave the score, with or without the colon: {@code 0715} or {@code 07:15}. */
  private String time;

  private Integer judgeNumber;

  private String dogNumber;

  private Integer points;
}
