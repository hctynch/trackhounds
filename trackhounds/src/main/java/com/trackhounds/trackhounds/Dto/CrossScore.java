package com.trackhounds.trackhounds.Dto;

/**
 * One dog's line in a cross, as the list of crosses shows it. Read straight
 * from the score table: a score entity brings its dog and every other score of
 * that dog with it, which a list has no use for.
 *
 * @param id            id of the score
 * @param crossId       the cross it belongs to
 * @param crossPosition its place in the crossing order
 * @param dogNumber     the dog
 * @param points        points given
 * @param counted       whether it is the dog's highest in its scoring interval
 * @param timeBucket    the scoring interval, counted from 0
 */
public record CrossScore(Long id, Long crossId, int crossPosition, String dogNumber, int points, boolean counted,
    int timeBucket) {
}
