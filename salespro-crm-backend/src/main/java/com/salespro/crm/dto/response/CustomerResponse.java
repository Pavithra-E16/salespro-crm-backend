package com.salespro.crm.dto.response;

import com.salespro.crm.entity.Customer;

import java.time.LocalDateTime;

/** What the API returns for a customer. */
public record CustomerResponse(
        Long id,
        String firstName,
        String lastName,
        String company,
        String email,
        String phone,
        String address,
        String city,
        String state,
        String country,
        Long convertedFromLeadId,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {

    /** Call inside the loading transaction: convertedFromLead is lazy. */
    public static CustomerResponse from(Customer customer) {
        return new CustomerResponse(
                customer.getId(),
                customer.getFirstName(),
                customer.getLastName(),
                customer.getCompany(),
                customer.getEmail(),
                customer.getPhone(),
                customer.getAddress(),
                customer.getCity(),
                customer.getState(),
                customer.getCountry(),
                customer.getConvertedFromLead() == null ? null : customer.getConvertedFromLead().getId(),
                customer.getCreatedAt(),
                customer.getUpdatedAt()
        );
    }
}
