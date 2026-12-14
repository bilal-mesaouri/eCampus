package com.example.eCampus.Activity;

import com.example.eCampus.Enrollement.EnrollementService;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.Optional;
import com.example.eCampus.Rights.RightsService;
import com.example.eCampus.User.CurrentUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class ActivityServiceDuplicateTest {

    private static final LocalDate START = LocalDate.of(2026, 1, 1);
    private static final LocalDate END = LocalDate.of(2026, 1, 10);

    private ActivityRepository activityRepository;
    private ActivityService activityService;
    private Activity original;

    @BeforeEach
    void setUp() {
        activityRepository = mock(ActivityRepository.class);
        activityService = new ActivityService(
            activityRepository, mock(RightsService.class), mock(CurrentUserService.class), mock(EnrollementService.class));
        original = new Activity(1L, "Intro", "Read the intro", ActivityTypes.QUIZ, 10, 30);
        original.setStartDate(START);
        original.setEndDate(END);
        when(activityRepository.findById(1L)).thenReturn(Optional.of(original));
        when(activityRepository.save(any(Activity.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void copiesEveryFieldIntoANewActivityWithCopyTitle() {
        Activity copy = activityService.duplicateActivity(1L, null);

        assertNotSame(original, copy);
        assertNull(copy.getId());
        assertEquals("Intro (copy)", copy.getTitle());
        assertEquals("Read the intro", copy.getDescription());
        assertEquals(ActivityTypes.QUIZ, copy.getType());
        assertEquals(10, copy.getPoints());
        assertEquals(30, copy.getDuration());
        assertEquals(START, copy.getStartDate());
        assertEquals(END, copy.getEndDate());
        assertEquals("Intro", original.getTitle());
    }

    @Test
    void newStartDateShiftsBothDatesKeepingTheLength() {
        Activity copy = activityService.duplicateActivity(1L, LocalDate.of(2026, 2, 1));

        assertEquals(LocalDate.of(2026, 2, 1), copy.getStartDate());
        assertEquals(LocalDate.of(2026, 2, 10), copy.getEndDate());
        assertEquals(START, original.getStartDate());
        assertEquals(END, original.getEndDate());
    }

    @Test
    void newStartDateIsIgnoredWhenOriginalHasNoDates() {
        original.setStartDate(null);
        original.setEndDate(null);

        Activity copy = activityService.duplicateActivity(1L, LocalDate.of(2026, 2, 1));

        assertNull(copy.getStartDate());
        assertNull(copy.getEndDate());
    }

    @Test
    void unknownActivityReturnsNotFound() {
        when(activityRepository.findById(99L)).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
            ResponseStatusException.class, () -> activityService.duplicateActivity(99L, null));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
    }
}
