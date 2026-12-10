package com.example.notifications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.List;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

/**
 * Integration test: starts a REAL Kafka broker in Docker and the whole notification-service
 * Spring context, then checks the listener and the dead-letter handling end to end.
 *
 * Unlike NotificationListenerTest (which calls onNotification(...) directly), this test proves
 * the plumbing: application.properties, the @KafkaListener wiring, the error handler and the DLT.
 *
 * Run it (Docker socket + host network let Testcontainers start Kafka from inside the Maven container):
 *   docker run --rm --network host -v /var/run/docker.sock:/var/run/docker.sock \
 *     -v "$PWD":/app -v "$HOME/.m2":/root/.m2 -w /app maven:3.9-eclipse-temurin-21 \
 *     mvn -pl services/notification-service test -Dtest=NotificationKafkaIntegrationTest
 * Without Docker access the class is skipped, not failed.
 */
@SpringBootTest                                  // start the full application context, like in production
@Testcontainers(disabledWithoutDocker = true)     // manage @Container; SKIP the class if Docker is unreachable
@ExtendWith(OutputCaptureExtension.class)        // capture System.out so we can assert on log lines
class NotificationKafkaIntegrationTest {

    // static = one broker for the whole class (started before the Spring context, stopped after).
    // @ServiceConnection = Spring Boot reads the container's random host/port and sets
    // spring.kafka.bootstrap-servers for us. No hard-coded "localhost:9092" in tests.
    @Container
    @ServiceConnection
    static KafkaContainer kafka = new KafkaContainer("apache/kafka:4.1.1");

    // Built by Spring Boot from the spring.kafka.producer.* properties: the test plays the role of eCampus.
    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    // Built from spring.kafka.consumer.*: lets the test create its own consumer to read the DLT.
    @Autowired
    private ConsumerFactory<String, String> consumerFactory;

    // Holds the listener containers created for each @KafkaListener: lets a test stop/start the consumer.
    @Autowired
    private KafkaListenerEndpointRegistry listenerRegistry;

    @Value("${ecampus.notifications.topic}")
    private String topic;

    @Test
    void consumesNotificationPublishedToTopic(CapturedOutput output) throws Exception {
        // .get(): continue only once the broker has stored the record (a send failure fails here, clearly)
        kafkaTemplate.send(topic, "7", """
                {
                "learnerId": 7,
                "learningObjectId": 42,
                "type": "STARTING",
                "date": "2026-11-12"
                }
            """).get();

        // The listener runs on another thread, a little later: retry the assertion instead of sleeping
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            assertThat(output.getOut()).contains(
                "Notify learner 7 : learning object 42 STARTING on 2026-11-12"
            );
        });
    }

    @Test
    void sendsPoisonMessageToDeadLetterTopic() throws Exception {
        String poison = "poisoned message";
        kafkaTemplate.send(topic, "7", poison).get();

        // Own group id: a different group gets its own copy of every message, so it steals nothing from the app.
        // try-with-resources: the consumer is closed even if the assertion fails.
        try (Consumer<String, String> consumer = consumerFactory.createConsumer("dlt-test", null)) {
            consumer.subscribe(List.of(topic + ".DLT"));
            // Waits up to 20 s (the error handler retries twice, 1 s apart, before publishing to the DLT)
            ConsumerRecord<String, String> deadLetter =
                KafkaTestUtils.getSingleRecord(consumer, topic + ".DLT", Duration.ofSeconds(20));

            assertThat(deadLetter.value()).isEqualTo(poison);   // published unchanged, ready to inspect/replay
            assertThat(deadLetter.key()).isEqualTo("7");
        }
    }

    @Test
    void messagesWaitInTopicWhileListenerIsStopped(CapturedOutput output) throws Exception {
        // Simulates the notification service being down: the app's consumer leaves its group
        listenerRegistry.getListenerContainers().forEach(MessageListenerContainer::stop);
        try {
            for (long learnerId = 101; learnerId <= 103; learnerId++) {
                kafkaTemplate.send(topic, String.valueOf(learnerId), """
                    {"learnerId":%d,"learningObjectId":42,"type":"ENDING","date":"2026-11-12"}
                    """.formatted(learnerId)).get();
            }
            // during(...): the condition must stay true for the WHOLE 2 s, i.e. nothing is consumed while stopped
            await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(3))
                .until(() -> !output.getOut().contains("Notify learner 101"));
        } finally {
            // Always restart: the Spring context (and its listener) is shared with the other tests of the class
            listenerRegistry.getListenerContainers().forEach(MessageListenerContainer::start);
        }

        // Restarted, the consumer group resumes from its committed offset: the 3 waiting messages are handled
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(output.getOut())
            .contains("Notify learner 101 : learning object 42 ENDING on 2026-11-12")
            .contains("Notify learner 102 : learning object 42 ENDING on 2026-11-12")
            .contains("Notify learner 103 : learning object 42 ENDING on 2026-11-12"));
    }
}
