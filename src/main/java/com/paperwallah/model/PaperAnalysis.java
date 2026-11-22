package com.paperwallah.model;
import java.util.*;
/** Result of analysing one paper. Difficulty arrays are indexed by Difficulty.ordinal(). */
public record PaperAnalysis(int totalMarks, int questionCount, int syllabusSize, int coveredCount, double coveragePercent,
    Map<String, Integer> topicMarks, List<String> uncovered, List<String> excessTopics, List<String> outsideSyllabus,
    int[] diffMarks, int[] diffCounts, double[] diffMarkPercent, double[] diffCountPercent,
    Map<Bloom, int[]> bloom, double estimatedMinutes, int manualMinutesCount, Integer availableMinutes,
    Map<String, int[]> sections, List<SimilarPair> similar, List<String> warnings, AnalysisSettings settings, Set<Integer> questionIds) {}
