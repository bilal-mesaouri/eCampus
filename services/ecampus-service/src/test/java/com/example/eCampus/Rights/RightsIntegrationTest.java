package com.example.eCampus.Rights;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.eCampus.Activity.Activity;
import com.example.eCampus.Activity.ActivityRepository;
import com.example.eCampus.Activity.ActivityTypes;
import com.example.eCampus.Admin.Admin;
import com.example.eCampus.Auth.JwtService;
import com.example.eCampus.Enrollement.Enrollement;
import com.example.eCampus.Enrollement.EnrollementRepository;
import com.example.eCampus.Learner.Learner;
import com.example.eCampus.Module.Module;
import com.example.eCampus.Module.ModuleRepository;
import com.example.eCampus.Program.Program;
import com.example.eCampus.Program.ProgramRepository;
import com.example.eCampus.User.User;
import com.example.eCampus.User.UserRepository;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * Rights checked end to end, through HTTP: JwtFilter -> SecurityConfig -> controller -> service -> RightsService.
 *
 * Layer 1 (SecurityConfig): which roles may call a URL at all -> 401 / 403.
 * Layer 2 (RightsService): which learning objects (LO) a user may see -> 404, or left out of lists.
 *
 * @Transactional: MockMvc runs the request on the test's thread, so the whole request joins the test
 * transaction, and everything saved here is rolled back after each test.
 */
@SpringBootTest(properties = {
    "jwt.secret=integration-test-secret-at-least-32-bytes-long",
    "ecampus.notifications.cron=-"
})
@AutoConfigureMockMvc
@Transactional
class RightsIntegrationTest {

    private static final String JSON_PROGRAM = "{\"title\":\"Updated\",\"description\":\"desc\"}";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProgramRepository programRepository;

    @Autowired
    private ModuleRepository moduleRepository;

    @Autowired
    private ActivityRepository activityRepository;

    @Autowired
    private EnrollementRepository enrollementRepository;

    private Admin level1;
    private Admin level2Creator;
    private Admin level2Other;
    private Admin level3;
    private Learner learner;

    // Tree created by level2Creator: program -> module -> activity. otherProgram belongs to nobody here.
    private Program program;
    private Module module;
    private Activity activity;
    private Program otherProgram;

    @BeforeEach
    void setUp() {
        level1 = userRepository.save(new Admin(null, "it-admin-1", "hash", 1));
        level2Creator = userRepository.save(new Admin(null, "it-admin-2-creator", "hash", 2));
        level2Other = userRepository.save(new Admin(null, "it-admin-2-other", "hash", 2));
        level3 = userRepository.save(new Admin(null, "it-admin-3", "hash", 3));
        learner = userRepository.save(new Learner(null, "it-learner", "hash", null));

        program = new Program();
        program.setTitle("Java");
        program.setCreatedBy(level2Creator);
        program = programRepository.save(program);

        module = new Module(null, "Basics", "desc", 50);
        module.setCreatedBy(level2Creator);
        program.addModule(module);
        module = moduleRepository.save(module);

        activity = new Activity(null, "Quiz", "desc", ActivityTypes.QUIZ, 10);
        activity.setCreatedBy(level2Creator);
        module.addActivity(activity);
        activity = activityRepository.save(activity);

        otherProgram = new Program();
        otherProgram.setTitle("Other");
        otherProgram = programRepository.save(otherProgram);
    }

    // =====================================================================
    // Layer 1: SecurityConfig (URL + role)
    // =====================================================================

