package com.trackhounds.trackhounds.Service;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.trackhounds.trackhounds.Dto.CategoryScoreDto;
import com.trackhounds.trackhounds.Dto.ScoreDto;
import com.trackhounds.trackhounds.Entity.DogEntity;
import com.trackhounds.trackhounds.Entity.HuntEntity;
import com.trackhounds.trackhounds.Entity.JudgeEntity;
import com.trackhounds.trackhounds.Entity.Scratch;
import com.trackhounds.trackhounds.Enums.StakeType;
import com.trackhounds.trackhounds.Exception.TrackHoundsAPIException;
import com.trackhounds.trackhounds.Repository.DaysRepository;
import com.trackhounds.trackhounds.Repository.HuntRepository;
import com.trackhounds.trackhounds.Repository.JudgeRepository;

import jakarta.transaction.Transactional;

/**
 * The endurance percentage of days 3 and 4 as a setting of the hunt (asked for
 * on 2026-12-19): "instead of the default 30% we need to be able to set it at
 * the beginning of the hunt", for day 3 and for day 4. Days 1 and 2 keep 10 and
 * 20 percent. Endurance stays exact, so a total can carry two decimals.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class EndurancePercentTest {

  @Autowired
  private DogService dogService;
  @Autowired
  private HuntService huntService;
  @Autowired
  private CategoryScoreService categoryScores;
  @Autowired
  private ReportService reportService;
  @Autowired
  private ReportDatasetService datasets;
  @Autowired
  private JudgeRepository judgeRepository;
  @Autowired
  private DaysRepository daysRepository;
  @Autowired
  private HuntRepository huntRepository;
  @Autowired
  private ObjectMapper objectMapper;

  @BeforeEach
  void setUp() {
    dogService.clear();
    daysRepository.deleteAll();
    judgeRepository.deleteAll();
    huntRepository.deleteAll();
    judgeRepository.save(new JudgeEntity(1, "", "Judge One"));
  }

  /** A hunt as the form sends it, with the two percentages. */
  private static HuntEntity hunt(int day3, int day4) {
    HuntEntity hunt = new HuntEntity("Endurance hunt", "2026", StakeType.ALL_AGE, 5);
    hunt.setEndurancePercentDay3(day3);
    hunt.setEndurancePercentDay4(day4);
    return hunt;
  }

  private void registerDogs(String... numbers) {
    dogService.createDogs(List.of(numbers).stream().map(number -> new DogEntity(number, "Dog " + number, StakeType.ALL_AGE, "Owner", "Sire", "Dam")).toList());
  }

  /** One cross of a day, ten minutes after its start: the dogs in order with their points. */
  private void cross(int day, String[] dogs, int[] points) {
    dogService.createScore(new ScoreDto(day, "07:00", 1, "07:10", dogs, points, 5));
  }

  private double points(String number) {
    return dogService.getDogByNumber(number).getPoints();
  }

  @SuppressWarnings("unchecked")
  private static List<Map<String, Object>> rows(Map<String, Object> dataset) {
    return (List<Map<String, Object>>) dataset.get("rows");
  }

  private static Map<String, Object> rowOf(List<Map<String, Object>> rows, String key, String number) {
    return rows.stream().filter(row -> number.equals(String.valueOf(row.get(key)))).findFirst().orElseThrow();
  }

  @Test
  void aHuntHasThirtyAndFortyUnlessItSetsOtherPercentages() throws Exception {
    HuntEntity usual = huntService.createHunt(new HuntEntity("Usual", "2026", StakeType.ALL_AGE, 5));
    assertAll("a hunt that says nothing: ten percent per day number, as it always was",
        () -> assertEquals(10, usual.endurancePercent(1)),
        () -> assertEquals(20, usual.endurancePercent(2)),
        () -> assertEquals(30, usual.endurancePercent(3)),
        () -> assertEquals(40, usual.endurancePercent(4)));

    HuntEntity set = huntService.createHunt(hunt(25, 50));
    assertAll("set when the hunt is created; days 1 and 2 are not settings",
        () -> assertEquals(10, set.endurancePercent(1)),
        () -> assertEquals(20, set.endurancePercent(2)),
        () -> assertEquals(25, set.endurancePercent(3)),
        () -> assertEquals(50, set.endurancePercent(4)),
        () -> assertEquals(25, huntService.getHunt().getEndurancePercentDay3()),
        () -> assertEquals(50, huntService.getHunt().getEndurancePercentDay4()));

    // What the pages send and receive: the two numbers by name, and the usual ones when they are left out.
    HuntEntity without = objectMapper.readValue("{\"title\":\"Plain\",\"huntInterval\":5}", HuntEntity.class);
    HuntEntity with = objectMapper.readValue("{\"title\":\"Set\",\"huntInterval\":5,\"endurancePercentDay3\":35,\"endurancePercentDay4\":45}", HuntEntity.class);
    String sent = objectMapper.writeValueAsString(set);
    assertAll(
        () -> assertEquals(30, without.getEndurancePercentDay3()),
        () -> assertEquals(40, without.getEndurancePercentDay4()),
        () -> assertEquals(35, with.getEndurancePercentDay3()),
        () -> assertEquals(45, with.getEndurancePercentDay4()),
        () -> assertTrue(sent.contains("\"endurancePercentDay3\":25"), sent),
        () -> assertTrue(sent.contains("\"endurancePercentDay4\":50"), sent));
  }

  @Test
  void aDayIsScoredAtThePercentageOfTheHunt() {
    huntService.createHunt(hunt(25, 50));
    registerDogs("1", "2");
    for (int day = 1; day <= 4; day++) {
      cross(day, new String[] { "1", "2" }, new int[] { 35, 30 });
    }

    assertAll("the totals: every day's speed and drive, and its endurance at 10, 20, 25 and 50 percent",
        () -> assertEquals(176.75, points("1"), "140, and 3.5 + 7 + 8.75 + 17.5"),
        () -> assertEquals(151.5, points("2"), "120, and 3 + 6 + 7.5 + 15"));

    Map<String, Object> day3 = rowOf(dogService.getDogScoresByDay(3), "dogNumber", "1");
    Map<String, Object> day4 = rowOf(dogService.getDogScoresByDay(4), "dogNumber", "2");
    Map<String, Object> day2 = rowOf(dogService.getDogScoresByDay(2), "dogNumber", "1");
    assertAll("the standings of a day",
        () -> assertEquals(8.75, day3.get("endurance"), "a quarter of 35, not rounded"),
        () -> assertEquals(43.75, day3.get("dayTotal")),
        () -> assertEquals(15, day4.get("endurance"), "half of 30: a whole number stays one"),
        () -> assertEquals(45, day4.get("dayTotal")),
        () -> assertEquals(7, day2.get("endurance"), "day 2 is 20 percent whatever the hunt sets for the later days"));

    Map<String, Object> sheet = rowOf(rows(datasets.dataset("dogs", null, null, null, null, null)), "number", "1");
    Map<String, Object> sheetOfDay = rowOf(rows(datasets.dataset("dogs", 3, null, null, null, null)), "number", "1");
    assertAll("the sheets",
        () -> assertEquals(3.5, sheet.get("enduranceDay1")),
        () -> assertEquals(7, sheet.get("enduranceDay2")),
        () -> assertEquals(8.75, sheet.get("enduranceDay3")),
        () -> assertEquals(17.5, sheet.get("enduranceDay4")),
        () -> assertEquals(43.75, sheet.get("totalDay3")),
        () -> assertEquals(36.75, sheet.get("endurance")),
        () -> assertEquals(176.75, sheet.get("total"), "the sheet and the stored total agree"),
        () -> assertEquals(8.75, sheetOfDay.get("dayEndurance")),
        () -> assertEquals(43.75, sheetOfDay.get("dayTotal")));

    List<Map<String, Object>> overall = dogService.getTopScoringDogsOverall(10);
    assertAll("the final standings",
        () -> assertEquals("1", overall.get(0).get("dogNumber")),
        () -> assertEquals(176.75, ((Number) overall.get(0).get("totalPoints")).doubleValue()),
        () -> assertEquals(151.5, ((Number) overall.get(1).get("totalPoints")).doubleValue()));
  }

  @Test
  void changingAPercentageAddsEveryDogUpAgainAndLeavesTheCrossesAlone() {
    huntService.createHunt(new HuntEntity("Endurance hunt", "2026", StakeType.ALL_AGE, 5));
    registerDogs("1", "2", "3");
    cross(1, new String[] { "1" }, new int[] { 35 });
    cross(3, new String[] { "1", "2", "3" }, new int[] { 35, 30, 25 });
    categoryScores.createScore(new CategoryScoreDto("HUNTING", 3, "07:20", 1, "2", 10));
    Scratch scratch = new Scratch();
    scratch.setDogNumber("3");
    scratch.setJudgeNumber(1);
    scratch.setDay(3);
    scratch.setTime(LocalTime.of(9, 30));
    scratch.setReason("Went home");
    dogService.scratchDog(scratch);

    assertAll("at 30 percent on day 3",
        () -> assertEquals(84.0, points("1"), "38.5 on day 1, 35 + 10.5 on day 3"),
        () -> assertEquals(49.0, points("2"), "30 + 9, and 10 for hunting"),
        () -> assertEquals(32.5, points("3"), "what a scratched dog earned is kept"));

    huntService.editHunt(hunt(25, 40));
    assertAll("at 25 percent: every dog is added up again, the scratched one too",
        () -> assertEquals(82.25, points("1"), "day 1 is untouched; day 3 is 35 + 8.75"),
        () -> assertEquals(47.5, points("2"), "30 + 7.5; hunting counts as given, without endurance"),
        () -> assertEquals(31.25, points("3")),
        () -> assertEquals(0.0, dogService.getDogByNumber("3").standingPoints(), "and still stands on 0"));

    List<Map<String, Object>> day3 = dogService.getDogScoresByDay(3);
    assertAll("the crosses are as they were entered: only the sums moved",
        () -> assertEquals(3, day3.size()),
        () -> assertEquals(35, rowOf(day3, "dogNumber", "1").get("totalPoints")),
        () -> assertEquals(30, rowOf(day3, "dogNumber", "2").get("totalPoints")),
        () -> assertEquals(25, rowOf(day3, "dogNumber", "3").get("totalPoints")),
        () -> assertEquals(8.75, rowOf(day3, "dogNumber", "1").get("endurance")),
        () -> assertEquals(10, rowOf(day3, "dogNumber", "2").get("hunting")));

    // Day 4 has no score: its percentage changes nothing.
    huntService.editHunt(hunt(25, 60));
    assertAll(
        () -> assertEquals(82.25, points("1")),
        () -> assertEquals(47.5, points("2")));

    huntService.editHunt(hunt(30, 40));
    assertAll("set back: exactly what it was",
        () -> assertEquals(84.0, points("1")),
        () -> assertEquals(49.0, points("2")),
        () -> assertEquals(32.5, points("3")));
  }

  @Test
  void aStakeChangeAndANewPercentageInOneSaveEndInTheSameTotals() {
    // A dual hunt whose derby dogs start at 100: dogs 10 and 60 are both all age and share a ladder.
    HuntEntity dual = new HuntEntity("Endurance hunt", "2026", StakeType.DUAL, 5);
    dual.setStakeRange(new int[] { 1, 100, 100, 100 });
    dual.setStakeTypeRange(new StakeType[] { StakeType.ALL_AGE, StakeType.DERBY, StakeType.DERBY, StakeType.DERBY });
    huntService.createHunt(dual);
    registerDogs("10", "60");
    cross(3, new String[] { "10", "60" }, new int[] { 35, 30 });
    assertAll("as entered: one ladder, 30 percent",
        () -> assertEquals(45.5, points("10")),
        () -> assertEquals(39.0, points("60")));

    // One save corrects the ranges (derby from 50: dog 60 is alone on the derby ladder) and sets day 3 to 25 percent.
    HuntEntity corrected = new HuntEntity("Endurance hunt", "2026", StakeType.DUAL, 5);
    corrected.setStakeRange(new int[] { 1, 50, 50, 50 });
    corrected.setStakeTypeRange(new StakeType[] { StakeType.ALL_AGE, StakeType.DERBY, StakeType.DERBY, StakeType.DERBY });
    corrected.setEndurancePercentDay3(25);
    huntService.editHunt(corrected);

    List<Map<String, Object>> day3 = dogService.getDogScoresByDay(3);
    assertAll("the cross is scored again for the new stakes, and every total is added up at the new percentage",
        () -> assertEquals(StakeType.DERBY, dogService.getDogByNumber("60").getStake()),
        () -> assertEquals(35, rowOf(day3, "dogNumber", "60").get("totalPoints"), "first on its own ladder now"),
        () -> assertEquals(8.75, rowOf(day3, "dogNumber", "60").get("endurance")),
        () -> assertEquals(43.75, points("60")),
        () -> assertEquals(43.75, points("10"), "the dog whose cross did not change is added up again too"));
  }

  @Test
  void aPercentageIsBetweenZeroAndAHundred() {
    assertAll("refused when the hunt is created, with the box that is wrong",
        () -> assertTrue(assertThrows(TrackHoundsAPIException.class, () -> huntService.createHunt(hunt(-1, 40))).getFields().containsKey("endurancePercentDay3")),
        () -> assertTrue(assertThrows(TrackHoundsAPIException.class, () -> huntService.createHunt(hunt(30, 101))).getFields().containsKey("endurancePercentDay4")),
        () -> assertEquals(0, huntRepository.count()));

    huntService.createHunt(hunt(0, 100));
    registerDogs("1");
    cross(3, new String[] { "1" }, new int[] { 35 });
    cross(4, new String[] { "1" }, new int[] { 35 });
    assertAll("0 and 100 are allowed: no endurance on day 3, the day's speed and drive again on day 4",
        () -> assertEquals(105.0, points("1")),
        () -> assertEquals(0, rowOf(dogService.getDogScoresByDay(3), "dogNumber", "1").get("endurance")),
        () -> assertEquals(35, rowOf(dogService.getDogScoresByDay(4), "dogNumber", "1").get("endurance")));

    assertAll("refused on the hunt's page too, and nothing is changed",
        () -> assertTrue(assertThrows(TrackHoundsAPIException.class, () -> huntService.editHunt(hunt(101, 100))).getFields().containsKey("endurancePercentDay3")),
        () -> assertTrue(assertThrows(TrackHoundsAPIException.class, () -> huntService.editHunt(hunt(0, -5))).getFields().containsKey("endurancePercentDay4")),
        () -> assertEquals(0, huntService.getHunt().getEndurancePercentDay3()),
        () -> assertEquals(100, huntService.getHunt().getEndurancePercentDay4()),
        () -> assertEquals(105.0, points("1")));
  }

  @Test
  @SuppressWarnings("unchecked")
  void theHuntSummaryStatesThePercentageOfEachDayOfTheHunt() {
    HuntEntity threeDays = hunt(25, 50);
    threeDays.setHuntDays(3);
    huntService.createHunt(threeDays);
    Map<String, Object> facts = (Map<String, Object>) reportService.getHuntSummary().get("hunt");
    assertEquals(List.of(10, 20, 25), facts.get("endurancePercents"), "a three day hunt has no day 4 to state");

    HuntEntity fourDays = hunt(25, 50);
    huntService.editHunt(fourDays);
    Map<String, Object> later = (Map<String, Object>) reportService.getHuntSummary().get("hunt");
    assertEquals(List.of(10, 20, 25, 50), later.get("endurancePercents"));
  }
}
