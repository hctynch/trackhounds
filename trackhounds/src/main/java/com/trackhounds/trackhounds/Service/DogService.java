package com.trackhounds.trackhounds.Service;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.trackhounds.trackhounds.Dto.CategoryPoints;
import com.trackhounds.trackhounds.Dto.CrossScore;
import com.trackhounds.trackhounds.Dto.DogSummary;
import com.trackhounds.trackhounds.Dto.ScoreDto;
import com.trackhounds.trackhounds.Dto.TimeScoringChange;
import com.trackhounds.trackhounds.Entity.CrossEntity;
import com.trackhounds.trackhounds.Entity.DailyScore;
import com.trackhounds.trackhounds.Entity.Days;
import com.trackhounds.trackhounds.Entity.DogEntity;
import com.trackhounds.trackhounds.Entity.HuntEntity;
import com.trackhounds.trackhounds.Entity.JudgeEntity;
import com.trackhounds.trackhounds.Entity.Score;
import com.trackhounds.trackhounds.Entity.Scratch;
import com.trackhounds.trackhounds.Entity.UnregisteredDog;
import com.trackhounds.trackhounds.Enums.StakeType;
import com.trackhounds.trackhounds.Exception.TrackHoundsAPIException;
import com.trackhounds.trackhounds.Repository.AwardRepository;
import com.trackhounds.trackhounds.Repository.CategoryScoreRepository;
import com.trackhounds.trackhounds.Repository.CrossRepository;
import com.trackhounds.trackhounds.Repository.DailyScoreRepository;
import com.trackhounds.trackhounds.Repository.DaysRepository;
import com.trackhounds.trackhounds.Repository.DogRepository;
import com.trackhounds.trackhounds.Repository.HuntRepository;
import com.trackhounds.trackhounds.Repository.JudgeRepository;
import com.trackhounds.trackhounds.Repository.ScoreRepository;
import com.trackhounds.trackhounds.Repository.ScratchRepository;
import com.trackhounds.trackhounds.Repository.UnregisteredDogRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.AllArgsConstructor;

@Service
@Transactional
@AllArgsConstructor
/**
 * Dog service class for the controller.
 *
 * Every public method runs in one transaction (one persistence context): the
 * methods work on entities across several repository calls and the ordered
 * {@code DogEntity.scores} list requires that the collection owner is flushed
 * together with new {@code DailyScore} rows.
 */
public class DogService {

  /**
   * Dog Repository
   */
  @Autowired
  private DogRepository dogRepository;

  /**
   * Daily Score Repository
   */
  @Autowired
  private DailyScoreRepository dailyScoreRepository;

  /**
   * Score Repository
   */
  @Autowired
  private ScoreRepository scoreRepository;

  /**
   * Days Repository
   */
  @Autowired
  private DaysRepository daysRepository;

  /**
   * Judge Repository
   */
  @Autowired
  private JudgeRepository judgeRepository;

  /**
   * Scratch Repository
   */
  @Autowired
  private ScratchRepository scratchRepository;

  /**
   * Hunt Repository
   */
  @Autowired
  private HuntRepository huntRepository;

  /**
   * Cross Repository
   */
  @Autowired
  private CrossRepository crossRepository;

  /**
   * Award Repository
   */
  @Autowired
  private AwardRepository awardRepository;

  /**
   * Hunting and trailing scores: they are entered by their own service, but
   * they count in a dog's total and go wherever the dog goes.
   */
  @Autowired
  private CategoryScoreRepository categoryScoreRepository;

  /**
   * The dog numbers of crosses that are not registered: skipped when the cross
   * was entered, and kept with it for the judge to check.
   */
  @Autowired
  private UnregisteredDogRepository unregisteredDogRepository;

  /**
   * Entity manager, used where a change has to bypass the entity mapping
   * (renumbering a dog rewrites its primary key).
   */
  @PersistenceContext
  private EntityManager entityManager;

