package com.example.eCampus.Assignment;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/learning-objects/{learningObjectId}/admins/{adminId}")
public class AssignmentController {

    private final AssignmentService assignmentService;

    public AssignmentController(AssignmentService assignmentService) {
        this.assignmentService = assignmentService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void assign(@PathVariable Long learningObjectId, @PathVariable Long adminId) {
        assignmentService.assign(learningObjectId, adminId);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unassign(@PathVariable Long learningObjectId, @PathVariable Long adminId) {
        assignmentService.unassign(learningObjectId, adminId);
    }
}
