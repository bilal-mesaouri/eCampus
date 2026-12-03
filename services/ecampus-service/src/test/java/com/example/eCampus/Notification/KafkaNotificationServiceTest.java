package com.example.eCampus.Notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.eCampus.Learner.Learner;
import com.example.eCampus.LearningObject.LearningObjectLifecycleEvent;
import java.time.LocalDate;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class KafkaNotificationServiceTest {

    private static final String TOPIC = "ecampus.notifications.v1";
    private static final LocalDate DATE = LocalDate.of(2026, 11, 12);

    @Mock
    private KafkaTemplate<String, String> kafkaTemplate;

    private final ObjectMapper objectMapper = JsonMapper.builder().build();
    private final Learner learner = new Learner(7L, "learner", "private-password-hash", "en");

    @ParameterizedTest
    @EnumSource(LearningObjectLifecycleEvent.Type.class)
    void publishesOnlyTheNotificationContractWithLearnerKey(LearningObjectLifecycleEvent.Type type) {
        when(kafkaTemplate.send(eq(TOPIC), eq("7"), anyString()))
            .thenReturn(CompletableFuture.completedFuture(null));

        service().notify(learner, new LearningObjectLifecycleEvent(42L, type, DATE));

        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(kafkaTemplate).send(eq(TOPIC), eq("7"), payload.capture());
        assertEquals(
            objectMapper.readTree("""
                {"learnerId":7,"learningObjectId":42,"type":"%s","date":"2026-11-12"}
                """.formatted(type)),
            objectMapper.readTree(payload.getValue())
        );
    }

    @Test
    void propagatesBrokerFailureInsteadOfReportingSuccess() {
        RuntimeException failure = new RuntimeException("Broker unavailable");
        when(kafkaTemplate.send(eq(TOPIC), eq("7"), anyString()))
            .thenReturn(CompletableFuture.failedFuture(failure));

        IllegalStateException exception = assertThrows(IllegalStateException.class,
            () -> service().notify(learner, new LearningObjectLifecycleEvent(
                42L, LearningObjectLifecycleEvent.Type.STARTING, DATE)));

        assertSame(failure, exception.getCause());
    }

    @Test
    void preservesInterruptWhenWaitingForBrokerAcknowledgement() {
        when(kafkaTemplate.send(eq(TOPIC), eq("7"), anyString()))
            .thenReturn(new CompletableFuture<>());
        Thread.currentThread().interrupt();

        try {
            assertThrows(IllegalStateException.class,
                () -> service().notify(learner, new LearningObjectLifecycleEvent(
                    42L, LearningObjectLifecycleEvent.Type.STARTING, DATE)));
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
    }

    private KafkaNotificationService service() {
        return new KafkaNotificationService(kafkaTemplate, objectMapper, TOPIC);
    }
}
