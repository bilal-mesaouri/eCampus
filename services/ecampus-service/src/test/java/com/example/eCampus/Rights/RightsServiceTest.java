package com.example.eCampus.Rights;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.eCampus.Activity.Activity;
import com.example.eCampus.Activity.ActivityTypes;
import com.example.eCampus.Admin.Admin;
import com.example.eCampus.Enrollement.EnrollementRepository;
import com.example.eCampus.Learner.Learner;
import com.example.eCampus.Module.Module;
import com.example.eCampus.Program.Program;
import com.example.eCampus.Program.ProgramRepository;
import com.example.eCampus.User.CurrentUserService;
import com.example.eCampus.User.User;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class RightsServiceTest {

    // Ids above 127 on purpose: Long objects outside the -128..127 cache are distinct instances,
    // so these tests fail if RightsService ever compares ids with == instead of equals.
    private static final Long PROGRAM_ID = 1000L;
    private static final Long MODULE_ID = 2000L;
    private static final Long ACTIVITY_ID = 3000L;
    private static final Long ADMIN_ID = 500L;
    private static final Long LEARNER_ID = 600L;

    private ProgramRepository programRepository;
    private EnrollementRepository enrollementRepository;
    private CurrentUserService currentUserService;
    private RightsService rightsService;

    // Tree used by most tests: program -> module -> activity.
    private Program program;
    private Module module;
    private Activity activity;

    @BeforeEach
    void setUp() {
        programRepository = mock(ProgramRepository.class);
        enrollementRepository = mock(EnrollementRepository.class);
        currentUserService = mock(CurrentUserService.class);
        rightsService = new RightsService(programRepository, enrollementRepository, currentUserService);

        program = new Program();
        program.setId(PROGRAM_ID);
        module = new Module(MODULE_ID, "Module", "desc", 50);
        activity = new Activity(ACTIVITY_ID, "Activity", "desc", ActivityTypes.QUIZ, 10);
        program.addModule(module);
        module.addActivity(activity);
    }

    // ---------- Admins ----------

    @Test
    void level1AdminAccessesAnyLearningObjectWithoutQueryingTheDatabase() {
        Admin admin = admin(1);

        assertTrue(rightsService.canAccess(admin, activity));
        verifyNoInteractions(programRepository, enrollementRepository);
    }

    @Test
    void level2AdminAccessesALearningObjectTheyCreated() {
        Admin admin = admin(2);
        activity.setCreatedBy(admin);

        assertTrue(rightsService.canAccess(admin, activity));
    }

    @Test
    void level2AdminAccessesAnActivityWhenTheyCreatedItsProgram() {
        Admin admin = admin(2);
        program.setCreatedBy(admin);

        assertTrue(rightsService.canAccess(admin, activity));
    }

    @Test
    void creatorIsRecognisedByIdNotByObjectIdentity() {
        Admin loggedIn = admin(2);
        // Another instance with an equal (but not identical) id, as Hibernate may load it.
        Admin creatorLoadedElsewhere = new Admin(Long.valueOf(500L), "admin", "hash", 2);
        activity.setCreatedBy(creatorLoadedElsewhere);

        assertTrue(rightsService.canAccess(loggedIn, activity));
    }

    @Test
    void level2AdminIsDeniedWhenAnotherAdminCreatedTheTreeAndTheyAreNotAssigned() {
        Admin admin = admin(2);
        program.setCreatedBy(new Admin(999L, "other", "hash", 2));

        assertFalse(rightsService.canAccess(admin, activity));
    }

    @Test
    void level2AdminAccessesAnActivityWhenAssignedToItsProgram() {
        Admin admin = admin(2);
        when(programRepository.existsByIdInAndAssignedAdmins_Id(Set.of(ACTIVITY_ID, MODULE_ID, PROGRAM_ID), ADMIN_ID))
            .thenReturn(true);

        assertTrue(rightsService.canAccess(admin, activity));
    }

    @Test
    void level3AdminAccessesWhenAssigned() {
        Admin admin = admin(3);
        when(programRepository.existsByIdInAndAssignedAdmins_Id(anyCollection(), eq(ADMIN_ID))).thenReturn(true);

        assertTrue(rightsService.canAccess(admin, module));
    }

    @Test
    void level3AdminIsDeniedWhenNotAssigned() {
        Admin admin = admin(3);

        assertFalse(rightsService.canAccess(admin, module));
    }

    @Test
    void assignmentLookupOnAModuleUsesOnlyTheModuleAndItsProgram() {
        Admin admin = admin(3);

        rightsService.canAccess(admin, module);

        verify(programRepository).existsByIdInAndAssignedAdmins_Id(Set.of(MODULE_ID, PROGRAM_ID), ADMIN_ID);
    }

    @Test
    void assignmentLookupOnAnIndependentActivityUsesOnlyItsOwnId() {
        Admin admin = admin(3);
        Activity independent = new Activity(4000L, "Alone", "desc", ActivityTypes.QUIZ, 5);

        rightsService.canAccess(admin, independent);

        verify(programRepository).existsByIdInAndAssignedAdmins_Id(Set.of(4000L), ADMIN_ID);
    }

    // ---------- Learners ----------

    @Test
    void learnerEnrolledOnTheProgramAccessesItsActivity() {
        Learner learner = learner();
        when(enrollementRepository.existsByLearner_IdAndLearningObject_IdIn(
            LEARNER_ID, Set.of(ACTIVITY_ID, MODULE_ID, PROGRAM_ID))).thenReturn(true);

        assertTrue(rightsService.canAccess(learner, activity));
    }

    @Test
    void learnerWithoutEnrollmentIsDenied() {
        Learner learner = learner();

        assertFalse(rightsService.canAccess(learner, activity));
    }

    @Test
    void enrolledLearnerIsDeniedAfterTheEndDate() {
        Learner learner = learner();
        activity.setEndDate(LocalDate.now().minusDays(1));
        when(enrollementRepository.existsByLearner_IdAndLearningObject_IdIn(anyLong(), anyCollection()))
            .thenReturn(true);

        assertFalse(rightsService.canAccess(learner, activity));
        // && short-circuits: a closed LO never reaches the database.
        verify(enrollementRepository, never()).existsByLearner_IdAndLearningObject_IdIn(anyLong(), anyCollection());
    }

    @Test
    void enrolledLearnerIsDeniedBeforeTheStartDate() {
        Learner learner = learner();
        activity.setStartDate(LocalDate.now().plusDays(1));
        when(enrollementRepository.existsByLearner_IdAndLearningObject_IdIn(anyLong(), anyCollection()))
            .thenReturn(true);

        assertFalse(rightsService.canAccess(learner, activity));
    }

    @Test
    void enrolledLearnerAccessesOnTheStartAndEndDay() {
        Learner learner = learner();
        activity.setStartDate(LocalDate.now());
        activity.setEndDate(LocalDate.now());
        when(enrollementRepository.existsByLearner_IdAndLearningObject_IdIn(anyLong(), anyCollection()))
            .thenReturn(true);

        assertTrue(rightsService.canAccess(learner, activity));
    }

    // ---------- Other users ----------

    @Test
    void unknownUserTypeIsDenied() {
        User stranger = new User() { };

        assertFalse(rightsService.canAccess(stranger, activity));
    }

    // ---------- requireAccess / filterAccessible (use the current user) ----------

    @Test
    void requireAccessThrows404WhenDenied() {
        when(currentUserService.current()).thenReturn(learner());

        ResponseStatusException exception =
            assertThrows(ResponseStatusException.class, () -> rightsService.requireAccess(activity));
        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
    }

    @Test
    void requireAccessDoesNothingWhenAllowed() {
        when(currentUserService.current()).thenReturn(admin(1));

        assertDoesNotThrow(() -> rightsService.requireAccess(activity));
    }

    @Test
    void filterAccessibleKeepsOnlyAccessibleItemsInOrder() {
        Admin admin = admin(2);
        when(currentUserService.current()).thenReturn(admin);
        Program mine = new Program();
        mine.setId(10L);
        mine.setCreatedBy(admin);
        Program notMine = new Program();
        notMine.setId(11L);
        Program alsoMine = new Program();
        alsoMine.setId(12L);
        alsoMine.setCreatedBy(admin);

        List<Program> result = rightsService.filterAccessible(List.of(mine, notMine, alsoMine));

        assertEquals(List.of(mine, alsoMine), result);
        // The current user is resolved once for the whole list, not once per item.
        verify(currentUserService, times(1)).current();
    }
    

    private Admin admin(int level) {
        return new Admin(ADMIN_ID, "admin", "hash", level);
    }

    private Learner learner() {
        return new Learner(LEARNER_ID, "learner", "hash", null);
    }
}
