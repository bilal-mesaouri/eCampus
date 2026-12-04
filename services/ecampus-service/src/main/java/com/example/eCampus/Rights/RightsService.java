package com.example.eCampus.Rights;

import com.example.eCampus.Admin.Admin;
import com.example.eCampus.Enrollement.EnrollementRepository;
import com.example.eCampus.Learner.Learner;
import com.example.eCampus.LearningObject.LearningObject;
import com.example.eCampus.Program.ProgramRepository;
import com.example.eCampus.User.User;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import org.springframework.stereotype.Service;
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

    public RightsService(ProgramRepository programRepository, EnrollementRepository enrollementRepository) {
        this.programRepository = programRepository;
        this.enrollementRepository = enrollementRepository;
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

    // Level 1 sees everything; other admins need to be assigned to a parent program of the LO.
    private boolean canAdminAccess(Admin admin, LearningObject learningObject) {
        return admin.getPrivilegeLevel() == 1
            || programRepository.existsByIdInAndAssignedAdmins_Id(selfAndParentIds(learningObject), admin.getId());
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
