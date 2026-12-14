package com.trackhounds.trackhounds.Dto;

import com.trackhounds.trackhounds.Enums.StakeType;

/**
 * A dog as a list shows it: its details, its points and whether it is
 * scratched, without its scores. Read straight from the dogs table, so a list
 * of dogs does not load every score of the hunt along with them.
 *
 * @param number             dog number
 * @param name               name
 * @param registrationNumber the number another organization knows the dog by,
 *                           or null when none was entered
 * @param stake              stake the dog runs in
 * @param owner              owner or kennel
 * @param ownerTown          the owner's town
 * @param ownerState         the owner's state
 * @param sire               sire
 * @param dam                dam
 * @param scratched          whether the dog is out of the hunt
 * @param oneDayOption       whether the dog was entered as a One Day Option
 * @param points             what the dog has earned (a scratched dog stands on
 *                           0 whatever this says)
 */
public record DogSummary(String number, String name, String registrationNumber, StakeType stake, String owner,
    String ownerTown, String ownerState, String sire, String dam, boolean scratched, boolean oneDayOption, double points) {
}
