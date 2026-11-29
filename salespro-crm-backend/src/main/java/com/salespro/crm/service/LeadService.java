package com.salespro.crm.service;

import com.salespro.crm.dto.request.ConvertLeadRequest;
import com.salespro.crm.dto.request.CreateLeadRequest;
import com.salespro.crm.dto.request.UpdateLeadRequest;
import com.salespro.crm.dto.response.CustomerResponse;
import com.salespro.crm.dto.response.LeadResponse;
import com.salespro.crm.dto.response.PageResponse;
import com.salespro.crm.enums.LeadStatus;
import org.springframework.data.domain.Pageable;

/** Lead management use cases. */
public interface LeadService {

    LeadResponse createLead(CreateLeadRequest request);

    PageResponse<LeadResponse> getLeads(String search, LeadStatus status, String source,
                                        Long assignedToId, Pageable pageable);

    LeadResponse getLeadById(Long id);

    LeadResponse updateLead(Long id, UpdateLeadRequest request);

    LeadResponse updateStatus(Long id, LeadStatus status);

    /** Creates the customer, marks the lead CONVERTED, all in one transaction. */
    CustomerResponse convertLead(Long id, ConvertLeadRequest request);

    void deleteLead(Long id);
}
