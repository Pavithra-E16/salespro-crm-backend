package com.salespro.crm.service.impl;

import com.salespro.crm.dto.request.CreateActivityRequest;
import com.salespro.crm.dto.request.UpdateActivityRequest;
import com.salespro.crm.dto.response.ActivityResponse;
import com.salespro.crm.dto.response.PageResponse;
import com.salespro.crm.entity.Activity;
import com.salespro.crm.entity.Customer;
import com.salespro.crm.entity.Lead;
import com.salespro.crm.entity.User;
import com.salespro.crm.enums.ActivityStatus;
import com.salespro.crm.enums.ActivityType;
import com.salespro.crm.exception.BusinessRuleException;
import com.salespro.crm.exception.ResourceNotFoundException;
import com.salespro.crm.repository.ActivityRepository;
import com.salespro.crm.repository.CustomerRepository;
import com.salespro.crm.repository.LeadRepository;
import com.salespro.crm.repository.UserRepository;
import com.salespro.crm.security.CurrentUserProvider;
import com.salespro.crm.service.ActivityService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class ActivityServiceImpl implements ActivityService {

    private static final Logger log = LoggerFactory.getLogger(ActivityServiceImpl.class);

    private final ActivityRepository activityRepository;
    private final LeadRepository leadRepository;
    private final CustomerRepository customerRepository;
    private final UserRepository userRepository;
    private final CurrentUserProvider currentUser;

    @Override
    @Transactional
    public ActivityResponse createActivity(CreateActivityRequest request) {
        assertExactlyOneOwner(request.leadId(), request.customerId());

        Activity activity = Activity.builder()
                .title(request.title().trim())
                .description(trimToNull(request.description()))
                .type(request.type())
                .dueDate(request.dueDate())
                .status(ActivityStatus.PENDING)
                // A new follow-up is never already complete.
                .completedAt(null)
                .lead(request.leadId() == null ? null : resolveLead(request.leadId()))
                .customer(request.customerId() == null ? null : resolveCustomer(request.customerId()))
                .assignedTo(resolveAssignee(request.assignedToId()))
                .build();

        Activity saved = activityRepository.save(activity);
        log.info("Created activity id={} type={} due={} lead={} customer={}",
                saved.getId(), saved.getType(), saved.getDueDate(),
                request.leadId(), request.customerId());

        return ActivityResponse.from(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ActivityResponse> getActivities(String search, ActivityType type,
                                                         ActivityStatus status, Long assignedToId,
                                                         Long leadId, Long customerId,
                                                         LocalDateTime dueFrom, LocalDateTime dueTo,
                                                         Boolean overdue, Pageable pageable) {
        if (dueFrom != null && dueTo != null && dueFrom.isAfter(dueTo)) {
            throw new BusinessRuleException("dueFrom must not be after dueTo.");
        }

        return PageResponse.from(
                activityRepository.search(
                        StringUtils.hasText(search) ? search.trim() : null,
                        type,
                        status,
                        assigneeFilter(assignedToId),
                        leadId,
                        customerId,
                        dueFrom,
                        dueTo,
                        overdue,
                        LocalDateTime.now(),
                        pageable),
                ActivityResponse::from);
    }

    @Override
    @Transactional(readOnly = true)
    public ActivityResponse getActivityById(Long id) {
        Activity activity = findOrThrow(id);
        assertCanAccess(activity);
        return ActivityResponse.from(activity);
    }

    @Override
    @Transactional
    public ActivityResponse updateActivity(Long id, UpdateActivityRequest request) {
        Activity activity = findOrThrow(id);
        assertCanAccess(activity);
        assertExactlyOneOwner(request.leadId(), request.customerId());

        activity.setTitle(request.title().trim());
        activity.setDescription(trimToNull(request.description()));
        activity.setType(request.type());
        activity.setDueDate(request.dueDate());

        // Both are set every time: moving a follow-up from a lead to a
        // customer must clear the old side, or the row would hold two
        // owners and violate chk_activity_owner.
        activity.setLead(request.leadId() == null ? null : resolveLead(request.leadId()));
        activity.setCustomer(request.customerId() == null ? null : resolveCustomer(request.customerId()));
        activity.setAssignedTo(resolveAssignee(request.assignedToId()));

        log.info("Updated activity id={}", id);
        return ActivityResponse.from(activity);
    }

    @Override
    @Transactional
    public ActivityResponse completeActivity(Long id) {
        Activity activity = findOrThrow(id);
        assertCanAccess(activity);

        if (activity.getStatus() == ActivityStatus.COMPLETED) {
            throw new BusinessRuleException(
                    "Activity " + id + " is already completed (at " + activity.getCompletedAt() + ").");
        }
        if (activity.getStatus() == ActivityStatus.CANCELLED) {
            throw new BusinessRuleException(
                    "Activity " + id + " was cancelled. Reopen it with "
                            + "PATCH /api/activities/" + id + "/status before completing it.");
        }

        applyStatus(activity, ActivityStatus.COMPLETED);
        log.info("Completed activity id={} at {}", id, activity.getCompletedAt());
        return ActivityResponse.from(activity);
    }

    @Override
    @Transactional
    public ActivityResponse updateStatus(Long id, ActivityStatus status) {
        Activity activity = findOrThrow(id);
        assertCanAccess(activity);

        ActivityStatus previous = activity.getStatus();
        applyStatus(activity, status);

        log.info("Activity id={} status changed from {} to {} (completedAt={})",
                id, previous, status, activity.getCompletedAt());
        return ActivityResponse.from(activity);
    }

    @Override
    @Transactional
    public void deleteActivity(Long id) {
        Activity activity = findOrThrow(id);

        // Nothing references an activity, so there is no foreign key to
        // guard here.
        activityRepository.delete(activity);
        log.info("Deleted activity id={}", id);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ActivityResponse> getUpcoming(Integer withinDays, Pageable pageable) {
        if (withinDays != null && withinDays < 1) {
            throw new BusinessRuleException("withinDays must be at least 1.");
        }

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime until = withinDays == null ? null : now.plusDays(withinDays);

        return PageResponse.from(
                activityRepository.findUpcoming(now, until, assigneeFilter(null), pageable),
                ActivityResponse::from);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ActivityResponse> getOverdue(Pageable pageable) {
        return PageResponse.from(
                activityRepository.findOverdue(LocalDateTime.now(), assigneeFilter(null), pageable),
                ActivityResponse::from);
    }

    // ----------------------------------------------------------------
    // helpers
    // ----------------------------------------------------------------

    /**
     * Keeps status and completedAt consistent, which is the whole reason
     * status is not editable through PUT.
     *
     * Your specification requires a completion timestamp on completed
     * activities. The matching half matters just as much: reopening or
     * cancelling must clear it, otherwise a PENDING row would still claim
     * to have been finished at some point.
     */
    private void applyStatus(Activity activity, ActivityStatus status) {
        activity.setStatus(status);

        if (status == ActivityStatus.COMPLETED) {
            // Preserve the original timestamp if one somehow exists.
            if (activity.getCompletedAt() == null) {
                activity.setCompletedAt(LocalDateTime.now());
            }
        } else {
            activity.setCompletedAt(null);
        }
    }

    /**
     * Enforces "an activity must be associated with exactly one lead or
     * one customer" before the database has to.
     *
     * The chk_activity_owner CHECK constraint would reject a bad row
     * anyway, but as a generic 409; this produces a message that says
     * which of the two mistakes was made.
     */
    private void assertExactlyOneOwner(Long leadId, Long customerId) {
        if (leadId != null && customerId != null) {
            throw new BusinessRuleException(
                    "An activity must belong to either a lead or a customer, not both. "
                            + "Send only leadId or only customerId.");
        }
        if (leadId == null && customerId == null) {
            throw new BusinessRuleException(
                    "An activity must belong to a lead or a customer. "
                            + "Send either leadId or customerId.");
        }
    }

    private Activity findOrThrow(Long id) {
        return activityRepository.findWithRelationsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Activity", id));
    }

    /** A SALES user may only touch follow-ups assigned to them. */
    private void assertCanAccess(Activity activity) {
        if (currentUser.isAdmin()) {
            return;
        }
        Long myId = currentUser.requireId();
        Long ownerId = activity.getAssignedTo() == null ? null : activity.getAssignedTo().getId();

        if (!myId.equals(ownerId)) {
            throw new AccessDeniedException("This activity is not assigned to you.");
        }
    }

    /** null for ADMIN (no filter); the caller's own id for SALES. */
    private Long assigneeFilter(Long requested) {
        return currentUser.isAdmin() ? requested : currentUser.requireId();
    }

    private Lead resolveLead(Long leadId) {
        return leadRepository.findById(leadId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Cannot save activity: lead not found with id " + leadId));
    }

    private Customer resolveCustomer(Long customerId) {
        return customerRepository.findById(customerId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Cannot save activity: customer not found with id " + customerId));
    }

    private User resolveAssignee(Long assignedToId) {
        if (assignedToId == null) {
            return currentUser.isAdmin()
                    ? null
                    : userRepository.getReferenceById(currentUser.requireId());
        }

        if (!currentUser.isAdmin() && !assignedToId.equals(currentUser.requireId())) {
            throw new AccessDeniedException("You can only assign activities to yourself.");
        }

        User assignee = userRepository.findById(assignedToId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Cannot assign activity: user not found with id " + assignedToId));

        if (assignee.getActive() != null && !assignee.getActive()) {
            throw new BusinessRuleException(
                    "Cannot assign an activity to a deactivated user (id " + assignedToId + ").");
        }
        return assignee;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
