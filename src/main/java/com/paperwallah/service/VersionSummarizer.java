package com.paperwallah.service;
import com.paperwallah.model.*;
import java.util.*;
/** Describes what changed between two versions of a paper in one short line. Returns null when nothing changed. */
public final class VersionSummarizer {
    private VersionSummarizer() {}
    private static String key(PaperQuestion q) { return q.getOriginalQuestionId() != null ? "id:" + q.getOriginalQuestionId() : "text:" + TextUtil.normalize(q.getQuestionContent()); }
    private static boolean sameContent(PaperQuestion a, PaperQuestion b) {
        return Objects.equals(a.getQuestionContent(), b.getQuestionContent()) && Objects.equals(a.getAnswerContent(), b.getAnswerContent()) && a.getMarks() == b.getMarks() && a.getDifficulty() == b.getDifficulty()
            && a.getBloom() == b.getBloom() && Objects.equals(a.getEstimatedMinutes(), b.getEstimatedMinutes()) && a.getImagePaths().equals(b.getImagePaths()) && Objects.equals(a.getTopic(), b.getTopic());
    }
    public static String summarize(Paper old, Paper neu) {
        List<String> parts = new ArrayList<>(), hdr = new ArrayList<>();
        if (!Objects.equals(old.getTitle(), neu.getTitle())) hdr.add("title"); if (!Objects.equals(old.getSubject(), neu.getSubject())) hdr.add("subject"); if (!Objects.equals(old.getCollege(), neu.getCollege())) hdr.add("college");
        if (!Objects.equals(old.getDuration(), neu.getDuration())) hdr.add("duration"); if (!Objects.equals(old.getInstructions(), neu.getInstructions())) hdr.add("instructions");
        if (!hdr.isEmpty()) parts.add("header changed (" + String.join(", ", hdr) + ")");
        List<PaperQuestion> a = old.getQuestions(), b = neu.getQuestions(); boolean[] used = new boolean[a.size()]; int added = 0, edited = 0, moved = 0, last = -1; boolean reordered = false;
        for (PaperQuestion q : b) {
            int j = -1; for (int i = 0; i < a.size(); i++) if (!used[i] && key(a.get(i)).equals(key(q))) { j = i; break; }
            if (j < 0) { added++; continue; }
            used[j] = true; if (!sameContent(a.get(j), q)) edited++; if (!Objects.equals(a.get(j).getSectionName(), q.getSectionName())) moved++; if (j < last) reordered = true; last = Math.max(last, j);
        }
        int removed = 0; for (boolean u : used) if (!u) removed++;
        if (added > 0) parts.add("+" + added + " question" + (added > 1 ? "s" : "")); if (removed > 0) parts.add("-" + removed + " question" + (removed > 1 ? "s" : ""));
        if (edited > 0) parts.add(edited + " edited"); if (moved > 0) parts.add(moved + " moved to another section"); if (reordered) parts.add("reordered");
        if (!old.getSections().equals(neu.getSections())) parts.add("sections changed (" + String.join(", ", old.getSections()) + " -> " + String.join(", ", neu.getSections()) + ")");
        if (old.getTotalMarks() != neu.getTotalMarks()) parts.add("total marks " + old.getTotalMarks() + " -> " + neu.getTotalMarks());
        return parts.isEmpty() ? null : String.join("; ", parts);
    }
}
