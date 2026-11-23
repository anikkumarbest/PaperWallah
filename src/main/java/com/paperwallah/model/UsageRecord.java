package com.paperwallah.model;
import java.time.LocalDate;
public record UsageRecord(LocalDate usedOn, Integer paperId, String paperTitle) {}
