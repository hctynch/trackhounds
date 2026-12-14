package com.trackhounds.trackhounds.Service;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.trackhounds.trackhounds.Dto.DogSummary;
import com.trackhounds.trackhounds.Dto.ScoreDto;
import com.trackhounds.trackhounds.Entity.Award;
import com.trackhounds.trackhounds.Entity.DogEntity;
import com.trackhounds.trackhounds.Entity.HuntEntity;
import com.trackhounds.trackhounds.Entity.JudgeEntity;
import com.trackhounds.trackhounds.Enums.StakeType;
import com.trackhounds.trackhounds.Exception.TrackHoundsAPIException;
import com.trackhounds.trackhounds.Repository.DaysRepository;
import com.trackhounds.trackhounds.Repository.HuntRepository;
import com.trackhounds.trackhounds.Repository.JudgeRepository;

import jakarta.transaction.Transactional;

/**
 * A dog's registration number: the number another organization knows it by.
 * Optional, letters and digits as typed, shown with the dog and offered as a
 * column on every sheet that lists dogs (asked for on 2026-12-13).
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class RegistrationNumberTest {

  @Autowired
  private DogService dogService;
  @Autowired
  private AwardService awardService;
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
    huntRepository.save(new HuntEntity("Registered hunt", "2026", StakeType.ALL_AGE, 5));
  }

  private static DogEntity dog(String number, String name, String registrationNumber) {
    DogEntity dog = new DogEntity(number, name, StakeType.ALL_AGE, "Owner", "Sire", "Dam");
    dog.setRegistrationNumber(registrationNumber);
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

  @Test
  void itIsOptionalAndStoredAsTyped() {
    dogService.createDogs(List.of(dog("12", "Rex", "  HP123456/01 "), dog("13", "Belle", "   "), dog("14", "Scout", null), dog("15", "Duke", "mfh-0042 b")));

    assertAll(
        () -> assertEquals("HP123456/01", dogService.getDogByNumber("12").getRegistrationNumber(), "without the spaces around it"),
        () -> assertNull(dogService.getDogByNumber("13").getRegistrationNumber(), "left empty is no number at all"),
        () -> assertNull(dogService.getDogByNumber("14").getRegistrationNumber()),
        () -> assertEquals("mfh-0042 b", dogService.getDogByNumber("15").getRegistrationNumber(), "letters, digits and what stands between them, as typed"));
  }

  @Test
  void twoDogsMayCarryTheSameOneAndOneThatIsTooLongIsRefused() {
    dogService.createDogs(List.of(dog("12", "Rex", "A1"), dog("13", "Belle", "A1")));
    assertEquals(2, dogService.getDogTotal(), "it does not identify the dog here; the dog number does");

    String tooLong = "X".repeat(DogEntity.REGISTRATION_NUMBER_LENGTH + 1);
    TrackHoundsAPIException refused = assertThrows(TrackHoundsAPIException.class,
        () -> dogService.createDogs(List.of(dog("20", "Fine", "X".repeat(DogEntity.REGISTRATION_NUMBER_LENGTH)), dog("21", "Long", tooLong))));
    assertAll(
        () -> assertTrue(refused.getFields().get("registrationNumber2").contains("40 characters")),
        () -> assertEquals(1, refused.getFields().size()),
        () -> assertEquals(2, dogService.getDogTotal(), "nothing of a refused list is saved"));

    DogEntity edited = dog("12", "Rex", tooLong);
    TrackHoundsAPIException refusedEdit = assertThrows(TrackHoundsAPIException.class, () -> dogService.editDog(edited));
    assertAll(
        () -> assertTrue(refusedEdit.getFields().get("registrationNumber").contains("40 characters")),
        () -> assertEquals("A1", dogService.getDogByNumber("12").getRegistrationNumber()));
  }

  @Test
  void itCanBeAddedCorrectedAndTakenAwayLater() {
    dogService.createDogs(List.of(dog("12", "Rex", null)));

    dogService.editDog(dog("12", "Rex", " UKC P123-456 "));
    assertEquals("UKC P123-456", dogService.getDogByNumber("12").getRegistrationNumber());

    dogService.editDog(dog("12", "Rex", "P123-457"));
    assertEquals("P123-457", dogService.getDogByNumber("12").getRegistrationNumber());

    // It goes where the dog goes when the dog's number is corrected.
    dogService.renumberDog("12", "012");
    assertEquals("P123-457", dogService.getDogByNumber("012").getRegistrationNumber());

    dogService.editDog(dog("012", "Rex", ""));
    assertNull(dogService.getDogByNumber("012").getRegistrationNumber());
  }

  @Test
  void itShowsWithTheDogInTheListAndOnTheSheets() {
    dogService.createDogs(List.of(dog("12", "Rex", "HP123456"), dog("13", "Belle", null)));
    dogService.createScore(new ScoreDto(1, "07:00", 1, "07:10", new String[] { "12", "13" }, new int[] { 35, 30 }, 5));
    awardService.createAward(new Award("Best Mouth", "12", null));

    List<DogSummary> list = dogService.getDogList();
    assertAll("the dog list",
        () -> assertEquals("HP123456", list.get(0).registrationNumber()),
        () -> assertNull(list.get(1).registrationNumber()));

    Map<String, Object> dogs = datasets.dataset("dogs", null, null, null, null, null);
    Map<String, Object> scores = datasets.dataset("scores", null, null, null, null, null);
    Map<String, Object> awards = datasets.dataset("awards", null, null, null, null, null);
    assertAll("a column every sheet about dogs can use: filled for the dog that has one, empty for the other",
        () -> assertEquals(columnKeys(dogs).indexOf("name") + 1, columnKeys(dogs).indexOf("registrationNumber"), "offered right after the name"),
        () -> assertEquals("HP123456", rows(dogs).get(0).get("registrationNumber")),
        () -> assertNull(rows(dogs).get(1).get("registrationNumber")),
        () -> assertTrue(columnKeys(scores).contains("registrationNumber")),
        () -> assertEquals("HP123456", rows(scores).get(0).get("registrationNumber")),
        () -> assertNull(rows(scores).get(1).get("registrationNumber")),
        () -> assertTrue(columnKeys(awards).contains("registrationNumber")),
        () -> assertEquals("HP123456", rows(awards).get(0).get("registrationNumber")),
        () -> assertTrue(columnKeys(datasets.dataset("scratches", null, null, null, null, null)).contains("registrationNumber")),
        () -> assertTrue(columnKeys(datasets.dataset("categoryScores", null, null, null, null, null)).contains("registrationNumber")));
  }
}
