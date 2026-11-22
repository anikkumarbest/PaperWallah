package com.paperwallah.model;
/** Bloom's taxonomy level. UNKNOWN means not classified yet; nothing forces a level on a question. */
public enum Bloom {
    UNKNOWN("Unclassified"), REMEMBER("Remember"), UNDERSTAND("Understand"), APPLY("Apply"), ANALYZE("Analyze"), EVALUATE("Evaluate"), CREATE("Create");
    private final String label; Bloom(String l) { label = l; }
    public String label() { return label; }
    @Override public String toString() { return label; }
    public static Bloom fromDb(String s) { try { return s == null || s.isBlank() ? UNKNOWN : valueOf(s.trim().toUpperCase()); } catch (IllegalArgumentException e) { return UNKNOWN; } }
}
