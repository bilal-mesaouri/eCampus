package com.example.eCampus.Program;

import com.example.eCampus.Enrollement.EnrollementService;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.eCampus.Activity.Activity;
import com.example.eCampus.Activity.ActivityTypes;
import com.example.eCampus.Module.Module;
import com.example.eCampus.Module.ModuleRepository;
import java.time.LocalDate;
import java.util.Optional;
import com.example.eCampus.Rights.RightsService;
import com.example.eCampus.User.CurrentUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class ProgramServiceDuplicateTest {

    private ProgramRepository programRepository;
    private ModuleRepository moduleRepository;
    private ProgramService programService;

    @BeforeEach
    void setUp() {
        programRepository = mock(ProgramRepository.class);
        moduleRepository = mock(ModuleRepository.class);
        programService = new ProgramService(
            programRepository, moduleRepository, mock(ApplicationEventPublisher.class),
            mock(RightsService.class), mock(CurrentUserService.class), mock(EnrollementService.class));
        when(programRepository.save(any(Program.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void copiesProgramFieldsWithCopyTitle() {
        Program original = program(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 6, 30));
        when(programRepository.findById(1L)).thenReturn(Optional.of(original));

        Program copy = programService.duplicateProgram(1L, null);

        assertNotSame(original, copy);
        assertNull(copy.getId());
        assertEquals("Java (copy)", copy.getTitle());
        assertEquals("Learn Java", copy.getDescription());
        assertEquals(LocalDate.of(2026, 1, 1), copy.getStartDate());
        assertEquals(LocalDate.of(2026, 6, 30), copy.getEndDate());
        assertEquals("Java", original.getTitle());
    }

    @Test
    void unknownProgramReturnsNotFound() {
        when(programRepository.findById(99L)).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
            ResponseStatusException.class, () -> programService.duplicateProgram(99L, null));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
    }

    @Test
    void fullProgramIsDeepCopiedAndShiftedAtEveryLevel() {
        Program original = program(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 6, 30));
        Module basics = module(2L, "Basics", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 31));
        basics.addActivity(activity(20L, "Syntax", LocalDate.of(2026, 1, 5), LocalDate.of(2026, 1, 20)));
        basics.addActivity(activity(21L, "Types", LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 15)));
        Module advanced = module(3L, "Advanced", LocalDate.of(2026, 4, 1), LocalDate.of(2026, 6, 30));
        advanced.addActivity(activity(30L, "Streams", LocalDate.of(2026, 4, 10), LocalDate.of(2026, 4, 30)));
        original.getModules().add(basics);
        original.getModules().add(advanced);
        when(programRepository.findById(1L)).thenReturn(Optional.of(original));

        // 2026-01-01 -> 2027-01-01 is a 365-day shift
        Program copy = programService.duplicateProgram(1L, LocalDate.of(2027, 1, 1));

        assertEquals("Java (copy)", copy.getTitle());
        assertEquals(LocalDate.of(2027, 1, 1), copy.getStartDate());
        assertEquals(LocalDate.of(2027, 6, 30), copy.getEndDate());
        assertEquals(2, copy.getModules().size());

        for (int m = 0; m < original.getModules().size(); m++) {
            Module originalModule = original.getModules().get(m);
            Module copiedModule = copy.getModules().get(m);
            assertNotSame(originalModule, copiedModule);
            assertNull(copiedModule.getId());
            assertEquals(originalModule.getTitle(), copiedModule.getTitle());
            assertEquals(originalModule.getThreeshold(), copiedModule.getThreeshold());
            assertEquals(originalModule.getStartDate().plusDays(365), copiedModule.getStartDate());
            assertEquals(originalModule.getEndDate().plusDays(365), copiedModule.getEndDate());
            assertEquals(originalModule.getActivities().size(), copiedModule.getActivities().size());

            for (int a = 0; a < originalModule.getActivities().size(); a++) {
                Activity originalActivity = originalModule.getActivities().get(a);
                Activity copiedActivity = copiedModule.getActivities().get(a);
                assertNotSame(originalActivity, copiedActivity);
                assertNull(copiedActivity.getId());
                assertEquals(originalActivity.getTitle(), copiedActivity.getTitle());
                assertEquals(originalActivity.getType(), copiedActivity.getType());
                assertEquals(originalActivity.getPoints(), copiedActivity.getPoints());
                assertEquals(originalActivity.getDuration(), copiedActivity.getDuration());
                assertEquals(originalActivity.getStartDate().plusDays(365), copiedActivity.getStartDate());
                assertEquals(originalActivity.getEndDate().plusDays(365), copiedActivity.getEndDate());
            }
        }

        verify(moduleRepository).saveAll(copy.getModules());

        // the original tree is untouched
        assertEquals("Java", original.getTitle());
        assertEquals(LocalDate.of(2026, 1, 1), original.getStartDate());
        assertEquals(LocalDate.of(2026, 1, 1), basics.getStartDate());
        assertEquals(LocalDate.of(2026, 1, 5), basics.getActivities().get(0).getStartDate());
        assertEquals(Long.valueOf(20L), basics.getActivities().get(0).getId());
    }

    private static Program program(LocalDate start, LocalDate end) {
        Program program = new Program();
        program.setId(1L);
        program.setTitle("Java");
        program.setDescription("Learn Java");
        program.setStartDate(start);
        program.setEndDate(end);
        return program;
    }

    private static Module module(Long id, String title, LocalDate start, LocalDate end) {
        Module module = new Module(id, title, title + " description", 40);
        module.setStartDate(start);
        module.setEndDate(end);
        return module;
    }

    private static Activity activity(Long id, String title, LocalDate start, LocalDate end) {
        Activity activity = new Activity(id, title, title + " description", ActivityTypes.READING, 5, 10);
        activity.setStartDate(start);
        activity.setEndDate(end);
        return activity;
    }
}
