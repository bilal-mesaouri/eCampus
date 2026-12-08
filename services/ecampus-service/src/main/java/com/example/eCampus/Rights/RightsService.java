package com.example.eCampus.Rights;

import com.example.eCampus.Admin.Admin;
import com.example.eCampus.Enrollement.EnrollementRepository;
import com.example.eCampus.Learner.Learner;
import com.example.eCampus.LearningObject.LearningObject;
import com.example.eCampus.Program.ProgramRepository;
import com.example.eCampus.User.CurrentUserService;
import com.example.eCampus.User.User;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;

/**
 * Single place deciding whether a user may access a learning object (LO).
 * Rights on a program cascade to its modules and their activities.
 */
@Service
@Transactional(readOnly = true)
public class RightsService {

    private final ProgramRepository programRepository;
    private final EnrollementRepository enrollementRepository;
    private final CurrentUserService currentUserService;

    public RightsService(
        ProgramRepository programRepository,
        EnrollementRepository enrollementRepository,
        CurrentUserService currentUserService
    ) {
        this.programRepository = programRepository;
        this.enrollementRepository = enrollementRepository;
        this.currentUserService = currentUserService;
    }

    // 404 rather than 403, so the API does not reveal that the LO exists.
    public void requireAccess(LearningObject learningObject) {
        if (!canAccess(currentUserService.current(), learningObject)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Learning object not found");
        }
    }

    // Keeps only the LOs the current user may access, with the same rules as requireAccess.
    public <T extends LearningObject> List<T> filterAccessible(List<T> learningObjects) {
        User user = currentUserService.current();
        return learningObjects.stream().filter(learningObject -> canAccess(user, learningObject)).toList();
    }

    public boolean canAccess(User user, LearningObject learningObject) {
        if (user instanceof Admin admin) {
            return canAdminAccess(admin, learningObject);
        }
        if (user instanceof Learner learner) {
            return canLearnerAccess(learner, learningObject);
        }
        return false;
    }

    // Level 1 sees everything; other lvl 2 admins need to have created the LO or a parent of it,
    // or to be assigned to a parent program of the LO.
    // lvl 3 admins need this method when enrolling or reading an LO, 
    // they can only access when they are assigned, for write endpoints they are filtered before
    private boolean canAdminAccess(Admin admin, LearningObject learningObject) {
        return admin.getPrivilegeLevel() == 1
            || createdSelfOrParent(admin, learningObject)
            || programRepository.existsByIdInAndAssignedAdmins_Id(selfAndParentIds(learningObject), admin.getId());
    }

    private boolean createdSelfOrParent(Admin admin, LearningObject learningObject) {
        for (LearningObject current = learningObject; current != null; current = current.getParent()) {
            if (current.getCreatedBy() != null && admin.getId().equals(current.getCreatedBy().getId())) {
                return true;
            }
        }
        return false;
    }

    // A learner needs an enrollment on the LO or one of its parents, and today within the LO's dates.
    private boolean canLearnerAccess(Learner learner, LearningObject learningObject) {
        return learningObject.isOpenOn(LocalDate.now())
            && enrollementRepository.existsByLearner_IdAndLearningObject_IdIn(learner.getId(), selfAndParentIds(learningObject));
    }

    // The LO's id and its ancestors' ids: activity -> module -> program, at most one parent each.
    private Set<Long> selfAndParentIds(LearningObject learningObject) {
        Set<Long> ids = new HashSet<>();
        for (LearningObject current = learningObject; current != null; current = current.getParent()) {
            ids.add(current.getId());
        }
        return ids;
    }
}
