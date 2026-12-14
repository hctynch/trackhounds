package com.trackhounds.trackhounds.Controller;

import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.trackhounds.trackhounds.Dto.CrossInfoRequest;
import com.trackhounds.trackhounds.Dto.DogSummary;
import com.trackhounds.trackhounds.Dto.ScoreDto;
import com.trackhounds.trackhounds.Entity.DogEntity;
import com.trackhounds.trackhounds.Entity.Score;
import com.trackhounds.trackhounds.Entity.Scratch;
import com.trackhounds.trackhounds.Enums.StakeType;
import com.trackhounds.trackhounds.Exception.TrackHoundsAPIException;
import com.trackhounds.trackhounds.Service.DogService;

/**
 * Dog Controller
 */
@RestController
@CrossOrigin("*")
@RequestMapping("/dogs")
public class DogController {

  /**
   * Dog service reference
   */
  @Autowired
  private DogService dogService;

  /**
   * Get all dogs
   * 
   * @return a list of all dogs
   */
  @GetMapping
  public List<DogEntity> getAllDogs() {
    return dogService.getDogs();
  }

  /**
   * Every dog as a list shows it: details, points and whether it is scratched,
   * without its scores. The pages that list dogs use this one.
   *
   * @return dogs in number order
   */
  @GetMapping("/list")
  public List<DogSummary> getDogList() {
    return dogService.getDogList();
  }

  /**
   * Total number of dogs
   * 
   * @return total number of dogs
   */
  @GetMapping("/total")
  public int getMethodName() {
    return dogService.getDogTotal();
  }

  /**
   * Get a specific dog
   * 
   * @param number Number of dog
   * @return dog specified by number
   */
  @GetMapping("/{number}")
  public DogEntity getDog(@PathVariable("number") String number) {
    return dogService.getDogByNumber(number);
  }

  /**
   * Create a list of dogs
   * 
   * @param entities Dogs to create
   */
  @PostMapping
  public void postDogs(@RequestBody List<DogEntity> entities) {
    dogService.createDogs(entities);
  }

  /**
   * Edit a dog
   * 
   * @param entity Editied Dog
   */
  @PutMapping
  public void putDog(@RequestBody DogEntity entity) {
    dogService.editDog(entity);
  }

  /**
   * Change a dog's number; its scores and scratches move with it.
   *
   * @param number the dog's current number
   * @param body   {@code {"number": "<new number>"}}
   * @return the dog under its new number
   */
  @PutMapping("/{number}/number")
  public DogEntity renumberDog(@PathVariable("number") String number, @RequestBody Map<String, String> body) {
    return dogService.renumberDog(number, body == null ? null : body.get("number"));
  }

  /**
   * Delete a dog by number
   * 
   * @param number Number of dog
   */
  @DeleteMapping("/{number}")
  public List<DogEntity> deleteDog(@PathVariable("number") String number) {
    return dogService.deleteDog(number);
  }

  /**
   * Create a score
   * 
   * @param score Score to create
   */
  @PostMapping("/scores")
  public void postScores(@RequestBody ScoreDto score) {
    dogService.createScore(score);
  }

  /**
   * Every cross with its dogs in crossing order: by day, cross time, then
   * order of entry. The highest id is the cross entered last.
   *
   * @param day    only this day; every day when left out
   * @param judge  only this judge; every judge when left out
   * @param recent instead of the above: this many of the crosses entered last,
   *               the newest first
   * @return one row per cross
   */
  @GetMapping("/crosses")
  public List<Map<String, Object>> getCrosses(@RequestParam(value = "day", required = false) Integer day,
      @RequestParam(value = "judge", required = false) Integer judge,
      @RequestParam(value = "recent", required = false) Integer recent) {
    return recent != null ? dogService.getRecentCrosses(recent) : dogService.getCrosses(day, judge);
  }

