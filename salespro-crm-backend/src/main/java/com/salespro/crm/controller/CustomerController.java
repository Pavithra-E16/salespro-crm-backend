package com.salespro.crm.controller;

import com.salespro.crm.dto.request.CreateCustomerRequest;
import com.salespro.crm.dto.request.UpdateCustomerRequest;
import com.salespro.crm.dto.response.ActivityResponse;
import com.salespro.crm.dto.response.ApiResponse;
import com.salespro.crm.dto.response.CustomerResponse;
import com.salespro.crm.dto.response.OpportunityResponse;
import com.salespro.crm.dto.response.PageResponse;
import com.salespro.crm.service.CustomerService;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Customer management endpoints.
 *
 * Both roles may read and edit customers, because the customers table
 * has no assigned-employee column: a customer belongs to the business,
 * not to one salesperson. Deleting is ADMIN-only.
 */
@RestController
@RequestMapping("/api/customers")
@RequiredArgsConstructor
public class CustomerController {

    private final CustomerService customerService;

    /** POST /api/customers -> 201 Created */
    @PostMapping
    public ResponseEntity<ApiResponse<CustomerResponse>> create(
            @Valid @RequestBody CreateCustomerRequest request) {

        CustomerResponse created = customerService.createCustomer(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Customer created successfully", created));
    }

    /**
     * GET /api/customers
     * Query parameters: search, city, state, country, convertedOnly,
     * page, size, sort.
     * convertedOnly=true returns only customers converted from a lead.
     */
    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<CustomerResponse>>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String state,
            @RequestParam(required = false) String country,
            @RequestParam(required = false) Boolean convertedOnly,
            @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {

        PageResponse<CustomerResponse> page = customerService.getCustomers(
                search, city, state, country, convertedOnly, pageable);
        return ResponseEntity.ok(ApiResponse.ok("Customers retrieved successfully", page));
    }

    /** GET /api/customers/{id} - the customer profile. */
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<CustomerResponse>> getById(@PathVariable Long id) {
        return ResponseEntity.ok(
                ApiResponse.ok("Customer retrieved successfully", customerService.getCustomerById(id)));
    }

    /** PUT /api/customers/{id} */
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<CustomerResponse>> update(
            @PathVariable Long id,
            @Valid @RequestBody UpdateCustomerRequest request) {

        return ResponseEntity.ok(
                ApiResponse.ok("Customer updated successfully", customerService.updateCustomer(id, request)));
    }

    /** DELETE /api/customers/{id} -> 204 No Content. ADMIN only. */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        customerService.deleteCustomer(id);
        return ResponseEntity.noContent().build();
    }

    /**
     * GET /api/customers/{id}/opportunities
     * A SALES user sees only the deals assigned to them.
     */
    @GetMapping("/{id}/opportunities")
    public ResponseEntity<ApiResponse<PageResponse<OpportunityResponse>>> opportunities(
            @PathVariable Long id,
            @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {

        PageResponse<OpportunityResponse> page = customerService.getCustomerOpportunities(id, pageable);
        return ResponseEntity.ok(ApiResponse.ok("Customer opportunities retrieved successfully", page));
    }

    /**
     * GET /api/customers/{id}/activities
     * A SALES user sees only the follow-ups assigned to them.
     */
    @GetMapping("/{id}/activities")
    public ResponseEntity<ApiResponse<PageResponse<ActivityResponse>>> activities(
            @PathVariable Long id,
            @PageableDefault(size = 20, sort = "dueDate", direction = Sort.Direction.DESC) Pageable pageable) {

        PageResponse<ActivityResponse> page = customerService.getCustomerActivities(id, pageable);
        return ResponseEntity.ok(ApiResponse.ok("Customer activities retrieved successfully", page));
    }
}
