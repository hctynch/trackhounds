package com.trackhounds.trackhounds.Service;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.trackhounds.trackhounds.Dto.StakeChange;
import com.trackhounds.trackhounds.Dto.StakeChange.CrossChange;
import com.trackhounds.trackhounds.Dto.StakeChange.DogChange;
import com.trackhounds.trackhounds.Dto.StakeChange.KeptPoints;
import com.trackhounds.trackhounds.Dto.StakeChange.PointChange;
import com.trackhounds.trackhounds.Entity.DailyScore;
import com.trackhounds.trackhounds.Entity.DogEntity;
import com.trackhounds.trackhounds.Entity.HuntEntity;
import com.trackhounds.trackhounds.Entity.Score;
import com.trackhounds.trackhounds.Enums.StakeType;
import com.trackhounds.trackhounds.Repository.DogRepository;

import lombok.AllArgsConstructor;

/**
 * Brings the data already entered in line with a corrected stake setup. When
 * the hunt's number ranges are changed, or the hunt goes from ranges to evens
 * and odds or back, every registered dog takes the stake its number has under
 * the new rule, and every saved cross whose points
 * depend on the stakes of its dogs is scored again: in a dual hunt all age and
 * derby dogs count down on separate ladders, so a dog that changes stake moves
 * from one ladder to the other and the dogs behind it move up or down.
 * <p>
 * Points a judge typed in by hand are not touched. A cross only stores the
 * points, so "typed in" is read off them: a figure that equals what the
 * scoring proposed under the old stakes was proposed and follows the new
 * stakes; any other figure was typed and stays. Where that leaves a figure
 * different from the new proposal, the cross is listed so it can be looked at.
 * <p>
 * The ladder itself (first-dog points, point step, pack minimum) is the one
 * the hunt had before the change: changing those settings never alters crosses
 * that are already saved, and it does not start to here.
 */
@Service
@Transactional
@AllArgsConstructor
public class StakeChangeService {

  private static final Logger LOG = LoggerFactory.getLogger(StakeChangeService.class);

  private final DogRepository dogRepository;
  private final DogService dogService;

  /**
   * What saving the submitted hunt would change in dogs and crosses. Nothing
   * is written.
   *
   * @param current   the hunt as stored
   * @param submitted the hunt as it is about to be saved
   */
  public StakeChange plan(HuntEntity current, HuntEntity submitted) {
    return work(current, submitted, false);
  }

  /**
   * Move the dogs to their new stakes and score the affected crosses again.
   * Call before the stored hunt takes the submitted values.
   *
   * @param current   the hunt as stored
   * @param submitted the hunt as it is about to be saved
   * @return what was changed
   */
  public StakeChange apply(HuntEntity current, HuntEntity submitted) {
    StakeChange change = work(current, submitted, true);
    if (change.changesAnything()) {
      LOG.info("Stakes changed: {} dogs moved to another stake, {} crosses scored again, {} typed-in figures kept",
          change.dogs().size(), change.crosses().size(), change.kept().size());
    }
    return change;
  }

