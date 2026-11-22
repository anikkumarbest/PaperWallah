package com.paperwallah.model;
/** level: EXACT, VERY_SIMILAR, SAME_CONCEPT or CONFIRMED (teacher said duplicate). decision is the teacher's saved decision, if any. */
public record SimilarPair(String labelA, String labelB, Integer idA, Integer idB, String level, double similarity, String reason, String decision) {}
