package com.trackhounds.trackhounds.Service;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import com.trackhounds.trackhounds.Dto.ScoreDto;
import com.trackhounds.trackhounds.Dto.TimeScoringChange;
import com.trackhounds.trackhounds.Entity.DailyScore;
import com.trackhounds.trackhounds.Entity.DogEntity;
import com.trackhounds.trackhounds.Entity.HuntEntity;
import com.trackhounds.trackhounds.Entity.JudgeEntity;
import com.trackhounds.trackhounds.Entity.Score;
import com.trackhounds.trackhounds.Enums.StakeType;
import com.trackhounds.trackhounds.Repository.DaysRepository;
import com.trackhounds.trackhounds.Repository.HuntRepository;
import com.trackhounds.trackhounds.Repository.JudgeRepository;

import jakarta.transaction.Transactional;

/**
 * Blocks or intervals as a setting of the hunt (asked for on 2026-12-23):
 * "These are two scoring options for the times. They want both options to be
 * added in. So that would be something that would need to be decided when the
 * computer operator is setting up the new hunt." The rule itself is in
 * {@code IntervalScoringTest}; here a hunt is scored by it, corrected, and
 * taken from one way to the other.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class IntervalScoringHuntTest {

  @Autowired
  private DogService dogService;
  @Autowired
  private HuntService huntService;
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

  /** A hunt as the form sends it: by blocks or by intervals, with its minutes. */
  private static HuntEntity hunt(boolean byIntervals, int minutes) {
    HuntEntity hunt = new HuntEntity("Blocks and intervals", "2026", StakeType.ALL_AGE, minutes);
    hunt.setIntervalScoring(byIntervals);
    return hunt;
  }

  private void registerDogs(String... numbers) {
    dogService.createDogs(List.of(numbers).stream().map(number -> new DogEntity(number, "Dog " + number, StakeType.ALL_AGE, "Owner", "Sire", "Dam")).toList());
  }

  /** One dog's cross on a day that starts at 7:00. */
  private void cross(int day, String time, String dog, int points) {
    dogService.createScore(new ScoreDto(day, "07:00", 1, time, new String[] { dog }, new int[] { points }, 5));
  }

  private DailyScore dayOf(String number, int day) {
    return dogService.getDogByNumber(number).dailyScoreFor(day).orElseThrow();
  }

  private int speedAndDrive(String number, int day) {
    return dayOf(number, day).getDailyScore();
  }

  /** The times of the crosses of a dog's day that count, in order. */
  private List<String> counted(String number, int day) {
    return dayOf(number, day).getScores().stream().filter(Score::isCounted).map(score -> score.getTime().toString()).sorted().toList();
  }

  private double points(String number) {
    return dogService.getDogByNumber(number).getPoints();
  }

  private Long crossAt(int day, String time) {
    return dogService.getCrosses(day).stream().filter(cross -> LocalTime.parse(time).equals(cross.get("time"))).map(cross -> (Long) cross.get("id")).findFirst()
        .orElseThrow();
  }

  @SuppressWarnings("unchecked")
  private static List<Map<String, Object>> list(Map<String, Object> from, String key) {
    return (List<Map<String, Object>>) from.get(key);
  }

  @Test
  void aHuntIsSetUpByBlocksOrByIntervals() throws Exception {
    HuntEntity usual = huntService.createHunt(new HuntEntity("Usual", "2026", StakeType.ALL_AGE, 5));
    assertFalse(usual.isIntervalScoring(), "a hunt that says nothing is scored by blocks, as every hunt was");
    assertFalse(objectMapper.readValue("{\"title\":\"Plain\",\"huntInterval\":5}", HuntEntity.class).isIntervalScoring());

    HuntEntity set = huntService.createHunt(objectMapper.readValue("{\"title\":\"National rules\",\"stake\":\"ALL_AGE\",\"huntInterval\":5,\"intervalScoring\":true,"
        + "\"stakeRange\":[0,0,0,0],\"stakeTypeRange\":[\"ALL_AGE\",\"ALL_AGE\",\"ALL_AGE\",\"ALL_AGE\"]}", HuntEntity.class));
    assertAll(
        () -> assertTrue(set.isIntervalScoring()),
        () -> assertTrue(huntService.getHunt().isIntervalScoring()),
        () -> assertEquals(5, huntService.getHunt().getHuntInterval()),
        () -> assertTrue(objectMapper.writeValueAsString(huntService.getHunt()).contains("\"intervalScoring\":true"), "the page reads it with the hunt"));
  }

  @Test
  void byIntervalsADogKeepsTheCrossesThatGiveItsHighestTotal() {
    huntService.createHunt(hunt(true, 5));
    registerDogs("1", "2", "3");
    // The hunts' own example: 35 at 7:07 with 20 at 7:04 and 20 at 7:10.
    cross(1, "07:07", "1", 35);
    assertEquals(35, speedAndDrive("1", 1));
    cross(1, "07:04", "1", 20);
    assertAll("7:04 is inside the interval of 7:07, and lower",
        () -> assertEquals(35, speedAndDrive("1", 1)),
        () -> assertEquals(List.of("07:07"), counted("1", 1)));
    cross(1, "07:10", "1", 20);
    assertAll("with 7:10 as well, the two of 20 are worth more than the 35 between them",
        () -> assertEquals(40, speedAndDrive("1", 1)),
        () -> assertEquals(List.of("07:04", "07:10"), counted("1", 1)),
        () -> assertEquals(44.0, points("1"), "endurance of day 1 on the 40"));
    // 7:04 and 7:05: two blocks from 7:00, one interval.
    cross(1, "07:04", "2", 35);
    cross(1, "07:05", "2", 35);
    assertAll(
        () -> assertEquals(35, speedAndDrive("2", 1)),
        () -> assertEquals(List.of("07:05"), counted("2", 1)));
    // Five minutes apart is far enough.
    cross(2, "07:07", "3", 35);
    cross(2, "07:12", "3", 30);
    cross(2, "07:16", "3", 25);
    assertAll(
        () -> assertEquals(65, speedAndDrive("3", 2)),
        () -> assertEquals(List.of("07:07", "07:12"), counted("3", 2)));
  }

  @Test
  void deletingOrCorrectingACrossScoresTheDayAgain() {
    huntService.createHunt(hunt(true, 5));
    registerDogs("1");
    cross(1, "07:07", "1", 35);
    cross(1, "07:04", "1", 20);
    cross(1, "07:10", "1", 20);
    assertEquals(40, speedAndDrive("1", 1));

    dogService.deleteCross(crossAt(1, "07:10"));
    assertAll("without 7:10 the 35 is worth more than the 20 that is left",
        () -> assertEquals(35, speedAndDrive("1", 1)),
        () -> assertEquals(List.of("07:07"), counted("1", 1)),
        () -> assertEquals(38.5, points("1")));

    // The judge's card said 7:02, not 7:04: now it is five minutes from 7:07.
    dogService.updateCross(crossAt(1, "07:04"), new ScoreDto(1, "07:00", 1, "07:02", new String[] { "1" }, new int[] { 20 }, 5));
    assertAll(
        () -> assertEquals(55, speedAndDrive("1", 1)),
        () -> assertEquals(List.of("07:02", "07:07"), counted("1", 1)),
        () -> assertEquals(60.5, points("1")));
  }

  @Test
  void aHuntGoesFromBlocksToIntervalsAndBackAndEveryDayIsScoredAgain() {
    huntService.createHunt(hunt(false, 5));
    registerDogs("1", "2", "3");
    cross(1, "07:04", "1", 35);
    cross(1, "07:05", "1", 35);
    cross(1, "07:07", "2", 35);
    cross(1, "07:04", "2", 20);
    cross(1, "07:10", "2", 20);
    cross(1, "07:00", "3", 35);
    cross(1, "07:10", "3", 30);
    cross(2, "07:03", "1", 35);
    cross(2, "07:06", "1", 30);
    assertAll("by blocks from 7:00",
        () -> assertEquals(70, speedAndDrive("1", 1)),
        () -> assertEquals(75, speedAndDrive("2", 1)),
        () -> assertEquals(65, speedAndDrive("3", 1)),
        () -> assertEquals(65, speedAndDrive("1", 2)),
        () -> assertEquals(155.0, points("1"), "70 and 10 percent, 65 and 20 percent"),
        () -> assertEquals(82.5, points("2")),
        () -> assertEquals(71.5, points("3")));

    TimeScoringChange preview = huntService.previewTimeScoring(hunt(true, 5));
    assertAll("what going to intervals would do, before anything is saved",
        () -> assertEquals(4, preview.dogDays()),
        () -> assertEquals(List.of("1 day 1: 70 to 35", "2 day 1: 75 to 40", "1 day 2: 65 to 35"),
            preview.changes().stream().map(change -> change.dogNumber() + " day " + change.day() + ": " + change.from() + " to " + change.to()).toList()),
        () -> assertEquals("Dog 1", preview.changes().get(0).dogName()),
        () -> assertEquals(70, speedAndDrive("1", 1), "the preview changes nothing"),
        () -> assertEquals(155.0, points("1")),
        () -> assertFalse(huntService.getHunt().isIntervalScoring()),
        () -> assertEquals(TimeScoringChange.NONE, huntService.previewTimeScoring(hunt(false, 5)), "the same time scoring changes nothing"));

    huntService.editHunt(hunt(true, 5));
    assertAll("by intervals: every day of every dog was scored again",
        () -> assertTrue(huntService.getHunt().isIntervalScoring()),
        () -> assertEquals(35, speedAndDrive("1", 1)),
        () -> assertEquals(List.of("07:05"), counted("1", 1)),
        () -> assertEquals(40, speedAndDrive("2", 1)),
        () -> assertEquals(List.of("07:04", "07:10"), counted("2", 1)),
        () -> assertEquals(65, speedAndDrive("3", 1), "ten minutes apart counts either way"),
        () -> assertEquals(35, speedAndDrive("1", 2)),
        () -> assertEquals(List.of("07:03"), counted("1", 2)),
        () -> assertEquals(80.5, points("1"), "35 and 10 percent, 35 and 20 percent"),
        () -> assertEquals(44.0, points("2")),
        () -> assertEquals(71.5, points("3")),
        () -> assertEquals(0, huntService.previewTimeScoring(hunt(true, 5)).changes().size()));

    // A cross entered now is scored by intervals with the rest of its day.
    cross(2, "07:08", "1", 30);
    assertAll(
        () -> assertEquals(65, speedAndDrive("1", 2)),
        () -> assertEquals(List.of("07:03", "07:08"), counted("1", 2)));
    dogService.deleteCross(crossAt(2, "07:08"));

    huntService.editHunt(hunt(false, 5));
    assertAll("and back on blocks everything is what it was",
        () -> assertFalse(huntService.getHunt().isIntervalScoring()),
        () -> assertEquals(70, speedAndDrive("1", 1)),
        () -> assertEquals(List.of("07:04", "07:05"), counted("1", 1)),
        () -> assertEquals(75, speedAndDrive("2", 1)),
        () -> assertEquals(65, speedAndDrive("3", 1)),
        () -> assertEquals(65, speedAndDrive("1", 2)),
        () -> assertEquals(155.0, points("1")),
        () -> assertEquals(82.5, points("2")),
        () -> assertEquals(71.5, points("3")));
  }

  @Test
  void otherMinutesScoreEveryDayAgainToo() {
    huntService.createHunt(hunt(false, 5));
    registerDogs("1");
    cross(1, "07:02", "1", 35);
    cross(1, "07:07", "1", 30);
    cross(1, "07:12", "1", 25);
    assertEquals(90, speedAndDrive("1", 1), "three blocks of five minutes");

    assertEquals(List.of("90 to 60"), huntService.previewTimeScoring(hunt(false, 10)).changes().stream().map(change -> change.from() + " to " + change.to()).toList());
    huntService.editHunt(hunt(false, 10));
    assertAll("blocks of ten minutes: 7:02 and 7:07 share the first",
        () -> assertEquals(60, speedAndDrive("1", 1)),
        () -> assertEquals(List.of("07:02", "07:12"), counted("1", 1)),
        () -> assertEquals(66.0, points("1")));

    huntService.editHunt(hunt(true, 10));
    assertAll("intervals of ten minutes: 7:02 and 7:12 are ten apart",
        () -> assertEquals(60, speedAndDrive("1", 1)),
        () -> assertEquals(List.of("07:02", "07:12"), counted("1", 1)));

    huntService.editHunt(hunt(true, 11));
    assertAll("eleven: only one of them can stay",
        () -> assertEquals(35, speedAndDrive("1", 1)),
        () -> assertEquals(List.of("07:02"), counted("1", 1)));

    huntService.editHunt(hunt(true, 0));
    assertAll("with no minutes every cross counts",
        () -> assertEquals(90, speedAndDrive("1", 1)),
        () -> assertEquals(99.0, points("1")));
    huntService.editHunt(hunt(false, 5));
    assertEquals(90, speedAndDrive("1", 1));
  }

  @Test
  void byIntervalsTheStartTimeOfTheDayDecidesNothing() {
    huntService.createHunt(hunt(false, 5));
    registerDogs("1");
    cross(1, "07:10", "1", 35);
    cross(1, "07:14", "1", 30);
    assertEquals(35, speedAndDrive("1", 1), "from 7:00 both are in the block of 7:10 to 7:14");
    dogService.changeStartTime(1, LocalTime.of(7, 2));
    assertEquals(65, speedAndDrive("1", 1), "from 7:02 they are in two blocks: the start time decides by blocks");

    huntService.editHunt(hunt(true, 5));
    assertEquals(35, speedAndDrive("1", 1), "four minutes apart is one interval");
    dogService.changeStartTime(1, LocalTime.of(7, 0));
    assertAll("and stays one, wherever the day starts",
        () -> assertEquals(35, speedAndDrive("1", 1)),
        () -> assertEquals(List.of("07:10"), counted("1", 1)),
        () -> assertEquals(LocalTime.of(7, 0), dogService.getStartTime(1)));
  }

  @Test
  void theSheetsSayHowTheHuntIsScored() {
    huntService.createHunt(hunt(false, 5));
    registerDogs("1");
    cross(1, "07:07", "1", 35);
    cross(1, "07:04", "1", 20);

    Map<String, Object> byBlocks = datasets.dataset("scores", null, null, null, null, null);
    assertAll("by blocks a cross is in a block, counted from 1",
        () -> assertEquals("Block", list(byBlocks, "columns").stream().filter(column -> "interval".equals(column.get("key"))).findFirst().orElseThrow().get("label")),
        () -> assertEquals(List.of(1, 2), list(byBlocks, "rows").stream().map(row -> row.get("interval")).toList()),
        () -> assertEquals(Boolean.FALSE, ((Map<?, ?>) reportService.getHuntSummary().get("hunt")).get("intervalScoring")));

    huntService.editHunt(hunt(true, 5));
    Map<String, Object> byIntervals = datasets.dataset("scores", null, null, null, null, null);
    assertAll("by intervals there are no blocks to name",
        () -> assertNull(list(byIntervals, "rows").get(0).get("interval")),
        () -> assertEquals(List.of(false, true), list(byIntervals, "rows").stream().map(row -> row.get("counted")).toList(), "7:04 gives way to 7:07"),
        () -> assertEquals(Boolean.TRUE, ((Map<?, ?>) reportService.getHuntSummary().get("hunt")).get("intervalScoring")),
        () -> assertEquals(5, ((Map<?, ?>) reportService.getHuntSummary().get("hunt")).get("huntInterval")));
    // The crosses as the Scores page gets them still carry the block they would be in.
    assertEquals(2, list(dogService.getCrosses(1).stream().filter(cross -> LocalTime.of(7, 7).equals(cross.get("time"))).findFirst().orElseThrow(), "scores").get(0).get("interval"));
  }
}
