package com.example.notifications;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(OutputCaptureExtension.class)
class NotificationListenerTest {

    private final NotificationListener listener = new NotificationListener(JsonMapper.builder().build());

    @ParameterizedTest
    @EnumSource(NotificationListener.Type.class)
    void receivesLifecycleNotifications(NotificationListener.Type type, CapturedOutput output) {
        listener.onNotification("""
            {"learnerId":7,"learningObjectId":42,"type":"%s","date":"2026-11-12"}
            """.formatted(type));

        assertTrue(output.getOut().contains("Notify learner 7 : learning object 42 " + type + " on 2026-11-12"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "not-json",
        "{\"learnerId\":7,\"learningObjectId\":42,\"type\":\"UNKNOWN\",\"date\":\"2026-11-12\"}",
        "{\"learnerId\":7,\"learningObjectId\":42,\"type\":\"STARTING\"}",
        "{\"learnerId\":-1,\"learningObjectId\":42,\"type\":\"STARTING\",\"date\":\"2026-11-12\"}"
    })
    void rejectsInvalidMessagesForErrorHandlerRecovery(String payload) {
        assertThrows(JacksonException.class, () -> listener.onNotification(payload));
    }

    @Test
    void rejectsJsonNullForErrorHandlerRecovery() {
        assertThrows(NullPointerException.class, () -> listener.onNotification("null"));
    }
}
