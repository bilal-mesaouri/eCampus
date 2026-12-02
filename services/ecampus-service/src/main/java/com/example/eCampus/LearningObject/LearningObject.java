package com.example.eCampus.LearningObject;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;

@Entity
@Inheritance(strategy = InheritanceType.JOINED)
public abstract class LearningObject {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String title;
    private String description;
    private LocalDate startDate;
    private LocalDate endDate;

    protected LearningObject() {
    }

    protected LearningObject(Long id, String title, String description) {
        this.id = id;
        this.title = title;
        this.description = description;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public void setEndDate(LocalDate endDate) {
        this.endDate = endDate;
    }

    public abstract LearningObject duplicate();

    public void prepareAsCopy(LocalDate newStartDate) {
        title = title + " (copy)";
        if (newStartDate != null && startDate != null) {
            shiftDates(ChronoUnit.DAYS.between(startDate, newStartDate));
        }
    }

    public void shiftDates(long days) {
        if (startDate != null) {
            startDate = startDate.plusDays(days);
        }
        if (endDate != null) {
            endDate = endDate.plusDays(days);
        }
    }
}