package com.ainterview.controller;


import com.ainterview.dto.CandidateQuestionResponse;
import com.ainterview.dto.QuestionDto;
import com.ainterview.model.Question;
import com.ainterview.service.QuestionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/questions")
@RequiredArgsConstructor
public class QuestionController {
    private final QuestionService questionService;

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public Question createQuestion(@RequestBody @Valid QuestionDto dto) {
        return questionService.createQuestion(dto);
    }

    @GetMapping
    public List<CandidateQuestionResponse> getAllQuestions() {

        return questionService.getAllQuestions()
                .stream()
                .map(CandidateQuestionResponse::from)
                .toList();
    }

    @GetMapping("/{id}")
    public CandidateQuestionResponse getQuestionById(@PathVariable Long id) {
        return CandidateQuestionResponse.from(questionService.getQuestionById(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Question updateQuestion(
            @PathVariable Long id,
            @RequestBody @Valid QuestionDto dto
    ) {
        return questionService.updateQuestion(id, dto);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public String deleteQuestion(@PathVariable Long id) {

        questionService.deleteQuestion(id);

        return "Question deleted successfully";
    }
}
