package com.example.eCampus.Program;

import com.example.eCampus.LearningObject.LearningObject;
import com.example.eCampus.Module.Module;
import java.util.ArrayList;
import java.util.List;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;

@Entity
public class Program extends LearningObject {

    // Inverse side: the foreign key lives in Module.program. Deleting a program deletes its modules.
    @OneToMany(mappedBy = "program", cascade = CascadeType.REMOVE)
    private List<Module> modules = new ArrayList<>();

    public Program() {
    }

    public List<Module> getModules() {
        return modules;
    }

    public void addModule(Module module) {
        module.setProgram(this);
        if (!modules.contains(module)) {
            modules.add(module);
        }
    }

    // Replaces the modules: removed ones become independent, new ones point to this program.
    public void setModules(List<Module> newModules) {
        modules.forEach(module -> module.setProgram(null));
        modules = new ArrayList<>();
        if (newModules != null) {
            newModules.forEach(this::addModule);
        }
    }

    @Override
    public Program duplicate() {
        Program duplicate = new Program();
        duplicate.setTitle(getTitle());
        duplicate.setDescription(getDescription());
        duplicate.setStartDate(getStartDate());
        duplicate.setEndDate(getEndDate());
        if (modules != null) {
            modules.forEach(module -> duplicate.addModule(module.duplicate()));
        }
        return duplicate;
    }

    @Override
    public void shiftDates(long days) {
        super.shiftDates(days);
        modules.forEach(module -> module.shiftDates(days));
    }
}