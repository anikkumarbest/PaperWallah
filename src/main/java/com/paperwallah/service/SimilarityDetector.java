package com.paperwallah.service;
import com.paperwallah.model.*;
import java.util.*;
/** Warns about duplicate and similar questions. It never deletes anything. */
public final class SimilarityDetector {
    private SimilarityDetector() {}
    public record Item(String label, Integer id, String text, String answer, String topic) {}
    public static final double VERY_SIMILAR = 0.80;
    public static String key(int a, int b) { return Math.min(a, b) + "-" + Math.max(a, b); }
    private static int rank(String level) { return switch (level) { case "CONFIRMED" -> 0; case "EXACT" -> 1; case "VERY_SIMILAR" -> 2; default -> 3; }; }
    /** decisions: "a-b" -> DUPLICATE, RELATED_DISTINCT or NOT_RELATED. The last two silence the warning. */
    public static List<SimilarPair> detect(List<Item> items, Map<Integer, Set<String>> tags, Map<String, String> decisions, int limit) {
        List<Question> temp = new ArrayList<>(); for (int i = 0; i < items.size(); i++) temp.add(new Question(i + 1, items.get(i).text(), items.get(i).answer() == null ? "" : items.get(i).answer(), 1, Difficulty.MEDIUM, ""));
        TextIndex idx = new TextIndex(temp); List<SimilarPair> out = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) for (int j = i + 1; j < items.size(); j++) {
            Item a = items.get(i), b = items.get(j); double sim = TextIndex.cosine(idx.vector(i + 1), idx.vector(j + 1)); String dec = null, level = null, reason = null;
            if (a.id() != null && b.id() != null) dec = decisions.get(key(a.id(), b.id()));
            if ("NOT_RELATED".equals(dec) || "RELATED_DISTINCT".equals(dec)) continue;
            boolean sameId = a.id() != null && a.id().equals(b.id());
            if (sameId) { level = "EXACT"; reason = "The same bank question is used twice"; }
            else if (!TextUtil.normalize(a.text()).isEmpty() && TextUtil.normalize(a.text()).equals(TextUtil.normalize(b.text()))) { level = "EXACT"; reason = "Identical wording after ignoring case, spaces and punctuation"; }
            else if (sim >= VERY_SIMILAR) { level = "VERY_SIMILAR"; reason = "Very similar wording (" + Math.round(sim * 100) + "%)"; }
            else if (a.id() != null && b.id() != null && !a.topic().isBlank() && a.topic().equals(b.topic())) {
                Set<String> shared = new TreeSet<>(tags.getOrDefault(a.id(), Set.of())); shared.retainAll(tags.getOrDefault(b.id(), Set.of()));
                if (shared.size() >= 2 && sim >= 0.3) { level = "SAME_CONCEPT"; reason = "Same topic and shared tags " + String.join(", ", shared) + " (wording " + Math.round(sim * 100) + "% similar)"; }
            }
            if ("DUPLICATE".equals(dec)) { level = "CONFIRMED"; reason = "You marked this pair as a duplicate"; }
            if (level != null) out.add(new SimilarPair(a.label(), b.label(), a.id(), b.id(), level, sim, reason, dec));
        }
        out.sort((x, y) -> { int c = Integer.compare(rank(x.level()), rank(y.level())); return c != 0 ? c : Double.compare(y.similarity(), x.similarity()); });
        return out.subList(0, Math.min(limit, out.size()));
    }
}
