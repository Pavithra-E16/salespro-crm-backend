package com.salespro.crm.dto.response;

import com.salespro.crm.entity.Customer;

/** A slim view of a customer, for embedding in lead and activity responses. */
public record CustomerSummaryResponse(
        Long id,
        String firstName,
        String lastName,
        String company,
        String email
) {

    public static CustomerSummaryResponse from(Customer customer) {
        if (customer == null) {
            return null;
        }
        return new CustomerSummaryResponse(
                customer.getId(),
                customer.getFirstName(),
                customer.getLastName(),
                customer.getCompany(),
                customer.getEmail()
        );
    }
}
