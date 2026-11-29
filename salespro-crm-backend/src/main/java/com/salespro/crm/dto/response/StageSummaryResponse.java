package com.salespro.crm.dto.response;

import com.salespro.crm.enums.OpportunityStage;

import java.math.BigDecimal;

/**
 * One slice of the pipeline-by-stage chart: how many deals sit in the
 * stage and what they are worth.
 *
 * All five stages are always present, zero-filled where empty.
 */
public record StageSummaryResponse(
        OpportunityStage stage,
        long count,
        BigDecimal totalAmount
) {
}
