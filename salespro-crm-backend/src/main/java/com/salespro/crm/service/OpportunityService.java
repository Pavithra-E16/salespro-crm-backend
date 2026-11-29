package com.salespro.crm.service;

import com.salespro.crm.dto.request.CreateOpportunityRequest;
import com.salespro.crm.dto.request.UpdateOpportunityRequest;
import com.salespro.crm.dto.response.OpportunityResponse;
import com.salespro.crm.dto.response.PageResponse;
import com.salespro.crm.enums.OpportunityStage;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;

/** Sales and opportunity management use cases. */
public interface OpportunityService {

    OpportunityResponse createOpportunity(CreateOpportunityRequest request);

    PageResponse<OpportunityResponse> getOpportunities(String search, OpportunityStage stage,
                                                       Long customerId, Long assignedToId,
                                                       LocalDate closeFrom, LocalDate closeTo,
                                                       Boolean openOnly, Pageable pageable);

    OpportunityResponse getOpportunityById(Long id);

    OpportunityResponse updateOpportunity(Long id, UpdateOpportunityRequest request);

    OpportunityResponse updateStage(Long id, OpportunityStage stage);

    void deleteOpportunity(Long id);
}
