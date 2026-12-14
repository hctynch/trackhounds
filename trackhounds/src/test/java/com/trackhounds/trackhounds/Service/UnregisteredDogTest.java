package com.trackhounds.trackhounds.Service;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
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
import org.springframework.test.context.ActiveProfiles;

import com.trackhounds.trackhounds.Dto.ScoreDto;
import com.trackhounds.trackhounds.Entity.DogEntity;
import com.trackhounds.trackhounds.Entity.HuntEntity;
import com.trackhounds.trackhounds.Entity.JudgeEntity;
import com.trackhounds.trackhounds.Enums.StakeType;
import com.trackhounds.trackhounds.Exception.TrackHoundsAPIException;
import com.trackhounds.trackhounds.Repository.CrossRepository;
import com.trackhounds.trackhounds.Repository.DaysRepository;
import com.trackhounds.trackhounds.Repository.HuntRepository;
import com.trackhounds.trackhounds.Repository.JudgeRepository;
import com.trackhounds.trackhounds.Repository.ScoreRepository;
import com.trackhounds.trackhounds.Repository.UnregisteredDogRepository;

import jakarta.transaction.Transactional;

/**
 * A dog number in a cross that is not registered and was skipped: it is kept
 * with its cross, at its place, so the judge can be asked about it, and it
 * goes when the cross is corrected (asked for on 2026-12-13).
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class UnregisteredDogTest {

  @Autowired
  private DogService dogService;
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
  private ScoreRepository scoreRepository;
  @Autowired
  private CrossRepository crossRepository;
  @Autowired
  private UnregisteredDogRepository unregisteredDogRepository;

  @BeforeEach
  void setUp() {
    dogService.clear();
    daysRepository.deleteAll();
    judgeRepository.deleteAll();
    huntRepository.deleteAll();
    judgeRepository.save(new JudgeEntity(1, "", "Judge One"));
    judgeRepository.save(new JudgeEntity(2, "", "Judge Two"));
    judgeRepository.save(new JudgeEntity(3, "", "Judge Three"));
    huntRepository.save(new HuntEntity("Unregistered hunt", "2026", StakeType.ALL_AGE, 5));
    dogService.createDogs(java.util.stream.IntStream.of(5, 6, 7, 8)
        .mapToObj(n -> new DogEntity(n, "Dog " + n, StakeType.ALL_AGE, "Owner", "Sire", "Dam"))
        .toList());
  }

  private static ScoreDto cross(int day, int judge, String time, int[] dogs, int[] points) {
    return new ScoreDto(day, "07:00", judge, time, dogs, points, 5);
  }

  private static String[] numbers(String... values) {
    return values;
  }

  private static int[] places(int... values) {
    return values;
  }

  /** Judge 1, day 1, 07:10: dog 5, then 99 (not registered), then 6 and 7 on the points behind it. */
  private Long crossWithAnUnknownSecondDog() {
    dogService.createScore(cross(1, 1, "07:10", new int[] { 5, 6, 7 }, new int[] { 35, 25, 20 }).withUnregistered(numbers("99"), places(1)));
    return (Long) dogService.getCrosses(null).get(0).get("id");
  }

  @SuppressWarnings("unchecked")
  private static List<Map<String, Object>> list(Map<String, Object> cross, String key) {
    return (List<Map<String, Object>>) cross.get(key);
  }

  private static List<Object> column(List<Map<String, Object>> rows, String key) {
    return rows.stream().map(row -> row.get(key)).toList();
  }

  @SuppressWarnings("unchecked")
  private List<Map<String, Object>> sheet(Integer day, String dog, Integer judge) {
    return (List<Map<String, Object>>) datasets.dataset("unregistered", day, null, null, dog, judge).get("rows");
  }

  @Test
  void aSkippedNumberIsKeptWithItsCrossAtItsPlace() {
    Long id = crossWithAnUnknownSecondDog();

    Map<String, Object> stored = dogService.getCross(id);
    assertAll("the cross reads in crossing order, the skipped number in its place",
        () -> assertEquals(List.of("5", "6", "7"), column(list(stored, "scores"), "dogNumber")),
        () -> assertEquals(List.of(1, 3, 4), column(list(stored, "scores"), "position")),
        () -> assertEquals(List.of(35, 25, 20), column(list(stored, "scores"), "points")),
        () -> assertEquals(List.of("99"), column(list(stored, "unregistered"), "dogNumber")),
        () -> assertEquals(List.of(2), column(list(stored, "unregistered"), "position")),
        () -> assertEquals(List.of(false), column(list(stored, "unregistered"), "registered")));
    assertAll("it has no score and changes nobody's points",
        () -> assertEquals(3, scoreRepository.count()),
        () -> assertEquals(38.5, dogService.getDogByNumber("5").getPoints()),
        () -> assertEquals(27.5, dogService.getDogByNumber("6").getPoints()));

    List<Map<String, Object>> toCheck = dogService.getUnregisteredDogs();
    assertEquals(1, toCheck.size());
    Map<String, Object> row = toCheck.get(0);
    assertAll("what the judge is asked about",
        () -> assertEquals(id, row.get("crossId")),
        () -> assertEquals(1, row.get("day")),
        () -> assertEquals(LocalTime.of(7, 10), row.get("time")),
        () -> assertEquals(1, row.get("judgeNumber")),
        () -> assertEquals("Judge One", row.get("judgeName")),
        () -> assertEquals("99", row.get("dogNumber")),
        () -> assertEquals(2, row.get("position")),
        () -> assertEquals(4, row.get("dogsInCross")),
        () -> assertEquals("5, [99], 6, 7", row.get("crossDogs")),
        () -> assertEquals(false, row.get("registered")),
        () -> assertNull(row.get("dogName")));
    assertEquals(List.of("99"), column(list(dogService.getCrosses(null).get(0), "unregistered"), "dogNumber"),
        "the list of crosses carries the same entry");
  }

  @Test
  void aCrossWithoutOneReadsAsBefore() {
    dogService.createScore(cross(1, 1, "07:10", new int[] { 5, 6 }, new int[] { 35, 30 }));
    Map<String, Object> stored = dogService.getCrosses(null).get(0);
    assertAll(
        () -> assertEquals(List.of(1, 2), column(list(stored, "scores"), "position")),
        () -> assertEquals(List.of(), list(stored, "unregistered")),
        () -> assertEquals(List.of(), dogService.getUnregisteredDogs()),
        () -> assertEquals(0, unregisteredDogRepository.count()));
  }

  @Test
  void theListIsReadJudgeByJudgeThenByDayAndTime() {
    // Typed in this order: judge 2 late on day 1, judge 1 on day 2, judge 2 early on day 1 with two unknown numbers.
    dogService.createScore(cross(1, 2, "09:00", new int[] { 5 }, new int[] { 30 }).withUnregistered(numbers("41"), places(0)));
    dogService.createScore(cross(2, 1, "07:30", new int[] { 6, 5 }, new int[] { 35, 30 }).withUnregistered(numbers("42"), places(2)));
    dogService.createScore(cross(1, 2, "07:20", new int[] { 7 }, new int[] { 30 }).withUnregistered(numbers("44", "43"), places(2, 0)));

    List<Map<String, Object>> toCheck = dogService.getUnregisteredDogs();
    assertAll(
        () -> assertEquals(List.of(1, 2, 2, 2), column(toCheck, "judgeNumber")),
        () -> assertEquals(List.of("42", "43", "44", "41"), column(toCheck, "dogNumber")),
        () -> assertEquals(List.of(3, 1, 3, 1), column(toCheck, "position")),
        () -> assertEquals(List.of("6, 5, [42]", "[43], 7, [44]", "[43], 7, [44]", "[41], 5"), column(toCheck, "crossDogs")));
    assertAll("the same rows on the sheet, narrowed by day, judge and number",
        () -> assertEquals(List.of("42", "43", "44", "41"), column(sheet(null, null, null), "dogNumber")),
        () -> assertEquals(List.of("43", "44", "41"), column(sheet(1, null, null), "dogNumber")),
        () -> assertEquals(List.of("42"), column(sheet(null, null, 1), "dogNumber")),
        () -> assertEquals(List.of("44"), column(sheet(null, " 44 ", null), "dogNumber")),
        () -> assertEquals(List.of(), sheet(2, null, 2)),
        () -> assertEquals("Not registered", sheet(null, null, 1).get(0).get("status")),
        () -> assertEquals("Judge One", sheet(null, null, 1).get(0).get("judgeName")));
  }

  @Test
  void correctingTheCrossSettlesIt() {
    Long id = crossWithAnUnknownSecondDog();

    // Saved again as it stands (another dog's points were corrected): still one entry, not two.
    dogService.updateCross(id, cross(1, 1, "07:10", new int[] { 5, 6, 7 }, new int[] { 35, 25, 15 }).withUnregistered(numbers("99"), places(1)));
    assertEquals(1, dogService.getUnregisteredDogs().size());

    // The judge is asked: it was dog 8. The cross is saved with 8 in second place.
    Map<String, Object> corrected = dogService.updateCross(id, cross(1, 1, "07:10", new int[] { 5, 8, 6, 7 }, new int[] { 35, 30, 25, 20 }));
    assertAll(
        () -> assertEquals(List.of("5", "8", "6", "7"), column(list(corrected, "scores"), "dogNumber")),
        () -> assertEquals(List.of(1, 2, 3, 4), column(list(corrected, "scores"), "position")),
        () -> assertEquals(List.of(), list(corrected, "unregistered")),
        () -> assertEquals(List.of(), dogService.getUnregisteredDogs()),
        () -> assertEquals(0, unregisteredDogRepository.count()),
        () -> assertEquals(33, dogService.getDogByNumber("8").getPoints()));
  }

  @Test
  void aNumberRegisteredLaterStaysListedUntilItsCrossIsSavedWithTheDogInIt() {
    Long id = crossWithAnUnknownSecondDog();

    dogService.createDogs(List.of(new DogEntity("99", "Latecomer", StakeType.ALL_AGE, "Owner", "Sire", "Dam")));

    Map<String, Object> row = dogService.getUnregisteredDogs().get(0);
    assertAll("registering the dog does not score it by itself",
        () -> assertEquals(true, row.get("registered")),
        () -> assertEquals("Latecomer", row.get("dogName")),
        () -> assertEquals(true, list(dogService.getCross(id), "unregistered").get(0).get("registered")),
        () -> assertEquals(0, dogService.getDogByNumber("99").getPoints()),
        () -> assertEquals("Registered since, not scored in this cross", sheet(null, null, null).get(0).get("status")));

    // It can no longer be set aside as not registered ...
    TrackHoundsAPIException stillSkipped = assertThrows(TrackHoundsAPIException.class,
        () -> dogService.updateCross(id, cross(1, 1, "07:10", new int[] { 5, 6, 7 }, new int[] { 35, 25, 20 }).withUnregistered(numbers("99"), places(1))));
    assertTrue(stillSkipped.getFields().get("unregistered0").contains("Dog 99 is registered"));
    assertEquals(1, dogService.getUnregisteredDogs().size(), "a refused correction changes nothing");

    // ... and saving the cross with the dog in its place gives it its points.
    dogService.updateCross(id, cross(1, 1, "07:10", new int[] { 5, 99, 6, 7 }, new int[] { 35, 30, 25, 20 }));
    assertAll(
        () -> assertEquals(List.of(), dogService.getUnregisteredDogs()),
        () -> assertEquals(33, dogService.getDogByNumber("99").getPoints()));
  }

  @Test
  void aSkippedNumberMustBeANumberOnceInTheCrossAndNotRegistered() {
    TrackHoundsAPIException registered = assertThrows(TrackHoundsAPIException.class,
        () -> dogService.createScore(cross(1, 1, "07:10", new int[] { 5 }, new int[] { 35 }).withUnregistered(numbers("6"), places(1))));
    TrackHoundsAPIException twice = assertThrows(TrackHoundsAPIException.class,
        () -> dogService.createScore(cross(1, 1, "07:10", new int[] { 5 }, new int[] { 35 }).withUnregistered(numbers("99", "5", " 99 "), places(1, 2, 3))));
    TrackHoundsAPIException notANumber = assertThrows(TrackHoundsAPIException.class,
        () -> dogService.createScore(cross(1, 1, "07:10", new int[] { 5 }, new int[] { 35 }).withUnregistered(numbers("9a", ""), places(1, 2))));
    TrackHoundsAPIException noPlace = assertThrows(TrackHoundsAPIException.class,
        () -> dogService.createScore(cross(1, 1, "07:10", new int[] { 5 }, new int[] { 35 }).withUnregistered(numbers("99"), null)));
    TrackHoundsAPIException noDogAtAll = assertThrows(TrackHoundsAPIException.class,
        () -> dogService.createScore(cross(1, 1, "07:10", new int[] {}, new int[] {})));

    assertAll(
        () -> assertEquals("Dog 6 is registered in this hunt: give it its place in the cross instead of skipping it.", registered.getFields().get("unregistered0")),
        () -> assertEquals("Dog 5 is listed twice in this cross.", twice.getFields().get("unregistered1")),
        () -> assertEquals("Dog 99 is listed twice in this cross.", twice.getFields().get("unregistered2")),
        () -> assertEquals("Dog numbers are digits only.", notANumber.getFields().get("unregistered0")),
        () -> assertEquals("Dog numbers are digits only.", notANumber.getFields().get("unregistered1")),
        () -> assertTrue(noPlace.getFields().containsKey("unregistered")),
        () -> assertEquals("Dog numbers cannot be empty.", noDogAtAll.getFields().get("dogNumbers")),
        () -> assertEquals(0, crossRepository.count(), "nothing is stored when a cross is refused"),
        () -> assertEquals(0, unregisteredDogRepository.count()));
  }

  @Test
  void aCrossCanHoldNothingButANumberThatIsNotRegistered() {
    // The judge's card has one dog on it, and nobody knows the number.
    dogService.createScore(cross(2, 3, "08:15", new int[] {}, new int[] {}).withUnregistered(numbers("77"), places(0)));

    Map<String, Object> stored = dogService.getCrosses(2).get(0);
    assertAll(
        () -> assertEquals(1, crossRepository.count()),
        () -> assertEquals(0, scoreRepository.count()),
        () -> assertEquals(List.of(), list(stored, "scores")),
        () -> assertEquals(List.of("77"), column(list(stored, "unregistered"), "dogNumber")),
        () -> assertEquals(List.of(1), column(list(stored, "unregistered"), "position")),
        () -> assertEquals("[77]", dogService.getUnregisteredDogs().get(0).get("crossDogs")),
        () -> assertEquals(LocalTime.of(7, 0), dogService.getStartTime(2), "it is a cross of the day like any other"));

    // Settled by saving it with the dog the judge meant.
    dogService.updateCross((Long) stored.get("id"), cross(2, 3, "08:15", new int[] { 7 }, new int[] { 35 }));
    assertAll(
        () -> assertEquals(List.of(), dogService.getUnregisteredDogs()),
        () -> assertEquals(35 + 7, dogService.getDogByNumber("7").getPoints()));
  }

  @Test
  void aPlaceBeyondTheCrossIsTheLastPlace() {
    dogService.createScore(cross(1, 1, "07:10", new int[] { 5, 6 }, new int[] { 35, 30 }).withUnregistered(numbers("99"), places(12)));
    Map<String, Object> stored = dogService.getCrosses(null).get(0);
    assertAll(
        () -> assertEquals(List.of(1, 2), column(list(stored, "scores"), "position")),
        () -> assertEquals(List.of(3), column(list(stored, "unregistered"), "position")));
  }

  @Test
  void theyGoWithTheirCrossAndStayWhileItHoldsOne() {
    Long id = crossWithAnUnknownSecondDog();
    dogService.createScore(cross(1, 2, "07:40", new int[] { 8 }, new int[] { 35 }).withUnregistered(numbers("98"), places(1)));
    dogService.createScore(cross(1, 2, "07:50", new int[] { 8 }, new int[] { 35 }));
    assertEquals(2, dogService.getUnregisteredDogs().size());

    // Dog 8 is removed from the hunt: the cross that only held it goes, the one with a number to
    // check stays for the judge.
    dogService.deleteDog("8");
    assertAll(
        () -> assertEquals(2, crossRepository.count()),
        () -> assertEquals(List.of("99", "98"), column(dogService.getUnregisteredDogs(), "dogNumber")),
        () -> assertEquals("[98]", dogService.getUnregisteredDogs().get(1).get("crossDogs")));

    dogService.deleteCross(id);
    assertEquals(List.of("98"), column(dogService.getUnregisteredDogs(), "dogNumber"));

    dogService.clear();
    assertAll("a new hunt starts without them",
        () -> assertEquals(0, unregisteredDogRepository.count()),
        () -> assertEquals(List.of(), dogService.getUnregisteredDogs()));
  }

  @Test
  @SuppressWarnings("unchecked")
  void theJudgeSummaryCountsThem() {
    crossWithAnUnknownSecondDog();
    dogService.createScore(cross(1, 1, "07:40", new int[] { 8 }, new int[] { 35 }).withUnregistered(numbers("98", "97"), places(1, 2)));
    dogService.createScore(cross(1, 2, "07:50", new int[] { 8 }, new int[] { 35 }));

    List<Map<String, Object>> summary = reportService.getJudgeSummary();
    assertEquals(List.of(3, 0, 0), column(summary, "unregisteredDogs"));

    Map<String, Object> judges = datasets.dataset("judges", null, null, null, null, null);
    List<Map<String, Object>> rows = (List<Map<String, Object>>) judges.get("rows");
    List<String> keys = ((List<Map<String, Object>>) judges.get("columns")).stream().map(c -> (String) c.get("key")).toList();
    assertAll("a number on the sheet for the judge who has some, nothing for the others so the column can be left out",
        () -> assertTrue(keys.contains("unregisteredDogs")),
        () -> assertEquals(3, rows.get(0).get("unregisteredDogs")),
        () -> assertNull(rows.get(1).get("unregisteredDogs")),
        () -> assertNull(rows.get(2).get("unregisteredDogs")));
  }
}
