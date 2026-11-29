package com.salespro.crm.controller;

import com.salespro.crm.dto.request.CreateActivityRequest;
import com.salespro.crm.dto.request.UpdateActivityRequest;
import com.salespro.crm.dto.request.UpdateActivityStatusRequest;
import com.salespro.crm.dto.response.ActivityResponse;
import com.salespro.crm.dto.response.ApiResponse;
import com.salespro.crm.dto.response.PageResponse;
import com.salespro.crm.enums.ActivityStatus;
import com.salespro.crm.enums.ActivityType;
import com.salespro.crm.service.ActivityService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;

/**
 * Follow-up and activity management endpoints.
 *
 * Both roles may use these; a SALES user sees and edits only the
 * follow-ups assigned to them. Deleting is ADMIN-only.
 *
 * Note the route order: /upcoming and /overdue are declared before
 * /{id} so they are matched as literal paths rather than being treated
 * as an id.
 */
@RestController
@RequestMapping("/api/activities")
@RequiredArgsConstructor
public class ActivityController {

    private final ActivityService activityService;

    /** POST /api/activities -> 201 Created */
    @PostMapping
    public ResponseEntity<ApiResponse<ActivityResponse>> create(
            @Valid @RequestBody CreateActivityRequest request) {

        ActivityResponse created = activityService.createActivity(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Activity created successfully", created));
    }

    /**
     * GET /api/activities
     * Query parameters: search, type, status, assignedToId, leadId,
     * customerId, dueFrom, dueTo (ISO date-time), overdue, page, size, sort.
     */
    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<ActivityResponse>>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) ActivityType type,
            @RequestParam(required = false) ActivityStatus status,
            @RequestParam(required = false) Long assignedToId,
            @RequestParam(required = false) Long leadId,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dueFrom,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime dueTo,
            @RequestParam(required = false) Boolean overdue,
            @PageableDefault(size = 20, sort = "dueDate", direction = Sort.Direction.ASC) Pageable pageable) {

        PageResponse<ActivityResponse> page = activityService.getActivities(
                search, type, status, assignedToId, leadId, customerId, dueFrom, dueTo, overdue, pageable);
        return ResponseEntity.ok(ApiResponse.ok("Activities retrieved successfully", page));
    }

    /**
     * GET /api/activities/upcoming
     * Pending follow-ups due now or later, soonest first.
     * Optional ?withinDays=7 narrows it to the coming week.
     */
    @GetMapping("/upcoming")
    public ResponseEntity<ApiResponse<PageResponse<ActivityResponse>>> upcoming(
            @RequestParam(required = false) Integer withinDays,
            @PageableDefault(size = 20) Pageable pageable) {

        PageResponse<ActivityResponse> page = activityService.getUpcoming(withinDays, pageable);
        return ResponseEntity.ok(ApiResponse.ok("Upcoming activities retrieved successfully", page));
    }

    /**
     * GET /api/activities/overdue
     * Pending follow-ups whose due date has passed, oldest first.
     */
    @GetMapping("/overdue")
    public ResponseEntity<ApiResponse<PageResponse<ActivityResponse>>> overdue(
            @PageableDefault(size = 20) Pageable pageable) {

        PageResponse<ActivityResponse> page = activityService.getOverdue(pageable);
        return ResponseEntity.ok(ApiResponse.ok("Overdue activities retrieved successfully", page));
    }

    /** GET /api/activities/{id} */
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ActivityResponse>> getById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Activity retrieved successfully", activityService.getActivityById(id)));
    }

    /** PUT /api/activities/{id} */
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<ActivityResponse>> update(
            @PathVariable Long id,
            @Valid @RequestBody UpdateActivityRequest request) {

        return ResponseEntity.ok(ApiResponse.ok(
                "Activity updated successfully", activityService.updateActivity(id, request)));
    }

    /** PATCH /api/activities/{id}/complete - marks done and stamps the time. */
    @PatchMapping("/{id}/complete")
    public ResponseEntity<ApiResponse<ActivityResponse>> complete(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Activity marked as completed", activityService.completeActivity(id)));
    }

    /**
     * PATCH /api/activities/{id}/status - cancel or reopen a follow-up.
     *
     * /complete covers the common case your endpoint list specifies;
     * this covers cancelling and reopening, which your feature list
     * requires but that endpoint cannot express.
     */
    @PatchMapping("/{id}/status")
    public ResponseEntity<ApiResponse<ActivityResponse>> updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateActivityStatusRequest request) {

        return ResponseEntity.ok(ApiResponse.ok(
                "Activity status updated to " + request.status(),
                activityService.updateStatus(id, request.status())));
    }

    /** DELETE /api/activities/{id} -> 204 No Content. ADMIN only. */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        activityService.deleteActivity(id);
        return ResponseEntity.noContent().build();
    }
}
