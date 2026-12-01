package com.trackhounds.trackhounds.Service;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.trackhounds.trackhounds.Dto.ScoreDto;
import com.trackhounds.trackhounds.Dto.StakeChange;
import com.trackhounds.trackhounds.Dto.StakeChange.KeptPoints;
import com.trackhounds.trackhounds.Dto.StakeChange.PointChange;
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
 * Correcting the stake setup after the hunt has started (asked for by the
 * author on 2026-12-01, docs/LOGIC_REVIEW.md Q41 to Q43): when the number
 * ranges are changed every registered dog takes the stake of its number, and
 * the saved crosses are scored again for the new stakes, with typed-in points
 * left as typed.
 * <p>
 * The hunt in these tests is a dual one, 35 points for the first dog and 5
 * fewer for each dog behind it on the same ladder, scored in 10-minute
 * intervals from 07:00. It was set up with all age from 1 and derby from 100;
 * the derby dogs really start at 50, so dogs 60 and 70 were registered and
 * scored as all age by mistake.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class StakeChangeTest {

  private static final StakeType ALL_AGE = StakeType.ALL_AGE;
  private static final StakeType DERBY = StakeType.DERBY;
  private static final StakeType[] ALL_AGE_THEN_DERBY = { ALL_AGE, DERBY, DERBY, DERBY };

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

  @BeforeEach
  void setUp() {
    dogService.clear();
    daysRepository.deleteAll();
    judgeRepository.deleteAll();
    huntRepository.deleteAll();
    judgeRepository.save(new JudgeEntity(1, "", "Judge One"));
    huntRepository.save(hunt(StakeType.DUAL, 100));
    register(ALL_AGE, 10, 20, 60, 70);
    register(DERBY, 110);
  }

  /** The hunt with all age from 1 and derby from the given number. */
  private static HuntEntity hunt(StakeType stake, int derbyFrom) {
    return hunt(stake, new int[] { 1, derbyFrom, derbyFrom, derbyFrom }, ALL_AGE_THEN_DERBY);
  }

  private static HuntEntity hunt(StakeType stake, int[] starts, StakeType[] stakes) {
    HuntEntity hunt = new HuntEntity("Stake hunt", "2026", stake, 10);
    hunt.setStakeRange(starts);
    hunt.setStakeTypeRange(stakes);
    return hunt;
  }

  private void register(StakeType stake, int... numbers) {
    dogService.createDogs(Arrays.stream(numbers)
        .mapToObj(n -> new DogEntity(n, "Dog " + n, stake, "Owner", "Sire", "Dam"))
        .toList());
  }

  /** Save a cross with the points the scoring proposes for it, as the entry page does. */
  private void cross(String time, int... dogs) {
    HuntEntity hunt = huntRepository.findAll().get(0);
    List<Map<String, Object>> proposal = dogService.getCrossInfo(dogs, hunt.getFirstDogPoints(), hunt.getPointStep(), hunt.getStake());
    cross(time, dogs, proposal.stream().mapToInt(row -> (Integer) row.get("points")).toArray());
  }

  private void cross(String time, int[] dogs, int[] points) {
    dogService.createScore(new ScoreDto(1, "07:00", 1, time, dogs, points, 10));
  }

  private StakeType stakeOf(int dog) {
    return dogService.getDogByNumber(dog).getStake();
  }

  private double pointsOf(int dog) {
    return dogService.getDogByNumber(dog).getPoints();
  }

  /** The points of a dog's crosses on day 1, in the order of their times. */
  private int[] crossPoints(int dog) {
    return dogService.getScoresByDogNumberAndDay(dog, 1).stream().mapToInt(Score::getPoints).toArray();
  }

  private static List<String> numbers(List<Map<String, Object>> ranking) {
    return ranking.stream().map(row -> (String) row.get("dogNumber")).toList();
  }

  @Test
  void changingTheRangesMovesTheDogsAndScoresTheirCrossesAgain() {
    // All age: 10, 60, 20, 70 count down 35, 30, 25, 20. Derby: 110 alone, 35.
    cross("07:05", 10, 60, 20, 110, 70);
    cross("07:25", 110, 10);
    assertAll("as entered under the wrong ranges",
        () -> assertArrayEquals(new int[] { 30 }, crossPoints(60)),
        () -> assertArrayEquals(new int[] { 25 }, crossPoints(20)),
        () -> assertArrayEquals(new int[] { 35, 35 }, crossPoints(110)),
        () -> assertArrayEquals(new int[] { 20 }, crossPoints(70)));

    huntService.editHunt(hunt(StakeType.DUAL, 50));

    assertAll("dogs 60 and 70 are derby dogs now",
        () -> assertEquals(ALL_AGE, stakeOf(10)),
        () -> assertEquals(ALL_AGE, stakeOf(20)),
        () -> assertEquals(DERBY, stakeOf(60)),
        () -> assertEquals(DERBY, stakeOf(70)),
        () -> assertEquals(DERBY, stakeOf(110)));
    // All age: 10, 20 count down 35, 30. Derby: 60, 110, 70 count down 35, 30, 25.
    assertAll("the cross they were in is scored on the right ladders",
        () -> assertArrayEquals(new int[] { 35, 35 }, crossPoints(10)),
        () -> assertArrayEquals(new int[] { 35 }, crossPoints(60)),
        () -> assertArrayEquals(new int[] { 30 }, crossPoints(20)),
        () -> assertArrayEquals(new int[] { 30, 35 }, crossPoints(110), "the cross without a moved dog is untouched"),
        () -> assertArrayEquals(new int[] { 25 }, crossPoints(70)));
    assertAll("speed and drive, endurance and the totals follow",
        () -> assertEquals(35, dogService.getDogByNumber(60).dailyScoreFor(1).orElseThrow().getDailyScore()),
        () -> assertEquals(38.5, pointsOf(60)),
        () -> assertEquals(33, pointsOf(20)),
        () -> assertEquals(27.5, pointsOf(70)),
        () -> assertEquals(71.5, pointsOf(110)),
        () -> assertEquals(77, pointsOf(10)));
    assertAll("and each stake is placed with its own dogs",
        () -> assertEquals(List.of("10", "20"), numbers(dogService.getTopScoringDogsByStakeType(ALL_AGE, 10))),
        () -> assertEquals(List.of("110", "60", "70"), numbers(dogService.getTopScoringDogsByStakeType(DERBY, 10))));

    HuntEntity stored = huntService.getHunt();
    assertArrayEquals(new int[] { 1, 50, 50, 50 }, stored.getStakeRange());
  }

  @Test
  void thePreviewSaysWhatWouldChangeAndChangesNothing() {
    cross("07:05", 10, 60, 20, 110, 70);
    cross("07:25", 110, 10);

    StakeChange change = huntService.previewStakeChange(hunt(StakeType.DUAL, 50));

    assertAll("two dogs, one cross with four dogs in it, nothing typed",
        () -> assertTrue(change.changesAnything()),
        () -> assertEquals(List.of("60", "70"), change.dogs().stream().map(StakeChange.DogChange::number).toList()),
        () -> assertEquals("Dog 60", change.dogs().get(0).name()),
        () -> assertEquals(ALL_AGE, change.dogs().get(0).from()),
        () -> assertEquals(DERBY, change.dogs().get(0).to()),
        () -> assertEquals(1, change.crosses().size()),
        () -> assertEquals(1, change.crosses().get(0).day()),
        () -> assertEquals(LocalTime.of(7, 5), change.crosses().get(0).time()),
        () -> assertEquals(1, change.crosses().get(0).judgeNumber()),
        () -> assertEquals(List.of(new PointChange("60", 30, 35), new PointChange("20", 25, 30), new PointChange("110", 35, 30), new PointChange("70", 20, 25)),
            change.crosses().get(0).points()),
        () -> assertTrue(change.kept().isEmpty()));
    assertAll("nothing was written",
        () -> assertEquals(ALL_AGE, stakeOf(60)),
        () -> assertArrayEquals(new int[] { 30 }, crossPoints(60)),
        () -> assertEquals(33, pointsOf(60)),
        () -> assertArrayEquals(new int[] { 1, 100, 100, 100 }, huntService.getHunt().getStakeRange()));

    assertFalse(huntService.previewStakeChange(hunt(StakeType.DUAL, 100)).changesAnything(), "the same ranges change nothing");
  }

  @Test
  void pointsTypedInByHandStayAsTyped() {
    // The judge's own figures for dogs 20 and 60: 28 for one, and for the other the 35 it should
    // have had as the first derby dog, typed in because the proposal was wrong.
    cross("07:05", new int[] { 10, 60, 20, 110, 70 }, new int[] { 35, 35, 28, 35, 20 });

    StakeChange preview = huntService.previewStakeChange(hunt(StakeType.DUAL, 50));
    huntService.editHunt(hunt(StakeType.DUAL, 50));

    assertAll("proposed points follow the new stakes, typed ones stay",
        () -> assertArrayEquals(new int[] { 35 }, crossPoints(10)),
        () -> assertArrayEquals(new int[] { 35 }, crossPoints(60), "typed, and already what the new stakes give"),
        () -> assertArrayEquals(new int[] { 28 }, crossPoints(20), "typed: kept"),
        () -> assertArrayEquals(new int[] { 30 }, crossPoints(110)),
        () -> assertArrayEquals(new int[] { 25 }, crossPoints(70)));
    assertAll("the kept figure that differs from the new proposal is pointed out",
        () -> assertEquals(List.of(new PointChange("110", 35, 30), new PointChange("70", 20, 25)), preview.crosses().get(0).points()),
        () -> assertEquals(1, preview.kept().size()),
        () -> assertEquals(new KeptPoints(preview.crosses().get(0).crossId(), 1, LocalTime.of(7, 5), 1, "20", 28, 30), preview.kept().get(0)));
  }

  @Test
  void theCrossThatCountsInAnIntervalIsDecidedAgain() {
    register(ALL_AGE, 30);
    // 07:05: dog 70 is the fourth all age dog, 20 points. 07:07, the same interval: dog 70 is the
    // only all age dog beside derby dog 110, 35 points. The second cross counts.
    cross("07:05", 10, 20, 30, 70);
    cross("07:07", 110, 70);
    DailyScore before = dogService.getDogByNumber(70).dailyScoreFor(1).orElseThrow();
    assertAll("as entered",
        () -> assertArrayEquals(new int[] { 20, 35 }, crossPoints(70)),
        () -> assertEquals(35, before.getDailyScore()),
        () -> assertEquals(35, before.getAssociatedPoints()));

    huntService.editHunt(hunt(StakeType.DUAL, 50));

    // As a derby dog 70 is first on its ladder at 07:05 (35) and second behind 110 at 07:07 (30).
    DailyScore after = dogService.getDogByNumber(70).dailyScoreFor(1).orElseThrow();
    List<Score> scores = dogService.getScoresByDogNumberAndDay(70, 1);
    assertAll("now the first cross is the higher one",
        () -> assertArrayEquals(new int[] { 35, 30 }, crossPoints(70)),
        () -> assertTrue(scores.get(0).isCounted()),
        () -> assertFalse(scores.get(1).isCounted()),
        () -> assertEquals(35, after.getDailyScore()),
        () -> assertEquals(LocalTime.of(7, 7), after.getLastCross(), "the last crossing is still the one at 07:07"),
        () -> assertEquals(30, after.getAssociatedPoints(), "and the points in it, which break a tie, are the new ones"),
        () -> assertEquals(38.5, pointsOf(70)));
  }

  @Test
  void everyDogFollowsTheNewRangesEvenAStakePickedByHand() {
    // Dog 20 was made a derby dog by hand, against the ranges.
    DogEntity edited = new DogEntity(20, "Dog 20", DERBY, "Owner", "Sire", "Dam");
    dogService.editDog(edited);
    assertEquals(DERBY, stakeOf(20));

    // An edit that leaves the ranges alone leaves the dogs alone.
    HuntEntity renamed = hunt(StakeType.DUAL, 100);
    renamed.setTitle("Stake hunt, renamed");
    renamed.setFirstDogPoints(40);
    huntService.editHunt(renamed);
    assertAll("ranges untouched: nothing moves",
        () -> assertEquals("Stake hunt, renamed", huntService.getHunt().getTitle()),
        () -> assertEquals(DERBY, stakeOf(20)),
        () -> assertEquals(ALL_AGE, stakeOf(60)));

    // Changed ranges are applied to every dog.
    HuntEntity corrected = hunt(StakeType.DUAL, 50);
    corrected.setTitle("Stake hunt, renamed");
    StakeChange change = huntService.previewStakeChange(corrected);
    huntService.editHunt(corrected);
    assertAll("dog 20 is back in the stake of its number",
        () -> assertEquals(List.of("20", "60", "70"), change.dogs().stream().map(StakeChange.DogChange::number).toList()),
        () -> assertEquals(ALL_AGE, stakeOf(20)),
        () -> assertEquals(DERBY, stakeOf(60)),
        () -> assertEquals(DERBY, stakeOf(70)));
  }

  @Test
  void aNumberTheRangesSayNothingAboutKeepsItsStake() {
    register(DERBY, 5);
    HuntEntity fromTen = hunt(StakeType.DUAL, new int[] { 10, 50, 50, 50 }, ALL_AGE_THEN_DERBY);

    assertAll("the ranges as a rule",
        () -> assertNull(fromTen.stakeForNumber(5), "below the first range"),
        () -> assertEquals(ALL_AGE, fromTen.stakeForNumber(10)),
        () -> assertEquals(ALL_AGE, fromTen.stakeForNumber(49)),
        () -> assertEquals(DERBY, fromTen.stakeForNumber(50)),
        () -> assertEquals(DERBY, fromTen.stakeForNumber(999999)),
        () -> assertEquals(ALL_AGE, hunt(StakeType.ALL_AGE, new int[] { 0, 0, 0, 0 }, new StakeType[] { ALL_AGE, ALL_AGE, ALL_AGE, ALL_AGE }).stakeForNumber(7),
            "every range at 0: one stake for every number"),
        () -> assertNull(new HuntEntity().stakeForNumber(7), "ranges without stakes"));

    huntService.editHunt(fromTen);
    assertAll(
        () -> assertEquals(DERBY, stakeOf(5), "kept: its number is below the first range"),
        () -> assertEquals(DERBY, stakeOf(60)));
  }

  @Test
  void aHuntOfOneStakeHasOneLadderSoOnlyTheDogsChange() {
    huntRepository.deleteAll();
    huntRepository.save(hunt(ALL_AGE, 100));
    cross("07:05", 10, 60, 20, 110, 70);
    assertArrayEquals(new int[] { 15 }, crossPoints(70));

    StakeChange change = huntService.previewStakeChange(hunt(ALL_AGE, 50));
    huntService.editHunt(hunt(ALL_AGE, 50));

    assertAll("the dogs move, the points do not",
        () -> assertEquals(2, change.dogs().size()),
        () -> assertTrue(change.crosses().isEmpty()),
        () -> assertEquals(DERBY, stakeOf(60)),
        () -> assertArrayEquals(new int[] { 30 }, crossPoints(60)),
        () -> assertArrayEquals(new int[] { 15 }, crossPoints(70)));
  }

  @Test
  void makingTheHuntDualScoresItsMixedCrossesOnTwoLadders() {
    // The ranges were right but the hunt was set up as all age: one ladder for everybody.
    huntRepository.deleteAll();
    huntRepository.save(hunt(ALL_AGE, 50));
    for (int dog : new int[] { 60, 70 }) {
      dogService.editDog(new DogEntity(dog, "Dog " + dog, DERBY, "Owner", "Sire", "Dam"));
    }
    cross("07:05", 10, 60, 20, 110, 70);
    cross("07:25", 10, 20);
    assertArrayEquals(new int[] { 30 }, crossPoints(60));

    StakeChange change = huntService.previewStakeChange(hunt(StakeType.DUAL, 50));
    huntService.editHunt(hunt(StakeType.DUAL, 50));

    assertAll("no dog changes stake; the cross with both stakes in it is scored again",
        () -> assertTrue(change.dogs().isEmpty()),
        () -> assertTrue(change.changesAnything()),
        () -> assertEquals(1, change.crosses().size()),
        () -> assertArrayEquals(new int[] { 35, 35 }, crossPoints(10)),
        () -> assertArrayEquals(new int[] { 35 }, crossPoints(60)),
        () -> assertArrayEquals(new int[] { 30, 30 }, crossPoints(20)),
        () -> assertArrayEquals(new int[] { 30 }, crossPoints(110)),
        () -> assertArrayEquals(new int[] { 25 }, crossPoints(70)));

    // And back: a dual hunt made all age again counts everybody down one ladder.
    huntService.editHunt(hunt(ALL_AGE, 50));
    assertAll("one ladder again",
        () -> assertArrayEquals(new int[] { 30 }, crossPoints(60)),
        () -> assertArrayEquals(new int[] { 25, 30 }, crossPoints(20)),
        () -> assertArrayEquals(new int[] { 20 }, crossPoints(110)),
        () -> assertArrayEquals(new int[] { 15 }, crossPoints(70)));
  }

  @Test
  void theLadderIsTheOneTheCrossesWereSavedWith() {
    // Pack scoring: 35 down to 25, and every later dog also gets 25.
    huntRepository.deleteAll();
    HuntEntity pack = hunt(StakeType.DUAL, 100);
    pack.setPackScoring(true);
    pack.setPackMinimumPoints(25);
    huntRepository.save(pack);
    cross("07:05", 10, 60, 20, 70, 110);
    assertArrayEquals(new int[] { 25 }, crossPoints(70));

    // The ranges are corrected and, in the same save, the first-dog points are raised: the saved
    // cross is scored again on the ladder it was saved with.
    HuntEntity corrected = hunt(StakeType.DUAL, 50);
    corrected.setPackScoring(true);
    corrected.setPackMinimumPoints(25);
    corrected.setFirstDogPoints(50);
    huntService.editHunt(corrected);

    assertAll("35, 30 for all age; 35, 30, 25 for derby",
        () -> assertArrayEquals(new int[] { 35 }, crossPoints(10)),
        () -> assertArrayEquals(new int[] { 30 }, crossPoints(20)),
        () -> assertArrayEquals(new int[] { 35 }, crossPoints(60)),
        () -> assertArrayEquals(new int[] { 30 }, crossPoints(70)),
        () -> assertArrayEquals(new int[] { 25 }, crossPoints(110)),
        () -> assertEquals(50, huntService.getHunt().getFirstDogPoints()));
  }

  @Test
  void theProposalForASavedCrossIsTheOneTheEntryPageGets() {
    register(DERBY, 120, 130);
    int[] dogs = { 110, 10, 120, 60, 20, 130, 70 };
    List<StakeType> stakes = Arrays.stream(dogs).mapToObj(this::stakeOf).toList();
    for (boolean dual : new boolean[] { true, false }) {
      for (int lowest : new int[] { 0, 25 }) {
        HuntEntity hunt = huntRepository.findAll().get(0);
        hunt.setPackScoring(lowest > 0);
        hunt.setPackMinimumPoints(lowest);
        huntRepository.save(hunt);
        StakeType huntStake = dual ? StakeType.DUAL : ALL_AGE;
        int[] fromEntryPage = dogService.getCrossInfo(dogs, 35, 5, huntStake).stream().mapToInt(row -> (Integer) row.get("points")).toArray();
        assertArrayEquals(fromEntryPage, DogService.proposedPoints(stakes, dual, 35, 5, lowest), "dual " + dual + ", lowest " + lowest);
      }
    }
  }
}