  /**
   * How many crosses each day has, so a page can open on a day without reading
   * the crosses of the whole hunt.
   *
   * @return one row per day that has crosses: day, crosses
   */
  @GetMapping("/crosses/days")
  public List<Map<String, Object>> getCrossDays() {
    return dogService.getCrossDays();
  }

  /**
   * The dog numbers that were skipped in a cross because they are not
   * registered, judge by judge: what the Judges page lists beside each judge.
   *
   * @return one row per number: the cross (id, day, time, judge), the number,
   *         its place in the cross, and whether it has been registered since
   */
  @GetMapping("/crosses/unregistered")
  public List<Map<String, Object>> getUnregisteredDogs() {
    return dogService.getUnregisteredDogs();
  }

  /**
   * One cross with its dogs in crossing order; 404 when it does not exist.
   *
   * @param id id of the cross
   */
  @GetMapping("/crosses/{id}")
  public Map<String, Object> getCross(@PathVariable("id") Long id) {
    return dogService.getCross(id);
  }

  /**
   * Correct a cross: its day, time, judge, dogs and points are replaced by the
   * submitted ones and the standings are recalculated.
   *
   * @param id    id of the cross
   * @param score the corrected cross, in the shape a new cross is posted in
   * @return the cross as stored
   */
  @PutMapping("/crosses/{id}")
  public Map<String, Object> putCross(@PathVariable("id") Long id, @RequestBody ScoreDto score) {
    return dogService.updateCross(id, score);
  }

  /**
   * Delete a cross with every score in it.
   *
   * @param id id of the cross
   */
  @DeleteMapping("/crosses/{id}")
  public void deleteCross(@PathVariable("id") Long id) {
    dogService.deleteCross(id);
  }

  /**
   * Delete a score by dog number and score ID
   *
   * @param dogNumber Dog number
   * @param scoreId   Score ID
   */
  @DeleteMapping("/{dogNumber}/scores/{scoreId}")
  public void deleteScore(@PathVariable("dogNumber") String dogNumber, @PathVariable("scoreId") Long scoreId) {
    dogService.removeScore(dogNumber, scoreId);
  }

  /**
   * Get the start time of a day
   * 
   * @param day Day
   * @return Start time of the day
   */
  @GetMapping("/day/{day}")
  public LocalTime getStartTime(@PathVariable("day") int day) {
    return dogService.getStartTime(day);
  }

