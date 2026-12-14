package com.example.eCampus.LearningObject;

import com.example.eCampus.Admin.Admin;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Transient;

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

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_id")
    private Admin createdBy;

    @JsonIgnore
    @ManyToMany
    @JoinTable(
        name = "learning_object_admin",
        joinColumns = @JoinColumn(name = "learning_object_id"),
        inverseJoinColumns = @JoinColumn(name = "admin_id")
    )
    private Set<Admin> assignedAdmins = new HashSet<>();

    // Not a column: filled by EnrollementService.withLearners for admins on independent LOs, left out of the JSON when null.
    @Transient
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private List<String> learnerNames;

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

    public Admin getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(Admin createdBy) {
        this.createdBy = createdBy;
    }

    public Set<Admin> getAssignedAdmins() {
        return assignedAdmins;
    }

    // Exposes only the names, never the Admin entities (login, password hash...).
    public List<String> getAssignedAdminNames() {
        return assignedAdmins.stream().map(Admin::getName).toList();
    }

    public List<String> getLearnerNames() {
        return learnerNames;
    }

    public void setLearnerNames(List<String> learnerNames) {
        this.learnerNames = learnerNames;
    }

    // The single direct parent (module of an activity, program of a module), or null when independent.
    @JsonIgnore
    public LearningObject getParent() {
        return null;
    }

    // A missing start or end date means the LO is open on that side.
    public boolean isOpenOn(LocalDate date) {
        return (startDate == null || !date.isBefore(startDate))
            && (endDate == null || !date.isAfter(endDate));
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