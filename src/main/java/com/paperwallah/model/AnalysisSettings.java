package com.paperwallah.model;
/** Target share of marks per difficulty (percent), allowed deviation in percentage points, and the share of marks one topic may take before it is flagged. */
public record AnalysisSettings(double easy, double medium, double hard, double tolerance, double excessPercent) {
    public static AnalysisSettings defaults() { return new AnalysisSettings(30, 50, 20, 10, 30); }
    public double target(Difficulty d) { return d == Difficulty.EASY ? easy : d == Difficulty.MEDIUM ? medium : hard; }
}
