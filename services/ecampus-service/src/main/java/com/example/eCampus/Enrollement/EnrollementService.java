package com.example.eCampus.Enrollement;

import com.example.eCampus.Learner.Learner;
import com.example.eCampus.LearningObject.LearningObject;
import com.example.eCampus.LearningObject.LearningObjectRepository;
import com.example.eCampus.User.UserRepository;
import java.util.List;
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

    public EnrollementService(
        EnrollementRepository enrollementRepository,
        UserRepository userRepository,
        LearningObjectRepository learningObjectRepository
    ) {
        this.enrollementRepository = enrollementRepository;
        this.userRepository = userRepository;
        this.learningObjectRepository = learningObjectRepository;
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
