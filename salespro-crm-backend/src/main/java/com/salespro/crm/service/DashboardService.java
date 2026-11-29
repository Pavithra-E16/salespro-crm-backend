package com.salespro.crm.service;

import com.salespro.crm.dto.response.ActivityResponse;
import com.salespro.crm.dto.response.DashboardSummaryResponse;
import com.salespro.crm.dto.response.LeadStatusCountResponse;
import com.salespro.crm.dto.response.SalesPerformanceResponse;
import com.salespro.crm.dto.response.StageSummaryResponse;

import java.util.List;

/**
 * Read-only dashboard aggregates.
 *
 * Every figure is computed by the database. For a SALES user the numbers
 * are scoped to their own records, matching "view permitted dashboard
 * information" in the specification.
 */
public interface DashboardService {

    DashboardSummaryResponse getSummary(int recentLimit);

    SalesPerformanceResponse getSalesPerformance(int months);

    List<LeadStatusCountResponse> getLeadsByStatus();

    List<StageSummaryResponse> getOpportunitiesByStage();

    List<ActivityResponse> getRecentActivities(int limit);
}
