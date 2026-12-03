package com.example.notifications;

import java.time.LocalDate;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class NotificationListener {

    private static final Logger log = LoggerFactory.getLogger(NotificationListener.class);

    private final ObjectMapper objectMapper;

    public NotificationListener(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = "${ecampus.notifications.topic}")
    public void onNotification(String payload) {
        NotificationRequested notification = Objects.requireNonNull(
            objectMapper.readValue(payload, NotificationRequested.class), "Notification must not be null");
        log.info("Notify learner {} : learning object {} {} on {}",
            notification.learnerId(), notification.learningObjectId(), notification.type(), notification.date());
    }

    public record NotificationRequested(Long learnerId, Long learningObjectId, Type type, LocalDate date) {

        public NotificationRequested {
            Objects.requireNonNull(learnerId, "learnerId is required");
            Objects.requireNonNull(learningObjectId, "learningObjectId is required");
            Objects.requireNonNull(type, "type is required");
            Objects.requireNonNull(date, "date is required");
            if (learnerId <= 0 || learningObjectId <= 0) {
                throw new IllegalArgumentException("learnerId and learningObjectId must be positive");
            }
        }
    }

    public enum Type {
        STARTING,
        ENDING,
        RESCHEDULED
    }
}
