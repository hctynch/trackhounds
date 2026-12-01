package com.trackhounds.trackhounds.Dto;

import java.time.LocalTime;
import java.util.List;

import com.trackhounds.trackhounds.Enums.StakeType;

/**
 * What a change of the hunt's stakes (its number ranges, or the stake of the
 * hunt itself) does to data that is already entered: the dogs that move to
 * another stake, the saved crosses whose points follow, and the figures a
 * judge typed in by hand, which are left as typed and listed for checking.
 *
 * @param dogs    dogs that get another stake, in number order
 * @param crosses crosses that are scored again, in hunt order, each with the
 *                dogs whose points change
 * @param kept    typed-in points that the new stakes would have changed and
 *                that stay as they are, in hunt order
 */
public record StakeChange(List<DogChange> dogs, List<CrossChange> crosses, List<KeptPoints> kept) {

  /** A change that touches nothing. */
  public static final StakeChange NONE = new StakeChange(List.of(), List.of(), List.of());

  /** A dog that moves from one stake to another. */
  public record DogChange(String number, String name, StakeType from, StakeType to) {
  }

  /** One dog's points in a cross, before and after. */
  public record PointChange(String dogNumber, int from, int to) {
  }

  /** A saved cross that is scored again. */
  public record CrossChange(Long crossId, int day, LocalTime time, int judgeNumber, List<PointChange> points) {
  }

  /**
   * Points that were typed over the proposed ones and are kept.
   *
   * @param points   what the cross holds for the dog
   * @param proposed what the scoring gives the dog under the new stakes
   */
  public record KeptPoints(Long crossId, int day, LocalTime time, int judgeNumber, String dogNumber, int points, int proposed) {
  }

  /** Whether any dog or cross is changed. */
  public boolean changesAnything() {
    return !dogs.isEmpty() || !crosses.isEmpty();
  }
}
