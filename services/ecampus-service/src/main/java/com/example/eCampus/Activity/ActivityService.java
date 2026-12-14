package com.example.eCampus.Activity;

import com.example.eCampus.Enrollement.EnrollementService;
import com.example.eCampus.Rights.RightsService;
import com.example.eCampus.User.CurrentUserService;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class ActivityService {

	private final ActivityRepository activityRepository;
	private final RightsService rightsService;
	private final CurrentUserService currentUserService;
	private final EnrollementService enrollementService;

	public ActivityService(
			ActivityRepository activityRepository,
			RightsService rightsService,
			CurrentUserService currentUserService,
			EnrollementService enrollementService) {
		this.activityRepository = activityRepository;
		this.rightsService = rightsService;
		this.currentUserService = currentUserService;
		this.enrollementService = enrollementService;
	}

	public List<Activity> getAllActivities() {
		return enrollementService.withLearners(rightsService.filterAccessible(activityRepository.findAll()));
	}

	// Loads an activity the current user may read or change; 404 otherwise.
	public Activity getActivityById(Long id) {
		Activity activity = activityRepository.findById(id)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
						"Activity not found with id " + id));
		rightsService.requireAccess(activity);
		return activity;
	}

	// Same as getActivityById, plus the enrolled learners' names for an admin when the activity is independent.
	public Activity getActivityDetails(Long id) {
		return enrollementService.withLearners(getActivityById(id));
	}

	public Activity createActivity(Activity activity) {
		activity.setId(null);
		activity.setCreatedBy(currentUserService.currentAdmin());
		return activityRepository.save(activity);
	}

	public Activity updateActivity(Long id, Activity updatedActivity) {
		Activity activity = getActivityById(id);
		activity.setTitle(updatedActivity.getTitle());
		activity.setDescription(updatedActivity.getDescription());
		activity.setType(updatedActivity.getType());
		activity.setPoints(updatedActivity.getPoints());
		activity.setDuration(updatedActivity.getDuration());
		return activityRepository.save(activity);
	}

	public Activity duplicateActivity(Long id, LocalDate startDate) {
		Activity copy = getActivityById(id).duplicate();
		copy.prepareAsCopy(startDate);
		copy.setCreatedBy(currentUserService.currentAdmin());
		return activityRepository.save(copy);
	}

	public void deleteActivity(Long id) {
		activityRepository.delete(getActivityById(id));
	}
}
