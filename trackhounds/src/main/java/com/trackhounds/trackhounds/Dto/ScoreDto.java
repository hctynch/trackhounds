package com.trackhounds.trackhounds.Dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
/**
 * Data Transfer Object for a Score
 */
public class ScoreDto {
    /**
     * day of the score
     */
    private int day;
    /**
     * Start time of the score
     */
    private String startTime;
    /**
     * Judge of the score
     */
    private int judge;
    /**
     * Cross time of the score
     */
    private String crossTime;
    /**
     * Dog numbers of the score
     */
    private String[] dogNumbers;
    /**
     * Scores of the score
     */
    private int[] scores;

    /**
     * Interval of the hunt
     */
    private int interval;

    /**
     * Dog numbers of the cross that are not registered and were skipped: they
     * get no score and are kept with the cross for the judge to check. Left out
     * (null) when every dog of the cross is registered.
     */
    private String[] unregisteredNumbers;

    /**
     * The place each of {@link #unregisteredNumbers} had in the crossing order,
     * counted from 0 among every dog of the cross (the scored ones and the
     * skipped ones together).
     */
    private int[] unregisteredPositions;

    public ScoreDto(int day, String startTime, int judge, String crossTime, String[] dogNumbers, int[] scores, int interval) {
        this.day = day;
        this.startTime = startTime;
        this.judge = judge;
        this.crossTime = crossTime;
        this.dogNumbers = dogNumbers;
        this.scores = scores;
        this.interval = interval;
    }

    /** Convenience for callers that still hold numeric dog numbers. */
    public ScoreDto(int day, String startTime, int judge, String crossTime, int[] dogNumbers, int[] scores, int interval) {
        this(day, startTime, judge, crossTime, toStrings(dogNumbers), scores, interval);
    }

    /**
     * The same cross with dog numbers that are not registered, each at its
     * place in the crossing order.
     *
     * @param numbers   the numbers as the judge wrote them
     * @param positions the place of each, counted from 0 among every dog of the cross
     * @return this cross
     */
    public ScoreDto withUnregistered(String[] numbers, int[] positions) {
        this.unregisteredNumbers = numbers;
        this.unregisteredPositions = positions;
        return this;
    }

    private static String[] toStrings(int[] numbers) {
        if (numbers == null) {
            return null;
        }
        String[] result = new String[numbers.length];
        for (int i = 0; i < numbers.length; i++) {
            result[i] = String.valueOf(numbers[i]);
        }
        return result;
    }

}
