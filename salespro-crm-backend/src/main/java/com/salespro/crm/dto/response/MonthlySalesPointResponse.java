package com.salespro.crm.dto.response;

import java.math.BigDecimal;

/**
 * One month on the sales performance chart.
 *
 * label is pre-formatted ("2026-11") so every client renders the axis
 * identically instead of each one inventing its own month formatting.
 */
public record MonthlySalesPointResponse(
        int year,
        int month,
        String label,
        long wonDeals,
        BigDecimal revenue
) {
}
