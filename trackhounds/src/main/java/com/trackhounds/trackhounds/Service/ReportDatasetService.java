package com.trackhounds.trackhounds.Service;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.trackhounds.trackhounds.Dto.CategoryPoints;
import com.trackhounds.trackhounds.Entity.CategoryScore;
import com.trackhounds.trackhounds.Entity.DailyScore;
import com.trackhounds.trackhounds.Entity.DogEntity;
import com.trackhounds.trackhounds.Entity.HuntEntity;
import com.trackhounds.trackhounds.Entity.JudgeEntity;
import com.trackhounds.trackhounds.Entity.Score;
import com.trackhounds.trackhounds.Entity.Scratch;
import com.trackhounds.trackhounds.Enums.ScoreCategory;
import com.trackhounds.trackhounds.Enums.StakeType;
import com.trackhounds.trackhounds.Exception.TrackHoundsAPIException;
import com.trackhounds.trackhounds.Repository.CategoryScoreRepository;
import com.trackhounds.trackhounds.Repository.DogRepository;
import com.trackhounds.trackhounds.Repository.HuntRepository;
import com.trackhounds.trackhounds.Repository.JudgeRepository;
import com.trackhounds.trackhounds.Repository.ScoreRepository;
import com.trackhounds.trackhounds.Repository.ScratchRepository;

import lombok.AllArgsConstructor;

/**
 * The flat row sets the report builder composes sheets from. Every column is
 * filled in by the server so the UI never recomputes scoring maths; the
 * ranking of dogs uses {@link DogService}'s rule (points, then the tie-break)
 * so "top N" keeps the same order as the standings.
 *
 * A dataset answer carries its column catalogue (key, label, whether the
 * column is numeric, and an optional group for the header) and the rows, keyed
 * by those column keys. Day columns follow the hunt's day count.
 */
@Service
@Transactional
@AllArgsConstructor
public class ReportDatasetService {

  public static final Set<String> DATASETS = Set.of("dogs", "scores", "categoryScores", "scratches", "judges", "awards", "unregistered");

  private final HuntRepository huntRepository;
  private final DogRepository dogRepository;
  private final JudgeRepository judgeRepository;
  private final ScoreRepository scoreRepository;
  private final ScratchRepository scratchRepository;
  private final CategoryScoreRepository categoryScoreRepository;
  private final DogService dogService;
  private final ReportService reportService;
  private final AwardService awardService;

