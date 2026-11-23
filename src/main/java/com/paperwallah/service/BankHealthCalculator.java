package com.paperwallah.service;
import com.paperwallah.model.*;
import java.util.*;
/** Question bank health score out of 100. Every component shows its weight, its fraction and how it was worked out. Pure code: no database access. */
public final class BankHealthCalculator {
    private BankHealthCalculator() {}
    public static final String[] NAMES = {"Topic coverage", "Questions per topic", "Difficulty balance", "Duplicate rate", "Bloom distribution", "Answers and tags"};
    public record Settings(double[] weights, int targetPerTopic) { public static Settings defaults() { return new Settings(new double[]{25, 20, 15, 15, 10, 15}, 5); } }
    public record Component(String name, double weight, double fraction, String explanation) { public double points() { return weight * fraction; } }
    public record Report(double score, List<Component> components, List<String> recommendations, int questions) {}
    /** Ids of questions involved in an identical, very similar or confirmed-duplicate pair. */
    public static Set<Integer> duplicateIds(List<Question> bank, Map<Integer, Set<String>> tags, Map<String, String> decisions) {
        List<SimilarityDetector.Item> items = new ArrayList<>();
        for (Question q : bank) items.add(new SimilarityDetector.Item("#" + q.getQuestionId(), q.getQuestionId(), q.getQuestionContent(), q.getAnswerContent(), q.getTopic()));
        Set<Integer> ids = new HashSet<>();
        for (SimilarPair p : SimilarityDetector.detect(items, tags, decisions, Integer.MAX_VALUE)) if (!p.level().equals("SAME_CONCEPT")) { ids.add(p.idA()); ids.add(p.idB()); }
        return ids;
    }
    private static String list(List<String> l, int max) { return String.join(", ", l.subList(0, Math.min(max, l.size()))) + (l.size() > max ? " (+" + (l.size() - max) + " more)" : ""); }
    public static Report compute(List<Question> bank, Collection<String> syllabus, Map<Integer, Set<String>> tags, Set<Integer> dup, AnalysisSettings target, Settings st) {
        int n = bank.size(); List<String> rec = new ArrayList<>(), topics = new ArrayList<>(new LinkedHashSet<>(syllabus)); String basis = "the active syllabus topics";
        if (topics.isEmpty()) { topics = new ArrayList<>(new TreeSet<>(bank.stream().map(Question::getTopic).toList())); basis = "all topics in the bank (no syllabus is selected)"; }
        Map<String, Integer> perTopic = new HashMap<>(); for (Question q : bank) perTopic.merge(q.getTopic(), 1, Integer::sum);
        List<String> none = new ArrayList<>(), low = new ArrayList<>(); double covered = 0, suff = 0;
        for (String t : topics) { int c = perTopic.getOrDefault(t, 0); if (c > 0) covered++; else none.add(t); suff += Math.min(1.0, (double) c / Math.max(1, st.targetPerTopic())); if (c > 0 && c < st.targetPerTopic()) low.add(t + " (" + c + " of " + st.targetPerTopic() + ")"); }
        double cov = topics.isEmpty() ? 0 : covered / topics.size(), suf = topics.isEmpty() ? 0 : suff / topics.size();
        int[] d = new int[3]; for (Question q : bank) d[q.getDifficulty().ordinal()]++;
        double dist = 0, diff = 0; String dtxt = "no questions";
        if (n > 0) { double[] sh = {d[0] * 100.0 / n, d[1] * 100.0 / n, d[2] * 100.0 / n}; for (Difficulty x : Difficulty.values()) dist += Math.abs(sh[x.ordinal()] - target.target(x)); dist /= 2; diff = Math.max(0, 1 - dist / 100);
            dtxt = "Easy " + Math.round(sh[0]) + "% / Medium " + Math.round(sh[1]) + "% / Hard " + Math.round(sh[2]) + "% against targets " + Math.round(target.easy()) + "/" + Math.round(target.medium()) + "/" + Math.round(target.hard()) + "%";
            for (Difficulty x : Difficulty.values()) if (sh[x.ordinal()] < target.target(x) - target.tolerance()) rec.add("Add more " + x.name().toLowerCase() + " questions (currently " + Math.round(sh[x.ordinal()]) + "% of the bank, target " + Math.round(target.target(x)) + "%).");
        }
        double rate = n == 0 ? 0 : (double) dup.size() / n, dupF = n == 0 ? 0 : Math.max(0, 1 - rate * 5);
        int classified = 0; Set<Bloom> levels = EnumSet.noneOf(Bloom.class); int higher = 0;
        for (Question q : bank) if (q.getBloom() != Bloom.UNKNOWN) { classified++; levels.add(q.getBloom()); if (q.getBloom().ordinal() >= Bloom.APPLY.ordinal()) higher++; }
        double cs = n == 0 ? 0 : (double) classified / n, bloomF = 0.6 * cs + 0.4 * Math.min(1.0, levels.size() / 4.0);
        int noAnswer = 0, noTag = 0; for (Question q : bank) { if (q.getAnswerContent() == null || q.getAnswerContent().isBlank()) noAnswer++; if (tags.getOrDefault(q.getQuestionId(), Set.of()).isEmpty()) noTag++; }
        double comp = n == 0 ? 0 : 1 - (noAnswer + noTag) / (2.0 * n);
        double[] w = st.weights();
        List<Component> cs2 = List.of(
            new Component(NAMES[0], w[0], cov, Math.round(covered) + " of " + topics.size() + " topics in " + basis + " have at least one question."),
            new Component(NAMES[1], w[1], suf, "Average over topics of (questions / target of " + st.targetPerTopic() + " per topic, capped at 1)."),
            new Component(NAMES[2], w[2], diff, dtxt + ". Score = 1 - (distance from target / 100)."),
            new Component(NAMES[3], w[3], dupF, dup.size() + " of " + n + " questions are in identical or very similar pairs (" + Math.round(rate * 100) + "%). Score = 1 - 5 x rate."),
            new Component(NAMES[4], w[4], bloomF, classified + " of " + n + " questions have a Bloom level; " + levels.size() + " different levels used. Score = 0.6 x classified share + 0.4 x (levels / 4)."),
            new Component(NAMES[5], w[5], comp, noAnswer + " question(s) without an answer and " + noTag + " without any tag. Score = 1 - (missing / (2 x questions))."));
        if (n == 0) rec.add(0, "The bank is empty. Add questions first.");
        if (!none.isEmpty()) rec.add("Add questions for topics with no coverage: " + list(none, 5) + ".");
        if (!low.isEmpty()) { low.sort(Comparator.comparing(x -> x)); rec.add("Add more questions for topics below the target: " + list(low, 4) + "."); }
        if (!dup.isEmpty()) rec.add("Review " + dup.size() + " near-duplicate question(s) (Question Bank > Find duplicates).");
        if (noAnswer > 0) rec.add("Add missing answers to " + noAnswer + " question(s).");
        if (noTag > 0) rec.add("Tag " + noTag + " untagged question(s) (Tags tab > Re-tag question bank, or add trigger phrases).");
        if (n > 0 && classified < n) rec.add("Classify the Bloom level of " + (n - classified) + " question(s) (optional, but it improves the analysis).");
        if (classified >= 5 && higher * 100.0 / classified < 20) rec.add("Add application and analysis questions: only " + Math.round(higher * 100.0 / classified) + "% of the classified questions are Apply level or higher.");
        if (rec.isEmpty()) rec.add("Nothing stands out. The bank looks healthy against your current settings.");
        double total = 0, pts = 0; for (Component c : cs2) { total += c.weight(); pts += c.points(); }
        return new Report(total == 0 ? 0 : pts / total * 100.0, cs2, rec, n);
    }
}
