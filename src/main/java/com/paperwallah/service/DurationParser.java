package com.paperwallah.service;
import java.util.regex.*;
/** Reads free-text durations such as "3 Hours", "90 min", "1.5 hrs", "2h 30m" or a bare number (minutes). Returns null if unreadable. */
public final class DurationParser {
    private DurationParser() {}
    private static final Pattern H = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(?:hours?|hrs?|h)\\b"), M = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(?:minutes?|mins?|m)\\b");
    public static Integer minutes(String s) {
        if (s == null || s.isBlank()) return null; String t = s.toLowerCase().trim(); double total = 0; boolean found = false;
        Matcher h = H.matcher(t); while (h.find()) { total += Double.parseDouble(h.group(1)) * 60; found = true; }
        Matcher m = M.matcher(t); while (m.find()) { total += Double.parseDouble(m.group(1)); found = true; }
        if (!found && t.matches("\\d+(\\.\\d+)?")) { total = Double.parseDouble(t); found = true; }
        return found && total > 0 ? (int) Math.round(total) : null;
    }
}
