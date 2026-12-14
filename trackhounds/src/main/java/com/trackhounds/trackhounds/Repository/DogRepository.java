package com.trackhounds.trackhounds.Repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.trackhounds.trackhounds.Dto.DogSummary;
import com.trackhounds.trackhounds.Entity.DogEntity;

/**
 * Repository for Dogs
 */
public interface DogRepository extends JpaRepository<DogEntity, String> {

  /** Every dog without its scores, for lists and for naming the dogs of a cross. */
  @Query("select new com.trackhounds.trackhounds.Dto.DogSummary(d.number, d.name, d.registrationNumber, d.stake, d.owner, "
      + "d.ownerTown, d.ownerState, d.sire, d.dam, d.scratched, d.oneDayOption, d.points) from DogEntity d")
  List<DogSummary> findSummaries();
}
