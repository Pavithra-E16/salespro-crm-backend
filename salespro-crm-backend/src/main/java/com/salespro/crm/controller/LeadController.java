package com.salespro.crm.controller;

import com.salespro.crm.dto.request.ConvertLeadRequest;
import com.salespro.crm.dto.request.CreateLeadRequest;
import com.salespro.crm.dto.request.UpdateLeadRequest;
import com.salespro.crm.dto.request.UpdateLeadStatusRequest;
import com.salespro.crm.dto.response.ApiResponse;
import com.salespro.crm.dto.response.CustomerResponse;
import com.salespro.crm.dto.response.LeadResponse;
import com.salespro.crm.dto.response.PageResponse;
import com.salespro.crm.enums.LeadStatus;
import com.salespro.crm.service.LeadService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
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

/**
 * Lead management endpoints.
 *
 * Both ADMIN and SALES may use these, unlike /api/users. The difference
 * is enforced per row inside the service: a SALES user only ever sees
 * and edits leads assigned to them. Deleting is ADMIN-only.
 */
@RestController
@RequestMapping("/api/leads")
@RequiredArgsConstructor
public class LeadController {

    private final LeadService leadService;

    /** POST /api/leads -> 201 Created */
    @PostMapping
    public ResponseEntity<ApiResponse<LeadResponse>> create(@Valid @RequestBody CreateLeadRequest request) {
        LeadResponse created = leadService.createLead(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Lead created successfully", created));
    }

    /**
     * GET /api/leads
     * Query parameters: search, status, source, assignedToId, page, size, sort.
     * assignedToId is ignored for SALES users, who always see only their own.
     */
    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<LeadResponse>>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) LeadStatus status,
            @RequestParam(required = false) String source,
            @RequestParam(required = false) Long assignedToId,
            @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {

        PageResponse<LeadResponse> page =
                leadService.getLeads(search, status, source, assignedToId, pageable);
        return ResponseEntity.ok(ApiResponse.ok("Leads retrieved successfully", page));
    }

    /** GET /api/leads/{id} */
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<LeadResponse>> getById(@PathVariable Long id) {
        return ResponseEntity.ok(
                ApiResponse.ok("Lead retrieved successfully", leadService.getLeadById(id)));
    }

    /** PUT /api/leads/{id} */
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<LeadResponse>> update(@PathVariable Long id,
                                                            @Valid @RequestBody UpdateLeadRequest request) {
        return ResponseEntity.ok(
                ApiResponse.ok("Lead updated successfully", leadService.updateLead(id, request)));
    }

    /** PATCH /api/leads/{id}/status */
    @PatchMapping("/{id}/status")
    public ResponseEntity<ApiResponse<LeadResponse>> updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateLeadStatusRequest request) {

        return ResponseEntity.ok(ApiResponse.ok(
                "Lead status updated to " + request.status(),
                leadService.updateStatus(id, request.status())));
    }

    /**
     * POST /api/leads/{id}/convert -> 201 Created (the new customer)
     *
     * The body is optional: send {} to copy the lead details as they are,
     * or supply address, city, state and country.
     */
    @PostMapping("/{id}/convert")
    public ResponseEntity<ApiResponse<CustomerResponse>> convert(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) ConvertLeadRequest request) {

        CustomerResponse customer = leadService.convertLead(id, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Lead converted to customer successfully", customer));
    }

    /** DELETE /api/leads/{id} -> 204 No Content. ADMIN only. */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        leadService.deleteLead(id);
        return ResponseEntity.noContent().build();
    }
}
