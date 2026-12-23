package com.trackhounds.trackhounds.Service;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;

import com.trackhounds.trackhounds.Dto.CategoryScoreDto;
import com.trackhounds.trackhounds.Dto.ScoreDto;
import com.trackhounds.trackhounds.Entity.DogEntity;
import com.trackhounds.trackhounds.Entity.HuntEntity;
import com.trackhounds.trackhounds.Entity.JudgeEntity;
import com.trackhounds.trackhounds.Entity.Scratch;
import com.trackhounds.trackhounds.Enums.ScoreCategory;
import com.trackhounds.trackhounds.Enums.StakeType;
import com.trackhounds.trackhounds.Exception.TrackHoundsAPIException;
import com.trackhounds.trackhounds.Repository.CategoryScoreRepository;
import com.trackhounds.trackhounds.Repository.DaysRepository;
import com.trackhounds.trackhounds.Repository.HuntRepository;
import com.trackhounds.trackhounds.Repository.JudgeRepository;

import jakarta.transaction.Transactional;

/**
 * Hunting and trailing scores (rules given by the author on 2026-12-01,
 * docs/LOGIC_REVIEW.md Q39 and Q40): a judge gives one dog points at a time on
 * a day. The points go on the grand total as entered, endurance is taken on
 * speed and drive only, and every entry counts whatever its time.
 * <p>
 * The hunt in these tests has three days and scores crosses in 10-minute
 * intervals from 07:00.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class CategoryScoreServiceTest {

  @Autowired
  private CategoryScoreService categoryScores;
  @Autowired
  private CategoryScoreRepository categoryScoreRepository;
  @Autowired
  private DogService dogService;
  @Autowired
  private ReportDatasetService datasets;
  @Autowired
  private ReportService reportService;
  @Autowired
  private JudgeRepository judgeRepository;
  @Autowired
  private DaysRepository daysRepository;
  @Autowired
  private HuntRepository huntRepository;

  @BeforeEach
  void setUp() {
    dogService.clear();
    daysRepository.deleteAll();
    judgeRepository.deleteAll();
    huntRepository.deleteAll();
    judgeRepository.save(new JudgeEntity(1, "", "Judge One"));
    judgeRepository.save(new JudgeEntity(2, "", "Judge Two"));
    HuntEntity hunt = new HuntEntity("Hunting and trailing hunt", "2026", StakeType.ALL_AGE, 10);
    hunt.setHuntDays(3);
    huntRepository.save(hunt);
    dogService.createDogs(List.of(
        new DogEntity("5", "Five", StakeType.ALL_AGE, "Owner Five", "Sire", "Dam"),
        new DogEntity("6", "Six", StakeType.ALL_AGE, "Owner Six", "Sire", "Dam"),
        new DogEntity("7", "Seven", StakeType.ALL_AGE, "Owner Seven", "Sire", "Dam")));
  }

  private static CategoryScoreDto entry(String category, int day, String time, int judge, String dog, Integer points) {
    return new CategoryScoreDto(category, day, time, judge, dog, points);
  }

  private Long hunting(int day, String time, String dog, int points) {
    return (Long) categoryScores.createScore(entry("HUNTING", day, time, 1, dog, points)).get("id");
  }

  private Long trailing(int day, String time, String dog, int points) {
    return (Long) categoryScores.createScore(entry("TRAILING", day, time, 2, dog, points)).get("id");
  }

  private void cross(int day, String time, String dog, int points) {
    dogService.createScore(new ScoreDto(day, "07:00", 1, time, new String[] { dog }, new int[] { points }, 10));
  }

  @SuppressWarnings("unchecked")
  private Map<String, Object> sheetRow(String dogNumber) {
    List<Map<String, Object>> rows = (List<Map<String, Object>>) datasets.dataset("dogs", null, null, null, null, null).get("rows");
    return rows.stream().filter(row -> dogNumber.equals(row.get("number"))).findFirst().orElseThrow();
  }

  private double pointsOf(String dogNumber) {
    return dogService.getDogByNumber(dogNumber).getPoints();
  }

  @Test
  void aScoreIsOneDogOneJudgeATimeAndThePoints() {
    Map<String, Object> saved = categoryScores.createScore(entry("hunting", 1, "0715", 1, " 5 ", 10));

    assertAll("stored as typed, with the names the page shows",
        () -> assertEquals(ScoreCategory.HUNTING, saved.get("category")),
        () -> assertEquals(1, saved.get("day")),
        () -> assertEquals(LocalTime.of(7, 15), saved.get("time"), "typed without the colon"),
        () -> assertEquals(1, saved.get("judgeNumber")),
        () -> assertEquals("Judge One", saved.get("judgeName")),
        () -> assertEquals("5", saved.get("dogNumber")),
        () -> assertEquals("Five", saved.get("dogName")),
        () -> assertEquals(StakeType.ALL_AGE, saved.get("stake")),
        () -> assertEquals(false, saved.get("scratched")),
        () -> assertEquals(10, saved.get("points")));

    trailing(1, "07:40", "6", 8);
    Long later = hunting(1, "06:50", "7", 4);
    hunting(2, "07:10", "5", 6);

    List<Map<String, Object>> dayOne = categoryScores.getScores(ScoreCategory.HUNTING, 1);
    assertAll("the list is one category on one day, the entry typed last on top",
        () -> assertEquals(2, dayOne.size()),
        () -> assertEquals(later, dayOne.get(0).get("id")),
        () -> assertEquals("7", dayOne.get(0).get("dogNumber")),
        () -> assertEquals("5", dayOne.get(1).get("dogNumber")),
        () -> assertEquals(3, categoryScores.getScores(ScoreCategory.HUNTING, null).size()),
        () -> assertEquals(1, categoryScores.getScores(ScoreCategory.TRAILING, 1).size()),
        () -> assertEquals(3, categoryScores.getScores(null, 1).size()),
        () -> assertEquals(4, categoryScores.getScores(null, null).size()));

    List<Map<String, Object>> counts = categoryScores.getDayCounts();
    assertAll("scores per category and day",
        () -> assertEquals(3, counts.size()),
        () -> assertEquals(Map.of("category", ScoreCategory.HUNTING, "day", 1, "scores", 2L), counts.get(0)),
        () -> assertEquals(Map.of("category", ScoreCategory.HUNTING, "day", 2, "scores", 1L), counts.get(1)),
        () -> assertEquals(Map.of("category", ScoreCategory.TRAILING, "day", 1, "scores", 1L), counts.get(2)));
  }

  @Test
  void huntingAndTrailingGoOnTheGrandTotalAndEnduranceIsTakenOnSpeedAndDriveOnly() {
    cross(2, "07:05", "5", 100);
    hunting(2, "07:20", "5", 10);
    trailing(2, "07:45", "5", 5);
    hunting(1, "07:20", "5", 3);

    // Day 2: 100 speed and drive earns 20 endurance; the 15 of hunting and trailing earn none.
    assertEquals(138, pointsOf("5"));

    Map<String, Object> row = sheetRow("5");
    assertAll("the Daily score sheet adds up",
        () -> assertEquals(3, row.get("huntingDay1")),
        () -> assertEquals(10, row.get("huntingDay2")),
        () -> assertEquals(0, row.get("huntingDay3")),
        () -> assertEquals(13, row.get("huntingTotal")),
        () -> assertEquals(5, row.get("trailingDay2")),
        () -> assertEquals(5, row.get("trailingTotal")),
        () -> assertEquals(100, row.get("sdDay2")),
        () -> assertEquals(20, row.get("enduranceDay2")),
        () -> assertEquals(3, row.get("totalDay1"), "a day with hunting only"),
        () -> assertEquals(135, row.get("totalDay2")),
        () -> assertEquals(100, row.get("speedAndDrive")),
        () -> assertEquals(20, row.get("endurance")),
        () -> assertEquals(138, row.get("total")),
        () -> assertEquals(1, row.get("place")));

    assertEquals(138, dogService.getTopScoringDogsOverall(10).get(0).get("totalPoints"));
  }

  @Test
  void everyEntryCountsEvenInsideOneScoringInterval() {
    // Two crosses in one interval: only the higher counts. Two hunting scores in it: both do.
    cross(1, "07:01", "5", 30);
    cross(1, "07:03", "5", 20);
    hunting(1, "07:01", "5", 10);
    hunting(1, "07:03", "5", 8);
    trailing(1, "07:03", "5", 4);

    assertAll(
        () -> assertEquals(30, dogService.getDogByNumber("5").dailyScoreFor(1).orElseThrow().getDailyScore()),
        () -> assertEquals(18, sheetRow("5").get("huntingDay1")),
        () -> assertEquals(4, sheetRow("5").get("trailingDay1")),
        () -> assertEquals(30 + 3 + 18 + 4, pointsOf("5")));
  }

  @Test
  void theDayIsStillRankedBySpeedAndDriveAndItsTotalIsEverythingEarnedThatDay() {
    cross(1, "07:05", "5", 30);
    cross(1, "07:15", "6", 35);
    hunting(1, "07:30", "5", 20);
    trailing(1, "07:35", "5", 5);

    List<Map<String, Object>> day = dogService.getTopScoringDogsByDay(1, 10);
    assertAll("dog 6 leads the day on speed and drive although dog 5 earned more",
        () -> assertEquals("6", day.get(0).get("dogNumber")),
        () -> assertEquals(35, day.get(0).get("totalPoints")),
        () -> assertEquals(0, day.get(0).get("hunting")),
        () -> assertEquals(38.5, day.get(0).get("dayTotal")),
        () -> assertEquals("5", day.get(1).get("dogNumber")),
        () -> assertEquals(30, day.get(1).get("totalPoints")),
        () -> assertEquals(20, day.get(1).get("hunting")),
        () -> assertEquals(5, day.get(1).get("trailing")),
        () -> assertEquals(3, day.get(1).get("endurance")),
        () -> assertEquals(58, day.get(1).get("dayTotal")));

    List<Map<String, Object>> overall = dogService.getTopScoringDogsOverall(10);
    assertAll("over the hunt dog 5 is ahead",
        () -> assertEquals("5", overall.get(0).get("dogNumber")),
        () -> assertEquals(58, overall.get(0).get("totalPoints")),
        () -> assertEquals("6", overall.get(1).get("dogNumber")));

    @SuppressWarnings("unchecked")
    List<Map<String, Object>> dayRows = (List<Map<String, Object>>) datasets.dataset("dogs", 1, null, null, null, null).get("rows");
    Map<String, Object> five = dayRows.stream().filter(row -> "5".equals(row.get("number"))).findFirst().orElseThrow();
    assertAll("the columns of the chosen day",
        () -> assertEquals(2, five.get("place")),
        () -> assertEquals(20, five.get("dayHunting")),
        () -> assertEquals(5, five.get("dayTrailing")),
        () -> assertEquals(30, five.get("daySpeedAndDrive")),
        () -> assertEquals(58, five.get("dayTotal")));
  }

  @Test
  void aDogWithOnlyHuntingPointsIsPlacedBehindADogThatCrossedOnTheSamePoints() {
    hunting(1, "07:30", "7", 33);
    cross(1, "07:05", "5", 30);

    List<Map<String, Object>> overall = dogService.getTopScoringDogsOverall(10);
    assertAll("33 each: the tie goes to the dog that crossed; a dog without points is not placed",
        () -> assertEquals(33, overall.get(0).get("totalPoints")),
        () -> assertEquals(33, overall.get(1).get("totalPoints")),
        () -> assertEquals("5", overall.get(0).get("dogNumber")),
        () -> assertEquals("7", overall.get(1).get("dogNumber")),
        () -> assertEquals(2, sheetRow("7").get("place")),
        () -> assertNull(sheetRow("6").get("place")));
  }

  @Test
  void aScoreCanBeCorrectedMovedToAnotherDogAndDeleted() {
    Long id = hunting(1, "07:30", "5", 10);
    assertEquals(10, pointsOf("5"));

    Map<String, Object> corrected = categoryScores.updateScore(id, entry("TRAILING", 2, "08:15", 2, "5", 12));
    assertAll("every value can change, the category included",
        () -> assertEquals(id, corrected.get("id")),
        () -> assertEquals(ScoreCategory.TRAILING, corrected.get("category")),
        () -> assertEquals(LocalTime.of(8, 15), corrected.get("time")),
        () -> assertEquals("Judge Two", corrected.get("judgeName")),
        () -> assertEquals(12, pointsOf("5")),
        () -> assertEquals(12, sheetRow("5").get("trailingDay2")),
        () -> assertEquals(0, sheetRow("5").get("huntingDay1")));

    categoryScores.updateScore(id, entry("TRAILING", 2, "08:15", 2, "6", 12));
    assertAll("given to the wrong dog: both totals follow",
        () -> assertEquals(0, pointsOf("5")),
        () -> assertEquals(12, pointsOf("6")));

    categoryScores.deleteScore(id);
    assertAll("deleted",
        () -> assertEquals(0, pointsOf("6")),
        () -> assertEquals(0, categoryScoreRepository.count()),
        () -> assertEquals(HttpStatus.NOT_FOUND, assertThrows(TrackHoundsAPIException.class, () -> categoryScores.deleteScore(id)).getStatus()),
        () -> assertEquals(HttpStatus.NOT_FOUND,
            assertThrows(TrackHoundsAPIException.class, () -> categoryScores.updateScore(id, entry("HUNTING", 1, "07:00", 1, "5", 1))).getStatus()));
  }

  @Test
  void everyBoxIsCheckedAndNothingIsSavedWhenOneIsWrong() {
    TrackHoundsAPIException empty = assertThrows(TrackHoundsAPIException.class, () -> categoryScores.createScore(new CategoryScoreDto()));
    TrackHoundsAPIException wrong = assertThrows(TrackHoundsAPIException.class,
        () -> categoryScores.createScore(entry("SPEED", 4, "25:00", 9, "99", -1)));
    TrackHoundsAPIException letters = assertThrows(TrackHoundsAPIException.class,
        () -> categoryScores.createScore(entry("HUNTING", 1, "0700", 1, "12a", 5)));

    assertAll("one message per box",
        () -> assertEquals(java.util.Set.of("category", "day", "time", "judgeNumber", "dogNumber", "points"), empty.getFields().keySet()),
        () -> assertEquals("Choose hunting or trailing.", wrong.getFields().get("category")),
        () -> assertEquals("Day must be between 1 and 3.", wrong.getFields().get("day")),
        () -> assertTrue(wrong.getFields().get("time").startsWith("Invalid time")),
        () -> assertEquals("Judge does not exist.", wrong.getFields().get("judgeNumber")),
        () -> assertEquals("Dog 99 is not registered in this hunt.", wrong.getFields().get("dogNumber")),
        () -> assertEquals("Points cannot be negative.", wrong.getFields().get("points")),
        () -> assertEquals(java.util.Set.of("dogNumber"), letters.getFields().keySet()),
        () -> assertEquals(0, categoryScoreRepository.count()));

    // A correction that is refused leaves the score as it was.
    Long id = hunting(1, "07:30", "5", 10);
    assertThrows(TrackHoundsAPIException.class, () -> categoryScores.updateScore(id, entry("HUNTING", 1, "07:30", 1, "99", 50)));
    assertAll(
        () -> assertEquals("5", categoryScoreRepository.findById(id).orElseThrow().getDogNumber()),
        () -> assertEquals(10, categoryScoreRepository.findById(id).orElseThrow().getPoints()),
        () -> assertEquals(10, pointsOf("5")));

    // Zero is a figure a judge can give.
    assertEquals(0, categoryScores.createScore(entry("TRAILING", 1, "07:45", 1, "6", 0)).get("points"));
  }

  @Test
  void aScratchedDogKeepsItsDaysAndStandsOnZero() {
    cross(1, "07:05", "5", 30);
    hunting(1, "07:30", "5", 10);
    trailing(1, "07:40", "5", 6);
    Scratch scratch = new Scratch();
    scratch.setDogNumber("5");
    scratch.setDay(2);
    scratch.setTime(LocalTime.of(6, 30));
    scratch.setJudgeNumber(1);
    scratch.setReason("Injured");
    dogService.scratchDog(scratch);

    Map<String, Object> row = sheetRow("5");
    assertAll("what it earned each day stays on the sheet; the totals of the hunt are 0",
        () -> assertEquals(10, row.get("huntingDay1")),
        () -> assertEquals(6, row.get("trailingDay1")),
        () -> assertEquals(49, row.get("totalDay1")),
        () -> assertEquals(0, row.get("huntingTotal")),
        () -> assertEquals(0, row.get("trailingTotal")),
        () -> assertEquals(0, row.get("total")),
        // What the Daily score sheet prints for a scratched dog: its hunting and trailing as given.
        () -> assertEquals(10, row.get("earnedHuntingTotal")),
        () -> assertEquals(6, row.get("earnedTrailingTotal")),
        () -> assertEquals(49, row.get("earnedTotal")),
        () -> assertNull(row.get("place")),
        () -> assertEquals(49, pointsOf("5"), "what it earned stays on record"));

    // A scratched dog can still be given a score: the judge's card is entered as it is.
    hunting(1, "07:50", "5", 2);
    assertEquals(true, categoryScores.getScores(ScoreCategory.HUNTING, 1).get(0).get("scratched"));

    dogService.deleteScratch(dogService.getScratches().get(0).getId());
    assertEquals(51, sheetRow("5").get("total"), "taking the scratch back restores the dog");
  }

  @Test
  void theScoresGoWhereverTheDogGoes() {
    hunting(1, "07:30", "5", 10);
    trailing(2, "07:40", "5", 6);
    hunting(1, "07:35", "6", 4);

    dogService.renumberDog("5", "05");
    assertAll("a corrected dog number takes the scores with it",
        () -> assertEquals(2, categoryScoreRepository.findByDogNumber("05").size()),
        () -> assertEquals(0, categoryScoreRepository.findByDogNumber("5").size()),
        () -> assertEquals(16, pointsOf("05")),
        () -> assertEquals(10, sheetRow("05").get("huntingDay1")));

    dogService.deleteDog("05");
    assertAll("a removed dog takes its scores with it",
        () -> assertEquals(1, categoryScoreRepository.count()),
        () -> assertEquals("6", categoryScoreRepository.findAll().get(0).getDogNumber()));

    dogService.clear();
    assertEquals(0, categoryScoreRepository.count(), "a new hunt starts without them");
  }

  @Test
  @SuppressWarnings("unchecked")
  void theSheetsListTheScoresAndCountThemPerJudge() {
    cross(1, "07:05", "5", 30);
    hunting(1, "07:30", "5", 10);
    hunting(2, "07:10", "6", 7);
    trailing(1, "07:20", "5", 6);

    Map<String, Object> dataset = datasets.dataset("categoryScores", null, null, null, null, null);
    List<Map<String, Object>> rows = (List<Map<String, Object>>) dataset.get("rows");
    List<String> keys = ((List<Map<String, Object>>) dataset.get("columns")).stream().map(column -> (String) column.get("key")).toList();
    assertAll("one row per score, by day and time",
        () -> assertEquals(List.of("day", "time", "category", "judgeNumber", "judgeName", "dogNumber", "dogName", "registrationNumber", "oneDayOption", "stake", "owner", "scratched", "points"), keys),
        () -> assertEquals(3, rows.size()),
        () -> assertEquals("Trailing", rows.get(0).get("category")),
        () -> assertEquals(LocalTime.of(7, 20), rows.get(0).get("time")),
        () -> assertEquals("Judge Two", rows.get(0).get("judgeName")),
        () -> assertEquals("Hunting", rows.get(1).get("category")),
        () -> assertEquals("Five", rows.get(1).get("dogName")),
        () -> assertEquals("Owner Five", rows.get(1).get("owner")),
        () -> assertEquals(10, rows.get(1).get("points")),
        () -> assertEquals(2, rows.get(2).get("day")));
    assertAll("narrowed to a day, a dog or a judge",
        () -> assertEquals(2, ((List<?>) datasets.dataset("categoryScores", 1, null, null, null, null).get("rows")).size()),
        () -> assertEquals(1, ((List<?>) datasets.dataset("categoryScores", null, null, null, "6", null).get("rows")).size()),
        () -> assertEquals(1, ((List<?>) datasets.dataset("categoryScores", null, null, null, null, 2).get("rows")).size()),
        () -> assertEquals(0, ((List<?>) datasets.dataset("categoryScores", null, StakeType.DERBY, null, null, null).get("rows")).size()));

    List<Map<String, Object>> judges = reportService.getJudgeSummary();
    assertAll("what each judge recorded",
        () -> assertEquals(2, judges.get(0).get("huntingScores")),
        () -> assertEquals(0, judges.get(0).get("trailingScores")),
        () -> assertEquals(0, judges.get(1).get("huntingScores")),
        () -> assertEquals(1, judges.get(1).get("trailingScores")));
    List<Map<String, Object>> judgeRows = (List<Map<String, Object>>) datasets.dataset("judges", null, null, null, null, null).get("rows");
    assertEquals(2, judgeRows.get(0).get("huntingScores"));

    Map<String, Object> summary = reportService.getHuntSummary();
    Map<String, Object> counts = (Map<String, Object>) summary.get("counts");
    List<Map<String, Object>> days = (List<Map<String, Object>>) summary.get("days");
    assertAll("the hunt summary counts them",
        () -> assertEquals(2, counts.get("huntingScores")),
        () -> assertEquals(1, counts.get("trailingScores")),
        () -> assertEquals(1, days.get(0).get("huntingScores")),
        () -> assertEquals(1, days.get(0).get("trailingScores")),
        () -> assertEquals(1, days.get(1).get("huntingScores")),
        () -> assertEquals(0, days.get(2).get("huntingScores")));
    assertFalse(((List<?>) summary.get("placings")).isEmpty());
  }
}
