package com.trackhounds.trackhounds.Service;

import java.util.HashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.trackhounds.trackhounds.Dto.StakeChange;
import com.trackhounds.trackhounds.Dto.TimeScoringChange;
import com.trackhounds.trackhounds.Entity.HuntEntity;
import com.trackhounds.trackhounds.Exception.TrackHoundsAPIException;
import com.trackhounds.trackhounds.Repository.HuntRepository;
import com.trackhounds.trackhounds.Repository.JudgeRepository;

import lombok.AllArgsConstructor;

/**
 * Service class for Hunt's. This class is used to interact with the database.
 */
@Service
@Transactional
@AllArgsConstructor
public class HuntService {
    /**
     * The repository for the hunts.
     */
    @Autowired
    private HuntRepository huntRepository;

    @Autowired
    private DogService dogService;

    @Autowired
    private StakeChangeService stakeChangeService;

    @Autowired
    private JudgeRepository judgeRepository;

    /**
     * Create a new Hunt. When there is a hunt already, everything that belongs
     * to it is cleared first: its dogs, scores and scratches, and its judges.
     * 
     * @param hunt Hunt to create
     * @throws TrackHoundsAPIException if the fields of the new hunt are invalid
     * @return newly created Hunt
     */
    public HuntEntity createHunt(HuntEntity hunt) {
        Map<String, String> errs = new HashMap<String, String>();
        if (hunt.getTitle() == null || hunt.getTitle().isEmpty()) {
            errs.put("title", "Title cannot be empty.");
        }
        if (hunt.getHuntInterval() < 0) {
            errs.put("interval", "The minutes cannot be negative.");
        }
        if (hunt.getPointStep() < 0) {
            errs.put("pointStep", "The point step cannot be negative.");
        }
        validateDaysAndPoints(hunt, errs);
        int[] stakeRange = hunt.getStakeRange();
        for (int i = 1; i < 4; i++) {
            if (stakeRange[i] < stakeRange[i - 1])
                errs.put(String.format("startingNumber%d", i + 1), "Value cannot be less than previous.");
        }
        if (errs.size() > 0)
            throw new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, "Invalid Fields", errs);
        if (huntRepository.count() > 0) {
            clearOldHunt();
        }
        hunt.setCity(tidy(hunt.getCity()));
        hunt.setState(tidy(hunt.getState()));
        hunt.setPresident(tidy(hunt.getPresident()));
        hunt.setMasterOfHounds(tidy(hunt.getMasterOfHounds()));
        return huntRepository.save(hunt);
    }

    /**
     * Private method used to clear everything neccessary from old hunts.
     */
    /** Maximum number of days a hunt can have. */
    public static final int MAX_DAYS = 4;

    private void validateDaysAndPoints(HuntEntity hunt, Map<String, String> errs) {
        if (hunt.getHuntDays() < 1 || hunt.getHuntDays() > MAX_DAYS) {
            errs.put("huntDays", "A hunt has between 1 and " + MAX_DAYS + " days.");
        }
        if (hunt.getFirstDogPoints() < 0) {
            errs.put("firstDogPoints", "The first-dog points cannot be negative.");
        }
        if (hunt.getPackMinimumPoints() < 0) {
            errs.put("packMinimumPoints", "The minimum points cannot be negative.");
        } else if (hunt.isPackScoring() && hunt.getPackMinimumPoints() > hunt.getFirstDogPoints()) {
            errs.put("packMinimumPoints", "The minimum points cannot be higher than the first-dog points.");
        }
        String endurance = "Endurance is between 0 and " + HuntEntity.MAX_ENDURANCE_PERCENT + " percent.";
        if (hunt.getEndurancePercentDay3() < 0 || hunt.getEndurancePercentDay3() > HuntEntity.MAX_ENDURANCE_PERCENT) {
            errs.put("endurancePercentDay3", endurance);
        }
        if (hunt.getEndurancePercentDay4() < 0 || hunt.getEndurancePercentDay4() > HuntEntity.MAX_ENDURANCE_PERCENT) {
            errs.put("endurancePercentDay4", endurance);
        }
    }

    /** Free-text details are stored trimmed; an empty value is stored as nothing. */
    private static String tidy(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * Everything of the hunt that is being replaced. The judges go with it: the
     * next hunt starts with an empty judge list, as it does with an empty dog
     * list (asked for on 2026-12-23; until then the judges were kept).
     */
    private void clearOldHunt() {
        huntRepository.deleteAll();
        dogService.clear();
        judgeRepository.deleteAll();
    }

    /**
     * Return the current hunt.
     * 
     * @throws TrackHoundsAPIException if no current hunt exists
     * @return current hunt.
     */
    public HuntEntity getHunt() {
        if (huntRepository.count() == 0) {
            throw new TrackHoundsAPIException(HttpStatus.NOT_FOUND, "No hunt has been created yet.",
                    Map.of("hunt", "Create a hunt from the Home page to get started."));
        }
        return huntRepository.findAll().get(0);
    }

    /**
     * What saving these values would do to the dogs and crosses already
     * entered: which dogs move to another stake and which crosses are scored
     * again. Nothing is changed. The page shows this before the hunt is saved.
     *
     * @param entity the hunt as it would be saved
     * @throws TrackHoundsAPIException if the values would be refused on saving
     * @return the changes; empty when the stakes stay as they are
     */
    public StakeChange previewStakeChange(HuntEntity entity) {
        checkEdit(entity);
        return stakeChangeService.plan(huntRepository.findAll().get(0), entity);
    }

    /**
     * What saving these values would do to the days already scored when they
     * change how the times of the crosses are scored (blocks or intervals, or
     * the minutes): the days of dogs whose speed and drive comes out
     * different. Nothing is changed. The page shows this before the hunt is
     * saved.
     *
     * @param entity the hunt as it would be saved
     * @throws TrackHoundsAPIException if the values would be refused on saving
     * @return the changes; nothing when the time scoring stays as it is
     */
    public TimeScoringChange previewTimeScoring(HuntEntity entity) {
        checkEdit(entity);
        if (huntRepository.findAll().get(0).timesScoredLike(entity)) {
            return TimeScoringChange.NONE;
        }
        return dogService.previewTimeScoring(entity);
    }

    /**
     * Update the current hunt. When the number ranges or the stake of the hunt
     * change, or the hunt goes from number ranges to evens and odds or back, the
     * registered dogs take the stake of their number and the saved
     * crosses they are in are scored again ({@link StakeChangeService}). When
     * the time scoring changes (blocks or intervals, or the minutes), every day
     * of every dog is scored again: which crosses count belongs to the hunt as
     * a whole, and a hunt with some days on one rule and some on another is
     * right under neither. When the endurance percentage of a day changes, the
     * total of every dog is added up again: endurance is worked out from the
     * days' speed and drive, not stored with a cross. Every other setting only
     * applies to what is entered from now on.
     *
     * @param entity the hunt with its new values
     * @throws TrackHoundsAPIException if the edited fields are invalid
     * @return updated Hunt
     */
    public HuntEntity editHunt(HuntEntity entity) {
        checkEdit(entity);
        HuntEntity hunt = huntRepository.findAll().get(0);
        // While the hunt still holds its old stakes: the crosses are compared under both.
        stakeChangeService.apply(hunt, entity);
        hunt.setTitle(entity.getTitle());
        hunt.setDates(entity.getDates());
        hunt.setStake(entity.getStake());
        boolean timesChanged = !hunt.timesScoredLike(entity);
        hunt.setHuntInterval(entity.getHuntInterval());
        hunt.setIntervalScoring(entity.isIntervalScoring());
        hunt.setPointStep(entity.getPointStep());
        hunt.setFirstDogPoints(entity.getFirstDogPoints());
        hunt.setHuntDays(entity.getHuntDays());
        hunt.setCity(tidy(entity.getCity()));
        hunt.setState(tidy(entity.getState()));
        hunt.setPresident(tidy(entity.getPresident()));
        hunt.setMasterOfHounds(tidy(entity.getMasterOfHounds()));
        hunt.setPackScoring(entity.isPackScoring());
        hunt.setPackMinimumPoints(entity.getPackMinimumPoints());
        boolean enduranceChanged = hunt.getEndurancePercentDay3() != entity.getEndurancePercentDay3()
                || hunt.getEndurancePercentDay4() != entity.getEndurancePercentDay4();
        hunt.setEndurancePercentDay3(entity.getEndurancePercentDay3());
        hunt.setEndurancePercentDay4(entity.getEndurancePercentDay4());
        hunt.setStakeRange(entity.getStakeRange());
        hunt.setStakeTypeRange(entity.getStakeTypeRange());
        hunt.setStakesByEvenOdd(entity.isStakesByEvenOdd());
        hunt.setEvenNumbersDerby(entity.isEvenNumbersDerby());
        HuntEntity saved = huntRepository.save(hunt);
        if (timesChanged) {
            // After the stake change above, so the points it rewrote are the ones the days are
            // scored on. Every total is added up again with it, under the new percentages too.
            dogService.rescoreTimes(saved);
        } else if (enduranceChanged) {
            // After the stake change above, which adds its dogs up under the percentages as they were.
            dogService.refreshAllPoints(saved);
        }
        return saved;
    }

    /** The checks an edited hunt has to pass, with one message per field that is wrong. */
    private void checkEdit(HuntEntity entity) {
        if (huntRepository.count() == 0)
            throw new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, "No Hunt has been created to edit.", null);
        Map<String, String> errs = new HashMap<>();
        if (entity.getTitle() == null || entity.getTitle().isEmpty()) {
            errs.put("title", "Title cannot be empty.");
        }
        if (entity.getHuntInterval() < 0) {
            errs.put("interval", "The minutes cannot be negative.");
        }
        if (entity.getPointStep() < 0) {
            errs.put("pointStep", "The point step cannot be negative.");
        }
        validateDaysAndPoints(entity, errs);
        int[] stakeRange = entity.getStakeRange();
        for (int i = 1; i < 4; i++) {
            if (stakeRange[i] < stakeRange[i - 1])
                errs.put(String.format("startingNumber%d", i + 1), "Value cannot be less than previous.");
        }
        if (errs.size() > 0)
            throw new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, "Invalid Edit Fields", errs);
    }
}