  private StakeChange work(HuntEntity current, HuntEntity submitted, boolean write) {
    // The rule that gives a number its stake: the number ranges, or evens and odds.
    boolean rangesChanged = !current.numbersStakesLike(submitted);
    boolean huntStakeChanged = current.getStake() != submitted.getStake();
    if (!rangesChanged && !huntStakeChanged) {
      return StakeChange.NONE;
    }

    List<DogEntity> dogs = new ArrayList<>(dogRepository.findAll());
    dogs.sort(Comparator.comparing(DogEntity::getNumber, DogEntity.NUMBER_ORDER));

    // Every dog follows the new rule: its range, or whether its number is even or odd. A number
    // the ranges say nothing about (below the first range) keeps the stake the dog was
    // registered with.
    Map<String, StakeType> stakeBefore = new HashMap<>();
    Map<String, StakeType> stakeAfter = new HashMap<>();
    List<DogChange> dogChanges = new ArrayList<>();
    for (DogEntity dog : dogs) {
      StakeType target = dog.getStake();
      if (rangesChanged) {
        StakeType byRange = submitted.stakeForNumber(dog.numericValue());
        if (byRange == StakeType.ALL_AGE || byRange == StakeType.DERBY) {
          target = byRange;
        }
      }
      stakeBefore.put(dog.getNumber(), dog.getStake());
      stakeAfter.put(dog.getNumber(), target);
      if (target != dog.getStake()) {
        dogChanges.add(new DogChange(dog.getNumber(), dog.getName(), dog.getStake(), target));
      }
    }
    if (dogChanges.isEmpty() && !huntStakeChanged) {
      return StakeChange.NONE;
    }

    // The saved crosses, each with its dogs in crossing order.
    Map<String, List<Score>> crosses = new HashMap<>();
    for (DogEntity dog : dogs) {
      for (DailyScore daily : dog.getScores()) {
        for (Score score : daily.getScores()) {
          crosses.computeIfAbsent(crossKey(score), key -> new ArrayList<>()).add(score);
        }
      }
    }
    List<List<Score>> inHuntOrder = new ArrayList<>(crosses.values());
    for (List<Score> cross : inHuntOrder) {
      cross.sort(Comparator.comparingInt(Score::getCrossPosition).thenComparing(Score::getId));
    }
    inHuntOrder.sort(Comparator.comparingInt((List<Score> cross) -> cross.get(0).getDay())
        .thenComparing(cross -> cross.get(0).getTime(), Comparator.nullsLast(Comparator.naturalOrder()))
        .thenComparing(cross -> cross.get(0).getId()));

    boolean dualBefore = current.getStake() == StakeType.DUAL;
    boolean dualAfter = submitted.getStake() == StakeType.DUAL;
    int first = current.getFirstDogPoints();
    int step = current.getPointStep();
    int lowest = current.lowestCrossPoints();

    List<CrossChange> crossChanges = new ArrayList<>();
    List<KeptPoints> kept = new ArrayList<>();
    Set<DailyScore> daysToRecount = new LinkedHashSet<>();
    for (List<Score> cross : inHuntOrder) {
      int[] before = DogService.proposedPoints(cross.stream().map(score -> stakeBefore.get(score.getDogNumber())).toList(), dualBefore, first, step, lowest);
      int[] after = DogService.proposedPoints(cross.stream().map(score -> stakeAfter.get(score.getDogNumber())).toList(), dualAfter, first, step, lowest);
      Score head = cross.get(0);
      Long crossId = head.getCrossId();
      int day = head.getDay();
      LocalTime time = head.getTime();
      int judge = head.getJudgeNumber();
      List<PointChange> pointChanges = new ArrayList<>();
      for (int i = 0; i < cross.size(); i++) {
        Score score = cross.get(i);
        if (before[i] == after[i] || score.getPoints() == after[i]) {
          continue;
        }
        if (score.getPoints() != before[i]) {
          // Typed in by hand: it stays, and the cross is pointed out.
          kept.add(new KeptPoints(crossId, day, time, judge, score.getDogNumber(), score.getPoints(), after[i]));
          continue;
        }
        pointChanges.add(new PointChange(score.getDogNumber(), score.getPoints(), after[i]));
        if (write) {
          score.setPoints(after[i]);
          if (score.getDailyScore() != null) {
            daysToRecount.add(score.getDailyScore());
          }
        }
      }
      if (!pointChanges.isEmpty()) {
        crossChanges.add(new CrossChange(crossId, day, time, judge, pointChanges));
      }
    }

    if (write) {
      for (DogEntity dog : dogs) {
        dog.setStake(stakeAfter.get(dog.getNumber()));
      }
      // Changed points change which cross of an interval is the highest, the day's speed and
      // drive and the points that break a tie; then the totals of the dogs concerned.
      Set<DogEntity> dogsToRefresh = new LinkedHashSet<>();
      for (DailyScore daily : daysToRecount) {
        daily.recount();
        if (daily.getDog() != null) {
          dogsToRefresh.add(daily.getDog());
        }
      }
      dogRepository.saveAll(dogs);
      dogsToRefresh.forEach(dogService::refreshPoints);
    }
    return new StakeChange(List.copyOf(dogChanges), List.copyOf(crossChanges), List.copyOf(kept));
  }

  /** What tells one cross from another: its id, or day, judge and time for a score without one. */
  private static String crossKey(Score score) {
    return score.getCrossId() != null ? "#" + score.getCrossId()
        : score.getDay() + "|" + score.getJudgeNumber() + "|" + score.getTime();
  }
}
