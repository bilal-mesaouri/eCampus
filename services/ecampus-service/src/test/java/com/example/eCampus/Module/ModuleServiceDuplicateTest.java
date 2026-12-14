package com.example.eCampus.Module;

import com.example.eCampus.Enrollement.EnrollementService;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.eCampus.Activity.Activity;
import com.example.eCampus.Activity.ActivityRepository;
import com.example.eCampus.Activity.ActivityTypes;
import com.example.eCampus.Program.ProgramRepository;
import java.time.LocalDate;
import java.util.Optional;
import com.example.eCampus.Rights.RightsService;
import com.example.eCampus.User.CurrentUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class ModuleServiceDuplicateTest {

    private ModuleRepository moduleRepository;
    private ModuleService moduleService;
    private Module original;
    private Activity activity;

    @BeforeEach
    void setUp() {
        moduleRepository = mock(ModuleRepository.class);
        moduleService = new ModuleService(
            moduleRepository, mock(ProgramRepository.class), mock(ActivityRepository.class),
            mock(RightsService.class), mock(CurrentUserService.class), mock(EnrollementService.class));

        original = new Module(1L, "Basics", "First steps", 50);
        original.setStartDate(LocalDate.of(2026, 1, 1));
        original.setEndDate(LocalDate.of(2026, 1, 31));
        activity = new Activity(10L, "Video", "Watch it", ActivityTypes.VIDEO, 20, 15);
        activity.setStartDate(LocalDate.of(2026, 1, 5));
        activity.setEndDate(LocalDate.of(2026, 1, 10));
        original.addActivity(activity);

        when(moduleRepository.findById(1L)).thenReturn(Optional.of(original));
        when(moduleRepository.save(any(Module.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void copiesModuleFieldsWithCopyTitle() {
        Module copy = moduleService.duplicateModule(1L, null);

        assertNotSame(original, copy);
        assertNull(copy.getId());
        assertEquals("Basics (copy)", copy.getTitle());
        assertEquals("First steps", copy.getDescription());
        assertEquals(50, copy.getThreeshold());
        assertEquals(LocalDate.of(2026, 1, 1), copy.getStartDate());
        assertEquals(LocalDate.of(2026, 1, 31), copy.getEndDate());
    }

    @Test
    void activitiesAreDeepCopiedNotShared() {
        Module copy = moduleService.duplicateModule(1L, null);

        assertEquals(1, copy.getActivities().size());
        Activity copiedActivity = copy.getActivities().get(0);
        assertNotSame(activity, copiedActivity);
        assertNull(copiedActivity.getId());
        assertEquals("Video", copiedActivity.getTitle());
        assertEquals(ActivityTypes.VIDEO, copiedActivity.getType());
        assertEquals(20, copiedActivity.getPoints());
        assertEquals(15, copiedActivity.getDuration());
        assertNotSame(original.getActivities(), copy.getActivities());
        assertEquals(1, original.getActivities().size());
    }

    @Test
    void newStartDateShiftsModuleAndItsActivities() {
        Module copy = moduleService.duplicateModule(1L, LocalDate.of(2026, 2, 1));

        assertEquals(LocalDate.of(2026, 2, 1), copy.getStartDate());
        assertEquals(LocalDate.of(2026, 3, 3), copy.getEndDate());
        Activity copiedActivity = copy.getActivities().get(0);
        assertEquals(LocalDate.of(2026, 2, 5), copiedActivity.getStartDate());
        assertEquals(LocalDate.of(2026, 2, 10), copiedActivity.getEndDate());
        assertEquals(LocalDate.of(2026, 1, 5), activity.getStartDate());
        assertEquals(LocalDate.of(2026, 1, 10), activity.getEndDate());
    }

    @Test
    void unknownModuleReturnsNotFound() {
        when(moduleRepository.findById(99L)).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
            ResponseStatusException.class, () -> moduleService.duplicateModule(99L, null));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
    }
}
