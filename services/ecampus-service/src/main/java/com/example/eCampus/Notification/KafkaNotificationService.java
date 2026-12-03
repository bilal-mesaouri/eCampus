package com.example.eCampus.Notification;

import com.example.eCampus.Learner.Learner;
import com.example.eCampus.LearningObject.LearningObjectLifecycleEvent;
import java.time.LocalDate;
import java.util.concurrent.ExecutionException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

@Service
public class KafkaNotificationService implements NotificationService {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final String topic;

    public KafkaNotificationService(
        KafkaTemplate<String, String> kafkaTemplate,
        ObjectMapper objectMapper,
        @Value("${ecampus.notifications.topic}") String topic
    ) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.topic = topic;
    }

    @Override
    public void notify(Learner learner, LearningObjectLifecycleEvent event) {
        NotificationRequested notification = new NotificationRequested(
            learner.getId(), event.learningObjectId(), event.type(), event.date());
        String payload = objectMapper.writeValueAsString(notification);

        try {
            kafkaTemplate.send(topic, learner.getId().toString(), payload).get();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while publishing notification for learner " + learner.getId(),
                exception);
        } catch (ExecutionException exception) {
            throw new IllegalStateException("Failed to publish notification for learner " + learner.getId(),
                exception.getCause());
        }
    }

    public record NotificationRequested(
        Long learnerId,
        Long learningObjectId,
        LearningObjectLifecycleEvent.Type type,
        LocalDate date
    ) {
    }
}