  /**
   * Create a group of dogs. A dog needs its number and nothing else: the name,
   * the sire, the dam and the owner may all be left empty and filled in later
   * (asked for on 2026-12-31). The stake is always there, because the page
   * proposes it from the number.
   *
   * @param dogs List of dogs to create
   * @throws TrackHoundsAPIException if dog number is not specified, dog with
   *                                 matching number already exists,
   *                                 stake is null.
   */
  public void createDogs(List<DogEntity> dogs) {
    Map<String, String> errs = new HashMap<>();
    if (dogs == null || dogs.size() == 0) {
      return;
    }
    Set<String> numbersInBatch = new HashSet<>();
    for (int i = 0; i < dogs.size(); i++) {
      DogEntity d = dogs.get(i);
      if (d == null)
        continue;
      if (d.getNumber() != null)
        d.setNumber(d.getNumber().trim());
      if (d.getNumber() == null || d.getNumber().isEmpty()) {
        errs.put(String.format("number%d", i + 1), "Dog number not specified.");
      } else if (!DogEntity.isValidNumber(d.getNumber())) {
        errs.put(String.format("number%d", i + 1), "Dog numbers are digits only, for example 12 or 007.");
      } else if (dogRepository.existsById(d.getNumber())) {
        errs.put(String.format("number%d", i + 1), "Existing dog with matching number.");
      } else if (!numbersInBatch.add(d.getNumber())) {
        errs.put(String.format("number%d", i + 1), "Dog number is repeated in this list.");
      }
      // The name may be left empty. It is stored as an empty text, never as nothing, so every
      // page and sheet can tell a dog without a name from a number no dog has.
      d.setName(tidyName(d.getName()));
      if (d.getStake() == null)
        errs.put(String.format("stake%d", i + 1), "Stake type cannot be null.");
      // Optional: letters and digits as they stand on the dog's papers. Stored as typed.
      d.setRegistrationNumber(DogEntity.tidyRegistrationNumber(d.getRegistrationNumber()));
      if (d.getRegistrationNumber() != null && d.getRegistrationNumber().length() > DogEntity.REGISTRATION_NUMBER_LENGTH)
        errs.put(String.format("registrationNumber%d", i + 1), REGISTRATION_NUMBER_TOO_LONG);
    }
    if (errs.size() > 0)
      throw new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, "Invalid Fields", errs);
    dogRepository.saveAll(dogs);
  }

  private static final String REGISTRATION_NUMBER_TOO_LONG = String.format("The registration number can have %d characters at most.",
      DogEntity.REGISTRATION_NUMBER_LENGTH);

  /** A dog's name as it is stored: without the spaces around it, and an empty text when none was given. */
  private static String tidyName(String name) {
    return name == null ? "" : name.trim();
  }

  /**
   * Delete a dog by number
   * 
   * @param number Number of dog
   */
  public List<DogEntity> deleteDog(String number) {
    dogRepository.deleteById(number);
    // The dog's scores go with it; its awards, its hunting and trailing scores and any cross
    // left without a dog go too. A cross that still holds a number that is not registered stays:
    // the judge has not been asked about it yet.
    awardRepository.deleteAll(awardRepository.findByDogNumber(number));
    categoryScoreRepository.deleteAll(categoryScoreRepository.findByDogNumber(number));
    removeEmptyCrosses();
    return getDogs();
  }

  /** Delete the crosses that no longer have a dog: no score, and no number that is not registered. */
  private void removeEmptyCrosses() {
    entityManager.flush();
    entityManager.createNativeQuery("delete from crosses where not exists (select 1 from score where score.cross_id = crosses.id)"
        + " and not exists (select 1 from unregistered_dog where unregistered_dog.cross_id = crosses.id)")
        .executeUpdate();
  }

  public List<DogEntity> deleteDog(int number) {
    return deleteDog(String.valueOf(number));
  }

  /**
   * Edit a dog. As when it is entered, nothing but its number is needed: the
   * name and the owner can be taken off again.
   *
   * @param dog Edited Dog
   * @throws TrackHoundsAPIException if dog does not exist, stake is null
   *                                 or dog number is not specified
   */
  public void editDog(DogEntity dog) {
    DogEntity d = dogRepository.findById(dog.getNumber())
        .orElseThrow(() -> new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, "Dog with this number does not exist.",
            Map.of("number", "Dog with this number does not exist.")));
    Map<String, String> errs = new HashMap<>();
    // Validate the submitted values, not the stored ones.
    if (dog.getStake() == null)
      errs.put("stake", "Stake not specified.");
    String registrationNumber = DogEntity.tidyRegistrationNumber(dog.getRegistrationNumber());
    if (registrationNumber != null && registrationNumber.length() > DogEntity.REGISTRATION_NUMBER_LENGTH)
      errs.put("registrationNumber", REGISTRATION_NUMBER_TOO_LONG);
    if (errs.size() > 0)
      throw new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, "Invalid fields", errs);
    d.setName(tidyName(dog.getName()));
    d.setRegistrationNumber(registrationNumber);
    // The mark is part of what the page sends: left out, it is taken off.
    d.setOneDayOption(dog.isOneDayOption());
    d.setOwner(dog.getOwner());
    d.setOwnerTown(dog.getOwnerTown());
    d.setOwnerState(dog.getOwnerState());
    d.setDam(dog.getDam());
    d.setSire(dog.getSire());
    d.setStake(dog.getStake());
    dogRepository.save(d);
  }

  /**
   * Change a dog's number. The number is the dog's identity and is copied onto
   * its daily scores, crosses, hunting and trailing scores, scratches and awards,
   * so all of them move with it. Points and standings are unaffected.
   *
   * @param currentNumber the dog's number today
   * @param newNumber     the number it should have
   * @return the dog under its new number
   * @throws TrackHoundsAPIException if the dog does not exist, the new number is
   *                                 not a valid number, or another dog has it
   */
  public DogEntity renumberDog(String currentNumber, String newNumber) {
    DogEntity dog = dogRepository.findById(currentNumber == null ? "" : currentNumber.trim())
        .orElseThrow(() -> new TrackHoundsAPIException(HttpStatus.NOT_FOUND, "Dog with this number does not exist.",
            Map.of("number", "Dog with this number does not exist.")));
    String target = newNumber == null ? "" : newNumber.trim();
    if (target.equals(dog.getNumber()))
      return dog;
    Map<String, String> errs = new HashMap<>();
    if (target.isEmpty())
      errs.put("number", "Enter the new number.");
    else if (!DogEntity.isValidNumber(target))
      errs.put("number", "Dog numbers are digits only, for example 12 or 007.");
    else if (dogRepository.existsById(target))
      errs.put("number", String.format("Dog %s already exists.", target));
    if (!errs.isEmpty())
      throw new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, "Invalid fields", errs);

    // The number is a primary key referenced from five tables; rewriting it in
    // place keeps every row's identity (score ids, scratch ids, award ids) unchanged.
    String source = dog.getNumber();
    entityManager.flush();
    entityManager.clear();
    for (String[] column : List.of(new String[] { "dogs", "number" }, new String[] { "daily_score", "dog_number" },
        new String[] { "score", "dog_number" }, new String[] { "scratch", "dog_number" },
        new String[] { "award", "dog_number" }, new String[] { "category_score", "dog_number" })) {
      entityManager.createNativeQuery(String.format("update %s set %s = :target where %s = :source", column[0], column[1], column[1]))
          .setParameter("target", target)
          .setParameter("source", source)
          .executeUpdate();
    }
    return dogRepository.findById(target).orElseThrow();
  }

  /**
   * Return total number of dogs
   * 
   * @return total number of dogs
   */
  public int getDogTotal() {
    return (int) dogRepository.count();
  }

  /**
   * Get a list of all dogs
   * 
   * @return all dogs
   */
  public List<DogEntity> getDogs() {
    // Points are maintained whenever scores change; reading must not write.
    List<DogEntity> dogs = new ArrayList<>(dogRepository.findAll());
    dogs.sort((a, b) -> DogEntity.NUMBER_ORDER.compare(a.getNumber(), b.getNumber()));
    return dogs;
  }

  /**
   * Every dog as a list shows it: its details, its points and whether it is
   * scratched, without its scores. {@link #getDogs()} sends every score of
   * every dog along, which grows with each cross; a list of dogs does not need
   * them.
   *
   * @return dogs in number order
   */
  public List<DogSummary> getDogList() {
    List<DogSummary> dogs = new ArrayList<>(dogRepository.findSummaries());
    dogs.sort((a, b) -> DogEntity.NUMBER_ORDER.compare(a.number(), b.number()));
    return dogs;
  }

  /**
   * Get a list of all dogs in a cross and the points they should be awarded.
   * 
   * @return dogs in cross, with stake, and points
   */
  public List<Map<String, Object>> getCrossInfo(int[] numbers, int startingPoints, int interval, StakeType stakeType) {
    String[] asStrings = new String[numbers == null ? 0 : numbers.length];
    for (int i = 0; i < asStrings.length; i++) {
      asStrings[i] = String.valueOf(numbers[i]);
    }
    return getCrossInfo(asStrings, startingPoints, interval, stakeType);
  }

  public List<Map<String, Object>> getCrossInfo(String[] numbers, int startingPoints, int interval, StakeType stakeType) {
    List<Map<String, Object>> crossInfo = new ArrayList<>();
    if (numbers == null || numbers.length == 0) {
      return crossInfo;
    }
    if (huntRepository.count() == 0)
      return crossInfo;
    HuntEntity hunt = huntRepository.findAll().get(0);
    // Under pack scoring the ladder stops at the hunt's minimum and every later dog gets it;
    // otherwise it stops at zero.
    int lowest = hunt.lowestCrossPoints();
    boolean dual = stakeType == StakeType.DUAL;
    // Places already taken: one ladder, or one per stake in a dual hunt.
    int placed = 0;
    int placedDerby = 0;
    for (int i = 0; i < numbers.length; i++) {
      Optional<DogEntity> dogRetrieval = dogRepository.findById(numbers[i]);
      Map<String, Object> dogInfo = new HashMap<>();
      if (dogRetrieval.isEmpty()) {
        // A dog that is not registered still takes its place in the cross.
        dogInfo.put("dogNumber", numbers[i]);
        dogInfo.put("error", "Dog does not exist. Skipping.");
        crossInfo.add(dogInfo);
        if (!dual) {
          placed++;
        } else {
          Boolean derby = derbyByNumberRange(hunt, numbers[i]);
          if (derby != null && derby) {
            placedDerby++;
          } else if (derby != null) {
            placed++;
          }
        }
        continue;
      }
      DogEntity dog = dogRetrieval.get();
      dogInfo.put("dogNumber", dog.getNumber());
      dogInfo.put("stake", dog.getStake());
      dogInfo.put("scratched", dog.isScratched());
      if (dual && dog.getStake() != StakeType.ALL_AGE) {
        dogInfo.put("points", ladderPoints(startingPoints, interval, placedDerby++, lowest));
      } else {
        dogInfo.put("points", ladderPoints(startingPoints, interval, placed++, lowest));
      }
      crossInfo.add(dogInfo);
    }

    return crossInfo;
  }

  /**
   * Points for a place in a cross: the first-dog points less the point step
   * for every dog ahead, never below {@code lowest}.
   *
   * @param startingPoints points of the first dog
   * @param step           points between two dogs
   * @param position       dogs ahead in the same ladder (0 for the first dog)
   * @param lowest         the pack minimum, or 0 without pack scoring
   * @return points for that place
   */
  public static int ladderPoints(int startingPoints, int step, int position, int lowest) {
    return Math.max(lowest, startingPoints - step * position);
  }

  /**
   * The points a cross proposes for registered dogs, in crossing order: what
   * {@link #getCrossInfo} answers for them. One ladder, or in a dual hunt one
   * for the all age dogs and one for the others. Used to score a saved cross
   * again when its dogs change stake.
   *
   * @param stakes         the stake of each dog, first dog across first
   * @param dual           whether all age and derby are scored separately
   * @param startingPoints points of the first dog
   * @param step           points between two dogs
   * @param lowest         the pack minimum, or 0 without pack scoring
   * @return the proposed points, one per dog
   */
  public static int[] proposedPoints(List<StakeType> stakes, boolean dual, int startingPoints, int step, int lowest) {
    int[] points = new int[stakes.size()];
    int placed = 0;
    int placedDerby = 0;
    for (int i = 0; i < points.length; i++) {
      boolean derbyLadder = dual && stakes.get(i) != StakeType.ALL_AGE;
      points[i] = ladderPoints(startingPoints, step, derbyLadder ? placedDerby++ : placed++, lowest);
    }
    return points;
  }

  /**
   * Which ladder of a dual hunt a number belongs to by the hunt's number
   * ranges, or by evens and odds when the hunt goes by them: {@code true} for
   * derby, {@code false} for all age, {@code null} when the hunt has no
   * ranges.
   */
  private static Boolean derbyByNumberRange(HuntEntity hunt, String number) {
    if (hunt.isStakesByEvenOdd()) {
      StakeType stake = hunt.stakeForNumber(DogEntity.numericValue(number));
      return stake == null ? null : stake != StakeType.ALL_AGE;
    }
    int[] range = hunt.getStakeRange();
    StakeType[] types = hunt.getStakeTypeRange();
    if (range == null || types == null || range.length < 4 || types.length < 4) {
      return null;
    }
    long value = DogEntity.numericValue(number);
    int index = value < range[1] ? 0 : value < range[2] ? 1 : value < range[3] ? 2 : 3;
    return types[index] != StakeType.ALL_AGE;
  }

  /**
   * Calculate the total points for a dog
   * 
   * @param dog Dog to calculate points for
   * @return total points
   */
  private double calculateTotalPoints(DogEntity dog) {
    return calculateTotalPoints(dog, huntRules());
  }

  /**
   * {@link #calculateTotalPoints(DogEntity)} under the settings of the hunt as
   * given, for a caller that adds up many dogs or has the hunt at hand.
   */
  private double calculateTotalPoints(DogEntity dog, HuntEntity rules) {
    // Added up in hundredths of a point, so two dogs with the same total always compare as equal.
    int hundredths = 0;
    for (DailyScore dailyScore : dog.getScores()) {
      int speedAndDrive = dailyScore.getDailyScore();
      dailyScoreRepository.save(dailyScore);
      hundredths += speedAndDrive * 100 + enduranceHundredths(speedAndDrive, rules.endurancePercent(dailyScore.getDay().getDay()));
    }
    // Hunting and trailing go on the total as the judges gave them; endurance is taken on
    // speed and drive only.
    hundredths += (int) categoryScoreRepository.sumPointsByDogNumber(dog.getNumber()) * 100;
    return hundredths / 100.0;
  }

  /**
   * The hunt whose settings the totals follow: the endurance percentage of each
   * day. Without a hunt, one with the usual settings.
   */
  private HuntEntity huntRules() {
    return huntRepository.findAll().stream().findFirst().orElseGet(HuntEntity::new);
  }

  /**
   * Work a dog's total out again from everything it has been given and store
   * it. Called whenever something that counts in the total changes outside a
   * cross: a hunting or trailing score, or the points of a cross that was
   * re-scored.
   *
   * @param dog the dog, as loaded in this transaction
   */
  public void refreshPoints(DogEntity dog) {
    dog.setPoints(calculateTotalPoints(dog));
    dogRepository.save(dog);
  }

  /**
   * Work the total of every dog out again under the settings of the hunt as
   * given. Called when a setting changes that the totals are worked out from:
   * the endurance percentage of a day. Crosses and daily scores stay as they
   * are; only the sums change.
   *
   * @param rules the hunt with the settings to follow
   */
  public void refreshAllPoints(HuntEntity rules) {
    for (DogEntity dog : dogRepository.findAll()) {
      dog.setPoints(calculateTotalPoints(dog, rules));
      dogRepository.save(dog);
    }
  }

  /**
   * What scoring the times of the crosses as the given hunt does would change
   * in the days already scored. Nothing is changed.
   *
   * @param rules the hunt with the time scoring to follow: blocks or
   *              intervals, and the minutes
   * @return the days of dogs that hold crosses, and the ones whose speed and
   *         drive would come out different
   */
  public TimeScoringChange previewTimeScoring(HuntEntity rules) {
    return scoreTimes(rules, false);
  }

  /**
   * Score every day of every dog again under the time scoring of the hunt as
   * given, and add the totals up again. Called when the hunt goes from blocks
   * to intervals or back, or takes other minutes. The crosses keep the points
   * they were entered with; what changes is which of them count.
   *
   * @param rules the hunt with the time scoring to follow
   * @return what changed
   */
  public TimeScoringChange rescoreTimes(HuntEntity rules) {
    TimeScoringChange change = scoreTimes(rules, true);
    refreshAllPoints(rules);
    return change;
  }

  private TimeScoringChange scoreTimes(HuntEntity rules, boolean write) {
    int minutes = rules.getHuntInterval();
    boolean byIntervals = rules.isIntervalScoring();
    int dogDays = 0;
    List<TimeScoringChange.DayChange> changes = new ArrayList<>();
    for (DogEntity dog : dogRepository.findAll()) {
      for (DailyScore dailyScore : dog.getScores()) {
        if (dailyScore.getScores().isEmpty()) {
          continue;
        }
        dogDays++;
        LocalTime startTime = dailyScore.getDay().getStartTime();
        int before = dailyScore.getDailyScore();
        int after = dailyScore.speedAndDriveUnder(startTime, minutes, byIntervals);
        if (write) {
          dailyScore.rebucket(startTime, minutes, byIntervals);
          dailyScoreRepository.save(dailyScore);
        }
        if (before != after) {
          changes.add(new TimeScoringChange.DayChange(dog.getNumber(), dog.getName(), dailyScore.getDay().getDay(), before, after));
        }
      }
    }
    changes.sort(Comparator.comparingInt(TimeScoringChange.DayChange::day)
        .thenComparing(TimeScoringChange.DayChange::dogNumber, DogEntity.NUMBER_ORDER));
    return new TimeScoringChange(dogDays, List.copyOf(changes));
  }

  /** {@link #refreshPoints(DogEntity)} for a dog known by its number; nothing happens when it is not registered. */
  public void refreshPoints(String dogNumber) {
    if (dogNumber != null) {
      dogRepository.findById(dogNumber).ifPresent(this::refreshPoints);
    }
  }

  /**
   * Endurance points for one day: a percentage of the day's speed and drive,
   * exactly. The percentage is the hunt's for that day
   * ({@link HuntEntity#endurancePercent(int)}): 10 on day 1 and 20 on day 2,
   * and on days 3 and 4 what the hunt sets, normally 30 and 40. Nothing is
   * rounded: 455 at 10 percent earns 45.5, and 35 at 25 percent earns 8.75.
   *
   * @param speedAndDrive counted points of the day
   * @param percent       the endurance percentage of the day
   * @return endurance points
   */
  public static double endurance(int speedAndDrive, int percent) {
    return enduranceHundredths(speedAndDrive, percent) / 100.0;
  }

  /**
   * {@link #endurance} in hundredths of a point, a whole number. Totals are
   * added up in hundredths and divided once, so the daily sheets and the overall
   * total always agree and equal totals are exactly equal.
   */
  public static int enduranceHundredths(int speedAndDrive, int percent) {
    return speedAndDrive * percent;
  }

  /**
   * Hundredths of a point as the number that is sent and printed: a whole
   * number when there is no fraction (146), otherwise a decimal (45.5, 8.75).
   */
  public static Number pointsFromHundredths(int hundredths) {
    // Not a conditional expression: that would turn the whole number into a decimal as well.
    if (hundredths % 100 == 0) {
      return Integer.valueOf(hundredths / 100);
    }
    return Double.valueOf(hundredths / 100.0);
  }

  /** A stored total as the number that is sent and printed (38 rather than 38.0). */
  public static Number pointsNumber(double total) {
    return pointsFromHundredths((int) Math.round(total * 100));
  }

  /**
   * Get a dog by number
   * 
   * @param number Number of dog
   * @throws TrackHoundsAPIException if dog does not exist
   * @return Dog with the specified number
   */
  public DogEntity getDogByNumber(int number) {
    return getDogByNumber(String.valueOf(number));
  }

  public DogEntity getDogByNumber(String number) {
    return dogRepository.findById(number)
        .orElseThrow(() -> new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, "Dog does not exist.",
            Map.of("number", "Dog does not exist with this number.")));
  }

  /**
   * Clear all dogs and days
   */
  public void clear() {
    dogRepository.deleteAll();
    daysRepository.deleteAll();
    scoreRepository.deleteAll();
    scratchRepository.deleteAll();
    crossRepository.deleteAll();
    awardRepository.deleteAll();
    categoryScoreRepository.deleteAll();
    unregisteredDogRepository.deleteAll();
  }

  /** {@code 06:05}, {@code 6:05} or {@code 06:05:00}. */
  private static final Pattern TIME_WITH_COLON = Pattern.compile("(\\d{1,2}):(\\d{2})(?::(\\d{2}))?");
  /** {@code 0605} or {@code 605}: the last two digits are the minutes. */
  private static final Pattern TIME_DIGITS = Pattern.compile("(\\d{1,2})(\\d{2})");

  /**
   * Read a time the way operators type it: with a colon ({@code 06:05},
   * {@code 6:05}, {@code 06:05:00}) or as digits only ({@code 0605},
   * {@code 605}, {@code 1300}).
   *
   * @param text what was typed
   * @return the time
   * @throws IllegalArgumentException if the text is not a time of day
   */
  public static LocalTime parseTime(String text) {
    String value = text == null ? "" : text.trim();
    Matcher colon = TIME_WITH_COLON.matcher(value);
    Matcher digits = TIME_DIGITS.matcher(value);
    try {
      if (colon.matches()) {
        return LocalTime.of(Integer.parseInt(colon.group(1)), Integer.parseInt(colon.group(2)),
            colon.group(3) == null ? 0 : Integer.parseInt(colon.group(3)));
      }
      if (digits.matches()) {
        return LocalTime.of(Integer.parseInt(digits.group(1)), Integer.parseInt(digits.group(2)));
      }
    } catch (java.time.DateTimeException e) {
      throw new IllegalArgumentException("Not a time of day: " + value, e);
    }
    throw new IllegalArgumentException("Not a time of day: " + value);
  }

  /** The times of a submitted cross once it has passed every check. */
  private record CheckedCross(LocalTime startTime, LocalTime crossTime) {
  }

  /**
   * Create a score
   *
   * @param score Score to create
   * @throws TrackHoundsAPIException if judge does not exist, dog does not exist,
   *                                 scores
   *                                 and dog numbers do not match, scores are
   *                                 negative,
   *                                 start time is empty, cross time is empty,
   *                                 cross time is before
   *                                 start time.
   */
  public void createScore(ScoreDto score) {
    CheckedCross checked = checkCross(score);
    CrossEntity cross = crossRepository.save(new CrossEntity(score.getDay(), checked.crossTime(), score.getJudge()));
    writeScores(cross, score, checked);
    writeUnregistered(cross, score);
  }

  /**
   * Check a submitted cross without changing anything.
   *
   * @param score the cross as entered
   * @return the start time of the day and the cross time
   * @throws TrackHoundsAPIException with one message per field that is wrong
   */
  private CheckedCross checkCross(ScoreDto score) {
    Map<String, String> errs = new HashMap<>();
    if (judgeRepository.findById(score.getJudge()).isEmpty())
      errs.put("judge", "Judge does not exist.");
    String[] dogNumbers = score.getDogNumbers() == null ? new String[0] : score.getDogNumbers();
    int[] points = score.getScores() == null ? new int[0] : score.getScores();
    String[] unregistered = score.getUnregisteredNumbers() == null ? new String[0] : score.getUnregisteredNumbers();
    int[] unregisteredPlaces = score.getUnregisteredPositions() == null ? new int[0] : score.getUnregisteredPositions();
    // A cross needs a dog: one that is scored, or at least a number that was skipped because it is
    // not registered (the judge's card had nothing else on it).
    if (dogNumbers.length == 0 && unregistered.length == 0)
      errs.put("dogNumbers", "Dog numbers cannot be empty.");
    if (points.length == 0 && unregistered.length == 0)
      errs.put("scores", "Scores cannot be empty.");
    if (dogNumbers.length != points.length)
      errs.put("scores", "Scores and dog numbers do not match.");
    if (unregistered.length != unregisteredPlaces.length)
      errs.put("unregistered", "Every dog that is not registered needs its place in the cross.");
    for (int i = 0; i < points.length; i++) {
      if (points[i] < 0)
        errs.put(String.format("scores%d", i), "Score cannot be negative.");
    }
    // Every dog in a cross must be registered and listed once; a silently dropped
    // dog is a lost score nobody notices until the standings are wrong.
    Set<String> seen = new HashSet<>();
    for (int i = 0; i < dogNumbers.length; i++) {
      if (dogNumbers[i] != null)
        dogNumbers[i] = dogNumbers[i].trim();
      if (!DogEntity.isValidNumber(dogNumbers[i]))
        errs.put(String.format("dogNumbers%d", i), "Dog numbers are digits only.");
      else if (!seen.add(dogNumbers[i]))
        errs.put(String.format("dogNumbers%d", i), String.format("Dog %s is listed twice in this cross.", dogNumbers[i]));
      else if (!dogRepository.existsById(dogNumbers[i]))
        errs.put(String.format("dogNumbers%d", i), String.format("Dog %s is not registered in this hunt.", dogNumbers[i]));
    }
    // The numbers that were skipped are kept with the cross for the judge. They are numbers like
    // any other, appear once in the cross, and are really not registered: a registered dog is
    // scored, not set aside.
    for (int i = 0; i < unregistered.length; i++) {
      if (unregistered[i] != null)
        unregistered[i] = unregistered[i].trim();
      String key = String.format("unregistered%d", i);
      if (!DogEntity.isValidNumber(unregistered[i]))
        errs.put(key, "Dog numbers are digits only.");
      else if (!seen.add(unregistered[i]))
        errs.put(key, String.format("Dog %s is listed twice in this cross.", unregistered[i]));
      else if (dogRepository.existsById(unregistered[i]))
        errs.put(key, String.format("Dog %s is registered in this hunt: give it its place in the cross instead of skipping it.", unregistered[i]));
    }

    // The day's start time is set by its first cross and is authoritative afterwards:
    // every bucket of the day is measured from it.
    Optional<Days> existingDay = daysRepository.findById(score.getDay());
    LocalTime startTime = existingDay.map(Days::getStartTime).orElse(null);
    if (startTime == null) {
      if (score.getStartTime() == null || score.getStartTime().isBlank()) {
        errs.put("startTime", "Start time cannot be empty.");
      } else {
        try {
          startTime = parseTime(score.getStartTime());
        } catch (Exception e) {
          errs.put("startTime", "Invalid start time. Enter it as 0600 or 06:00.");
        }
      }
    }
    LocalTime crossTime = null;
    if (score.getCrossTime() == null || score.getCrossTime().isBlank()) {
      errs.put("crossTime", "Cross time cannot be empty.");
    } else {
      try {
        crossTime = parseTime(score.getCrossTime());
      } catch (Exception e) {
        errs.put("crossTime", "Invalid cross time. Enter it as 0600 or 06:00.");
      }
    }
    if (crossTime != null && startTime != null && crossTime.isBefore(startTime))
      errs.put("crossTime", String.format("Cross time cannot be before the day's start time (%s).", startTime));

    if (errs.size() > 0)
      throw new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, "Invalid Fields", errs);
    return new CheckedCross(startTime, crossTime);
  }

  /**
   * Store the dogs of a checked cross: one score per dog, in crossing order,
   * each added to the dog's day and counted or not by the hunt's time scoring.
   */
  private void writeScores(CrossEntity cross, ScoreDto score, CheckedCross checked) {
    LocalTime startTime = checked.startTime();
    Days day = daysRepository.findById(score.getDay()).orElse(new Days(score.getDay(), startTime));
    if (day.getStartTime() == null)
      day.setStartTime(startTime);
    day = daysRepository.save(day);
    // How the times are scored (blocks or intervals, and the minutes) is a property of the hunt,
    // not of the cross. The value sent with the cross is only used when no hunt exists (unit tests).
    List<HuntEntity> hunts = huntRepository.findAll();
    int scoringInterval = hunts.isEmpty() ? score.getInterval() : hunts.get(0).getHuntInterval();
    boolean byIntervals = !hunts.isEmpty() && hunts.get(0).isIntervalScoring();
    // A cross can hold nothing but a number that is not registered: then there is no dog to score.
    int scored = score.getDogNumbers() == null ? 0 : score.getDogNumbers().length;
    for (int i = 0; i < scored; i++) {
      Optional<DogEntity> dogRetrieval = dogRepository.findById(score.getDogNumbers()[i]);
      if (dogRetrieval.isEmpty())
        continue;
      DogEntity dog = dogRetrieval.get();
      // One DailyScore per dog and day, created on the dog's first cross of that day.
      DailyScore dailyScore = dog.dailyScoreFor(score.getDay()).orElse(null);
      if (dailyScore == null) {
        dailyScore = dailyScoreRepository.save(new DailyScore(day, dog));
        dog.getScores().add(dailyScore);
      }
      Score s = new Score(score.getScores()[i], checked.crossTime(), false, score.getJudge(), dog.getNumber(), day.getDay());
      s.setCrossId(cross.getId());
      s.setCrossPosition(i);
      s = scoreRepository.save(s);
      dailyScore.addScore(s, startTime, scoringInterval, byIntervals);
      scoreRepository.save(s);
      dailyScoreRepository.save(dailyScore);
      dog.setPoints(calculateTotalPoints(dog));
      dogRepository.save(dog);
    }
  }

  /**
   * Keep the numbers of a checked cross that are not registered, each at the
   * place it had in the crossing order, in place of the ones stored before.
   */
  private void writeUnregistered(CrossEntity cross, ScoreDto score) {
    unregisteredDogRepository.deleteAll(unregisteredDogRepository.findByCrossIdOrderByCrossPositionAscIdAsc(cross.getId()));
    String[] numbers = score.getUnregisteredNumbers() == null ? new String[0] : score.getUnregisteredNumbers();
    int[] places = score.getUnregisteredPositions() == null ? new int[0] : score.getUnregisteredPositions();
    int dogs = (score.getDogNumbers() == null ? 0 : score.getDogNumbers().length) + numbers.length;
    for (int i = 0; i < numbers.length; i++) {
      int place = Math.max(0, Math.min(places[i], dogs - 1));
      unregisteredDogRepository.save(new UnregisteredDog(cross.getId(), place, numbers[i]));
    }
  }

  /**
   * Every cross of the hunt with its dogs in crossing order, by day, then
   * cross time, then order of entry. Ids grow with the order of entry, so the
   * highest id is the cross entered last.
   *
   * @param day only this day, or null for every day
   * @return one row per cross: id, day, time, judge, and its scores
   */
  public List<Map<String, Object>> getCrosses(Integer day) {
    return getCrosses(day, null);
  }

  /**
   * The crosses of one day, of one judge, or of one judge on one day, in the
   * order of {@link #getCrosses(Integer)}. Only those crosses and their scores
   * are read, so asking for a day does not cost the whole hunt.
   *
   * @param day   only this day, or null for every day
   * @param judge only this judge, or null for every judge
   * @return one row per cross: id, day, time, judge, and its scores
   */
  public List<Map<String, Object>> getCrosses(Integer day, Integer judge) {
    List<CrossEntity> crosses;
    if (day != null && judge != null)
      crosses = crossRepository.findByDayAndJudgeNumberOrderByTimeAscIdAsc(day, judge);
    else if (day != null)
      crosses = crossRepository.findByDayOrderByTimeAscIdAsc(day);
    else if (judge != null)
      crosses = crossRepository.findByJudgeNumberOrderByDayAscTimeAscIdAsc(judge);
    else
      crosses = crossRepository.findAllByOrderByDayAscTimeAscIdAsc();
    return describeCrosses(crosses, day == null && judge == null);
  }

  /**
   * The crosses entered last, newest first, whatever their day or cross time:
   * what the score entry page shows under the form.
   *
   * @param limit how many, between 1 and {@value #MAX_RECENT_CROSSES}
   * @return one row per cross, the one entered last first
   */
  public List<Map<String, Object>> getRecentCrosses(int limit) {
    int count = Math.max(1, Math.min(limit, MAX_RECENT_CROSSES));
    return describeCrosses(crossRepository.findAllByOrderByIdDesc(PageRequest.of(0, count)), false);
  }

  /**
   * How many crosses each day has, for choosing a day before its crosses are
   * read.
   *
   * @return one row per day that has crosses, in day order: day, crosses
   */
  public List<Map<String, Object>> getCrossDays() {
    List<Map<String, Object>> days = new ArrayList<>();
    for (Object[] row : crossRepository.countPerDay()) {
      Map<String, Object> entry = new LinkedHashMap<>();
      entry.put("day", ((Number) row[0]).intValue());
      entry.put("crosses", ((Number) row[1]).longValue());
      days.add(entry);
    }
    return days;
  }

  /** The most crosses {@link #getRecentCrosses(int)} gives. */
  public static final int MAX_RECENT_CROSSES = 50;

  /** Cross ids per statement when scores are read by cross: well inside what SQLite takes. */
  private static final int CROSS_ID_BATCH = 500;

  /**
   * Turn crosses into rows with their dogs. Scores and dogs are read as plain
   * rows, not as entities: an entity brings every score of its dog with it.
   *
   * @param crosses    the crosses, in the order the rows are wanted
   * @param everyCross whether these are all the crosses of the hunt, so their
   *                   scores can be read in one go
   */
  private List<Map<String, Object>> describeCrosses(List<CrossEntity> crosses, boolean everyCross) {
    List<CrossScore> scores;
    if (everyCross) {
      scores = scoreRepository.findCrossScores();
    } else {
      scores = new ArrayList<>();
      List<Long> ids = crosses.stream().map(CrossEntity::getId).toList();
      for (int from = 0; from < ids.size(); from += CROSS_ID_BATCH)
        scores.addAll(scoreRepository.findCrossScoresIn(ids.subList(from, Math.min(ids.size(), from + CROSS_ID_BATCH))));
    }
    Map<Long, List<CrossScore>> scoresByCross = new HashMap<>();
    for (CrossScore score : scores)
      scoresByCross.computeIfAbsent(score.crossId(), id -> new ArrayList<>()).add(score);
    // The numbers that are not registered: a handful in a whole hunt.
    Map<Long, List<UnregisteredDog>> unregisteredByCross = new HashMap<>();
    if (unregisteredDogRepository.count() > 0) {
      List<UnregisteredDog> unregistered;
      if (everyCross) {
        unregistered = unregisteredDogRepository.findAll();
      } else {
        unregistered = new ArrayList<>();
        List<Long> ids = crosses.stream().map(CrossEntity::getId).toList();
        for (int from = 0; from < ids.size(); from += CROSS_ID_BATCH)
          unregistered.addAll(unregisteredDogRepository.findByCrossIdIn(ids.subList(from, Math.min(ids.size(), from + CROSS_ID_BATCH))));
      }
      for (UnregisteredDog dog : unregistered)
        unregisteredByCross.computeIfAbsent(dog.getCrossId(), id -> new ArrayList<>()).add(dog);
    }
    Map<String, DogSummary> dogs = new HashMap<>();
    for (DogSummary dog : dogRepository.findSummaries())
      dogs.put(dog.number(), dog);
    Map<Integer, JudgeEntity> judges = new HashMap<>();
    for (JudgeEntity judge : judgeRepository.findAll())
      judges.put(judge.getNumber(), judge);

    List<Map<String, Object>> rows = new ArrayList<>();
    for (CrossEntity cross : crosses)
      rows.add(describeCross(cross, scoresByCross.getOrDefault(cross.getId(), List.of()),
          unregisteredByCross.getOrDefault(cross.getId(), List.of()), dogs, judges));
    return rows;
  }

  /**
   * One cross with its dogs in crossing order.
   *
   * @param crossId id of the cross
   * @throws TrackHoundsAPIException if the cross does not exist
   */
  public Map<String, Object> getCross(Long crossId) {
    return describeCrosses(List.of(findCross(crossId)), false).get(0);
  }

  private CrossEntity findCross(Long crossId) {
    return crossRepository.findById(crossId == null ? -1L : crossId)
        .orElseThrow(() -> new TrackHoundsAPIException(HttpStatus.NOT_FOUND, "Cross does not exist.",
            Map.of("cross", "This cross no longer exists. It may have been deleted.")));
  }

  /**
   * A cross as a row: its scores in crossing order under {@code scores}, and
   * under {@code unregistered} the numbers that were skipped because they are
   * not registered. Both carry {@code position}, the place in the crossing
   * order counted from 1 over all of them, so the two lists read as one.
   */
  private static Map<String, Object> describeCross(CrossEntity cross, List<CrossScore> scores, List<UnregisteredDog> unregistered,
      Map<String, DogSummary> dogs, Map<Integer, JudgeEntity> judges) {
    JudgeEntity judge = judges.get(cross.getJudgeNumber());
    Map<String, Object> row = new LinkedHashMap<>();
    row.put("id", cross.getId());
    row.put("day", cross.getDay());
    row.put("time", cross.getTime());
    row.put("judgeNumber", cross.getJudgeNumber());
    row.put("judgeName", judge == null ? null : judge.getName());
    List<CrossScore> ordered = new ArrayList<>(scores);
    ordered.sort(Comparator.comparingInt(CrossScore::crossPosition).thenComparing(CrossScore::id));
    // The crossing order: the scored dogs in their order, and each number that is not registered
    // put back at the place it had among all of them.
    List<Object> crossingOrder = new ArrayList<>(ordered);
    List<UnregisteredDog> skipped = new ArrayList<>(unregistered);
    skipped.sort(Comparator.comparingInt(UnregisteredDog::getCrossPosition).thenComparing(UnregisteredDog::getId));
    int after = 0;
    for (UnregisteredDog dog : skipped) {
      int at = Math.min(Math.max(dog.getCrossPosition(), after), crossingOrder.size());
      crossingOrder.add(at, dog);
      after = at + 1;
    }
    List<Map<String, Object>> entries = new ArrayList<>();
    List<Map<String, Object>> notRegistered = new ArrayList<>();
    for (int place = 0; place < crossingOrder.size(); place++) {
      if (crossingOrder.get(place) instanceof UnregisteredDog unknown) {
        // It may have been registered since: then it is a dog of the hunt that still has no
        // score from this cross.
        DogSummary dog = dogs.get(unknown.getDogNumber());
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("id", unknown.getId());
        entry.put("position", place + 1);
        entry.put("dogNumber", unknown.getDogNumber());
        entry.put("registered", dog != null);
        entry.put("dogName", dog == null ? null : dog.name());
        entry.put("stake", dog == null ? null : dog.stake());
        notRegistered.add(entry);
        continue;
      }
      CrossScore score = (CrossScore) crossingOrder.get(place);
      DogSummary dog = dogs.get(score.dogNumber());
      Map<String, Object> entry = new LinkedHashMap<>();
      entry.put("id", score.id());
      entry.put("position", place + 1);
      entry.put("dogNumber", score.dogNumber());
      // Whether the number is a dog of the hunt: its name cannot say so, a dog may have none.
      entry.put("registered", dog != null);
      entry.put("dogName", dog == null ? null : dog.name());
      entry.put("stake", dog == null ? null : dog.stake());
      entry.put("scratched", dog != null && dog.scratched());
      entry.put("points", score.points());
      entry.put("counted", score.counted());
      entry.put("interval", score.timeBucket() + 1);
      entries.add(entry);
    }
    row.put("scores", entries);
    row.put("unregistered", notRegistered);
    return row;
  }

  /**
   * Every dog number that was skipped in a cross because it is not registered,
   * judge by judge: what the judges are asked about. A number that has been
   * registered since is still listed, marked as registered, until its cross is
   * corrected: the dog has no score from that cross yet.
   *
   * @return one row per number, by judge, then day, cross time and place in
   *         the cross: id, crossId, day, time, judgeNumber, judgeName,
   *         dogNumber, position (from 1), dogsInCross, crossDogs (every dog of
   *         the cross in crossing order, the skipped ones in brackets),
   *         registered, dogName
   */
  @SuppressWarnings("unchecked")
  public List<Map<String, Object>> getUnregisteredDogs() {
    List<Long> crossIds = unregisteredDogRepository.findAll().stream().map(UnregisteredDog::getCrossId).distinct().toList();
    if (crossIds.isEmpty()) {
      return List.of();
    }
    List<CrossEntity> crosses = new ArrayList<>();
    for (int from = 0; from < crossIds.size(); from += CROSS_ID_BATCH)
      crosses.addAll(crossRepository.findAllById(crossIds.subList(from, Math.min(crossIds.size(), from + CROSS_ID_BATCH))));
    crosses.sort(Comparator.comparingInt(CrossEntity::getJudgeNumber).thenComparingInt(CrossEntity::getDay)
        .thenComparing(CrossEntity::getTime, Comparator.nullsLast(Comparator.naturalOrder())).thenComparing(CrossEntity::getId));
    List<Map<String, Object>> rows = new ArrayList<>();
    for (Map<String, Object> cross : describeCrosses(crosses, false)) {
      List<Map<String, Object>> scores = (List<Map<String, Object>>) cross.get("scores");
      List<Map<String, Object>> unregistered = (List<Map<String, Object>>) cross.get("unregistered");
      String[] line = new String[scores.size() + unregistered.size()];
      for (Map<String, Object> score : scores)
        line[(Integer) score.get("position") - 1] = String.valueOf(score.get("dogNumber"));
      for (Map<String, Object> unknown : unregistered)
        line[(Integer) unknown.get("position") - 1] = "[" + unknown.get("dogNumber") + "]";
      for (Map<String, Object> unknown : unregistered) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", unknown.get("id"));
        row.put("crossId", cross.get("id"));
        row.put("day", cross.get("day"));
        row.put("time", cross.get("time"));
        row.put("judgeNumber", cross.get("judgeNumber"));
        row.put("judgeName", cross.get("judgeName"));
        row.put("dogNumber", unknown.get("dogNumber"));
        row.put("position", unknown.get("position"));
        row.put("dogsInCross", line.length);
        row.put("crossDogs", String.join(", ", line));
        row.put("registered", unknown.get("registered"));
        row.put("dogName", unknown.get("dogName"));
        rows.add(row);
      }
    }
    return rows;
  }

  /**
   * Replace a cross with corrected values: its day, time, judge, dogs and
   * points. The old scores are removed and the corrected ones stored under the
   * same cross, so the cross keeps its id and its place in the order of entry;
   * every affected dog's points are recalculated. Nothing changes when the
   * corrected values are refused.
   *
   * @param crossId id of the cross to correct
   * @param score   the corrected cross
   * @return the cross as stored
   * @throws TrackHoundsAPIException if the cross does not exist or a field is
   *                                 wrong (the same checks as a new cross)
   */
  public Map<String, Object> updateCross(Long crossId, ScoreDto score) {
    CrossEntity cross = findCross(crossId);
    CheckedCross checked = checkCross(score);
    for (Score old : scoreRepository.findByCrossIdOrderByCrossPositionAscIdAsc(crossId)) {
      removeFromItsDay(old);
    }
    cross.setDay(score.getDay());
    cross.setTime(checked.crossTime());
    cross.setJudgeNumber(score.getJudge());
    crossRepository.save(cross);
    writeScores(cross, score, checked);
    writeUnregistered(cross, score);
    return getCross(crossId);
  }

  /**
   * Delete a cross with every score in it; the dogs' points are recalculated.
   *
   * @param crossId id of the cross
   * @throws TrackHoundsAPIException if the cross does not exist
   */
  public void deleteCross(Long crossId) {
    CrossEntity cross = findCross(crossId);
    for (Score score : scoreRepository.findByCrossIdOrderByCrossPositionAscIdAsc(crossId)) {
      removeFromItsDay(score);
    }
    unregisteredDogRepository.deleteAll(unregisteredDogRepository.findByCrossIdOrderByCrossPositionAscIdAsc(crossId));
    crossRepository.delete(cross);
  }

  /** Take one score out of its dog's day and bring the dog's points up to date. */
  private void removeFromItsDay(Score score) {
    DailyScore dailyScore = score.getDailyScore();
    if (dailyScore == null) {
      scoreRepository.delete(score);
      return;
    }
    dailyScore.removeScore(score);
    dailyScoreRepository.save(dailyScore);
    DogEntity dog = dailyScore.getDog();
    if (dog != null) {
      dog.setPoints(calculateTotalPoints(dog));
      dogRepository.save(dog);
    }
  }

  /**
   * Remove a score
   * 
   * @param dogNumber Dog number
   * @param scoreId   Score ID
   * @throws TrackHoundsAPIException if dog or score does not exist
   * @throws TrackHoundsAPIException if score does not exist for dog
   */
  public void removeScore(int dogNumber, Long scoreId) {
    removeScore(String.valueOf(dogNumber), scoreId);
  }

  public void removeScore(String dogNumber, Long scoreId) {
    DogEntity dog = dogRepository.findById(dogNumber)
        .orElseThrow(() -> new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, "Dog does not exist.",
            Map.of("number", "Dog does not exist with this number.")));

    Score score = scoreRepository.findById(scoreId)
        .orElseThrow(() -> new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, "Score does not exist.",
            Map.of("scoreId", "Score does not exist with this ID.")));

    DailyScore dailyScore = dog.getScores().stream()
        .filter(ds -> ds.getScores().contains(score))
        .findFirst()
        .orElseThrow(() -> new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, "DailyScore does not exist.",
            Map.of("dailyScore", "DailyScore does not exist for this score.")));

    dailyScore.removeScore(score);
    dailyScoreRepository.save(dailyScore);
    dog.setPoints(calculateTotalPoints(dog));
    dogRepository.save(dog);
    // A cross whose last dog was removed is gone too.
    Long crossId = score.getCrossId();
    if (crossId != null) {
      entityManager.flush();
      if (scoreRepository.countByCrossId(crossId) == 0 && unregisteredDogRepository.countByCrossId(crossId) == 0)
        crossRepository.findById(crossId).ifPresent(crossRepository::delete);
    }
  }

  /**
   * Get the start time for a day
   * 
   * @param day Day number
   * @throws TrackHoundsAPIException if day does not exist
   * @return Start time
   */
  public LocalTime getStartTime(int day) {
    return daysRepository.findById(day).orElseThrow(() -> new TrackHoundsAPIException(HttpStatus.BAD_REQUEST,
        "Day does not exist.", Map.of("day", "Day does not exist."))).getStartTime();
  }

  /**
   * Correct a day's start time after crosses have been entered. Every cross of
   * that day is sorted into blocks again from the new time and the dogs'
   * points are recalculated. In a hunt scored by intervals the start time does
   * not decide which crosses count, so only the time itself changes.
   *
   * @param day       hunt day
   * @param startTime new start time
   * @throws TrackHoundsAPIException if the day has not started or a cross of
   *                                 that day is earlier than the new start time
   */
  public void changeStartTime(int day, LocalTime startTime) {
    Days days = daysRepository.findById(day).orElseThrow(() -> new TrackHoundsAPIException(HttpStatus.BAD_REQUEST,
        "Day has not started.", Map.of("day", "No cross has been entered for this day yet.")));
    if (startTime == null)
      throw new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, "Invalid Fields", Map.of("startTime", "Start time cannot be empty."));
    List<Score> scores = scoreRepository.findByDayOrderByTimeAsc(day);
    if (!scores.isEmpty() && scores.get(0).getTime().isBefore(startTime)) {
      throw new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, "Invalid Fields", Map.of("startTime",
          String.format("The first cross of day %d was at %s; the start time cannot be later than that.", day,
              scores.get(0).getTime())));
    }
    days.setStartTime(startTime);
    daysRepository.save(days);
    List<HuntEntity> hunts = huntRepository.findAll();
    int scoringInterval = hunts.isEmpty() ? 0 : hunts.get(0).getHuntInterval();
    // By intervals the start time decides nothing: the same crosses count as before.
    boolean byIntervals = !hunts.isEmpty() && hunts.get(0).isIntervalScoring();
    for (DailyScore dailyScore : dailyScoreRepository.findAllByDayDay(day)) {
      dailyScore.rebucket(startTime, scoringInterval, byIntervals);
      dailyScoreRepository.save(dailyScore);
      DogEntity dog = dailyScore.getDog();
      if (dog != null) {
        dog.setPoints(calculateTotalPoints(dog));
        dogRepository.save(dog);
      }
    }
  }

  /**
   * Scratch a dog
   * 
   * @param dogNumber Dog number
   * @throws TrackHoundsAPIException if dog does not exist
   */
  public void scratchDog(Scratch scratch) {
    Map<String, String> errs = new HashMap<>();
    if (scratch.getReason() == null || scratch.getReason().isEmpty())
      errs.put("reason", "Reason cannot be empty.");
    if (scratch.getTime() == null)
      errs.put("time", "Time cannot be empty.");
    int dayCount = huntRepository.findAll().stream().findFirst().map(HuntEntity::getHuntDays).orElse(4);
    if (scratch.getDay() < 1 || scratch.getDay() > dayCount)
      errs.put("day", String.format("Day must be between 1 and %d.", dayCount));
    Optional<DogEntity> dogRetrieval = dogRepository.findById(scratch.getDogNumber());
    if (dogRetrieval.isEmpty())
      errs.put("dogNumber", "Dog does not exist.");
    Optional<JudgeEntity> judgeRetrieval = judgeRepository.findById(scratch.getJudgeNumber());
    if (judgeRetrieval.isEmpty())
      errs.put("judgeNumber", "Judge does not exist.");
    if (errs.size() > 0)
      throw new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, "Invalid Fields", errs);
    DogEntity dog = dogRetrieval.get();
    dog.setScratched(true);
    scratch.setDogName(dog.getName());
    scratchRepository.save(scratch);
    dogRepository.save(dog);
  }

  /**
   * Get all scratches
   * 
   * @return List of scratches
   */
  public List<Scratch> getScratches() {
    return scratchRepository.findAll();
  }

  /**
   * Delete a scratch
   * 
   * @param id ID of scratch
   */
  public void deleteScratch(Long id) {
    Optional<Scratch> scratch = scratchRepository.findById(id);
    if (scratch.isEmpty())
      return;
    String dogNumber = scratch.get().getDogNumber();
    scratchRepository.delete(scratch.get());
    boolean stillScratched = scratchRepository.findAll().stream().anyMatch(s -> dogNumber != null && dogNumber.equals(s.getDogNumber()));
    if (!stillScratched) {
      dogRepository.findById(dogNumber).ifPresent(dog -> {
        dog.setScratched(false);
        dogRepository.save(dog);
      });
    }
  }

  /**
   * The dogs that crossed on a day with what they earned on it: speed and
   * drive ({@code totalPoints}, what the day is ranked by), endurance, hunting,
   * trailing and the day's total of all four.
   *
   * @param day The day number (1-4)
   * @return one row per dog that has a cross on that day
   */
  public List<Map<String, Object>> getDogScoresByDay(int day) {
    List<DogEntity> allDogs = dogRepository.findAll();
    List<Map<String, Object>> dogScores = new ArrayList<>();
    Map<String, CategoryPoints> categoryPoints = CategoryPoints.byDog(categoryScoreRepository.findAll());
    int endurancePercent = huntRules().endurancePercent(day);

    for (DogEntity dog : allDogs) {
      Optional<DailyScore> forDay = dog.dailyScoreFor(day);
      // A day whose crosses were all deleted or moved away is not a scored day.
      if (forDay.isEmpty() || forDay.get().getScores().isEmpty()) {
        continue;
      }
      DailyScore dailyScore = forDay.get();

      Map<String, Object> dogScore = new HashMap<>();
      dogScore.put("dogNumber", dog.getNumber());
      dogScore.put("dogName", dog.getName());
      dogScore.put("scratched", dog.isScratched());
      dogScore.put("oneDayOption", dog.isOneDayOption());
      dogScore.put("owner", dog.getOwner());
      dogScore.put("sire", dog.getSire()); // Add sire
      dogScore.put("dam", dog.getDam()); // Add dam
      dogScore.put("stake", dog.getStake());
      dogScore.put("totalPoints", dailyScore.getDailyScore());
      int enduranceHundredths = enduranceHundredths(dailyScore.getDailyScore(), endurancePercent);
      dogScore.put("endurance", pointsFromHundredths(enduranceHundredths));
      // The day is ranked by speed and drive; its total is everything the dog earned that day.
      CategoryPoints extra = categoryPoints.getOrDefault(dog.getNumber(), CategoryPoints.NONE);
      dogScore.put("hunting", extra.hunting(day));
      dogScore.put("trailing", extra.trailing(day));
      dogScore.put("dayTotal", pointsFromHundredths((dailyScore.getDailyScore() + extra.day(day)) * 100 + enduranceHundredths));
      // The dog's last crossing of the day, counted or not: what breaks a tie.
      dogScore.put("lastScore", dailyScore.getLastCross());
      dogScore.put("lastScorePoints", dailyScore.getAssociatedPoints());
      dogScores.add(dogScore);
    }

    return dogScores;
  }

  /**
   * The order of every standings list. More points first. Dogs with the same
   * points are placed by their last crossing, counted or not: the dog that was
   * still crossing later wins the tie (the later day, then the later time of
   * day). If the tied dogs were in that same last crossing, the dog that
   * crossed ahead in it (more points from it) is placed higher; if even that is
   * equal, the lower dog number is listed first so the order never changes
   * from one print to the next. A dog that never crossed comes after every dog
   * that did.
   * <p>
   * Rows carry {@code totalPoints}, {@code lastScore} (time of the last
   * crossing), {@code lastScorePoints} and {@code dogNumber}; rows of a
   * whole-hunt ranking also carry {@code lastScoreDay}, rows of one day do not
   * need it.
   */
  public static final Comparator<Map<String, Object>> RANKING = (d1, d2) -> {
    int byPoints = Double.compare(numberOf(d2.get("totalPoints")), numberOf(d1.get("totalPoints")));
    if (byPoints != 0) {
      return byPoints;
    }
    int byDay = Integer.compare(intOf(d2.get("lastScoreDay")), intOf(d1.get("lastScoreDay")));
    if (byDay != 0) {
      return byDay;
    }
    LocalTime time1 = (LocalTime) d1.get("lastScore");
    LocalTime time2 = (LocalTime) d2.get("lastScore");
    if (time1 == null || time2 == null) {
      if (time1 != null) {
        return -1;
      }
      if (time2 != null) {
        return 1;
      }
    } else {
      int byTime = time2.compareTo(time1);
      if (byTime != 0) {
        return byTime;
      }
    }
    int byPlaceInThatCrossing = Integer.compare(intOf(d2.get("lastScorePoints")), intOf(d1.get("lastScorePoints")));
    if (byPlaceInThatCrossing != 0) {
      return byPlaceInThatCrossing;
    }
    return DogEntity.NUMBER_ORDER.compare(String.valueOf(d1.get("dogNumber")), String.valueOf(d2.get("dogNumber")));
  };

  private static int intOf(Object value) {
    return value instanceof Integer ? (Integer) value : 0;
  }

  /** Points as sent in a row: whole or with a fraction. Both come from hundredths, so equal totals compare as equal. */
  private static double numberOf(Object value) {
    return value instanceof Number ? ((Number) value).doubleValue() : 0;
  }

  /**
   * The dogs scored on one day, ranked by the day's speed and drive
   * ({@link #RANKING}).
   *
   * @param day   hunt day
   * @param stake only dogs of this stake, or null for every dog
   * @param limit at most this many dogs
   * @return the ranking; empty without a hunt or before the day has started
   */
  private List<Map<String, Object>> rankDay(int day, StakeType stake, int limit) {
    if (huntRepository.count() == 0 || daysRepository.findById(day).map(Days::getStartTime).isEmpty()) {
      return List.of();
    }
    return getDogScoresByDay(day).stream()
        .filter(dogScore -> stake == null || stake.equals(dogScore.get("stake")))
        .sorted(RANKING)
        .limit(limit)
        .collect(Collectors.toList());
  }

  /**
   * Every dog ranked by its points over the whole hunt ({@link #RANKING}). A
   * scratched dog is out of the final standings: it is listed with 0 points
   * (after every dog that has points) and carries {@code earnedPoints}, what it
   * had scored before the scratch.
   *
   * @param stake only dogs of this stake, or null for every dog
   * @param limit at most this many dogs
   * @return the ranking; empty without a hunt
   */
  private List<Map<String, Object>> rankOverall(StakeType stake, int limit) {
    if (huntRepository.count() == 0) {
      return List.of();
    }
    List<Map<String, Object>> dogScores = new ArrayList<>();
    for (DogEntity dog : dogRepository.findAll()) {
      if (stake != null && dog.getStake() != stake) {
        continue;
      }
      Map<String, Object> dogScore = new HashMap<>();
      dogScore.put("dogNumber", dog.getNumber());
      dogScore.put("dogName", dog.getName());
      dogScore.put("scratched", dog.isScratched());
      dogScore.put("oneDayOption", dog.isOneDayOption());
      dogScore.put("sire", dog.getSire());
      dogScore.put("dam", dog.getDam());
      dogScore.put("owner", dog.getOwner());
      dogScore.put("stake", dog.getStake());
      // The earned points are maintained whenever the dog's scores change; a scratch zeroes the standing.
      dogScore.put("totalPoints", pointsNumber(dog.standingPoints()));
      dogScore.put("earnedPoints", pointsNumber(dog.getPoints()));

      // The dog's last crossing of the hunt: the last crossing of the latest day it crossed on.
      // A day left without crossings (its crosses were deleted or moved) is not a day it crossed on.
      DailyScore lastDay = null;
      if (dog.getScores() != null) {
        for (DailyScore dailyScore : dog.getScores()) {
          dogScore.put("sdScore" + dailyScore.getDay().getDay(), dailyScore.getDailyScore());
          if (dailyScore.getScores().isEmpty() || dailyScore.getLastCross() == null) {
            continue;
          }
          if (lastDay == null || dailyScore.getDay().getDay() > lastDay.getDay().getDay()) {
            lastDay = dailyScore;
          }
        }
      }
      dogScore.put("lastScore", lastDay == null ? null : lastDay.getLastCross());
      dogScore.put("lastScoreDay", lastDay == null ? 0 : lastDay.getDay().getDay());
      dogScore.put("lastScorePoints", lastDay == null ? 0 : lastDay.getAssociatedPoints());
      dogScore.put("startTime", lastDay == null ? null : lastDay.getDay().getStartTime());
      dogScores.add(dogScore);
    }
    return dogScores.stream().sorted(RANKING).limit(limit).collect(Collectors.toList());
  }

  /**
   * Get the top highest scoring dogs for a specific day
   *
   * @param day   The day number (1-4)
   * @param limit The maximum number of dogs to return
   * @return List of top dogs with their scores
   */
  public List<Map<String, Object>> getTopScoringDogsByDay(int day, int limit) {
    return rankDay(day, null, limit);
  }

  /**
   * Get the top 10 highest scoring dogs for a specific day
   *
   * @param day The day number (1-4)
   * @return List of top 10 dogs with their scores
   */
  public List<Map<String, Object>> getTop10ScoringDogsByDay(int day) {
    return getTopScoringDogsByDay(day, 10);
  }

  /**
   * Get the top 10 highest scoring dogs overall (across all days)
   *
   * @return List of top 10 dogs with their total scores
   */
  public List<Map<String, Object>> getTop10ScoringDogsOverall() {
    return getTopScoringDogsOverall(10);
  }

  /**
   * Get the top scoring dogs overall (across all days) with a customizable limit
   *
   * @param limit The maximum number of dogs to return
   * @return List of top scoring dogs limited to the specified count
   */
  public List<Map<String, Object>> getTopScoringDogsOverall(int limit) {
    return rankOverall(null, limit);
  }

  /**
   * Get the top scoring dogs of a specific stake type with a limit
   *
   * @param stakeType The stake type to filter by (ALL_AGE or DERBY)
   * @param limit     The maximum number of dogs to return
   * @return List of top scoring dogs of the specified stake type
   */
  public List<Map<String, Object>> getTopScoringDogsByStakeType(StakeType stakeType, int limit) {
    return rankOverall(stakeType, limit);
  }

  /**
   * Get the top 10 highest scoring dogs of a specific stake type
   *
   * @param stakeType The stake type to filter by (ALL_AGE or DERBY)
   * @return List of top 10 dogs with their scores of the specified stake type
   */
  public List<Map<String, Object>> getTop10ScoringDogsByStakeType(StakeType stakeType) {
    return getTopScoringDogsByStakeType(stakeType, 10);
  }

  /**
   * Get the top scoring dogs of a specific stake type for a specific day with a
   * limit
   *
   * @param day       The day number (1-4)
   * @param stakeType The stake type to filter by (ALL_AGE or DERBY)
   * @param limit     The maximum number of dogs to return
   * @return List of top scoring dogs for the specified day and stake type
   */
  public List<Map<String, Object>> getTopScoringDogsByDayAndStakeType(int day, StakeType stakeType, int limit) {
    return rankDay(day, stakeType, limit);
  }

  /**
   * Get the top 10 highest scoring dogs of a specific stake type for a specific
   * day
   *
   * @param day       The day number (1-4)
   * @param stakeType The stake type to filter by (ALL_AGE or DERBY)
   * @return List of top 10 dogs with their scores for the specified day and stake
   *         type
   */
  public List<Map<String, Object>> getTop10ScoringDogsByDayAndStakeType(int day, StakeType stakeType) {
    return getTopScoringDogsByDayAndStakeType(day, stakeType, 10);
  }

  /**
   * Get all scores for a specific dog
   * 
   * @param dogNumber Number of the dog
   * @return List of scores for the specified dog
   */
  public List<Score> getScoresByDogNumber(int dogNumber) {
    return getScoresByDogNumber(String.valueOf(dogNumber));
  }

  public List<Score> getScoresByDogNumber(String dogNumber) {
    // Verify the dog exists
    if (!dogRepository.existsById(dogNumber)) {
      throw new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, "Dog does not exist.",
          Map.of("dogNumber", "Dog does not exist with this number."));
    }

    return scoreRepository.findByDogNumberOrderByDayAscTimeAsc(dogNumber);
  }

  /**
   * Get all scores for a specific judge
   * 
   * @param judgeNumber Number of the judge
   * @return List of scores given by the specified judge
   */
  public List<Score> getScoresByJudgeNumber(int judgeNumber) {
    // Verify the judge exists
    if (!judgeRepository.existsById(judgeNumber)) {
      throw new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, "Judge does not exist.",
          Map.of("judgeNumber", "Judge does not exist with this number."));
    }

    return scoreRepository.findByJudgeNumberOrderByDayAscTimeAsc(judgeNumber);
  }

  /**
   * Get all scores for a specific dog on a specific day
   * 
   * @param dogNumber Number of the dog
   * @param day       Day of the hunt (1-4)
   * @return List of scores for the specified dog on the specified day
   */
  public List<Score> getScoresByDogNumberAndDay(int dogNumber, int day) {
    return getScoresByDogNumberAndDay(String.valueOf(dogNumber), day);
  }

  public List<Score> getScoresByDogNumberAndDay(String dogNumber, int day) {
    // Verify the dog exists
    if (!dogRepository.existsById(dogNumber)) {
      throw new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, "Dog does not exist.",
          Map.of("dogNumber", "Dog does not exist with this number."));
    }

    // Verify the day exists
    if (!daysRepository.existsById(day)) {
      return List.of(); // Return empty list if day doesn't exist
    }

    return scoreRepository.findByDogNumberAndDayOrderByTimeAsc(dogNumber, day);
  }

  /**
   * Get all scores for a specific judge on a specific day
   * 
   * @param judgeNumber Number of the judge
   * @param day         Day of the hunt (1-4)
   * @return List of scores given by the specified judge on the specified day
   */
  public List<Score> getScoresByJudgeNumberAndDay(int judgeNumber, int day) {
    // Verify the judge exists
    if (!judgeRepository.existsById(judgeNumber)) {
      throw new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, "Judge does not exist.",
          Map.of("judgeNumber", "Judge does not exist with this number."));
    }

    // Verify the day exists
    if (!daysRepository.existsById(day)) {
      return List.of(); // Return empty list if day doesn't exist
    }

    return scoreRepository.findByJudgeNumberAndDayOrderByTimeAsc(judgeNumber, day);
  }

  /**
   * Get all scores
   * 
   * @return List of all scores
   */
  public List<Score> getScores() {
    return scoreRepository.findAllByOrderByDayAscTimeAsc();
  }

  /**
   * Get all scores for a specific day
   * 
   * @param day Day of the hunt (1-4)
   * @return List of scores for the specified day
   */
  public List<Score> getScoresByDay(int day) {
    // Verify the day exists
    if (!daysRepository.existsById(day)) {
      return List.of(); // Return empty list if day doesn't exist
    }

    return scoreRepository.findByDayOrderByTimeAsc(day);
  }
}
