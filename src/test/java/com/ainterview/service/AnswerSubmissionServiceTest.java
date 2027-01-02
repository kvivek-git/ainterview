package com.ainterview.service;

import com.ainterview.dto.SubmitAnswerRequest;
import com.ainterview.model.InterviewSession;
import com.ainterview.model.InterviewStatus;
import com.ainterview.model.ProgrammingLanguage;
import com.ainterview.repository.AnswerSubmissionRepository;
import com.ainterview.repository.EvaluationOutboxRepository;
import com.ainterview.repository.InterviewSessionRepository;
import com.ainterview.repository.QuestionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AnswerSubmissionServiceTest {

    @Mock
    private InterviewSessionRepository sessionRepository;

    @Mock
    private QuestionRepository questionRepository;

    @Mock
    private AnswerSubmissionRepository submissionRepository;

    @Mock
    private EvaluationOutboxRepository outboxRepository;

    @InjectMocks
    private AnswerSubmissionService answerSubmissionService;

    @Test
    void rejectsSubmissionWhenUserDoesNotOwnSession() {
        SubmitAnswerRequest request = new SubmitAnswerRequest();
        request.setSessionId(1L);
        request.setQuestionId(10L);
        request.setLanguage(ProgrammingLanguage.JAVA);
        request.setCode("class Main {}");

        InterviewSession session = InterviewSession.builder()
                .id(1L)
                .status(InterviewStatus.INPROGRESS)
                .build();

        when(sessionRepository.findById(1L))
                .thenReturn(Optional.of(session));
        when(sessionRepository.existsByIdAndUserEmail(1L, "user-b@example.com"))
                .thenReturn(false);

        assertThrows(
                AccessDeniedException.class,
                () -> answerSubmissionService.submitAnswer(
                        request,
                        "user-b@example.com"
                )
        );

        verify(sessionRepository).findById(1L);
        verify(sessionRepository)
                .existsByIdAndUserEmail(1L, "user-b@example.com");

        verifyNoInteractions(
                questionRepository,
                submissionRepository,
                outboxRepository
        );
    }
}