  /**
   * One dataset, filtered.
   *
   * @param name   {@code dogs}, {@code scores}, {@code categoryScores} (hunting and trailing),
   *               {@code scratches}, {@code judges}, {@code awards} or {@code unregistered}
   *               (dog numbers skipped in a cross because they are not registered)
   * @param day    a day of the hunt, or null for the whole hunt
   * @param stake  {@code ALL_AGE} or {@code DERBY}, or null for every dog
   * @param limit  at most this many rows (after ranking), or null
   * @param dog    only this dog's rows (scores, hunting and trailing, unregistered), or null
   * @param judge  only this judge's rows (scores, hunting and trailing, scratches, unregistered), or null
   */
  public Map<String, Object> dataset(String name, Integer day, StakeType stake, Integer limit, String dog, Integer judge) {
    if (name == null || !DATASETS.contains(name)) {
      throw new TrackHoundsAPIException(HttpStatus.NOT_FOUND, "There is no dataset called " + name + ".",
          Map.of("dataset", "One of: dogs, scores, categoryScores, scratches, judges, awards, unregistered."));
    }
    HuntEntity hunt = huntRepository.findAll().stream().findFirst().orElse(null);
    int dayCount = hunt == null ? HuntService.MAX_DAYS : hunt.getHuntDays();
    if (day != null && (day < 1 || day > dayCount)) {
      throw new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, String.format("Day must be between 1 and %d.", dayCount), Map.of("day", "Out of range."));
    }
    List<Map<String, Object>> columns;
    List<Map<String, Object>> rows;
    switch (name) {
      case "dogs" -> {
        columns = dogColumns(dayCount, day);
        rows = dogRows(hunt, dayCount, day, stake);
      }
      case "scores" -> {
        columns = scoreColumns();
        rows = scoreRows(day, stake, dog, judge, hunt != null && hunt.isIntervalScoring());
      }
      case "categoryScores" -> {
        columns = categoryScoreColumns();
        rows = categoryScoreRows(day, stake, dog, judge);
      }
      case "scratches" -> {
        columns = scratchColumns();
        rows = scratchRows(day, stake, judge);
      }
      case "awards" -> {
        columns = awardColumns();
        rows = awardRows(stake);
      }
      case "unregistered" -> {
        columns = unregisteredColumns();
        rows = unregisteredRows(day, dog, judge);
      }
      default -> {
        columns = judgeColumns(dayCount);
        rows = judgeRows();
      }
    }
    if (limit != null && limit > 0 && rows.size() > limit) {
      rows = new ArrayList<>(rows.subList(0, limit));
    }
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("dataset", name);
    result.put("day", day);
    result.put("stake", stake);
    result.put("limit", limit);
    result.put("huntDays", dayCount);
    result.put("dual", hunt != null && hunt.getStake() == StakeType.DUAL);
    result.put("columns", columns);
    result.put("rows", rows);
    return result;
  }

  // ------------------------------------------------------------------ dogs

  private static List<Map<String, Object>> dogColumns(int dayCount, Integer day) {
    List<Map<String, Object>> columns = new ArrayList<>();
    columns.add(column("place", "Place", true, null));
    columns.add(column("number", "Dog", true, null));
    columns.add(column("name", "Name", false, null));
    columns.add(column("registrationNumber", REGISTRATION_LABEL, false, null));
    columns.add(column("oneDayOption", ONE_DAY_OPTION_LABEL, false, null));
    columns.add(column("stake", "Stake", false, null));
    columns.add(column("owner", "Owner", false, null));
    columns.add(column("ownerLocation", "Owner town, state", false, null));
    columns.add(column("ownerTown", "Owner town", false, null));
    columns.add(column("ownerState", "Owner state", false, null));
    columns.add(column("sire", "Sire", false, null));
    columns.add(column("dam", "Dam", false, null));
    columns.add(column("scratched", "Scratched", false, null));
    columns.add(column("scratch", "Scratch", false, null));
    columns.add(column("awards", "Awards", false, null));
    if (day != null) {
      columns.add(column("dayHunting", "Hunting", true, "Day " + day));
      columns.add(column("dayTrailing", "Trailing", true, "Day " + day));
      columns.add(column("daySpeedAndDrive", "S&D", true, "Day " + day));
      columns.add(column("dayEndurance", "Endurance", true, "Day " + day));
      columns.add(column("dayTotal", "Total", true, "Day " + day));
    }
    // Hunting and trailing: what the judges gave the dog on each day, every entry counted.
    for (int d = 1; d <= dayCount; d++) {
      columns.add(column("huntingDay" + d, "Day " + d, true, "Hunting"));
    }
    columns.add(column("huntingTotal", "Total", true, "Hunting"));
    columns.add(column("earnedHuntingTotal", "Total earned", true, "Hunting"));
    for (int d = 1; d <= dayCount; d++) {
      columns.add(column("trailingDay" + d, "Day " + d, true, "Trailing"));
    }
    columns.add(column("trailingTotal", "Total", true, "Trailing"));
    columns.add(column("earnedTrailingTotal", "Total earned", true, "Trailing"));
    for (int d = 1; d <= dayCount; d++) {
      columns.add(column("sdDay" + d, "Day " + d, true, "Speed and drive"));
    }
    for (int d = 1; d <= dayCount; d++) {
      columns.add(column("enduranceDay" + d, "Day " + d, true, "Endurance"));
    }
    for (int d = 1; d <= dayCount; d++) {
      columns.add(column("totalDay" + d, "Day " + d, true, "Day total"));
    }
    columns.add(column("speedAndDrive", "Total S&D", true, null));
    columns.add(column("endurance", "Total endurance", true, null));
    columns.add(column("total", "Total points", true, null));
    // The totals above are the standings: a scratched dog stands on 0 in them. These are what a
    // dog earned, scratched or not, for a sheet that shows the scores of a scratched dog.
    columns.add(column("earnedSpeedAndDrive", "S&D earned", true, null));
    columns.add(column("earnedEndurance", "Endurance earned", true, null));
    columns.add(column("earnedTotal", "Points earned", true, null));
    columns.add(column("lastCrossDay", "Last cross day", true, null));
    columns.add(column("lastCrossTime", "Last cross time", false, null));
    return columns;
  }

  private List<Map<String, Object>> dogRows(HuntEntity hunt, int dayCount, Integer day, StakeType stake) {
    // The endurance percentage of each day is the hunt's; without a hunt, the usual ones.
    HuntEntity rules = hunt == null ? new HuntEntity() : hunt;
    // Ranking order from the standings code, so the tie-break rule lives in one place.
    List<Map<String, Object>> ranked;
    if (day == null) {
      ranked = stake == null ? dogService.getTopScoringDogsOverall(Integer.MAX_VALUE) : dogService.getTopScoringDogsByStakeType(stake, Integer.MAX_VALUE);
    } else {
      ranked = stake == null ? dogService.getTopScoringDogsByDay(day, Integer.MAX_VALUE) : dogService.getTopScoringDogsByDayAndStakeType(day, stake, Integer.MAX_VALUE);
    }
    // On a day every dog scored that day has a place. Over the whole hunt a place goes to dogs
    // with points: a scratched dog stands on 0 and a dog that never scored has nothing to place.
    Map<String, Integer> placeOf = new HashMap<>();
    for (Map<String, Object> standing : ranked) {
      Object points = standing.get("totalPoints");
      if (day == null && !(points instanceof Number && ((Number) points).doubleValue() > 0)) {
        continue;
      }
      placeOf.put(String.valueOf(standing.get("dogNumber")), placeOf.size() + 1);
    }
    List<DogEntity> dogs = new ArrayList<>(dogRepository.findAll());
    dogs.removeIf(d -> stake != null && d.getStake() != stake);
    dogs.sort(Comparator.comparing((DogEntity d) -> placeOf.getOrDefault(d.getNumber(), Integer.MAX_VALUE))
        .thenComparing(DogEntity::getNumber, DogEntity.NUMBER_ORDER));
    // The special awards of each dog, in the order the award service lists them (by title).
    Map<String, List<String>> awardsOf = new HashMap<>();
    for (Map<String, Object> award : awardService.getAwards()) {
      awardsOf.computeIfAbsent(String.valueOf(award.get("dogNumber")), number -> new ArrayList<>()).add(String.valueOf(award.get("title")));
    }

    // What the Scratch column prints for a scratched dog: the reason, the day and the time,
    // "Loafing (3) 06:25". With more than one scratch on record, the latest.
    Map<String, Scratch> scratchOf = new HashMap<>();
    for (Scratch scratch : scratchRepository.findAll()) {
      Scratch known = scratchOf.get(scratch.getDogNumber());
      boolean later = known == null || scratch.getDay() > known.getDay()
          || (scratch.getDay() == known.getDay() && scratch.getTime() != null
              && (known.getTime() == null || scratch.getTime().isAfter(known.getTime())));
      if (scratch.getDogNumber() != null && later) {
        scratchOf.put(scratch.getDogNumber(), scratch);
      }
    }

    Map<String, CategoryPoints> categoryPoints = CategoryPoints.byDog(categoryScoreRepository.findAll());

    List<Map<String, Object>> rows = new ArrayList<>();
    for (DogEntity dog : dogs) {
      Map<String, Object> row = new LinkedHashMap<>();
      CategoryPoints extra = categoryPoints.getOrDefault(dog.getNumber(), CategoryPoints.NONE);
      Integer place = placeOf.get(dog.getNumber());
      row.put("place", place);
      row.put("number", dog.getNumber());
      row.put("name", dog.getName());
      // Nothing for a dog without one, so a sheet can leave the column out when no dog has any.
      row.put("registrationNumber", dog.getRegistrationNumber());
      // True for a dog entered as a One Day Option: a sheet marks the dog, or says so in a column of its own.
      row.put("oneDayOption", dog.isOneDayOption());
      row.put("stake", dog.getStake());
      row.put("owner", dog.getOwner());
      row.put("ownerLocation", dog.ownerLocation());
      row.put("ownerTown", dog.getOwnerTown());
      row.put("ownerState", dog.getOwnerState());
      row.put("sire", dog.getSire());
      row.put("dam", dog.getDam());
      row.put("scratched", dog.isScratched());
      row.put("scratch", dog.isScratched() ? scratchText(scratchOf.get(dog.getNumber())) : null);
      // "Best Mouth, Classiest Hound"; nothing for a dog without an award, so a sheet can leave the column out.
      List<String> awards = awardsOf.get(dog.getNumber());
      row.put("awards", awards == null ? null : String.join(", ", awards));
      int sdTotal = 0;
      int enduranceTotalHundredths = 0;
      int lastDay = 0;
      LocalTime lastTime = null;
      Map<Integer, DailyScore> byDay = new HashMap<>();
      for (DailyScore daily : dog.getScores()) {
        byDay.put(daily.getDay().getDay(), daily);
      }
      for (int d = 1; d <= dayCount; d++) {
        DailyScore daily = byDay.get(d);
        int sd = daily == null ? 0 : daily.getDailyScore();
        // Endurance is exact; everything is added in hundredths of a point and divided once.
        // Endurance is taken on speed and drive only; hunting and trailing count as given.
        int enduranceHundredths = DogService.enduranceHundredths(sd, rules.endurancePercent(d));
        int dayTotalHundredths = (sd + extra.day(d)) * 100 + enduranceHundredths;
        row.put("huntingDay" + d, extra.hunting(d));
        row.put("trailingDay" + d, extra.trailing(d));
        row.put("sdDay" + d, sd);
        row.put("enduranceDay" + d, DogService.pointsFromHundredths(enduranceHundredths));
        row.put("totalDay" + d, DogService.pointsFromHundredths(dayTotalHundredths));
        sdTotal += sd;
        enduranceTotalHundredths += enduranceHundredths;
        // The last crossing of the hunt, counted or not: what places dogs with the same points.
        if (daily != null && !daily.getScores().isEmpty() && daily.getLastCross() != null) {
          lastDay = d;
          lastTime = daily.getLastCross();
        }
        if (day != null && day == d) {
          row.put("dayHunting", extra.hunting(d));
          row.put("dayTrailing", extra.trailing(d));
          row.put("daySpeedAndDrive", sd);
          row.put("dayEndurance", DogService.pointsFromHundredths(enduranceHundredths));
          row.put("dayTotal", DogService.pointsFromHundredths(dayTotalHundredths));
        }
      }
      // A scratched dog keeps what it scored each day, but its totals for the hunt are 0:
      // it is out of the final standings. What it earned is kept beside them ("earned..."), for
      // the sheets that show the score of a scratched dog with the scratch next to it.
      boolean out = dog.isScratched();
      int huntingTotal = extra.huntingTotal();
      int trailingTotal = extra.trailingTotal();
      row.put("huntingTotal", out ? 0 : huntingTotal);
      row.put("trailingTotal", out ? 0 : trailingTotal);
      row.put("speedAndDrive", out ? 0 : sdTotal);
      row.put("endurance", out ? 0 : DogService.pointsFromHundredths(enduranceTotalHundredths));
      Number earnedTotal = DogService.pointsFromHundredths((sdTotal + huntingTotal + trailingTotal) * 100 + enduranceTotalHundredths);
      row.put("total", out ? 0 : earnedTotal);
      row.put("earnedHuntingTotal", huntingTotal);
      row.put("earnedTrailingTotal", trailingTotal);
      row.put("earnedSpeedAndDrive", sdTotal);
      row.put("earnedEndurance", DogService.pointsFromHundredths(enduranceTotalHundredths));
      row.put("earnedTotal", earnedTotal);
      row.put("lastCrossDay", lastDay == 0 ? null : lastDay);
      row.put("lastCrossTime", lastTime);
      rows.add(row);
    }
    return rows;
  }

  /** "Loafing (3) 06:25": the reason of a scratch in words, its day and its time. */
  static String scratchText(Scratch scratch) {
    if (scratch == null) {
      return "Scratched";
    }
    StringBuilder text = new StringBuilder(scratch.getReason() == null || scratch.getReason().isBlank() ? "Scratched" : scratch.getReason().trim());
    text.append(" (").append(scratch.getDay()).append(')');
    if (scratch.getTime() != null) {
      text.append(' ').append(String.format("%02d:%02d", scratch.getTime().getHour(), scratch.getTime().getMinute()));
    }
    return text.toString();
  }

  // ---------------------------------------------------------------- scores

  private static List<Map<String, Object>> scoreColumns() {
    List<Map<String, Object>> columns = new ArrayList<>();
    columns.add(column("day", "Day", true, null));
    columns.add(column("time", "Time", false, null));
    columns.add(column("judgeNumber", "Judge", true, null));
    columns.add(column("judgeName", "Judge name", false, null));
    columns.add(column("dogNumber", "Dog", true, null));
    columns.add(column("dogName", "Name", false, null));
    columns.add(column("registrationNumber", REGISTRATION_LABEL, false, null));
    columns.add(column("oneDayOption", ONE_DAY_OPTION_LABEL, false, null));
    columns.add(column("stake", "Stake", false, null));
    columns.add(column("owner", "Owner", false, null));
    columns.add(column("scratched", "Scratched", false, null));
    columns.add(column("points", "Score", true, null));
    columns.add(column("counted", "Counted", false, null));
    // The block of the day the cross fell into, counted from 1. The key is the one saved sheets
    // know it by, from before the hunts could be scored by intervals.
    columns.add(column("interval", "Block", true, null));
    return columns;
  }

  /**
   * @param byIntervals the hunt scores by intervals: a cross is in no block,
   *                    so that column is empty
   */
  private List<Map<String, Object>> scoreRows(Integer day, StakeType stake, String dog, Integer judge, boolean byIntervals) {
    Map<String, DogEntity> dogs = dogsByNumber();
    Map<Integer, JudgeEntity> judges = judgesByNumber();
    List<Map<String, Object>> rows = new ArrayList<>();
    for (Score score : scoreRepository.findAllByOrderByDayAscTimeAsc()) {
      DogEntity owner = dogs.get(score.getDogNumber());
      if (day != null && score.getDay() != day)
        continue;
      if (stake != null && (owner == null || owner.getStake() != stake))
        continue;
      if (dog != null && !dog.isBlank() && !dog.trim().equals(score.getDogNumber()))
        continue;
      if (judge != null && score.getJudgeNumber() != judge)
        continue;
      JudgeEntity judgeEntity = judges.get(score.getJudgeNumber());
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("day", score.getDay());
      row.put("time", score.getTime());
      row.put("judgeNumber", score.getJudgeNumber());
      row.put("judgeName", judgeEntity == null ? null : judgeEntity.getName());
      row.put("dogNumber", score.getDogNumber());
      row.put("dogName", owner == null ? null : owner.getName());
      row.put("registrationNumber", owner == null ? null : owner.getRegistrationNumber());
      row.put("oneDayOption", owner != null && owner.isOneDayOption());
      row.put("stake", owner == null ? null : owner.getStake());
      row.put("owner", owner == null ? null : owner.getOwner());
      row.put("scratched", owner != null && owner.isScratched());
      row.put("points", score.getPoints());
      row.put("counted", score.isCounted());
      row.put("interval", byIntervals ? null : score.getTimeBucket() + 1);
      rows.add(row);
    }
    return rows;
  }

  // ------------------------------------------------- hunting and trailing

  private static List<Map<String, Object>> categoryScoreColumns() {
    List<Map<String, Object>> columns = new ArrayList<>();
    columns.add(column("day", "Day", true, null));
    columns.add(column("time", "Time", false, null));
    columns.add(column("category", "Category", false, null));
    columns.add(column("judgeNumber", "Judge", true, null));
    columns.add(column("judgeName", "Judge name", false, null));
    columns.add(column("dogNumber", "Dog", true, null));
    columns.add(column("dogName", "Name", false, null));
    columns.add(column("registrationNumber", REGISTRATION_LABEL, false, null));
    columns.add(column("oneDayOption", ONE_DAY_OPTION_LABEL, false, null));
    columns.add(column("stake", "Stake", false, null));
    columns.add(column("owner", "Owner", false, null));
    columns.add(column("scratched", "Scratched", false, null));
    columns.add(column("points", "Points", true, null));
    return columns;
  }

  /** One row per hunting or trailing score, by day, then time, then order of entry. */
  private List<Map<String, Object>> categoryScoreRows(Integer day, StakeType stake, String dog, Integer judge) {
    Map<String, DogEntity> dogs = dogsByNumber();
    Map<Integer, JudgeEntity> judges = judgesByNumber();
    List<Map<String, Object>> rows = new ArrayList<>();
    for (CategoryScore score : categoryScoreRepository.findAllByOrderByDayAscTimeAscIdAsc()) {
      DogEntity owner = dogs.get(score.getDogNumber());
      if (day != null && score.getDay() != day)
        continue;
      if (stake != null && (owner == null || owner.getStake() != stake))
        continue;
      if (dog != null && !dog.isBlank() && !dog.trim().equals(score.getDogNumber()))
        continue;
      if (judge != null && score.getJudgeNumber() != judge)
        continue;
      JudgeEntity judgeEntity = judges.get(score.getJudgeNumber());
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("day", score.getDay());
      row.put("time", score.getTime());
      row.put("category", score.getCategory() == ScoreCategory.HUNTING ? "Hunting" : "Trailing");
      row.put("judgeNumber", score.getJudgeNumber());
      row.put("judgeName", judgeEntity == null ? null : judgeEntity.getName());
      row.put("dogNumber", score.getDogNumber());
      row.put("dogName", owner == null ? null : owner.getName());
      row.put("registrationNumber", owner == null ? null : owner.getRegistrationNumber());
      row.put("oneDayOption", owner != null && owner.isOneDayOption());
      row.put("stake", owner == null ? null : owner.getStake());
      row.put("owner", owner == null ? null : owner.getOwner());
      row.put("scratched", owner != null && owner.isScratched());
      row.put("points", score.getPoints());
      rows.add(row);
    }
    return rows;
  }

  // ------------------------------------------------------------- scratches

  private static List<Map<String, Object>> scratchColumns() {
    List<Map<String, Object>> columns = new ArrayList<>();
    columns.add(column("day", "Day", true, null));
    columns.add(column("dogNumber", "Dog", true, null));
    columns.add(column("dogName", "Name", false, null));
    columns.add(column("registrationNumber", REGISTRATION_LABEL, false, null));
    columns.add(column("oneDayOption", ONE_DAY_OPTION_LABEL, false, null));
    columns.add(column("stake", "Stake", false, null));
    columns.add(column("owner", "Owner", false, null));
    columns.add(column("time", "Time", false, null));
    columns.add(column("judgeNumber", "Judge", true, null));
    columns.add(column("judgeName", "Judge name", false, null));
    columns.add(column("reason", "Reason", false, null));
    return columns;
  }

  private List<Map<String, Object>> scratchRows(Integer day, StakeType stake, Integer judge) {
    Map<String, DogEntity> dogs = dogsByNumber();
    Map<Integer, JudgeEntity> judges = judgesByNumber();
    List<Scratch> scratches = new ArrayList<>(scratchRepository.findAll());
    scratches.sort(Comparator.comparingInt(Scratch::getDay)
        .thenComparing(Scratch::getTime, Comparator.nullsLast(Comparator.naturalOrder()))
        .thenComparing(Scratch::getDogNumber, Comparator.nullsLast(DogEntity.NUMBER_ORDER)));
    List<Map<String, Object>> rows = new ArrayList<>();
    for (Scratch scratch : scratches) {
      DogEntity dog = dogs.get(scratch.getDogNumber());
      if (day != null && scratch.getDay() != day)
        continue;
      if (stake != null && (dog == null || dog.getStake() != stake))
        continue;
      if (judge != null && scratch.getJudgeNumber() != judge)
        continue;
      JudgeEntity judgeEntity = judges.get(scratch.getJudgeNumber());
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("day", scratch.getDay());
      row.put("dogNumber", scratch.getDogNumber());
      row.put("dogName", scratch.getDogName() != null ? scratch.getDogName() : dog == null ? null : dog.getName());
      row.put("registrationNumber", dog == null ? null : dog.getRegistrationNumber());
      row.put("oneDayOption", dog != null && dog.isOneDayOption());
      row.put("stake", dog == null ? null : dog.getStake());
      row.put("owner", dog == null ? null : dog.getOwner());
      row.put("time", scratch.getTime());
      row.put("judgeNumber", scratch.getJudgeNumber());
      row.put("judgeName", judgeEntity == null ? null : judgeEntity.getName());
      row.put("reason", scratch.getReason());
      rows.add(row);
    }
    return rows;
  }

  // ---------------------------------------------------------------- judges

  private static List<Map<String, Object>> judgeColumns(int dayCount) {
    List<Map<String, Object>> columns = new ArrayList<>();
    columns.add(column("number", "Judge", true, null));
    columns.add(column("name", "Name", false, null));
    columns.add(column("memberPin", "Member PIN", false, null));
    for (int d = 1; d <= dayCount; d++) {
      columns.add(column("crossesDay" + d, "Day " + d, true, "Crosses"));
    }
    for (int d = 1; d <= dayCount; d++) {
      columns.add(column("scoresDay" + d, "Day " + d, true, "Dogs scored"));
    }
    columns.add(column("totalCrosses", "Crosses", true, null));
    columns.add(column("totalScores", "Dogs scored", true, null));
    columns.add(column("huntingScores", "Hunting scores", true, null));
    columns.add(column("trailingScores", "Trailing scores", true, null));
    columns.add(column("scratches", "Scratches", true, null));
    columns.add(column("unregisteredDogs", "Unregistered dogs", true, null));
    return columns;
  }

  @SuppressWarnings("unchecked")
  private List<Map<String, Object>> judgeRows() {
    Map<Integer, JudgeEntity> judges = judgesByNumber();
    List<Map<String, Object>> rows = new ArrayList<>();
    for (Map<String, Object> summary : reportService.getJudgeSummary()) {
      Map<String, Object> row = new LinkedHashMap<>();
      int number = (Integer) summary.get("judgeNumber");
      JudgeEntity judge = judges.get(number);
      row.put("number", number);
      row.put("name", summary.get("judgeName"));
      row.put("memberPin", judge == null ? null : judge.getMemberPin());
      ((Map<String, Integer>) summary.get("crossesByDay")).forEach((d, count) -> row.put("crossesDay" + d, count));
      ((Map<String, Integer>) summary.get("scoresByDay")).forEach((d, count) -> row.put("scoresDay" + d, count));
      row.put("totalCrosses", summary.get("totalCrosses"));
      row.put("totalScores", summary.get("totalScores"));
      row.put("huntingScores", summary.get("huntingScores"));
      row.put("trailingScores", summary.get("trailingScores"));
      row.put("scratches", summary.get("scratches"));
      // Nothing rather than 0, so the sheet leaves the column out while every cross is in order.
      Object unregistered = summary.get("unregisteredDogs");
      row.put("unregisteredDogs", unregistered instanceof Integer count && count > 0 ? count : null);
      rows.add(row);
    }
    return rows;
  }

  // ---------------------------------------------------------------- awards

  private static List<Map<String, Object>> awardColumns() {
    List<Map<String, Object>> columns = new ArrayList<>();
    columns.add(column("title", "Award", false, null));
    columns.add(column("dogNumber", "Dog", true, null));
    columns.add(column("dogName", "Name", false, null));
    columns.add(column("registrationNumber", REGISTRATION_LABEL, false, null));
    columns.add(column("oneDayOption", ONE_DAY_OPTION_LABEL, false, null));
    columns.add(column("stake", "Stake", false, null));
    columns.add(column("owner", "Owner", false, null));
    columns.add(column("ownerLocation", "Owner town, state", false, null));
    columns.add(column("sire", "Sire", false, null));
    columns.add(column("dam", "Dam", false, null));
    columns.add(column("scratched", "Scratched", false, null));
    columns.add(column("notes", "Notes", false, null));
    return columns;
  }

  /** The special awards, by title then dog number; the award service already joins the dog. */
  private List<Map<String, Object>> awardRows(StakeType stake) {
    List<Map<String, Object>> rows = new ArrayList<>();
    for (Map<String, Object> award : awardService.getAwards()) {
      if (stake != null && award.get("stake") != stake)
        continue;
      Map<String, Object> row = new LinkedHashMap<>(award);
      row.remove("id");
      rows.add(row);
    }
    return rows;
  }

  // ---------------------------------------------- unregistered dogs in crosses

  private static List<Map<String, Object>> unregisteredColumns() {
    List<Map<String, Object>> columns = new ArrayList<>();
    columns.add(column("judgeNumber", "Judge", true, null));
    columns.add(column("judgeName", "Judge name", false, null));
    columns.add(column("day", "Day", true, null));
    columns.add(column("time", "Time", false, null));
    columns.add(column("dogNumber", "Dog", true, null));
    columns.add(column("position", "Place in cross", true, null));
    columns.add(column("dogsInCross", "Dogs in cross", true, null));
    columns.add(column("crossDogs", "Cross as entered", false, null));
    columns.add(column("status", "Status", false, null));
    return columns;
  }

  /**
   * One row per dog number that was skipped in a cross because it is not
   * registered, judge by judge, then by day and cross time: the list to go
   * through with the judges.
   */
  private List<Map<String, Object>> unregisteredRows(Integer day, String dog, Integer judge) {
    List<Map<String, Object>> rows = new ArrayList<>();
    for (Map<String, Object> unknown : dogService.getUnregisteredDogs()) {
      if (day != null && !day.equals(unknown.get("day")))
        continue;
      if (dog != null && !dog.isBlank() && !dog.trim().equals(unknown.get("dogNumber")))
        continue;
      if (judge != null && !judge.equals(unknown.get("judgeNumber")))
        continue;
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("judgeNumber", unknown.get("judgeNumber"));
      row.put("judgeName", unknown.get("judgeName"));
      row.put("day", unknown.get("day"));
      row.put("time", unknown.get("time"));
      row.put("dogNumber", unknown.get("dogNumber"));
      row.put("position", unknown.get("position"));
      row.put("dogsInCross", unknown.get("dogsInCross"));
      row.put("crossDogs", unknown.get("crossDogs"));
      row.put("status", Boolean.TRUE.equals(unknown.get("registered")) ? "Registered since, not scored in this cross" : "Not registered");
      rows.add(row);
    }
    return rows;
  }

  // --------------------------------------------------------------- helpers

  /** Heading of the column that holds a dog's registration number, wherever a dataset offers it. */
  private static final String REGISTRATION_LABEL = "Registration no.";

  /**
   * Heading of the column that says a dog was entered as a One Day Option. A
   * sheet without this column marks the dog beside its name instead.
   */
  private static final String ONE_DAY_OPTION_LABEL = "One Day Option";

  private Map<String, DogEntity> dogsByNumber() {
    Map<String, DogEntity> map = new HashMap<>();
    for (DogEntity dog : dogRepository.findAll()) {
      map.put(dog.getNumber(), dog);
    }
    return map;
  }

  private Map<Integer, JudgeEntity> judgesByNumber() {
    Map<Integer, JudgeEntity> map = new HashMap<>();
    for (JudgeEntity judge : judgeRepository.findAll()) {
      map.put(judge.getNumber(), judge);
    }
    return map;
  }

  private static Map<String, Object> column(String key, String label, boolean numeric, String group) {
    Map<String, Object> column = new LinkedHashMap<>();
    column.put("key", key);
    column.put("label", label);
    column.put("numeric", numeric);
    if (group != null) {
      column.put("group", group);
    }
    return column;
  }
}
