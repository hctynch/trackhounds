package com.trackhounds.trackhounds.Service;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalTime;
import java.util.ArrayList;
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
import com.trackhounds.trackhounds.Exception.TrackHoundsAPIException;
import com.trackhounds.trackhounds.Repository.DaysRepository;
import com.trackhounds.trackhounds.Repository.HuntRepository;
import com.trackhounds.trackhounds.Repository.JudgeRepository;

import jakarta.transaction.Transactional;

/**
 * A dog entered with its number and nothing else (asked for on 2026-12-31:
 * "the only requirement for a dog entry is the number when they are being
 * added"). The name, the sire, the dam and the owner can follow later or
 * never; the dog is scored, scratched, given awards and printed like any
 * other, and no page takes it for a number that is not registered.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class DogNumberOnlyTest {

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
    huntRepository.save(new HuntEntity("Numbers hunt", "2026", StakeType.ALL_AGE, 5));
  }

  /** A dog as the Add dogs page sends one whose row has only the number: the stake the page proposed, every text empty. */
  private static DogEntity numberOnly(String number) {
    return new DogEntity(number, "", StakeType.ALL_AGE, "", "", "");
  }

  /** The same as a program other than the page would send it: nothing but the number and the stake. */
  private static DogEntity bare(String number) {
    DogEntity dog = new DogEntity();
    dog.setNumber(number);
    dog.setStake(StakeType.ALL_AGE);
    return dog;
  }

  @SuppressWarnings("unchecked")
  private static List<Map<String, Object>> rows(Map<String, Object> dataset) {
    return (List<Map<String, Object>>) dataset.get("rows");
  }

  private static Map<String, Object> rowOf(List<Map<String, Object>> rows, String key, String number) {
    return rows.stream().filter(row -> number.equals(String.valueOf(row.get(key)))).findFirst().orElseThrow();
  }

  private static Scratch scratch(String dog, String reason) {
    Scratch scratch = new Scratch();
    scratch.setDogNumber(dog);
    scratch.setJudgeNumber(1);
    scratch.setDay(1);
    scratch.setTime(LocalTime.of(9, 30));
    scratch.setReason(reason);
    return scratch;
  }

  @Test
  void theNumberIsAllADogNeedsToBeEntered() {
    DogEntity spaces = numberOnly("14");
    spaces.setName("   ");
    DogEntity named = new DogEntity("15", "  Belle ", StakeType.DERBY, "Owner", "Sire", "Dam");
    dogService.createDogs(new ArrayList<>(List.of(numberOnly("12"), bare("13"), spaces, named)));

    assertAll("entered",
        () -> assertEquals(4, dogService.getDogTotal()),
        () -> assertEquals("", dogService.getDogByNumber("12").getName(), "a name left empty is an empty text"),
        () -> assertEquals("", dogService.getDogByNumber("13").getName(), "and so is a name that was never sent"),
        () -> assertEquals("", dogService.getDogByNumber("14").getName(), "spaces are no name"),
        () -> assertEquals("Belle", dogService.getDogByNumber("15").getName(), "a name is kept without the spaces around it"),
        () -> assertNull(dogService.getDogByNumber("13").getOwner()),
        () -> assertNull(dogService.getDogByNumber("13").getSire()),
        () -> assertEquals(StakeType.ALL_AGE, dogService.getDogByNumber("12").getStake()));

    List<DogSummary> list = dogService.getDogList();
    assertAll("the dog list has them all, in number order",
        () -> assertEquals(List.of("12", "13", "14", "15"), list.stream().map(DogSummary::number).toList()),
        () -> assertEquals("", list.get(0).name()));
  }

  @Test
  void theNumberAndTheStakeAreStillAskedFor() {
    DogEntity noNumber = new DogEntity("", "Rex", StakeType.ALL_AGE, "Owner", "Sire", "Dam");
    DogEntity noStake = new DogEntity("21", "", null, "", "", "");
    DogEntity letters = new DogEntity("2a", "", StakeType.ALL_AGE, "", "", "");
    TrackHoundsAPIException failure = assertThrows(TrackHoundsAPIException.class,
        () -> dogService.createDogs(new ArrayList<>(List.of(numberOnly("20"), noNumber, noStake, letters, numberOnly("20")))));
    assertAll(
        () -> assertEquals("Dog number not specified.", failure.getFields().get("number2")),
        () -> assertTrue(failure.getFields().containsKey("stake3")),
        () -> assertEquals("Dog numbers are digits only, for example 12 or 007.", failure.getFields().get("number4")),
        () -> assertEquals("Dog number is repeated in this list.", failure.getFields().get("number5")),
        () -> assertFalse(failure.getFields().keySet().stream().anyMatch(key -> key.startsWith("name")), "no name is asked for"),
        () -> assertEquals(0, dogService.getDogTotal(), "nothing of a refused list is kept"));
  }

  @Test
  void whatWasLeftOutCanBeAddedLaterAndTakenOffAgain() {
    dogService.createDogs(new ArrayList<>(List.of(numberOnly("12"))));

    DogEntity filled = new DogEntity("12", " Rex ", StakeType.ALL_AGE, "Ann Owner", "Blue Hank", "Sassy");
    dogService.editDog(filled);
    assertAll("filled in on the dog's page",
        () -> assertEquals("Rex", dogService.getDogByNumber("12").getName()),
        () -> assertEquals("Ann Owner", dogService.getDogByNumber("12").getOwner()),
        () -> assertEquals("Blue Hank", dogService.getDogByNumber("12").getSire()));

    // The owner alone is changed and the dog still has no name: that is saved too.
    dogService.editDog(new DogEntity("12", "", StakeType.ALL_AGE, "Other Owner", "", ""));
    assertAll("the name taken off again",
        () -> assertEquals("", dogService.getDogByNumber("12").getName()),
        () -> assertEquals("Other Owner", dogService.getDogByNumber("12").getOwner()));

    DogEntity nothing = bare("12");
    dogService.editDog(nothing);
    assertEquals("", dogService.getDogByNumber("12").getName(), "a name that is not sent is an empty text, as when the dog is entered");
  }

  @Test
  @SuppressWarnings("unchecked")
  void aDogWithoutANameIsScoredAndIsNotTakenForANumberNobodyHas() {
    dogService.createDogs(new ArrayList<>(List.of(numberOnly("12"), new DogEntity("13", "Belle", StakeType.ALL_AGE, "Owner", "Sire", "Dam"))));
    dogService.createScore(new ScoreDto(1, "07:00", 1, "07:10", new String[] { "12", "13" }, new int[] { 35, 30 }, 5));
    Map<String, Object> hunting = categoryScores.createScore(new CategoryScoreDto("HUNTING", 1, "07:20", 1, "12", 10));
    Map<String, Object> award = awardService.createAward(new Award("Best Mouth", "12", null));

    assertEquals(48.5, dogService.getDogByNumber("12").getPoints(), "35 with ten percent endurance, and 10 for hunting");

    Map<String, Object> cross = dogService.getCrosses(1).get(0);
    Map<String, Object> first = ((List<Map<String, Object>>) cross.get("scores")).get(0);
    assertAll("the pages are told it is a dog of the hunt, and that it has no name",
        () -> assertEquals("12", first.get("dogNumber")),
        () -> assertEquals(true, first.get("registered")),
        () -> assertEquals("", first.get("dogName")),
        () -> assertEquals(true, hunting.get("registered")),
        () -> assertEquals("", hunting.get("dogName")),
        () -> assertEquals(true, categoryScores.getScores(null, null).get(0).get("registered")),
        () -> assertEquals(true, award.get("registered")),
        () -> assertEquals("", award.get("dogName")),
        () -> assertEquals(true, awardService.getAwards().get(0).get("registered")));

    List<Map<String, Object>> standings = dogService.getTopScoringDogsOverall(10);
    assertAll("it is placed by its points like any other dog",
        () -> assertEquals("12", String.valueOf(standings.get(0).get("dogNumber"))),
        () -> assertEquals("", standings.get(0).get("dogName")));
  }

  @Test
  @SuppressWarnings("unchecked")
  void itIsScratchedAndPrintedWithAnEmptyName() {
    dogService.createDogs(new ArrayList<>(List.of(numberOnly("12"), bare("13"))));
    dogService.createScore(new ScoreDto(1, "07:00", 1, "07:10", new String[] { "12", "13" }, new int[] { 35, 30 }, 5));
    dogService.scratchDog(scratch("12", "Running Back Track"));

    assertAll("the scratch",
        () -> assertTrue(dogService.getDogByNumber("12").isScratched()),
        () -> assertEquals("", dogService.getScratches().get(0).getDogName()),
        () -> assertEquals("Running Back Track", dogService.getScratches().get(0).getReason(), "the fault is kept in words, as it was chosen"));

    for (String name : List.of("dogs", "scores", "categoryScores", "scratches", "awards")) {
      Map<String, Object> dataset = datasets.dataset(name, null, null, null, null, null);
      assertTrue(dataset.containsKey("rows"), "the " + name + " sheets are made with dogs that have no name");
    }
    List<Map<String, Object>> dogs = rows(datasets.dataset("dogs", null, null, null, null, null));
    assertAll("the sheets of the dogs",
        () -> assertEquals("", rowOf(dogs, "number", "12").get("name")),
        () -> assertEquals("", rowOf(dogs, "number", "13").get("name")),
        () -> assertEquals("Running Back Track (1) 09:30", rowOf(dogs, "number", "12").get("scratch"), "the Scratch column: the fault in words, the day and the time"));

    Map<String, Object> summary = reportService.getHuntSummary();
    List<Map<String, Object>> scratches = (List<Map<String, Object>>) summary.get("scratches");
    assertAll("the hunt summary",
        () -> assertEquals(2, ((Map<String, Object>) summary.get("counts")).get("dogs")),
        () -> assertEquals("Running Back Track", rowOf(scratches, "dogNumber", "12").get("reason")));
  }
}
