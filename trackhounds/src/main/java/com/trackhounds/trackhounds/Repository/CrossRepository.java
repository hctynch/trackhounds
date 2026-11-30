package com.trackhounds.trackhounds.Repository;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.trackhounds.trackhounds.Entity.CrossEntity;

/**
 * Repository for crosses (one judge's entry at one time on one day).
 */
public interface CrossRepository extends JpaRepository<CrossEntity, Long> {

  /** Every cross in hunt order: by day, then cross time, then order of entry. */
  List<CrossEntity> findAllByOrderByDayAscTimeAscIdAsc();

  /** The crosses of one day, by cross time, then order of entry. */
  List<CrossEntity> findByDayOrderByTimeAscIdAsc(int day);

  /** One judge's crosses of one day, by cross time, then order of entry. */
  List<CrossEntity> findByDayAndJudgeNumberOrderByTimeAscIdAsc(int day, int judgeNumber);

  /** One judge's crosses of the hunt, in hunt order. */
  List<CrossEntity> findByJudgeNumberOrderByDayAscTimeAscIdAsc(int judgeNumber);

  /** The crosses entered last, newest first: ids grow with the order of entry. */
  List<CrossEntity> findAllByOrderByIdDesc(Pageable pageable);

  /** How many crosses each day has: one row of day and count per day with crosses. */
  @Query("select c.day, count(c) from CrossEntity c group by c.day order by c.day")
  List<Object[]> countPerDay();
}
