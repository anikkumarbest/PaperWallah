package com.paperwallah.model;
import java.time.LocalDate;
public record UsageSummary(int count, LocalDate lastUsed) {}
