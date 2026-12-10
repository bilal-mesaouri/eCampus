package com.example.notifications;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
public class KafkaNotificationConfig {

    private static final Logger log = LoggerFactory.getLogger(KafkaNotificationConfig.class);

    @Bean
    public NewTopic notificationTopic(@Value("${ecampus.notifications.topic}") String topic) {
        return TopicBuilder.name(topic).partitions(1).replicas(1).build();
    }

    @Bean
    public NewTopic notificationDeadLetterTopic(@Value("${ecampus.notifications.topic}") String topic) {
        return TopicBuilder.name(topic + ".DLT").partitions(1).replicas(1).build();
    }

    @Bean
    public DefaultErrorHandler notificationErrorHandler(KafkaTemplate<String, String> kafkaTemplate) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(
            kafkaTemplate, (record, exception) -> new TopicPartition(record.topic() + ".DLT", record.partition()));
        recoverer.setFailIfSendResultIsError(true);
        // Spring Kafka moves the record to the DLT silently: log why, so failures are visible.
        return new DefaultErrorHandler((record, exception) -> {
            log.error("Notification at offset {} failed after retries, sending it to {}.DLT: {}",
                record.offset(), record.topic(), record.value(), exception);
            recoverer.accept(record, exception);
        }, new FixedBackOff(1_000L, 2L));
    }
}
