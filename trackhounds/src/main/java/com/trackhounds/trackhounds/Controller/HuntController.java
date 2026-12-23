package com.trackhounds.trackhounds.Controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.trackhounds.trackhounds.Dto.StakeChange;
import com.trackhounds.trackhounds.Dto.TimeScoringChange;
import com.trackhounds.trackhounds.Entity.HuntEntity;
import com.trackhounds.trackhounds.Service.HuntService;

/**
 * Controller for the hunts. This class is used to handle the requests for the
 * hunts.
 */
@RestController
@CrossOrigin("*")
@RequestMapping("/hunt")
public class HuntController {
    /**
     * The service for the hunts.
     */
    @Autowired
    private HuntService huntService;

    /**
     * Get the current hunt
     * 
     * @return Current Hunt
     */
    @GetMapping()
    public HuntEntity getHunt() {
        return huntService.getHunt();
    }

    /**
     * Post a new hunt
     * 
     * @param entity Hunt entity to post
     * @return the newly posted hunt
     */
    @PostMapping()
    public HuntEntity postHunt(@RequestBody HuntEntity entity) {
        return huntService.createHunt(entity);
    }

    /**
     * Edit the current hunt. Changed number ranges move the registered dogs to
     * the stake of their number and score the crosses they are in again.
     *
     * @param entity Hunt entity to edit to
     * @return the newly edited hunt
     */
    @PutMapping()
    public HuntEntity editHunt(@RequestBody HuntEntity entity) {
        return huntService.editHunt(entity);
    }

    /**
     * What editing the hunt to these values would change in the dogs and
     * crosses already entered, without changing anything: the dogs that move to
     * another stake, the crosses that are scored again, and the typed-in points
     * that are kept.
     *
     * @param entity the hunt as it would be saved
     * @return the changes; all three lists are empty when the stakes stay as they are
     */
    @PostMapping("/stake-change")
    public StakeChange previewStakeChange(@RequestBody HuntEntity entity) {
        return huntService.previewStakeChange(entity);
    }

    /**
     * What editing the hunt to these values would change in the days already
     * scored when they change the time scoring (blocks or intervals, or the
     * minutes), without changing anything: the days of dogs whose speed and
     * drive comes out different.
     *
     * @param entity the hunt as it would be saved
     * @return the changes; nothing when the time scoring stays as it is
     */
    @PostMapping("/time-scoring-change")
    public TimeScoringChange previewTimeScoring(@RequestBody HuntEntity entity) {
        return huntService.previewTimeScoring(entity);
    }

}
