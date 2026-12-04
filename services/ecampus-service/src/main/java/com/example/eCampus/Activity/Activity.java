package com.example.eCampus.Activity;

import com.example.eCampus.LearningObject.LearningObject;
import com.example.eCampus.Module.Module;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;

@Entity
public class Activity extends LearningObject {
    @Enumerated(EnumType.STRING)
    private ActivityTypes type;
    private int points;
    private int duration;

    // Owning side of Module.activities: null means the activity is independent.
    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "module_id")
    private Module module;

    public Activity() {
    }

    public Activity(Long id, String title, String description, ActivityTypes type, int points) {
        this(id, title, description, type, points, 0);
    }

    public Activity(Long id, String title, String description, ActivityTypes type, int points, int duration) {
        super(id, title, description);
        this.type = type;
        this.points = points;
        this.duration = duration;
    }

    public ActivityTypes getType() {
        return type;
    }

    public void setType(ActivityTypes type) {
        this.type = type;
    }

    public int getPoints() {
        return points;
    }

    public void setPoints(int points) {
        this.points = points;
    }

    public int getDuration() {
        return duration;
    }

    public void setDuration(int duration) {
        this.duration = duration;
    }

    @JsonIgnore
    @Override
    public Module getParent() {
        return module;
    }

    // Call through Module.addActivity so both sides of the relationship stay in sync.
    public void setModule(Module module) {
        this.module = module;
    }

    @Override
    public Activity duplicate() {
        Activity duplicate = new Activity(null, getTitle(), getDescription(), type, points, duration);
        duplicate.setStartDate(getStartDate());
        duplicate.setEndDate(getEndDate());
        return duplicate;
    }
}
