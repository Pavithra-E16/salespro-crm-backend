package com.salespro.crm.dto.response;

import java.math.BigDecimal;
import java.util.List;

/**
 * Won-deal performance over a trailing window of months.
 *
 * points always covers every month in the window, including months with
 * no sales, so a line chart has no gaps and no missing x-axis labels.
 */
public record SalesPerformanceResponse(
        int months,
        long totalWonDeals,
        BigDecimal totalRevenue,
        List<MonthlySalesPointResponse> points
) {
}
