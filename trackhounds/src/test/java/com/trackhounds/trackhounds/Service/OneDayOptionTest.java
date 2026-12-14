package com.trackhounds.trackhounds.Service;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.trackhounds.trackhounds.Dto.CategoryScoreDto;
import com.trackhounds.trackhounds.Dto.DogSummary;
import com.trackhounds.trackhounds.Dto.ScoreDto;
import com.trackhounds.trackhounds.Entity.Award;
import com.trackhounds.trackhounds.Entity.DogEntity;
import com.trackhounds.trackhounds.Entity.HuntEntity;
import com.trackhounds.trackhounds.Entity.JudgeEntity;
import com.trackhounds.trackhounds.Entity.Scratch;
import com.trackhounds.trackhounds.Enums.StakeType;
import com.trackhounds.trackhounds.Repository.DaysRepository;
import com.trackhounds.trackhounds.Repository.HuntRepository;
import com.trackhounds.trackhounds.Repository.JudgeRepository;

import jakarta.transaction.Transactional;

/**
 * A dog entered as a "One Day Option" (asked for on 2026-12-13): a mark that is
 * ticked beside the dog when it is entered and that every sheet printing the
 * dog can show. It is a mark only; the scoring does not read it.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class OneDayOptionTest {

  @Autowired
  private DogService dogService;
  @Autowired
  private AwardService awardService;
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

  @BeforeEach
  void setUp() {
    dogService.clear();
    daysRepository.deleteAll();
    judgeRepository.deleteAll();
    huntRepository.deleteAll();
    judgeRepository.save(new JudgeEntity(1, "", "Judge One"));
    huntRepository.save(new HuntEntity("One day hunt", "2026", StakeType.ALL_AGE, 5));
  }

  private static DogEntity dog(String number, String name, boolean oneDayOption) {
    DogEntity dog = new DogEntity(number, name, StakeType.ALL_AGE, "Owner", "Sire", "Dam");
    dog.setOneDayOption(oneDayOption);
    return dog;
  }

  @SuppressWarnings("unchecked")
  private static List<Map<String, Object>> rows(Map<String, Object> dataset) {
    return (List<Map<String, Object>>) dataset.get("rows");
  }

  @SuppressWarnings("unchecked")
  private static List<String> columnKeys(Map<String, Object> dataset) {
    return ((List<Map<String, Object>>) dataset.get("columns")).stream().map(c -> (String) c.get("key")).toList();
  }

  private static Map<String, Object> rowOf(List<Map<String, Object>> rows, String key, String number) {
    return rows.stream().filter(row -> number.equals(String.valueOf(row.get(key)))).findFirst().orElseThrow();
  }

  @Test
  void itIsTickedWhenTheDogIsEnteredAndCanBeChangedLater() {
    dogService.createDogs(List.of(dog("12", "Rex", true), dog("13", "Belle", false), new DogEntity("14", "Scout", StakeType.ALL_AGE, "Owner", "Sire", "Dam")));

    assertAll("as entered",
        () -> assertTrue(dogService.getDogByNumber("12").isOneDayOption()),
        () -> assertFalse(dogService.getDogByNumber("13").isOneDayOption()),
        () -> assertFalse(dogService.getDogByNumber("14").isOneDayOption(), "a dog is not one unless somebody says so"));

    dogService.editDog(dog("13", "Belle", true));
    dogService.editDog(dog("12", "Rex", false));
    assertAll("changed on the dog's page",
        () -> assertTrue(dogService.getDogByNumber("13").isOneDayOption()),
        () -> assertFalse(dogService.getDogByNumber("12").isOneDayOption()));

    // It goes where the dog goes when the dog's number is corrected.
    dogService.renumberDog("13", "013");
    assertTrue(dogService.getDogByNumber("013").isOneDayOption());
  }

  @Test
  void itDoesNotChangeWhatADogScores() {
    dogService.createDogs(List.of(dog("12", "Rex", true), dog("13", "Belle", false)));
    dogService.createScore(new ScoreDto(1, "07:00", 1, "07:10", new String[] { "12", "13" }, new int[] { 35, 30 }, 5));
    dogService.createScore(new ScoreDto(1, "07:00", 1, "07:40", new String[] { "13", "12" }, new int[] { 35, 30 }, 5));

    assertAll("the same two crosses, the places swapped: the same points with the mark as without",
        () -> assertEquals(dogService.getDogByNumber("13").getPoints(), dogService.getDogByNumber("12").getPoints()),
        () -> assertEquals(71.5, dogService.getDogByNumber("12").getPoints(), "35 + 30, and ten percent endurance on day 1"));

    List<Map<String, Object>> standings = dogService.getTopScoringDogsOverall(10);
    assertAll("it is placed like any other dog, and the standings say which dog carries the mark",
        () -> assertEquals(2, standings.size()),
        () -> assertEquals(true, rowOf(standings, "dogNumber", "12").get("oneDayOption")),
        () -> assertEquals(false, rowOf(standings, "dogNumber", "13").get("oneDayOption")));
  }

  @Test
  void everySheetThatPrintsTheDogCanSaySo() {
    dogService.createDogs(List.of(dog("12", "Rex", true), dog("13", "Belle", false)));
    dogService.createScore(new ScoreDto(1, "07:00", 1, "07:10", new String[] { "12", "13" }, new int[] { 35, 30 }, 5));
    categoryScores.createScore(new CategoryScoreDto("HUNTING", 1, "07:20", 1, "12", 10));
    categoryScores.createScore(new CategoryScoreDto("TRAILING", 1, "07:25", 1, "13", 5));
    awardService.createAward(new Award("Best Mouth", "12", null));
    awardService.createAward(new Award("Classiest Hound", "13", null));
    Scratch scratch = new Scratch();
    scratch.setDogNumber("12");
    scratch.setJudgeNumber(1);
    scratch.setDay(1);
    scratch.setTime(LocalTime.of(9, 30));
    scratch.setReason("Went home");
    dogService.scratchDog(scratch);

    List<DogSummary> list = dogService.getDogList();
    assertAll("the dog list",
        () -> assertTrue(list.get(0).oneDayOption()),
        () -> assertFalse(list.get(1).oneDayOption()));

    for (String name : List.of("dogs", "scores", "categoryScores", "scratches", "awards")) {
      Map<String, Object> dataset = datasets.dataset(name, null, null, null, null, null);
      String numberKey = name.equals("dogs") ? "number" : "dogNumber";
      assertAll("the " + name + " sheets",
          () -> assertEquals(columnKeys(dataset).indexOf("registrationNumber") + 1, columnKeys(dataset).indexOf("oneDayOption"), "offered as a column, after the registration number"),
          () -> assertEquals(columnKeys(dataset).indexOf("oneDayOption") + 1, columnKeys(dataset).indexOf("stake")),
          () -> assertEquals(true, rowOf(rows(dataset), numberKey, "12").get("oneDayOption"), "the row of the marked dog says so"),
          () -> assertTrue(rows(dataset).stream().filter(row -> "13".equals(String.valueOf(row.get(numberKey)))).allMatch(row -> Boolean.FALSE.equals(row.get("oneDayOption"))),
              "and the row of another dog does not"));
    }
    assertFalse(columnKeys(datasets.dataset("judges", null, null, null, null, null)).contains("oneDayOption"), "a judge is not a dog");
  }

  @Test
  @SuppressWarnings("unchecked")
  void theHuntSummaryCountsThemAndMarksThemWhereItListsDogs() {
    dogService.createDogs(List.of(dog("12", "Rex", true), dog("13", "Belle", false), dog("14", "Scout", true)));
    dogService.createScore(new ScoreDto(1, "07:00", 1, "07:10", new String[] { "12", "13" }, new int[] { 35, 30 }, 5));
    awardService.createAward(new Award("Best Mouth", "12", null));
    Scratch scratch = new Scratch();
    scratch.setDogNumber("14");
    scratch.setJudgeNumber(1);
    scratch.setDay(1);
    scratch.setTime(LocalTime.of(9, 30));
    scratch.setReason("Went home");
    dogService.scratchDog(scratch);

    Map<String, Object> summary = reportService.getHuntSummary();
    Map<String, Object> counts = (Map<String, Object>) summary.get("counts");
    List<Map<String, Object>> placings = (List<Map<String, Object>>) summary.get("placings");
    List<Map<String, Object>> scratches = (List<Map<String, Object>>) summary.get("scratches");
    List<Map<String, Object>> awards = (List<Map<String, Object>>) summary.get("awards");
    assertAll(
        () -> assertEquals(2, counts.get("oneDayOptionDogs")),
        () -> assertEquals(3, counts.get("dogs"), "they are dogs of the hunt like the others"),
        () -> assertEquals(true, rowOf(placings, "dogNumber", "12").get("oneDayOption")),
        () -> assertEquals(false, rowOf(placings, "dogNumber", "13").get("oneDayOption")),
        () -> assertEquals(true, rowOf(scratches, "dogNumber", "14").get("oneDayOption")),
        () -> assertEquals(true, rowOf(awards, "dogNumber", "12").get("oneDayOption")));
  }
}
