package com.paperwallah.service;
import com.paperwallah.model.Bloom;
import java.util.*;
/** Optional, rule-based hint from the first action verb in the question. It is a suggestion only: it can be wrong, and the teacher decides. */
public final class BloomSuggester {
    private BloomSuggester() {}
    public record Suggestion(Bloom level, String verb) {}
    private static final Map<String, Bloom> VERBS = new HashMap<>();
    static {
        for (String v : "define list state name identify recall what which".split(" ")) VERBS.put(v, Bloom.REMEMBER);
        for (String v : "explain describe differentiate distinguish summarize summarise illustrate discuss interpret classify".split(" ")) VERBS.put(v, Bloom.UNDERSTAND);
        for (String v : "write implement solve calculate compute demonstrate apply".split(" ")) VERBS.put(v, Bloom.APPLY);
        for (String v : "analyze analyse compare contrast examine trace debug".split(" ")) VERBS.put(v, Bloom.ANALYZE);
        for (String v : "evaluate justify critique assess judge recommend".split(" ")) VERBS.put(v, Bloom.EVALUATE);
        for (String v : "design create develop construct propose formulate".split(" ")) VERBS.put(v, Bloom.CREATE);
    }
    public static Suggestion suggest(String text) {
        for (TextUtil.Token t : TextUtil.tokenize(text)) { Bloom b = VERBS.get(t.text()); if (b != null) return new Suggestion(b, t.text()); }
        return null;
    }
}
