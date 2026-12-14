package com.trackhounds.trackhounds.Repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.trackhounds.trackhounds.Entity.UnregisteredDog;

/**
 * Repository for the dog numbers of a cross that are not registered.
 */
public interface UnregisteredDogRepository extends JpaRepository<UnregisteredDog, Long> {

  /** The unregistered numbers of one cross, in crossing order. */
  List<UnregisteredDog> findByCrossIdOrderByCrossPositionAscIdAsc(Long crossId);

  /**
   * The unregistered numbers of the given crosses.
   *
   * @param crossIds ids of the crosses; keep the list within what one SQLite
   *                 statement takes
   */
  List<UnregisteredDog> findByCrossIdIn(Collection<Long> crossIds);

  /** How many unregistered numbers a cross holds. */
  long countByCrossId(Long crossId);
}