    @Test
    void requestWithoutTokenIsRejectedWith401() throws Exception {
        mockMvc.perform(get("/programs"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void level2AdminCanCreateAProgram() throws Exception {
        // Positive control: proves the 403s below come from the role, not from a broken request.
        mockMvc.perform(write(post("/programs"), level2Creator))
            .andExpect(status().isCreated());
    }

    @Test
    void learnerCannotCreateAProgram() throws Exception {
        mockMvc.perform(write(post("/programs"), learner))
            .andExpect(status().isForbidden());
    }

    @Test
    void level3AdminCannotUpdateAProgramEvenWhenAssigned() throws Exception {
        assign(level3, program);

        mockMvc.perform(write(put("/programs/{id}", program.getId()), level3))
            .andExpect(status().isForbidden());
    }

    @Test
    void onlyLevel1AdminsCanAssignAdmins() throws Exception {
        String url = "/admin/learning-objects/{loId}/admins/{adminId}";

        mockMvc.perform(post(url, program.getId(), level3.getId()).with(csrf()).with(token(level2Creator)))
            .andExpect(status().isForbidden());
        mockMvc.perform(post(url, program.getId(), level3.getId()).with(csrf()).with(token(level1)))
            .andExpect(status().isNoContent());
    }

    @Test
    void writeWithoutCsrfTokenIsRejectedEvenForLevel1() throws Exception {
        // Documents current behaviour: writes need a CSRF token, whatever the role.
        mockMvc.perform(post("/programs").with(token(level1))
                .contentType(MediaType.APPLICATION_JSON).content(JSON_PROGRAM))
            .andExpect(status().isForbidden());
    }

    // =====================================================================
    // Layer 2: RightsService (which LO), admins
    // =====================================================================

    @Test
    void level1AdminReadsAnyProgram() throws Exception {
        mockMvc.perform(get("/programs/{id}", otherProgram.getId()).with(token(level1)))
            .andExpect(status().isOk());
    }

    @Test 
    void level1AdminReadsAnyModule() throws Exception {
        mockMvc.perform(get("/modules/{id}", module.getId()).with(token(level1)))
            .andExpect(status().isOk());
    }

    @Test
    void level2CreatorUpdatesTheirProgram() throws Exception {
        mockMvc.perform(write(put("/programs/{id}", program.getId()), level2Creator))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.title").value("Updated"));
    }

    @Test
    void level2AdminGets404OnAProgramTheyNeitherCreatedNorAreAssignedTo() throws Exception {
        // Passes layer 1 (level 2 may PUT) but is stopped by layer 2.
        mockMvc.perform(write(put("/programs/{id}", program.getId()), level2Other))
            .andExpect(status().isNotFound());
    }

    @Test
    void level2AdminAssignedToTheProgramReadsIt() throws Exception {
        assign(level2Other, program);

        mockMvc.perform(get("/programs/{id}", program.getId()).with(token(level2Other)))
            .andExpect(status().isOk());
    }

    @Test
    void level3AdminAssignedToTheProgramReadsItsActivity() throws Exception {
        assign(level3, program);

        mockMvc.perform(get("/activities/{id}", activity.getId()).with(token(level3)))
            .andExpect(status().isOk());
    }

    @Test
    void level3AdminNotAssignedGets404() throws Exception {
        mockMvc.perform(get("/modules/{id}", module.getId()).with(token(level3)))
            .andExpect(status().isNotFound());
    }

    @Test
    void programListOnlyShowsProgramsTheAdminMayAccess() throws Exception {
        mockMvc.perform(get("/programs").with(token(level2Creator)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[*].id", hasItem(program.getId().intValue())))
            .andExpect(jsonPath("$[*].id", not(hasItem(otherProgram.getId().intValue()))));
    }

    @Test 
    void level2AdminCantAddModuleToNotAssignedProgram() throws Exception {
        mockMvc.perform(post("/programs/{programId}/modules/{moduleId}", otherProgram.getId(), module.getId())
                .with(csrf()).with(token(level2Other)))
            .andExpect(status().isNotFound());
    }

    @Test
    void level2AdminCanAddModuleToTheirProgram() throws Exception {
        mockMvc.perform(post("/programs/{programId}/modules/{moduleId}", program.getId(), module.getId())
                .with(csrf()).with(token(level2Creator)))
            .andExpect(status().isOk());
    }

    @Test
    void level2AdminCannotAddActivityToModuleOfProgramTheyAreNotAssignedTo() throws Exception {
        mockMvc.perform(post("/modules/{moduleId}/activities/{activityId}", module.getId(), activity.getId())
                .with(csrf()).with(token(level2Other)))
            .andExpect(status().isNotFound());
    }
    // =====================================================================
    // Layer 2: RightsService (which LO), learners
    // =====================================================================

    @Test
    void learnerEnrolledOnTheProgramReadsItsActivity() throws Exception {
        enroll(learner, program);

        mockMvc.perform(get("/activities/{id}", activity.getId()).with(token(learner)))
            .andExpect(status().isOk());
    }

    @Test
    void learnerNotEnrolledGets404() throws Exception {
        mockMvc.perform(get("/programs/{id}", program.getId()).with(token(learner)))
            .andExpect(status().isNotFound());
    }

    @Test
    void enrolledLearnerGets404OnceTheProgramHasEnded() throws Exception {
        enroll(learner, program);
        program.setEndDate(LocalDate.now().minusDays(1));
        programRepository.save(program);

        mockMvc.perform(get("/programs/{id}", program.getId()).with(token(learner)))
            .andExpect(status().isNotFound());
    }

    @Test
    void learnerProgramListOnlyShowsEnrolledPrograms() throws Exception {
        enroll(learner, program);

        mockMvc.perform(get("/programs").with(token(learner)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[*].id", hasItem(program.getId().intValue())))
            .andExpect(jsonPath("$[*].id", not(hasItem(otherProgram.getId().intValue()))));
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    // A real JWT, so the request goes through JwtFilter and CustomUserDetailsService like in production.
    private org.springframework.test.web.servlet.request.RequestPostProcessor token(User user) {
        String jwt = jwtService.generateToken(user.getLogin());
        return request -> {
            request.addHeader("Authorization", "Bearer " + jwt);
            return request;
        };
    }

    private MockHttpServletRequestBuilder write(MockHttpServletRequestBuilder request, User user) {
        return request.with(csrf()).with(token(user))
            .contentType(MediaType.APPLICATION_JSON)
            .content(JSON_PROGRAM);
    }

    private void assign(Admin admin, Program target) {
        target.getAssignedAdmins().add(admin);
        programRepository.save(target);
    }

    private void enroll(Learner enrolled, Program target) {
        Enrollement enrollement = new Enrollement();
        enrollement.setLearner(enrolled);
        enrollement.setLearningObject(target);
        enrollementRepository.save(enrollement);
    }
}
