package com.example.eCampus.Enrollement;

import com.example.eCampus.Learner.Learner;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EnrollementRepository extends JpaRepository<Enrollement, Long> {

    /**
     * Subscribers of a learning object: learners enrolled in it or in one of its ancestors.
     * Each LO has at most one parent: activity -> module -> program.
     */
    @Query("""
        select distinct l from Enrollement e join e.learner l
        where e.learningObject.id = :learningObjectId
           or e.learningObject.id in (select m.program.id from Module m where m.id = :learningObjectId)
           or e.learningObject.id in (select a.module.id from Activity a where a.id = :learningObjectId)
           or e.learningObject.id in (select a.module.program.id from Activity a where a.id = :learningObjectId)
        """)
    List<Learner> findSubscribedLearners(@Param("learningObjectId") Long learningObjectId);

    // Learners enrolled directly in each of the given learning objects, in one query for all of them.
    @Query("""
        select distinct new com.example.eCampus.Enrollement.LearnerOfLearningObject(e.learningObject.id, l.name)
        from Enrollement e join e.learner l
        where e.learningObject.id in :learningObjectIds
        """)
    List<LearnerOfLearningObject> findLearnersOf(@Param("learningObjectIds") Collection<Long> learningObjectIds);

    boolean existsByLearnerIdAndLearningObjectId(Long learnerId, Long learningObjectId);
    boolean existsByLearner_IdAndLearningObject_IdIn(Long learnerId, Collection<Long> learningObjectIds);
}
