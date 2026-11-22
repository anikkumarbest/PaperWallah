package com.paperwallah.service;
import com.paperwallah.model.Difficulty;
/** A rule of thumb, NOT a measurement: 1.5 minutes per mark, x0.8 easy, x1.0 medium, x1.3 hard, rounded to half a minute. Teachers can override per question. */
public final class TimeEstimator {
    private TimeEstimator() {}
    public static double suggest(int marks, Difficulty d) {
        double mult = d == Difficulty.EASY ? 0.8 : d == Difficulty.HARD ? 1.3 : 1.0;
        return Math.max(1.0, Math.round(1.5 * marks * mult * 2) / 2.0);
    }
    public static double effective(int marks, Difficulty d, Double manual) { return manual != null && manual > 0 ? manual : suggest(marks, d); }
    public static String fmt(double m) { return m == Math.rint(m) ? String.valueOf((long) m) : String.valueOf(m); }
}
