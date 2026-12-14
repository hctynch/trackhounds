package com.trackhounds.trackhounds.Entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * A dog number a judge wrote down in a cross that is not registered in the
 * hunt, and that the scorer skipped instead of registering it. It has no
 * score; it is kept with its cross ({@link CrossEntity}) so the judge can be
 * asked about it and the cross corrected: the number was misread, or the dog
 * still has to be registered.
 * <p>
 * The place is the one the dog had in the crossing order, counted from 0
 * among every dog of the cross, the skipped ones included; the scored dogs
 * keep their own order in {@link Score#getCrossPosition()}.
 */
@Entity
@Getter
@Setter
@NoArgsConstructor
public class UnregisteredDog {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  /** The cross the number was written down in. */
  private Long crossId;

  /** Where the dog crossed: 0 for the first dog across. */
  private int crossPosition;

  /** The number as it was entered: a string of digits, like a dog's number. */
  private String dogNumber;

  public UnregisteredDog(Long crossId, int crossPosition, String dogNumber) {
    this.crossId = crossId;
    this.crossPosition = crossPosition;
    this.dogNumber = dogNumber;
  }
}
