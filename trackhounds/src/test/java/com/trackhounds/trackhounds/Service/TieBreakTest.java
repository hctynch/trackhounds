package com.trackhounds.trackhounds.Service;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.trackhounds.trackhounds.Dto.ScoreDto;
import com.trackhounds.trackhounds.Entity.DailyScore;
import com.trackhounds.trackhounds.Entity.DogEntity;
import com.trackhounds.trackhounds.Entity.HuntEntity;
import com.trackhounds.trackhounds.Entity.JudgeEntity;
import com.trackhounds.trackhounds.Enums.StakeType;
import com.trackhounds.trackhounds.Repository.DaysRepository;
import com.trackhounds.trackhounds.Repository.HuntRepository;
import com.trackhounds.trackhounds.Repository.JudgeRepository;

import jakarta.transaction.Transactional;

/**
 * Dogs with the same score are placed by their last crossing (rule confirmed
 * by the author on 2026-11-30, docs/LOGIC_REVIEW.md Q31 and Q32): the dog that
 * was still crossing later wins the tie, whether or not that crossing counted;
 * in the same last crossing the dog that crossed ahead wins; and when even
 * that is equal the lower dog number is listed first.
 * <p>
 * The hunt in these tests scores in 10-minute intervals from 07:00.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class TieBreakTest {

  @Autowired
  private DogService dogService;
  @Autowired
  private ReportDatasetService datasets;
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
    huntRepository.save(new HuntEntity("Tie hunt", "2026", StakeType.ALL_AGE, 10));
  }

  private void registerDogs(StakeType stake, int... numbers) {
    dogService.createDogs(java.util.Arrays.stream(numbers)
        .mapToObj(n -> new DogEntity(n, "Dog " + n, stake, "Owner", "Sire", "Dam"))
        .toList());
  }

  private void cross(int day, int judge, String time, int[] dogs, int[] points) {
    dogService.createScore(new ScoreDto(day, "07:00", judge, time, dogs, points, 10));
  }

  private static List<String> numbers(List<Map<String, Object>> ranking) {
    return ranking.stream().map(row -> (String) row.get("dogNumber")).toList();
  }

  /**
   * The case the rule was confirmed for. Dog 1 crosses at 10:02 for 35 and
   * again at 10:08 for 30: the same interval, so the 10:08 crossing does not
   * count. Dog 2 crosses once, at 10:05, for 35. Both have 35.
   */
  private void aLastCrossingThatDidNotCount(StakeType stake) {
    registerDogs(stake, 1, 2);
    cross(1, 1, "10:02", new int[] { 1 }, new int[] { 35 });
    cross(1, 1, "10:05", new int[] { 2 }, new int[] { 35 });
    cross(1, 2, "10:08", new int[] { 1 }, new int[] { 30 });
  }

  @Test
  void theLastCrossingOfTheDayBreaksTheTieEvenWhenItDidNotCount() {
    aLastCrossingThatDidNotCount(StakeType.ALL_AGE);

    DailyScore dayOfDogOne = dogService.getDogByNumber("1").dailyScoreFor(1).orElseThrow();
    assertAll("dog 1's day: 35 counted, and a last crossing at 10:08 that did not count",
        () -> assertEquals(35, dayOfDogOne.getDailyScore()),
        () -> assertEquals(1, dayOfDogOne.getHighestScores().size()),
        () -> assertEquals(LocalTime.of(10, 8), dayOfDogOne.getLastCross()),
        () -> assertEquals(30, dayOfDogOne.getAssociatedPoints()));

    List<Map<String, Object>> day = dogService.getTopScoringDogsByDay(1, 10);
    assertAll("both have 35; dog 1 was still crossing at 10:08, dog 2 last crossed at 10:05",
        () -> assertEquals(35, day.get(0).get("totalPoints")),
        () -> assertEquals(35, day.get(1).get("totalPoints")),
        () -> assertEquals(List.of("1", "2"), numbers(day)),
        () -> assertEquals(List.of("1", "2"), numbers(dogService.getTopScoringDogsOverall(10))),
        () -> assertEquals(List.of("1", "2"), numbers(dogService.getTopScoringDogsByStakeType(StakeType.ALL_AGE, 10))),
        () -> assertEquals(List.of("1", "2"), numbers(dogService.getTopScoringDogsByDayAndStakeType(1, StakeType.ALL_AGE, 10))));
  }

  @Test
  void theSameRuleHoldsWithinOneStake() {
    aLastCrossingThatDidNotCount(StakeType.DERBY);
    assertAll(
        () -> assertEquals(List.of("1", "2"), numbers(dogService.getTopScoringDogsByStakeType(StakeType.DERBY, 10))),
        () -> assertEquals(List.of("1", "2"), numbers(dogService.getTopScoringDogsByDayAndStakeType(1, StakeType.DERBY, 10))),
        () -> assertEquals(0, dogService.getTopScoringDogsByStakeType(StakeType.ALL_AGE, 10).size()));
  }

  @Test
  void deletingTheLastCrossingGivesTheTieBackToTheOtherDog() {
    aLastCrossingThatDidNotCount(StakeType.ALL_AGE);
    Long lateCross = (Long) dogService.getCrosses(null).stream()
        .filter(c -> LocalTime.of(10, 8).equals(c.get("time"))).findFirst().orElseThrow().get("id");

    dogService.deleteCross(lateCross);

    assertAll("dog 1's last crossing is 10:02 again, so dog 2 (10:05) leads",
        () -> assertEquals(LocalTime.of(10, 2), dogService.getDogByNumber("1").dailyScoreFor(1).orElseThrow().getLastCross()),
        () -> assertEquals(List.of("2", "1"), numbers(dogService.getTopScoringDogsByDay(1, 10))),
        () -> assertEquals(List.of("2", "1"), numbers(dogService.getTopScoringDogsOverall(10))));
  }

  @Test
  void overTheWholeHuntTheLaterDayWinsThenTheLaterTime() {
    registerDogs(StakeType.ALL_AGE, 1, 2, 3);
    // Day 1 alone would put dog 3 (11:00) ahead; dogs 1 and 2 cross again on day 2.
    cross(1, 1, "07:05", new int[] { 1 }, new int[] { 30 });
    cross(1, 1, "07:15", new int[] { 2 }, new int[] { 30 });
    cross(1, 1, "11:00", new int[] { 3 }, new int[] { 30 });
    cross(2, 1, "08:05", new int[] { 1, 2 }, new int[] { 0, 0 });
    cross(2, 1, "08:30", new int[] { 1 }, new int[] { 0 });

    List<Map<String, Object>> overall = dogService.getTopScoringDogsOverall(10);
    assertAll("all three have 33 points; day 2 beats day 1, and 08:30 beats 08:05",
        () -> assertEquals(List.of(33, 33, 33), overall.stream().map(row -> row.get("totalPoints")).toList()),
        () -> assertEquals(List.of("1", "2", "3"), numbers(overall)),
        () -> assertEquals(2, overall.get(0).get("lastScoreDay")),
        () -> assertEquals(LocalTime.of(8, 30), overall.get(0).get("lastScore")),
        () -> assertEquals(1, overall.get(2).get("lastScoreDay")));

    // The report builder's "last cross" columns say the same thing.
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> rows = (List<Map<String, Object>>) datasets.dataset("dogs", null, null, null, null, null).get("rows");
    assertAll(
        () -> assertEquals("1", rows.get(0).get("number")),
        () -> assertEquals(2, rows.get(0).get("lastCrossDay")),
        () -> assertEquals(LocalTime.of(8, 30), rows.get(0).get("lastCrossTime")),
        () -> assertEquals(1, rows.get(0).get("place")),
        () -> assertEquals(3, rows.get(2).get("place")));
  }

  @Test
  void inTheSameLastCrossingTheDogThatCrossedAheadWins() {
    registerDogs(StakeType.ALL_AGE, 1, 2);
    // 07:05: dog 2 ahead of dog 1. 07:35: dog 1 ahead of dog 2. Both end on 60.
    cross(1, 1, "07:05", new int[] { 2, 1 }, new int[] { 30, 25 });
    cross(1, 1, "07:35", new int[] { 1, 2 }, new int[] { 35, 30 });

    List<Map<String, Object>> day = dogService.getTopScoringDogsByDay(1, 10);
    assertAll("same points, same last crossing: dog 1 was ahead in it",
        () -> assertEquals(List.of(60, 60), day.stream().map(row -> row.get("totalPoints")).toList()),
        () -> assertEquals(List.of("1", "2"), numbers(day)),
        () -> assertEquals(List.of("1", "2"), numbers(dogService.getTopScoringDogsOverall(10))));
  }

  @Test
  void whenEverythingIsEqualTheLowerDogNumberIsListedFirst() {
    registerDogs(StakeType.ALL_AGE, 10, 9, 2);
    // Three judges' cards could not tell them apart: the same minute, the same points.
    cross(1, 1, "07:05", new int[] { 10 }, new int[] { 35 });
    cross(1, 2, "07:05", new int[] { 2 }, new int[] { 35 });
    cross(1, 1, "07:05", new int[] { 9 }, new int[] { 35 });

    assertAll("by number, as numbers (2 before 9 before 10), whatever order they were entered in",
        () -> assertEquals(List.of("2", "9", "10"), numbers(dogService.getTopScoringDogsByDay(1, 10))),
        () -> assertEquals(List.of("2", "9", "10"), numbers(dogService.getTopScoringDogsOverall(10))));
  }

  @Test
  void aDayLeftWithoutCrossingsDoesNotCountAsADayTheDogCrossedOn() {
    registerDogs(StakeType.ALL_AGE, 1, 2);
    cross(1, 1, "07:05", new int[] { 2 }, new int[] { 35 });
    cross(1, 1, "07:15", new int[] { 1 }, new int[] { 35 });
    // Dog 2 is entered on day 2 by mistake and the cross is deleted again.
    cross(2, 1, "08:00", new int[] { 2 }, new int[] { 0 });
    Long mistake = (Long) dogService.getCrosses(2).get(0).get("id");
    dogService.deleteCross(mistake);

    List<Map<String, Object>> overall = dogService.getTopScoringDogsOverall(10);
    assertAll("both have 38.5; dog 1's last crossing (07:15) is later than dog 2's (07:05)",
        () -> assertEquals(List.of(38.5, 38.5), overall.stream().map(row -> row.get("totalPoints")).toList()),
        () -> assertEquals(List.of("1", "2"), numbers(overall)),
        () -> assertEquals(1, overall.get(1).get("lastScoreDay")));
  }

  @Test
  void morePointsAlwaysComeFirstWhateverTheLastCrossing() {
    registerDogs(StakeType.ALL_AGE, 1, 2);
    cross(1, 1, "07:05", new int[] { 1 }, new int[] { 35 });
    cross(1, 1, "11:55", new int[] { 2 }, new int[] { 30 });
    assertEquals(List.of("1", "2"), numbers(dogService.getTopScoringDogsByDay(1, 10)));
  }
}
