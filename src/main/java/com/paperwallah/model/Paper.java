package com.paperwallah.model;
import java.io.Serializable;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
public class Paper implements Serializable {
    private static final long serialVersionUID = 1L;
    private int paperId;
    private String title, subject, college = "", generationMode, duration = "", instructions = "Answer all questions. Marks are shown beside each question.";
    private LocalDate creationDate = LocalDate.now();
    private List<PaperQuestion> questions = new ArrayList<>();
    private List<String> sections; // order of sections, including empty ones; null in papers saved by older versions
    public Paper(int id, String title, String subject, String mode, List<PaperQuestion> qs) {
        paperId = id; this.title = title; this.subject = subject; generationMode = mode; questions = new ArrayList<>(qs);
    }
    public int getPaperId() { return paperId; }
    public void setPaperId(int id) { paperId = id; }
    public String getTitle() { return title; }
    public String getSubject() { return subject; }
    public String getCollege() { return college == null ? "" : college; }
    public void setCollege(String s) { college = s; }
    public void setTitle(String s) { title = s; }
    public void setSubject(String s) { subject = s; }
    public String getDuration() { return duration == null ? "" : duration; }
    public void setDuration(String s) { duration = s; }
    public String getInstructions() { return instructions == null ? "" : instructions; }
    public void setInstructions(String s) { instructions = s; }
    public String getGenerationMode() { return generationMode; }
    public LocalDate getCreationDate() { return creationDate; }
    public void setCreationDate(LocalDate d) { if (d != null) creationDate = d; }
    public List<PaperQuestion> getQuestions() { return questions; }
    /** The ordered section list. Sections used by questions are added automatically; empty sections are kept. */
    public List<String> getSections() {
        if (sections == null) sections = new ArrayList<>();
        for (PaperQuestion q : questions) if (!sections.contains(q.getSectionName())) sections.add(q.getSectionName());
        return sections;
    }
    public void setSections(List<String> s) { sections = new ArrayList<>(s); }
    /** Keeps questions grouped in section order (stable, so the order inside a section is preserved). */
    public void normalizeSections() { List<String> s = getSections(); questions.sort(java.util.Comparator.comparingInt(q -> s.indexOf(q.getSectionName()))); }
    /** Renames a section; renaming onto an existing name merges the two. */
    public void renameSection(String from, String to) {
        List<String> s = getSections(); int i = s.indexOf(from); if (i < 0 || from.equals(to)) return;
        if (s.contains(to)) s.remove(i); else s.set(i, to);
        for (PaperQuestion q : questions) if (q.getSectionName().equals(from)) q.setSectionName(to);
        normalizeSections();
    }
    public int getTotalMarks() { return questions.stream().mapToInt(PaperQuestion::getMarks).sum(); }
}