  /**
   * Correct a day's start time; the day's crosses are re-sorted into intervals.
   *
   * @param day  hunt day
   * @param body {@code {"startTime": "HH:mm:ss"}}
   * @return the new start time
   */
  @PutMapping("/day/{day}")
  public LocalTime changeStartTime(@PathVariable("day") int day, @RequestBody Map<String, String> body) {
    String value = body == null ? null : body.get("startTime");
    LocalTime startTime;
    try {
      startTime = value == null || value.isBlank() ? null : DogService.parseTime(value);
    } catch (Exception e) {
      throw new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, "Invalid Fields",
          Map.of("startTime", "Invalid start time. Enter it as 0600 or 06:00."));
    }
    dogService.changeStartTime(day, startTime);
    return dogService.getStartTime(day);
  }

  /**
   * Get all scratches
   * 
   * @return List of scratches
   */
  @GetMapping("/scratches")
  public List<Scratch> getScratches() {
    return dogService.getScratches();
  }

  /**
   * Create a scratch
   * 
   * @param scratch Scratch to create
   */
  @PostMapping("/scratches")
  public void postScratch(@RequestBody Scratch scratch) {
    dogService.scratchDog(scratch);
  }

  /**
   * Delete a scratch by ID
   * 
   * @param id ID of scratch
   */
  @DeleteMapping("/scratches/{id}")
  public void deleteScratch(@PathVariable("id") Long id) {
    dogService.deleteScratch(id);
  }

  /**
   * Get dog scores by day
   * 
   * @param day The day number (1-4)
   * @return List of dogs with their scores for the specified day
   */
  @GetMapping("/scores/day/{day}")
  public List<Map<String, Object>> getDogScoresByDay(@PathVariable("day") int day) {
    return dogService.getDogScoresByDay(day);
  }

  /**
   * Get the top scoring dogs for a specific day with a limit
   * 
   * @param day   The day number (1-4)
   * @param limit The maximum number of dogs to return
   * @return List of top scoring dogs for the specified day
   */
  @GetMapping("/scores/day/{day}/top/{limit}")
  public List<Map<String, Object>> getTopScoringDogsByDay(
      @PathVariable("day") int day,
      @PathVariable("limit") int limit) {
    return dogService.getTopScoringDogsByDay(day, limit);
  }

  /**
   * Get the top 10 highest scoring dogs for a specific day
   * 
   * @param day The day number (1-4)
   * @return List of top 10 dogs with their scores for the specified day
   */
  @GetMapping("/scores/day/{day}/top10")
  public List<Map<String, Object>> getTop10ScoringDogsByDay(@PathVariable("day") int day) {
    return dogService.getTop10ScoringDogsByDay(day);
  }

  /**
   * Get the top 10 highest scoring dogs overall (across all days)
   * 
   * @return List of top 10 dogs with their total scores
   */
  @GetMapping("/scores/top10/overall")
  public List<Map<String, Object>> getTop10ScoringDogsOverall() {
    return dogService.getTop10ScoringDogsOverall();
  }

  /**
   * Get the top scoring dogs overall (across all days) with a customizable limit
   * 
   * @param limit The maximum number of dogs to return
   * @return List of top scoring dogs limited to the specified count
   */
  @GetMapping("/scores/top/{limit}/overall")
  public List<Map<String, Object>> getTopScoringDogsOverall(@PathVariable("limit") int limit) {
    return dogService.getTopScoringDogsOverall(limit);
  }

  /**
   * Get the top scoring dogs of a specific stake type with a limit
   * 
   * @param stakeType The stake type (ALL_AGE or DERBY)
   * @param limit     The maximum number of dogs to return
   * @return List of top scoring dogs of the specified stake type
   */
  @GetMapping("/scores/stake/{stakeType}/top/{limit}")
  public List<Map<String, Object>> getTopScoringDogsByStakeType(
      @PathVariable("stakeType") String stakeType,
      @PathVariable("limit") int limit) {
    try {
      StakeType stake = StakeType.valueOf(stakeType.toUpperCase());
      return dogService.getTopScoringDogsByStakeType(stake, limit);
    } catch (IllegalArgumentException e) {
      throw new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, "Invalid stake type: " + stakeType,
          Map.of("stake", stakeType));
    }
  }

  /**
   * Get the top 10 highest scoring dogs of a specific stake type
   * 
   * @param stakeType The stake type (ALL_AGE or DERBY)
   * @return List of top 10 dogs with their scores of the specified stake type
   */
  @GetMapping("/scores/stake/{stakeType}/top10")
  public List<Map<String, Object>> getTop10ScoringDogsByStakeType(
      @PathVariable("stakeType") String stakeType) {
    try {
      StakeType stake = StakeType.valueOf(stakeType.toUpperCase());
      return dogService.getTop10ScoringDogsByStakeType(stake);
    } catch (IllegalArgumentException e) {
      throw new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, "Invalid stake type: " + stakeType,
          Map.of("stake", stakeType));
    }
  }

  /**
   * Get the top scoring dogs of a specific stake type for a specific day with a
   * limit
   * 
   * @param day       The day number (1-4)
   * @param stakeType The stake type (ALL_AGE or DERBY)
   * @param limit     The maximum number of dogs to return
   * @return List of top scoring dogs for the specified day and stake type
   */
  @GetMapping("/scores/day/{day}/stake/{stakeType}/top/{limit}")
  public List<Map<String, Object>> getTopScoringDogsByDayAndStakeType(
      @PathVariable("day") int day,
      @PathVariable("stakeType") String stakeType,
      @PathVariable("limit") int limit) {
    try {
      StakeType stake = StakeType.valueOf(stakeType.toUpperCase());
      return dogService.getTopScoringDogsByDayAndStakeType(day, stake, limit);
    } catch (IllegalArgumentException e) {
      throw new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, "Invalid stake type: " + stakeType,
          Map.of("stake", stakeType));
    }

  }

  /**
   * Get the top 10 highest scoring dogs of a specific stake type for a specific
   * day
   * 
   * @param day       The day number (1-4)
   * @param stakeType The stake type (ALL_AGE or DERBY)
   * @return List of top 10 dogs with their scores for the specified day and stake
   *         type
   */
  @GetMapping("/scores/day/{day}/stake/{stakeType}/top10")
  public List<Map<String, Object>> getTop10ScoringDogsByDayAndStakeType(
      @PathVariable("day") int day,
      @PathVariable("stakeType") String stakeType) {
    try {
      StakeType stake = StakeType.valueOf(stakeType.toUpperCase());
      return dogService.getTop10ScoringDogsByDayAndStakeType(day, stake);
    } catch (IllegalArgumentException e) {
      throw new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, "Invalid stake type: " + stakeType,
          Map.of("stake", stakeType));
    }
  }

  /**
   * Get all scores for a specific dog
   * 
   * @param dogNumber Number of the dog
   * @return List of scores for the specified dog
   */
  @GetMapping("/{dogNumber}/scores")
  public List<Score> getScoresByDogNumber(@PathVariable("dogNumber") String dogNumber) {
    return dogService.getScoresByDogNumber(dogNumber);
  }

  /**
   * Get all scores for a specific judge
   * 
   * @param judgeNumber Number of the judge
   * @return List of scores given by the specified judge
   */
  @GetMapping("/scores/judge/{judgeNumber}")
  public List<Score> getScoresByJudgeNumber(@PathVariable("judgeNumber") int judgeNumber) {
    return dogService.getScoresByJudgeNumber(judgeNumber);
  }

  /**
   * Get all scores for a specific dog on a specific day
   * 
   * @param dogNumber Number of the dog
   * @param day       Day of the hunt (1-4)
   * @return List of scores for the specified dog on the specified day
   */
  @GetMapping("/{dogNumber}/scores/day/{day}")
  public List<Score> getScoresByDogNumberAndDay(
      @PathVariable("dogNumber") String dogNumber,
      @PathVariable("day") int day) {
    return dogService.getScoresByDogNumberAndDay(dogNumber, day);
  }

  /**
   * Get all scores for a specific judge on a specific day
   * 
   * @param judgeNumber Number of the judge
   * @param day         Day of the hunt (1-4)
   * @return List of scores given by the specified judge on the specified day
   */
  @GetMapping("/scores/judge/{judgeNumber}/day/{day}")
  public List<Score> getScoresByJudgeNumberAndDay(
      @PathVariable("judgeNumber") int judgeNumber,
      @PathVariable("day") int day) {
    return dogService.getScoresByJudgeNumberAndDay(judgeNumber, day);
  }

  /**
   * Get all scores
   * 
   * @return List of all scores
   */
  @GetMapping("/scores")
  public List<Score> getAllScores() {
    return dogService.getScores();
  }

  /**
   * Get all scores for a specific day
   * 
   * @param day Day of the hunt (1-4)
   * @return List of scores for the specified day
   */
  @GetMapping("/scores/{day}")
  public List<Score> getScoresByDay(@PathVariable("day") int day) {
    return dogService.getScoresByDay(day);
  }

  /**
   * Get cross information with calculated points for dogs
   * 
   * @param crossRequest Object containing dog numbers, starting points, interval,
   *                     and stake type
   * @return List of dogs in cross with their assigned points
   */
  @PostMapping("/cross-info")
  public List<Map<String, Object>> getCrossInfo(@RequestBody CrossInfoRequest crossRequest) {
    return dogService.getCrossInfo(
        crossRequest.getDogNumbers(),
        crossRequest.getStartingPoints(),
        crossRequest.getInterval(),
        crossRequest.getStakeType());
  }
}
