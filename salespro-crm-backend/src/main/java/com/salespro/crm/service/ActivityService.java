package com.salespro.crm.service;

import com.salespro.crm.dto.request.CreateActivityRequest;
import com.salespro.crm.dto.request.UpdateActivityRequest;
import com.salespro.crm.dto.response.ActivityResponse;
import com.salespro.crm.dto.response.PageResponse;
import com.salespro.crm.enums.ActivityStatus;
import com.salespro.crm.enums.ActivityType;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;

/** Follow-up and activity management use cases. */
public interface ActivityService {

    ActivityResponse createActivity(CreateActivityRequest request);

    PageResponse<ActivityResponse> getActivities(String search, ActivityType type, ActivityStatus status,
                                                  Long assignedToId, Long leadId, Long customerId,
                                                  LocalDateTime dueFrom, LocalDateTime dueTo,
                                                  Boolean overdue, Pageable pageable);

    ActivityResponse getActivityById(Long id);

    ActivityResponse updateActivity(Long id, UpdateActivityRequest request);

    /** Marks the follow-up done and stamps the completion time. */
    ActivityResponse completeActivity(Long id);

    /** Cancels, reopens, or completes a follow-up. */
    ActivityResponse updateStatus(Long id, ActivityStatus status);

    void deleteActivity(Long id);

    /** Pending follow-ups due now or later, soonest first. */
    PageResponse<ActivityResponse> getUpcoming(Integer withinDays, Pageable pageable);

    /** Pending follow-ups whose due date has passed, oldest first. */
    PageResponse<ActivityResponse> getOverdue(Pageable pageable);
}
