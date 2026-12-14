package com.example.eCampus.Module;

import com.example.eCampus.Activity.Activity;
import com.example.eCampus.LearningObject.LearningObject;
import com.example.eCampus.Program.Program;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.util.ArrayList;
import java.util.List;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;

@Entity 
public class Module extends LearningObject {
    
    private int threeshold;

    // Owning side of Program.modules: null means the module is independent.
    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "program_id")
    private Program program;

    // Inverse side: the foreign key lives in Activity.module. Deleting a module deletes its activities.
    @OneToMany(mappedBy = "module", cascade = {CascadeType.PERSIST, CascadeType.MERGE, CascadeType.REMOVE})
    private List<Activity> activities = new ArrayList<>();

    // Jackson 3 would otherwise build modules with the 4-arg constructor and fail on the missing threeshold.
    @JsonCreator
    public Module() {
    }

    public Module(Long id, String title, String description, int threeshold) {
        super(id, title, description);
        this.threeshold = threeshold;
    }

    public int getThreeshold() {
        return threeshold;
    }

    public List<Activity> getActivities() {
        return activities;
    }

    public void setThreeshold(int threeshold) {
        this.threeshold = threeshold;
    }

    @JsonIgnore
    @Override
    public Program getParent() {
        return program;
    }

    // Call through Program.addModule so both sides of the relationship stay in sync.
    public void setProgram(Program program) {
        this.program = program;
    }

    public void addActivity(Activity activity) {
        activity.setModule(this);
        if (!activities.contains(activity)) {
            activities.add(activity);
        }
    }

    // Replaces the activities: removed ones become independent, new ones point to this module.
    public void setActivities(List<Activity> newActivities) {
        activities.forEach(activity -> activity.setModule(null));
        activities = new ArrayList<>();
        if (newActivities != null) {
            newActivities.forEach(this::addActivity);
        }
    }

    public int getModuleDuration() {
        int totalDuration = 0;
        if (this.activities != null) {
            for (Activity activity : this.activities) {
                totalDuration += activity.getDuration();
            }
        }
        return totalDuration;
    }

    public int getTotalPoints() {
        int totalPoints = 0;
        if (this.activities != null) {
            for (Activity activity : this.activities) {
                totalPoints += activity.getPoints();
            }
        }
        return totalPoints;
    }

    public boolean isCompleted(int completedPoints) {
        return completedPoints >= this.threeshold;
    }

    @Override
    public Module duplicate() {
        Module duplicate = new Module(null, getTitle(), getDescription(), threeshold);
        duplicate.setStartDate(getStartDate());
        duplicate.setEndDate(getEndDate());
        if (activities != null) {
            activities.forEach(activity -> duplicate.addActivity(activity.duplicate()));
        }
        return duplicate;
    }

    @Override
    public void shiftDates(long days) {
        super.shiftDates(days);
        activities.forEach(activity -> activity.shiftDates(days));
    }

}
