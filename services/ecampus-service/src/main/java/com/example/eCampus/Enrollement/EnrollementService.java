package com.example.eCampus.Enrollement;

import com.example.eCampus.Admin.Admin;
import com.example.eCampus.Learner.Learner;
import com.example.eCampus.LearningObject.LearningObject;
import com.example.eCampus.LearningObject.LearningObjectRepository;
import com.example.eCampus.User.CurrentUserService;
import com.example.eCampus.User.UserRepository;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class EnrollementService {

    public record EnrollementRequest(Long learnerId, Long learningObjectId) {}

    public record EnrollementResponse(Long id, Long learnerId, String learnerLogin, Long learningObjectId, String learningObjectTitle) {
        static EnrollementResponse of(Enrollement e) {
            return new EnrollementResponse(e.getId(), e.getLearner().getId(), e.getLearner().getLogin(),
                e.getLearningObject().getId(), e.getLearningObject().getTitle());
        }
    }

    private final EnrollementRepository enrollementRepository;
    private final UserRepository userRepository;
    private final LearningObjectRepository learningObjectRepository;
    private final CurrentUserService currentUserService;

    public EnrollementService(
        EnrollementRepository enrollementRepository,
        UserRepository userRepository,
        LearningObjectRepository learningObjectRepository,
        CurrentUserService currentUserService
    ) {
        this.enrollementRepository = enrollementRepository;
        this.userRepository = userRepository;
        this.learningObjectRepository = learningObjectRepository;
        this.currentUserService = currentUserService;
    }

    // Admins only: fills learnerNames of the independent LOs (no parent) with one query for all of them.
    public <T extends LearningObject> List<T> withLearners(List<T> learningObjects) {
        if (learningObjects.isEmpty() || !(currentUserService.current() instanceof Admin)) {
            return learningObjects;
        }
        List<T> independents = learningObjects.stream().filter(lo -> lo.getParent() == null).toList();
        if (independents.isEmpty()) {
            return learningObjects;
        }
        Map<Long, List<String>> namesById = enrollementRepository
            .findLearnersOf(independents.stream().map(LearningObject::getId).toList())
            .stream()
            .collect(Collectors.groupingBy(LearnerOfLearningObject::learningObjectId,
                Collectors.mapping(LearnerOfLearningObject::learnerName, Collectors.toList())));
        independents.forEach(lo -> lo.setLearnerNames(namesById.getOrDefault(lo.getId(), List.of())));
        return learningObjects;
    }

    public <T extends LearningObject> T withLearners(T learningObject) {
        return withLearners(List.of(learningObject)).get(0);
    }

    public List<EnrollementResponse> getAllEnrollements() {
        return enrollementRepository.findAll().stream().map(EnrollementResponse::of).toList();
    }

    public EnrollementResponse enroll(EnrollementRequest request) {
        if (request == null || request.learnerId() == null || request.learningObjectId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "learnerId and learningObjectId are required");
        }
        if (!(userRepository.findById(request.learnerId()).orElse(null) instanceof Learner learner)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Learner not found");
        }
        LearningObject learningObject = learningObjectRepository.findById(request.learningObjectId())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Learning object not found"));
        if (enrollementRepository.existsByLearnerIdAndLearningObjectId(learner.getId(), learningObject.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Learner is already enrolled in this learning object");
        }
        Enrollement enrollement = new Enrollement();
        enrollement.setLearner(learner);
        enrollement.setLearningObject(learningObject);
        return EnrollementResponse.of(enrollementRepository.save(enrollement));
    }

    public void unenroll(Long id) {
        enrollementRepository.delete(enrollementRepository.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Enrollement not found")));
    }
}
