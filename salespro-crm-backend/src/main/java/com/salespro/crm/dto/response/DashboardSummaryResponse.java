package com.salespro.crm.dto.response;

import java.math.BigDecimal;
import java.util.List;

/**
 * Everything the dashboard home page needs in a single request.
 *
 * Each number comes from its own COUNT or SUM executed in the database.
 * Nothing here loads a list of rows just to measure its length.
 *
 * For a SALES user every figure except totalCustomers is scoped to their
 * own records; customers are shared across the team because the
 * customers table has no assigned-employee column.
 */
public record DashboardSummaryResponse(
        long totalLeads,
        long totalCustomers,
        long totalOpportunities,
        long openOpportunities,
        long wonOpportunities,
        long lostOpportunities,

        /** Sum of WON deals only. Never null: the query coalesces to 0. */
        BigDecimal wonRevenue,

        /** Value of everything still in play, i.e. not WON or LOST. */
        BigDecimal openPipelineValue,

        long pendingFollowUps,
        long overdueFollowUps,

        List<LeadResponse> recentLeads,
        List<ActivityResponse> recentActivities
) {
}
