package com.trackhounds.trackhounds.Entity;

import java.time.LocalTime;

import com.trackhounds.trackhounds.Enums.ScoreCategory;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * A hunting or a trailing score: the points one judge gave one dog at one time
 * on one day. Unlike a cross it stands alone: there is no order of dogs and no
 * ladder, and every entry counts in full whatever its time (the scoring
 * interval is a rule of crosses only). The points are added to the dog's grand
 * total as entered; endurance is not taken on them.
 */
@Entity
@Getter
@Setter
@NoArgsConstructor
public class CategoryScore {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  /** Hunting or trailing. */
  @Enumerated(EnumType.STRING)
  private ScoreCategory category;

  /** Hunt day (1 to the hunt's day count). */
  private int day;

  /** When the judge gave the score. Kept for the record; it does not decide whether the score counts. */
  private LocalTime time;

  private int judgeNumber;

  /** Dog number: a string of digits; leading zeros are significant ("0" and "00" differ). */
  private String dogNumber;

  private int points;

  public CategoryScore(ScoreCategory category, int day, LocalTime time, int judgeNumber, String dogNumber, int points) {
    this.category = category;
    this.day = day;
    this.time = time;
    this.judgeNumber = judgeNumber;
    this.dogNumber = dogNumber;
    this.points = points;
  }
}
