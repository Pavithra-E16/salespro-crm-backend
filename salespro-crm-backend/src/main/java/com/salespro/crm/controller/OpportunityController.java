package com.salespro.crm.controller;

import com.salespro.crm.dto.request.CreateOpportunityRequest;
import com.salespro.crm.dto.request.UpdateOpportunityRequest;
import com.salespro.crm.dto.request.UpdateOpportunityStageRequest;
import com.salespro.crm.dto.response.ApiResponse;
import com.salespro.crm.dto.response.OpportunityResponse;
import com.salespro.crm.dto.response.PageResponse;
import com.salespro.crm.enums.OpportunityStage;
import com.salespro.crm.service.OpportunityService;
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

import java.time.LocalDate;

/**
 * Sales and opportunity management endpoints.
 *
 * Both roles may use these. A SALES user sees and edits only the deals
 * assigned to them, enforced per row in the service. Deleting is
 * ADMIN-only.
 */
@RestController
@RequestMapping("/api/opportunities")
@RequiredArgsConstructor
public class OpportunityController {

    private final OpportunityService opportunityService;

    /** POST /api/opportunities -> 201 Created */
    @PostMapping
    public ResponseEntity<ApiResponse<OpportunityResponse>> create(
            @Valid @RequestBody CreateOpportunityRequest request) {

        OpportunityResponse created = opportunityService.createOpportunity(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Opportunity created successfully", created));
    }

    /**
     * GET /api/opportunities
     * Query parameters: search, stage, customerId, assignedToId,
     * closeFrom, closeTo (yyyy-MM-dd), openOnly, page, size, sort.
     *
     * openOnly=true returns the live pipeline (everything except WON and
     * LOST); openOnly=false returns only closed deals.
     */
    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<OpportunityResponse>>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) OpportunityStage stage,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) Long assignedToId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate closeFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate closeTo,
            @RequestParam(required = false) Boolean openOnly,
            @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {

        PageResponse<OpportunityResponse> page = opportunityService.getOpportunities(
                search, stage, customerId, assignedToId, closeFrom, closeTo, openOnly, pageable);
        return ResponseEntity.ok(ApiResponse.ok("Opportunities retrieved successfully", page));
    }

    /** GET /api/opportunities/{id} */
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<OpportunityResponse>> getById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Opportunity retrieved successfully", opportunityService.getOpportunityById(id)));
    }

    /** PUT /api/opportunities/{id} */
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<OpportunityResponse>> update(
            @PathVariable Long id,
            @Valid @RequestBody UpdateOpportunityRequest request) {

        return ResponseEntity.ok(ApiResponse.ok(
                "Opportunity updated successfully", opportunityService.updateOpportunity(id, request)));
    }

    /** PATCH /api/opportunities/{id}/stage */
    @PatchMapping("/{id}/stage")
    public ResponseEntity<ApiResponse<OpportunityResponse>> updateStage(
            @PathVariable Long id,
            @Valid @RequestBody UpdateOpportunityStageRequest request) {

        return ResponseEntity.ok(ApiResponse.ok(
                "Opportunity stage updated to " + request.stage(),
                opportunityService.updateStage(id, request.stage())));
    }

    /** DELETE /api/opportunities/{id} -> 204 No Content. ADMIN only. */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        opportunityService.deleteOpportunity(id);
        return ResponseEntity.noContent().build();
    }
}
