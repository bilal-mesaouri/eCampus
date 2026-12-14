package com.example.eCampus.Module;

import com.example.eCampus.LearningObject.DuplicateRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestBody;

@RestController 
@RequestMapping ("/modules")
public class ModuleController {
    
    private ModuleService moduleService;

    public ModuleController(ModuleService moduleService) {
        this.moduleService = moduleService;
    }
    
    @GetMapping
    public Module[] getModules() {
        return moduleService.getAllModules().toArray(new Module[0]);
    }

    @GetMapping("/{id}")
    public Module getModuleById(@PathVariable Long id) {
        return moduleService.getModuleDetails(id);
    }

    @PostMapping("/{moduleId}/activities/{activityId}")
    public Module addActivityToModule(@PathVariable Long moduleId, @PathVariable Long activityId) {
        return moduleService.addActivityToModule(moduleId, activityId);
    }

    @PostMapping("/{id}/duplicate")
    @ResponseStatus(HttpStatus.CREATED)
    public Module duplicateModule(@PathVariable Long id, @RequestBody(required = false) DuplicateRequest request) {
        return moduleService.duplicateModule(id, DuplicateRequest.startDateOf(request));
    }

    @PostMapping
    public Module createModule(@RequestBody Module module) {
        return moduleService.createModule(module);
    }

    @PutMapping("/{id}")
    public Module updateModule(@PathVariable Long id, @RequestBody Module module) {
        return moduleService.updateModule(id, module);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteModule(@PathVariable Long id) {
        moduleService.deleteModule(id);
    }
}
