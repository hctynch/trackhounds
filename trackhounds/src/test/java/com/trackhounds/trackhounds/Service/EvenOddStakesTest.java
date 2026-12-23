package com.trackhounds.trackhounds.Service;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.trackhounds.trackhounds.Dto.ScoreDto;
import com.trackhounds.trackhounds.Dto.StakeChange;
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
 * The stakes of a hunt by evens and odds (asked for on 2026-12-23,
 * docs/LOGIC_REVIEW.md Q50): instead of number ranges, the dogs with an even
 * number are one stake and the dogs with an odd number the other, either way
 * round. A number counts by its value, so 0 and 00, which are two dogs, are
 * both even.
 * <p>
 * The hunt in these tests is a dual one, 35 points for the first dog and 5
 * fewer for each dog behind it on the same ladder, scored in 10-minute
 * intervals from 07:00. Its number ranges say all age from 1 and derby from
 * 100, and stay as they are while the hunt goes by evens and odds.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class EvenOddStakesTest {

  private static final StakeType ALL_AGE = StakeType.ALL_AGE;
  private static final StakeType DERBY = StakeType.DERBY;

  @Autowired
  private HuntService huntService;
  @Autowired
  private DogService dogService;
  @Autowired
  private JudgeRepository judgeRepository;
  @Autowired
  private DaysRepository daysRepository;
  @Autowired
  private HuntRepository huntRepository;
  @Autowired
  private MockMvc mvc;

  @BeforeEach
  void setUp() {
    dogService.clear();
    daysRepository.deleteAll();
    judgeRepository.deleteAll();
    huntRepository.deleteAll();
    judgeRepository.save(new JudgeEntity(1, "", "Judge One"));
  }

  /** A dual hunt by its number ranges: all age from 1, derby from 100. */
  private static HuntEntity byRanges() {
    HuntEntity hunt = new HuntEntity("Even odd hunt", "2026", StakeType.DUAL, 10);
    hunt.setStakeRange(new int[] { 1, 100, 100, 100 });
    hunt.setStakeTypeRange(new StakeType[] { ALL_AGE, DERBY, DERBY, DERBY });
    return hunt;
  }

  /** The same hunt by evens and odds: the even numbers all age, or derby when {@code evenNumbersDerby}. */
  private static HuntEntity byEvenOdd(boolean evenNumbersDerby) {
    HuntEntity hunt = byRanges();
    hunt.setStakesByEvenOdd(true);
    hunt.setEvenNumbersDerby(evenNumbersDerby);
    return hunt;
  }

  private void register(StakeType stake, String... numbers) {
    dogService.createDogs(Arrays.stream(numbers)
        .map(number -> new DogEntity(number, "Dog " + number, stake, "Owner", "Sire", "Dam"))
        .toList());
  }

  /** Save a cross with the points the scoring proposes for it, as the entry page does. */
  private void cross(String time, int... dogs) {
    HuntEntity hunt = huntRepository.findAll().get(0);
    List<Map<String, Object>> proposal = dogService.getCrossInfo(dogs, hunt.getFirstDogPoints(), hunt.getPointStep(), hunt.getStake());
    dogService.createScore(new ScoreDto(1, "07:00", 1, time, dogs, proposal.stream().mapToInt(row -> (Integer) row.get("points")).toArray(), 10));
  }

  private StakeType stakeOf(String dog) {
    return dogService.getDogByNumber(dog).getStake();
  }

  private int[] crossPoints(String dog) {
    return dogService.getScoresByDogNumberAndDay(dog, 1).stream().mapToInt(Score::getPoints).toArray();
  }

  @Test
  void evenNumbersAreOneStakeAndOddNumbersTheOther() {
    HuntEntity evensAllAge = byEvenOdd(false);
    HuntEntity evensDerby = byEvenOdd(true);
    assertAll("even numbers all age, odd numbers derby",
        () -> assertEquals(ALL_AGE, evensAllAge.stakeForNumber(2)),
        () -> assertEquals(DERBY, evensAllAge.stakeForNumber(7)),
        () -> assertEquals(ALL_AGE, evensAllAge.stakeForNumber(110), "the ranges, which say derby from 100, are not read"),
        () -> assertEquals(DERBY, evensAllAge.stakeForNumber(999999)));
    assertAll("or the other way round",
        () -> assertEquals(DERBY, evensDerby.stakeForNumber(2)),
        () -> assertEquals(ALL_AGE, evensDerby.stakeForNumber(7)));
    assertAll("0 and 00 are two dogs, and both are even; 007 is odd",
        () -> assertEquals(ALL_AGE, evensAllAge.stakeForNumber(DogEntity.numericValue("0"))),
        () -> assertEquals(ALL_AGE, evensAllAge.stakeForNumber(DogEntity.numericValue("00"))),
        () -> assertEquals(DERBY, evensDerby.stakeForNumber(DogEntity.numericValue("0"))),
        () -> assertEquals(DERBY, evensDerby.stakeForNumber(DogEntity.numericValue("00"))),
        () -> assertEquals(DERBY, evensAllAge.stakeForNumber(DogEntity.numericValue("007"))),
        () -> assertNull(evensAllAge.stakeForNumber(DogEntity.numericValue("")), "no number, no stake"));
    assertAll("a hunt that says nothing goes by its ranges, as every hunt did",
        () -> assertFalse(new HuntEntity().isStakesByEvenOdd()),
        () -> assertFalse(new HuntEntity().isEvenNumbersDerby()),
        () -> assertEquals(ALL_AGE, byRanges().stakeForNumber(7)),
        () -> assertEquals(DERBY, byRanges().stakeForNumber(110)));
  }

  @Test
  void theChoiceTravelsAsJsonAndIsStoredWithTheHunt() throws Exception {
    String hunt = "{\"title\":\"Evens and odds\",\"dates\":\"December 2026\",\"stake\":\"DUAL\",\"huntInterval\":5,"
        + "\"pointStep\":5,\"firstDogPoints\":35,\"huntDays\":3,\"stakesByEvenOdd\":true,\"evenNumbersDerby\":true,"
        + "\"stakeTypeRange\":[\"ALL_AGE\",\"DERBY\",\"DERBY\",\"DERBY\"],\"stakeRange\":[1,100,100,100]}";
    mvc.perform(post("/hunt").contentType(MediaType.APPLICATION_JSON).content(hunt)).andExpect(status().isOk());

    mvc.perform(get("/hunt").accept(MediaType.APPLICATION_JSON))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.stakesByEvenOdd").value(true))
        .andExpect(jsonPath("$.evenNumbersDerby").value(true))
        .andExpect(jsonPath("$.stakeRange[1]").value(100));

    // A page that does not know the setting leaves it out: the hunt goes by its ranges.
    String older = "{\"title\":\"By ranges\",\"stake\":\"ALL_AGE\",\"huntInterval\":5,\"pointStep\":5,\"firstDogPoints\":35,\"huntDays\":3,"
        + "\"stakeTypeRange\":[\"ALL_AGE\",\"ALL_AGE\",\"ALL_AGE\",\"ALL_AGE\"],\"stakeRange\":[0,0,0,0]}";
    mvc.perform(post("/hunt").contentType(MediaType.APPLICATION_JSON).content(older)).andExpect(status().isOk());
    mvc.perform(get("/hunt").accept(MediaType.APPLICATION_JSON))
        .andExpect(jsonPath("$.stakesByEvenOdd").value(false))
        .andExpect(jsonPath("$.evenNumbersDerby").value(false));
  }

  @Test
  void goingToEvensAndOddsMovesTheDogsAndScoresTheirCrossesAgain() {
    huntService.createHunt(byRanges());
    register(ALL_AGE, "0", "00", "1", "2", "7");
    register(DERBY, "110");
    // All age by the ranges: 2, 1, 7, 0 count down 35, 30, 25, 20. Derby: 110 alone, 35.
    cross("07:05", 2, 1, 7, 110, 0);
    assertAll("as entered by the ranges",
        () -> assertArrayEquals(new int[] { 30 }, crossPoints("1")),
        () -> assertArrayEquals(new int[] { 25 }, crossPoints("7")),
        () -> assertArrayEquals(new int[] { 35 }, crossPoints("110")),
        () -> assertArrayEquals(new int[] { 20 }, crossPoints("0")));

    StakeChange preview = huntService.previewStakeChange(byEvenOdd(false));
    assertAll("the preview names the dogs whose number gives another stake now, and writes nothing",
        () -> assertEquals(List.of("1", "7", "110"), preview.dogs().stream().map(StakeChange.DogChange::number).toList()),
        () -> assertEquals(1, preview.crosses().size()),
        () -> assertEquals(ALL_AGE, stakeOf("1")),
        () -> assertFalse(huntService.getHunt().isStakesByEvenOdd()));

    huntService.editHunt(byEvenOdd(false));

    assertAll("even numbers are all age, odd numbers derby; 0 and 00 are both even",
        () -> assertEquals(ALL_AGE, stakeOf("0")),
        () -> assertEquals(ALL_AGE, stakeOf("00")),
        () -> assertEquals(DERBY, stakeOf("1")),
        () -> assertEquals(ALL_AGE, stakeOf("2")),
        () -> assertEquals(DERBY, stakeOf("7")),
        () -> assertEquals(ALL_AGE, stakeOf("110")));
    // All age now: 2, 110, 0 count down 35, 30, 25. Derby: 1, 7 count down 35, 30.
    assertAll("the cross is scored on the ladders of the new stakes",
        () -> assertArrayEquals(new int[] { 35 }, crossPoints("2")),
        () -> assertArrayEquals(new int[] { 35 }, crossPoints("1")),
        () -> assertArrayEquals(new int[] { 30 }, crossPoints("7")),
        () -> assertArrayEquals(new int[] { 30 }, crossPoints("110")),
        () -> assertArrayEquals(new int[] { 25 }, crossPoints("0")),
        () -> assertEquals(38.5, dogService.getDogByNumber("1").getPoints(), "35 and ten percent endurance"));

    HuntEntity stored = huntService.getHunt();
    assertAll("the hunt goes by evens and odds, and keeps its ranges for a way back",
        () -> assertTrue(stored.isStakesByEvenOdd()),
        () -> assertFalse(stored.isEvenNumbersDerby()),
        () -> assertArrayEquals(new int[] { 1, 100, 100, 100 }, stored.getStakeRange()));
  }

  @Test
  void turningEvensAndOddsRoundMovesEveryDog() {
    huntService.createHunt(byEvenOdd(false));
    register(ALL_AGE, "0", "2");
    register(DERBY, "3");

    assertFalse(huntService.previewStakeChange(byEvenOdd(false)).changesAnything(), "the same choice changes nothing");
    HuntEntity otherRanges = byEvenOdd(false);
    otherRanges.setStakeRange(new int[] { 1, 2, 2, 2 });
    assertFalse(huntService.previewStakeChange(otherRanges).changesAnything(), "the ranges are not read while the hunt goes by evens and odds");

    huntService.editHunt(byEvenOdd(true));
    assertAll("even numbers derby, odd numbers all age",
        () -> assertEquals(DERBY, stakeOf("0")),
        () -> assertEquals(DERBY, stakeOf("2")),
        () -> assertEquals(ALL_AGE, stakeOf("3")),
        () -> assertTrue(huntService.getHunt().isEvenNumbersDerby()));

    huntService.editHunt(byRanges());
    assertAll("back to the ranges: all age from 1, so every dog here but 0, which is below the first range and stays",
        () -> assertEquals(DERBY, stakeOf("0")),
        () -> assertEquals(ALL_AGE, stakeOf("2")),
        () -> assertEquals(ALL_AGE, stakeOf("3")),
        () -> assertFalse(huntService.getHunt().isStakesByEvenOdd()));
  }

  @Test
  void aNumberThatIsNotRegisteredTakesItsPlaceOnTheLadderOfItsParity() {
    huntService.createHunt(byEvenOdd(false));
    register(ALL_AGE, "2", "4");
    register(DERBY, "3");

    // 9 is not registered. It is odd, so it holds the first derby place: 3 is the second derby dog.
    List<Map<String, Object>> proposal = dogService.getCrossInfo(new int[] { 2, 9, 4, 3 }, 35, 5, StakeType.DUAL);
    assertAll(
        () -> assertEquals(35, proposal.get(0).get("points")),
        () -> assertNull(proposal.get(1).get("points"), "the unregistered number gets no points"),
        () -> assertEquals(30, proposal.get(2).get("points"), "4 is the second all age dog: 9 did not take an all age place"),
        () -> assertEquals(30, proposal.get(3).get("points"), "3 is behind 9 on the derby ladder"));
  }
}
