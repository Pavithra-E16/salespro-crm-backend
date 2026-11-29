package com.salespro.crm.controller;

import com.salespro.crm.dto.response.ActivityResponse;
import com.salespro.crm.dto.response.ApiResponse;
import com.salespro.crm.dto.response.DashboardSummaryResponse;
import com.salespro.crm.dto.response.LeadStatusCountResponse;
import com.salespro.crm.dto.response.SalesPerformanceResponse;
import com.salespro.crm.dto.response.StageSummaryResponse;
import com.salespro.crm.exception.BusinessRuleException;
import com.salespro.crm.service.DashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Dashboard endpoints: the home page of the application, not a fifth
 * business module. Everything here is read-only.
 *
 * Both roles may call these. An ADMIN sees organisation-wide figures; a
 * SALES user sees their own, which is what "view permitted dashboard
 * information" means in the specification.
 */
@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private static final int MAX_RECENT = 50;
    private static final int MAX_MONTHS = 36;

    private final DashboardService dashboardService;

    /**
     * GET /api/dashboard/summary
     * Every headline figure in one request, so the home page needs one
     * round trip rather than ten.
     * Optional ?recentLimit=5 controls the recent leads and activities.
     */
    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<DashboardSummaryResponse>> summary(
            @RequestParam(defaultValue = "5") int recentLimit) {

        return ResponseEntity.ok(ApiResponse.ok(
                "Dashboard summary retrieved successfully",
                dashboardService.getSummary(bounded(recentLimit, MAX_RECENT, "recentLimit"))));
    }

    /**
     * GET /api/dashboard/sales-performance
     * Won deals and revenue per month. Optional ?months=6 (default 12).
     */
    @GetMapping("/sales-performance")
    public ResponseEntity<ApiResponse<SalesPerformanceResponse>> salesPerformance(
            @RequestParam(defaultValue = "12") int months) {

        return ResponseEntity.ok(ApiResponse.ok(
                "Sales performance retrieved successfully",
                dashboardService.getSalesPerformance(bounded(months, MAX_MONTHS, "months"))));
    }

    /** GET /api/dashboard/leads-by-status - all five statuses, zero-filled. */
    @GetMapping("/leads-by-status")
    public ResponseEntity<ApiResponse<List<LeadStatusCountResponse>>> leadsByStatus() {
        return ResponseEntity.ok(ApiResponse.ok(
                "Leads by status retrieved successfully", dashboardService.getLeadsByStatus()));
    }

    /** GET /api/dashboard/opportunities-by-stage - all five stages, zero-filled. */
    @GetMapping("/opportunities-by-stage")
    public ResponseEntity<ApiResponse<List<StageSummaryResponse>>> opportunitiesByStage() {
        return ResponseEntity.ok(ApiResponse.ok(
                "Opportunities by stage retrieved successfully",
                dashboardService.getOpportunitiesByStage()));
    }

    /**
     * GET /api/dashboard/recent-activities
     * Newest follow-ups first. Optional ?limit=10.
     */
    @GetMapping("/recent-activities")
    public ResponseEntity<ApiResponse<List<ActivityResponse>>> recentActivities(
            @RequestParam(defaultValue = "10") int limit) {

        return ResponseEntity.ok(ApiResponse.ok(
                "Recent activities retrieved successfully",
                dashboardService.getRecentActivities(bounded(limit, MAX_RECENT, "limit"))));
    }

    /**
     * Keeps the caller from asking for an unbounded amount of work.
     * Without an upper bound, ?limit=1000000 would be a trivial way to
     * exhaust the server from a single request.
     */
    private int bounded(int value, int max, String name) {
        if (value < 1) {
            throw new BusinessRuleException(name + " must be at least 1.");
        }
        if (value > max) {
            throw new BusinessRuleException(name + " must not exceed " + max + ".");
        }
        return value;
    }
}
