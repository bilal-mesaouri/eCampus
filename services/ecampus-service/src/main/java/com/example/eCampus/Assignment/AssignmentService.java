package com.example.eCampus.Assignment;

import com.example.eCampus.Admin.Admin;
import com.example.eCampus.Admin.AdminRepository;
import com.example.eCampus.LearningObject.LearningObject;
import com.example.eCampus.Program.ProgramRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class AssignmentService {

    private final ProgramRepository programRepository;
    private final AdminRepository adminRepository;

    public AssignmentService(ProgramRepository programRepository, AdminRepository adminRepository) {
        this.programRepository = programRepository;
        this.adminRepository = adminRepository;
    }

    public void assign(Long learningObjectId, Long adminId) {
        findAssignable(learningObjectId).getAssignedAdmins().add(findAdmin(adminId));
    }

    public void unassign(Long learningObjectId, Long adminId) {
        findAssignable(learningObjectId).getAssignedAdmins().remove(findAdmin(adminId));
    }

    // Only programs can be assigned for now; independent learning objects will be added here later.
    private LearningObject findAssignable(Long learningObjectId) {
        return programRepository.findById(learningObjectId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Program not found"));
    }

    private Admin findAdmin(Long adminId) {
        return adminRepository.findById(adminId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Admin not found"));
    }
}
