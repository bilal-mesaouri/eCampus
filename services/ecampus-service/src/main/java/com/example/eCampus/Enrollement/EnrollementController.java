package com.example.eCampus.Enrollement;

import com.example.eCampus.Enrollement.EnrollementService.EnrollementRequest;
import com.example.eCampus.Enrollement.EnrollementService.EnrollementResponse;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Admin-only: secured by the "/admin/**" rule in SecurityConfig. */
@RestController
@RequestMapping("/admin/enrollements")
public class EnrollementController {

    private final EnrollementService enrollementService;

    public EnrollementController(EnrollementService enrollementService) {
        this.enrollementService = enrollementService;
    }

    @GetMapping
    public List<EnrollementResponse> getEnrollements() {
        return enrollementService.getAllEnrollements();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EnrollementResponse enroll(@RequestBody EnrollementRequest request) {
        return enrollementService.enroll(request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unenroll(@PathVariable Long id) {
        enrollementService.unenroll(id);
    }
}
