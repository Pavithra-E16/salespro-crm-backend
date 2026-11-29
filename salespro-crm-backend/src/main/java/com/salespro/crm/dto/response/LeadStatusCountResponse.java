package com.salespro.crm.dto.response;

import com.salespro.crm.enums.LeadStatus;

/**
 * One slice of the leads-by-status chart.
 *
 * Every status is always present, including those with a count of zero,
 * so a chart does not change shape as data arrives.
 */
public record LeadStatusCountResponse(
        LeadStatus status,
        long count
) {
}
