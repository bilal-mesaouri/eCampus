package com.example.eCampus.Module;

import com.example.eCampus.Activity.Activity;
import com.example.eCampus.Activity.ActivityRepository;
import com.example.eCampus.Enrollement.EnrollementService;
import com.example.eCampus.Program.Program;
import com.example.eCampus.Program.ProgramRepository;
import com.example.eCampus.Rights.RightsService;
import com.example.eCampus.User.CurrentUserService;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class ModuleService {

    private final ModuleRepository moduleRepository;
    private final ProgramRepository programRepository;
    private final ActivityRepository activityRepository;
    private final RightsService rightsService;
    private final CurrentUserService currentUserService;
    private final EnrollementService enrollementService;
    
    public ModuleService(
        ModuleRepository moduleRepository,
        ProgramRepository programRepository,
        ActivityRepository activityRepository,
        RightsService rightsService,
        CurrentUserService currentUserService,
        EnrollementService enrollementService
    ) {
        this.moduleRepository = moduleRepository;
        this.programRepository = programRepository;
        this.activityRepository = activityRepository;
        this.rightsService = rightsService;
        this.currentUserService = currentUserService;
        this.enrollementService = enrollementService;
    }

    // Loads a module the current user may read or change; 404 otherwise.
    public Module getModuleById(Long id) {
        Module module = moduleRepository.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Module not found"));
        rightsService.requireAccess(module);
        return module;
    }

    // Same as getModuleById, plus the enrolled learners' names for an admin when the module is independent.
    public Module getModuleDetails(Long id) {
        return enrollementService.withLearners(getModuleById(id));
    }
    
    // Create
    public Module createModule(Module module) {
        module.setId(null);
        module.setActivities(resolveActivities(module, module.getActivities()));
        validateDateRange(module);
        module.setCreatedBy(currentUserService.currentAdmin());
        return moduleRepository.save(module);
    }
    
    // Read - Get all modules
    public List<Module> getAllModules() {
        return enrollementService.withLearners(rightsService.filterAccessible(moduleRepository.findAll()));
    }

    public Module duplicateModule(Long id, LocalDate startDate) {
        Module copy = getModuleById(id).duplicate();
        copy.prepareAsCopy(startDate);
        copy.setCreatedBy(currentUserService.currentAdmin());
        return moduleRepository.save(copy);
    }

    public Module addActivityToModule(Long moduleId, Long activityId) {
        Module module = getModuleById(moduleId);
        Activity activity = activityRepository.findById(activityId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Activity not found"));
        rightsService.requireAccess(activity);
        ensureNotInAnotherModule(module, activity);
        inheritActivityDates(module, activity);
        validateActivityDates(module, List.of(activity));
        activityRepository.save(activity);
        module.addActivity(activity);
        return moduleRepository.save(module);
    }
    
    // Update
    public Module updateModule(Long id, Module moduleDetails) {
        Optional<Module> module = moduleRepository.findById(id);
        module.ifPresent(rightsService::requireAccess);
        if (module.isPresent()) {
            Module existingModule = module.get();
            existingModule.setTitle(moduleDetails.getTitle());
            existingModule.setDescription(moduleDetails.getDescription());
            existingModule.setThreeshold(moduleDetails.getThreeshold());
            existingModule.setActivities(resolveActivities(existingModule, moduleDetails.getActivities()));
            if (moduleDetails.getStartDate() != null || moduleDetails.getEndDate() != null) {
                validateDateRange(moduleDetails);
                validateProgramDateRanges(id, moduleDetails);
                existingModule.setStartDate(moduleDetails.getStartDate());
                existingModule.setEndDate(moduleDetails.getEndDate());
            }
            return moduleRepository.save(existingModule);
        }
        return null;
    }

    // An activity has at most one module: attaching it elsewhere must be an explicit detach first.
    private void ensureNotInAnotherModule(Module module, Activity activity) {
        Module owner = activity.getParent();
        if (owner != null && !Objects.equals(owner.getId(), module.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Activity " + activity.getId() + " already belongs to module " + owner.getId());
        }
    }

    // Activities in an update body are references to existing activities, found by id.
    private List<Activity> resolveActivities(Module module, List<Activity> activities) {
        List<Activity> resolvedActivities = new ArrayList<>();
        if (activities == null) {
            return resolvedActivities;
        }
        for (Activity activity : activities) {
            if (activity == null || activity.getId() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Each activity must have an ID");
            }
            Activity existingActivity = activityRepository.findById(activity.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Activity not found"));
            rightsService.requireAccess(existingActivity);
            ensureNotInAnotherModule(module, existingActivity);
            if (!resolvedActivities.contains(existingActivity)) {
                resolvedActivities.add(existingActivity);
            }
        }
        return resolvedActivities;
    }

    private void validateDateRange(Module module) {
        if (module.getStartDate() == null && module.getEndDate() == null) {
            return;
        }
        if (module.getStartDate() == null || module.getEndDate() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Module start and end dates are both required");
        }
        if (module.getStartDate().isAfter(module.getEndDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Module start date must not be after its end date");
        }
    }

    private void validateActivityDates(Module module, List<Activity> activities) {
        if (activities.isEmpty()) {
            return;
        }
        if (module.getStartDate() != null && module.getEndDate() != null
            && module.getStartDate().isAfter(module.getEndDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Module start date must not be after its end date");
        }

        for (Activity activity : activities) {
            if (activity.getStartDate() != null && activity.getEndDate() != null
                && activity.getStartDate().isAfter(activity.getEndDate())) {
                throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Activity start date must not be after its end date"
                );
            }
            if ((module.getStartDate() != null && activity.getStartDate() != null
                    && activity.getStartDate().isBefore(module.getStartDate()))
                || (module.getEndDate() != null && activity.getEndDate() != null
                    && activity.getEndDate().isAfter(module.getEndDate()))) {
                throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Activity dates must be within the module dates"
                );
            }
        }
    }

    private void inheritActivityDates(Module module, Activity activity) {
        if (activity.getStartDate() == null && module.getStartDate() != null) {
            activity.setStartDate(module.getStartDate());
        }
        if (activity.getEndDate() == null && module.getEndDate() != null) {
            activity.setEndDate(module.getEndDate());
        }
    }

    private void validateProgramDateRanges(Long moduleId, Module module) {
        for (Program program : programRepository.findByModules_Id(moduleId)) {
            if (program.getStartDate() != null && program.getEndDate() != null
                && program.getStartDate().isAfter(program.getEndDate())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Program start date must not be after its end date");
            }
            if ((program.getStartDate() != null && module.getStartDate() != null
                    && module.getStartDate().isBefore(program.getStartDate()))
                || (program.getEndDate() != null && module.getEndDate() != null
                    && module.getEndDate().isAfter(program.getEndDate()))) {
                throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Module dates must be within the program dates"
                );
            }
        }
    }
    
    // Delete
    public void deleteModule(Long id) {
        moduleRepository.delete(getModuleById(id));
    }
}
