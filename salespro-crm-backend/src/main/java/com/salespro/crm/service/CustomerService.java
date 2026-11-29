package com.salespro.crm.service;

import com.salespro.crm.dto.request.CreateCustomerRequest;
import com.salespro.crm.dto.request.UpdateCustomerRequest;
import com.salespro.crm.dto.response.ActivityResponse;
import com.salespro.crm.dto.response.CustomerResponse;
import com.salespro.crm.dto.response.OpportunityResponse;
import com.salespro.crm.dto.response.PageResponse;
import org.springframework.data.domain.Pageable;

/** Customer management use cases. */
public interface CustomerService {

    CustomerResponse createCustomer(CreateCustomerRequest request);

    PageResponse<CustomerResponse> getCustomers(String search, String city, String state,
                                                String country, Boolean convertedOnly, Pageable pageable);

    CustomerResponse getCustomerById(Long id);

    CustomerResponse updateCustomer(Long id, UpdateCustomerRequest request);

    void deleteCustomer(Long id);

    /** The deals for one customer. */
    PageResponse<OpportunityResponse> getCustomerOpportunities(Long id, Pageable pageable);

    /** The follow-up history for one customer. */
    PageResponse<ActivityResponse> getCustomerActivities(Long id, Pageable pageable);
}
