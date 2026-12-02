package com.example.eCampus.LearningObject;

import java.time.LocalDate;

public record DuplicateRequest(LocalDate startDate) {

    public static LocalDate startDateOf(DuplicateRequest request) {
        return request == null ? null : request.startDate();
    }
}
