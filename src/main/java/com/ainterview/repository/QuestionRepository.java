package com.ainterview.repository;
import com.ainterview.model.Difficulty;
import com.ainterview.model.Question;
import org.apache.commons.lang3.builder.Diff;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface QuestionRepository extends JpaRepository<Question, Long> {
    List<Question> findByDifficulty(Difficulty difficulty);

    List<Question> findByTopic(String topic);

    List<Question> findByCompany(String company);
}
