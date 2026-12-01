package com.trackhounds.trackhounds.Repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.trackhounds.trackhounds.Entity.CategoryScore;
import com.trackhounds.trackhounds.Enums.ScoreCategory;

/**
 * Repository for hunting and trailing scores.
 */
public interface CategoryScoreRepository extends JpaRepository<CategoryScore, Long> {

  /** Every score of the hunt, in hunt order: by day, then time, then order of entry. */
  List<CategoryScore> findAllByOrderByDayAscTimeAscIdAsc();

  /** The scores of one category, the one entered last first. */
  List<CategoryScore> findByCategoryOrderByIdDesc(ScoreCategory category);

  /** The scores of one category on one day, the one entered last first. */
  List<CategoryScore> findByCategoryAndDayOrderByIdDesc(ScoreCategory category, int day);

  /** Everything one dog was given. */
  List<CategoryScore> findByDogNumber(String dogNumber);

  /** The hunting and trailing points of one dog added together: what they put on its grand total. */
  @Query("select coalesce(sum(c.points), 0) from CategoryScore c where c.dogNumber = :dogNumber")
  long sumPointsByDogNumber(@Param("dogNumber") String dogNumber);

  /** How many scores each day has in each category: one row of category, day and count. */
  @Query("select c.category, c.day, count(c) from CategoryScore c group by c.category, c.day order by c.category, c.day")
  List<Object[]> countPerCategoryAndDay();
}
