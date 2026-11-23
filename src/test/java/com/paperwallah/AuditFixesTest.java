package com.paperwallah;
import com.paperwallah.model.*;
import com.paperwallah.service.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class AuditFixesTest {
    @Test void correctingFromAPaperAlsoUpdatesTopicAndDifficulty() {
        List<Question> bank = new ArrayList<>(List.of(new Question(1, "q", "a", 3, Difficulty.MEDIUM, "A")));
        PaperQuestion pq = new PaperQuestion(bank.get(0), "S"); pq.setTopic("B"); pq.setDifficulty(Difficulty.HARD);
        new QuestionEditService(bank).apply(pq, QuestionEditService.Choice.CORRECT_EXISTING);
        assertEquals("B", bank.get(0).getTopic()); assertEquals(Difficulty.HARD, bank.get(0).getDifficulty());
        PaperQuestion p2 = new PaperQuestion(bank.get(0), "S"); p2.setTopic("C"); new QuestionEditService(bank).apply(p2, QuestionEditService.Choice.PAPER_ONLY);
        assertEquals("B", bank.get(0).getTopic());
    }
    @Test void bankDuplicateDetectionNeedsNoDatabase() {
        List<Question> bank = List.of(new Question(1, "What is a stack?", "x", 2, Difficulty.EASY, "A"), new Question(2, "what is a  STACK", "x", 2, Difficulty.EASY, "A"), new Question(3, "Explain thread scheduling", "y", 3, Difficulty.MEDIUM, "A"));
        List<SimilarPair> r = PaperIntelligenceService.detectBank(bank, new PaperIntelligenceService.DupInputs(Map.of(), Map.of()), 10);
        assertEquals(1, r.size()); assertEquals("EXACT", r.get(0).level());
    }
}
