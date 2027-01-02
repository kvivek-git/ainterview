package com.ainterview.service;

import com.ainterview.dto.AnswerSubmissionResponse;
import com.ainterview.dto.EvaluationResult;
import com.ainterview.dto.SubmitAnswerRequest;
import com.ainterview.exception.EvaluationException;
import com.ainterview.exception.InterviewSessionException;
import com.ainterview.exception.ResourceNotFoundException;
import com.ainterview.model.*;
import com.ainterview.repository.AnswerSubmissionRepository;
import com.ainterview.repository.EvaluationOutboxRepository;
import com.ainterview.repository.InterviewSessionRepository;
import com.ainterview.repository.QuestionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class AnswerSubmissionService {
    final private InterviewSessionRepository sessionRepository;
    final private QuestionRepository questionRepository;
    final private AnswerSubmissionRepository submissionRepository;
    final private EvaluationOutboxRepository outboxRepository;

    @Transactional
    public AnswerSubmissionResponse submitAnswer(SubmitAnswerRequest request, String email){
        InterviewSession session = sessionRepository.findById(request.getSessionId())
                .orElseThrow(() -> new ResourceNotFoundException("Session not found", request.getSessionId()));

        if(!sessionRepository.existsByIdAndUserEmail(session.getId(), email)) {
            throw new AccessDeniedException("You do not own this interview session");
        }

        if(session.getStatus() != InterviewStatus.INPROGRESS){
            throw new InterviewSessionException("InterviewSession is not active");
        }
        Question question = questionRepository.findById(request.getQuestionId())
                .orElseThrow(() -> new ResourceNotFoundException("Question not found", request.getQuestionId()));

        AnswerSubmission submission = AnswerSubmission.builder()
                .interviewSession(session)
                .question(question)
                .language(request.getLanguage())
                .code(request.getCode())
                .build();
        AnswerSubmission saved = submissionRepository.save(submission);
        outboxRepository.save(
                new EvaluationOutboxEvent(saved.getId(), Instant.now())
        );


        return AnswerSubmissionResponse.builder()
                .id(saved.getId())
                .sessionId(session.getId())
                .questionId(question.getId())
                .language(saved.getLanguage().name())
                .submittedAt(saved.getSubmittedAt())
                .score(saved.getScore())
                .aiFeedback(saved.getAiFeedback())
                .timeComplexity(saved.getTimeComplexity())
                .spaceComplexity(saved.getSpaceComplexity())
                .strengths(saved.getStrengths())
                .improvements(saved.getImprovements())
                .evaluationStatus(saved.getEvaluationStatus().name())
                .evaluationFailureReason(saved.getEvaluationFailureReason())
                .build();
    }
}
