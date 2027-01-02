package com.ainterview.service;

import com.ainterview.dto.EvaluationResult;
import com.ainterview.dto.SubmitAnswerRequest;
import com.ainterview.exception.EvaluationException;
import com.ainterview.model.*;
import com.ainterview.repository.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

// Run only against disposable infrastructure created for this test.
@EnabledIfEnvironmentVariable(named = "RUN_BROKER_INTEGRATION_TESTS", matches = "true")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.show-sql=false",
        "spring.task.scheduling.pool.size=2",
        "spring.rabbitmq.listener.simple.concurrency=2"
})
@ActiveProfiles("test")
@Import(EvaluationRetryIntegrationTest.FakeConfig.class)
class EvaluationRetryIntegrationTest {
    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        int pgPort = testPort("RETRY_TEST_PG_PORT", 5432);
        int rabbitPort = testPort("RETRY_TEST_RABBIT_PORT", 5672);
        registry.add("spring.datasource.url",
                () -> "jdbc:postgresql://127.0.0.1:" + pgPort + "/retry_integration");
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.datasource.username", () -> "retry_test");
        registry.add("spring.datasource.password", () -> "retry_test");
        registry.add("spring.rabbitmq.host", () -> "127.0.0.1");
        registry.add("spring.rabbitmq.port", () -> rabbitPort);
        registry.add("spring.rabbitmq.username", () -> "retry_test");
        registry.add("spring.rabbitmq.password", () -> "retry_test");
    }

    private static int testPort(String name, int defaultPort) {
        String value = System.getenv(name);
        if (value == null) {
            throw new IllegalStateException("Missing " + name);
        }
        int port = Integer.parseInt(value);
        if (port < 1024 || port > 65535 || port == defaultPort) {
            throw new IllegalStateException("Expected a disposable test port for " + name);
        }
        return port;
    }

    @TestConfiguration
    static class FakeConfig {
        @Bean
        @Primary
        FlakyEvaluator flakyEvaluator() {
            return new FlakyEvaluator();
        }
    }

    static class FlakyEvaluator implements AnswerEvaluator {
        final AtomicInteger calls = new AtomicInteger();
        volatile boolean block;
        volatile boolean succeedImmediately;
        volatile CountDownLatch entered;
        volatile CountDownLatch release;

        void reset() {
            calls.set(0);
            block = false;
            succeedImmediately = false;
            entered = new CountDownLatch(1);
            release = new CountDownLatch(1);
        }

        @Override
        public EvaluationResult evaluate(EvaluationRequest request) {
            int attempt = calls.incrementAndGet();
            if (block) {
                entered.countDown();
                try {
                    if (!release.await(45, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Test did not release evaluator");
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("Test evaluator interrupted", ex);
                }
            } else if (!succeedImmediately && attempt == 1) {
                throw new EvaluationException("Simulated timeout",
                        EvaluationFailureType.TRANSIENT, null);
            }
            return new EvaluationResult(85, "Test feedback", "O(n)", "O(n)",
                    "Correct approach", "Check edge cases");
        }
    }

    @Autowired private UserRepository users;
    @Autowired private QuestionRepository questions;
    @Autowired private InterviewSessionRepository sessions;
    @Autowired private AnswerSubmissionRepository submissions;
    @Autowired private EvaluationOutboxRepository outbox;
    @Autowired private AnswerSubmissionService submissionService;
    @Autowired private SubmissionResultService resultService;
    @Autowired private FlakyEvaluator evaluator;
    @Autowired private RabbitTemplate rabbitTemplate;
    @MockitoSpyBean private SubmissionClaimService claimService;

    @BeforeEach
    void resetEvaluator() {
        evaluator.reset();
    }

    private record TestFixture(InterviewSession session, Question question, String email) {}

    private TestFixture createFixture() {
        String email = UUID.randomUUID() + "@example.com";
        User user = users.saveAndFlush(User.builder()
                .name("Retry test").email(email).password("test-only").build());
        Question question = questions.saveAndFlush(Question.builder()
                .title("Sum").description("Sum the values")
                .difficulty(Difficulty.EASY).build());
        InterviewSession session = sessions.saveAndFlush(InterviewSession.builder()
                .user(user).status(InterviewStatus.INPROGRESS).build());
        return new TestFixture(session, question, email);
    }

    private Long submitTestAnswer() {
        TestFixture fixture = createFixture();

        SubmitAnswerRequest request = new SubmitAnswerRequest();
        request.setSessionId(fixture.session().getId());
        request.setQuestionId(fixture.question().getId());
        request.setLanguage(ProgrammingLanguage.JAVA);
        request.setCode("class Main {}");
        return submissionService.submitAnswer(request, fixture.email()).getId();
    }

    @Test
    void retriesTransientFailureAndCompletes() throws Exception {
        Long id = submitTestAnswer();

        Instant deadline = Instant.now().plus(Duration.ofSeconds(90));
        AnswerSubmission submission;
        do {
            submission = submissions.findById(id).orElseThrow();
            var events = outbox.findAll().stream()
                    .filter(event -> id.equals(event.getSubmissionId())).toList();
            if (submission.getEvaluationStatus() == EvaluationStatus.COMPLETED
                    && events.size() == 2
                    && events.stream().allMatch(event -> event.getPublishedAt() != null)) {
                assertEquals(2, submission.getEvaluationAttempts());
                assertEquals(85, submission.getScore());
                assertEquals(2, evaluator.calls.get());
                return;
            }
            Thread.sleep(500);
        } while (Instant.now().isBefore(deadline));
        fail("Retry did not complete. Last status: " + submission.getEvaluationStatus()
                + ", attempts: " + submission.getEvaluationAttempts()
                + ", evaluator calls: " + evaluator.calls.get());
    }

    @Test
    void duplicateWhileRunningDoesNotEvaluateTwice() throws Exception {
        evaluator.block = true;
        Long id = submitTestAnswer();
        try {
            assertTrue(evaluator.entered.await(30, TimeUnit.SECONDS),
                    "First delivery did not reach the evaluator");

            CorrelationData confirm = new CorrelationData(UUID.randomUUID().toString());
            rabbitTemplate.convertAndSend("evaluation.exchange", "evaluation.requested",
                    id.toString(), confirm);
            assertTrue(confirm.getFuture().get(5, TimeUnit.SECONDS).ack());
            assertNull(confirm.getReturned());

            // The second listener must reach the claim while the first is blocked.
            verify(claimService, timeout(15000).times(2)).tryClaim(id);
            assertEquals(EvaluationStatus.RUNNING,
                    submissions.findById(id).orElseThrow().getEvaluationStatus());
            assertEquals(1, evaluator.calls.get());
        } finally {
            evaluator.release.countDown();
        }

        Instant deadline = Instant.now().plusSeconds(30);
        AnswerSubmission submission;
        do {
            submission = submissions.findById(id).orElseThrow();
            if (submission.getEvaluationStatus() == EvaluationStatus.COMPLETED) {
                assertEquals(1, submission.getEvaluationAttempts());
                assertEquals(85, submission.getScore());
                assertEquals(1, evaluator.calls.get());
                return;
            }
            Thread.sleep(250);
        } while (Instant.now().isBefore(deadline));
        fail("Submission did not complete: " + submission.getEvaluationStatus());
    }

    @Test
    void expiredWorkerClaimIsRecoveredAndCompletes() throws Exception {
        evaluator.succeedImmediately = true;
        TestFixture fixture = createFixture();
        UUID abandonedToken = UUID.randomUUID();
        AnswerSubmission abandoned = AnswerSubmission.builder()
                .interviewSession(fixture.session())
                .question(fixture.question())
                .language(ProgrammingLanguage.JAVA)
                .code("class Main {}")
                .build();
        // Simulate a worker that committed its claim and then crashed.
        abandoned.startEvaluation(abandonedToken, Instant.now().minusSeconds(1));
        Long id = submissions.saveAndFlush(abandoned).getId();

        Instant deadline = Instant.now().plus(Duration.ofSeconds(90));
        AnswerSubmission submission;
        do {
            submission = submissions.findById(id).orElseThrow();
            var events = outbox.findAll().stream()
                    .filter(event -> id.equals(event.getSubmissionId())).toList();
            if (submission.getEvaluationStatus() == EvaluationStatus.COMPLETED
                    && events.size() == 1
                    && events.getFirst().getPublishedAt() != null) {
                assertEquals(2, submission.getEvaluationAttempts());
                assertEquals(85, submission.getScore());
                assertEquals(1, evaluator.calls.get());
                assertNull(submission.getEvaluationClaimToken());
                assertThrows(IllegalStateException.class, () ->
                        resultService.complete(id, abandonedToken,
                                new EvaluationResult(10, "Stale result", "O(1)", "O(1)",
                                        "None", "None")));
                return;
            }
            Thread.sleep(500);
        } while (Instant.now().isBefore(deadline));
        fail("Expired claim was not recovered: " + submission.getEvaluationStatus()
                + ", attempts: " + submission.getEvaluationAttempts());
    }
}
