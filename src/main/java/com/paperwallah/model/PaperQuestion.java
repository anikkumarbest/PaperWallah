package com.paperwallah.model;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
/** A snapshot copy of a question inside a paper; independent of the bank. */
public class PaperQuestion implements Serializable {
    private static final long serialVersionUID = 1L;
    private Integer originalQuestionId; // null for manually written questions
    private String questionContent, answerContent, topic, sectionName;
    private int marks;
    private Difficulty difficulty;
    private List<String> imagePaths = new ArrayList<>();
    private Bloom bloom = Bloom.UNKNOWN;
    private Double estimatedMinutes;
    public PaperQuestion(Question q, String section) {
        originalQuestionId = q.getQuestionId(); questionContent = q.getQuestionContent();
        answerContent = q.getAnswerContent(); marks = q.getMarks(); topic = q.getTopic();
        difficulty = q.getDifficulty(); sectionName = section; imagePaths = new ArrayList<>(q.getImagePaths()); bloom = q.getBloom(); estimatedMinutes = q.getEstimatedMinutes();
    }
    public PaperQuestion(String q, String a, int marks, String topic, Difficulty d, String section) {
        questionContent = q; answerContent = a; this.marks = marks; this.topic = topic; difficulty = d; sectionName = section;
    }
    public Integer getOriginalQuestionId() { return originalQuestionId; }
    public void setOriginalQuestionId(Integer id) { originalQuestionId = id; }
    public String getQuestionContent() { return questionContent; }
    public void setQuestionContent(String s) { questionContent = s; }
    public String getAnswerContent() { return answerContent; }
    public void setAnswerContent(String s) { answerContent = s; }
    public int getMarks() { return marks; }
    public void setMarks(int m) { marks = m; }
    public String getTopic() { return topic; }
    public void setTopic(String t) { topic = t; }
    public void setDifficulty(Difficulty d) { difficulty = d; }
    public Difficulty getDifficulty() { return difficulty; }
    public String getSectionName() { return sectionName; }
    public void setSectionName(String s) { sectionName = s; }
    public List<String> getImagePaths() { return imagePaths; }
    public Bloom getBloom() { return bloom == null ? Bloom.UNKNOWN : bloom; } // null when read from papers saved by an older version
    public void setBloom(Bloom b) { bloom = b == null ? Bloom.UNKNOWN : b; }
    public Double getEstimatedMinutes() { return estimatedMinutes; }
    public void setEstimatedMinutes(Double m) { estimatedMinutes = m; }
    public Question toQuestion(int newId) {
        Question q = new Question(newId, questionContent, answerContent, marks, difficulty, topic);
        q.getImagePaths().addAll(imagePaths); q.setBloom(getBloom()); q.setEstimatedMinutes(estimatedMinutes); return q;
    }
}
