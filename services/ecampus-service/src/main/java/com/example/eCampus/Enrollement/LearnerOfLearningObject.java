package com.example.eCampus.Enrollement;

// One row of EnrollementRepository.findLearnersOf: a learner enrolled in a learning object.
public record LearnerOfLearningObject(Long learningObjectId, String learnerName) {
}
