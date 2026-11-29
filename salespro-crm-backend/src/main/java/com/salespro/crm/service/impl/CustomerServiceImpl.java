package com.salespro.crm.service.impl;

import com.salespro.crm.dto.request.CreateCustomerRequest;
import com.salespro.crm.dto.request.UpdateCustomerRequest;
import com.salespro.crm.dto.response.ActivityResponse;
import com.salespro.crm.dto.response.CustomerResponse;
import com.salespro.crm.dto.response.OpportunityResponse;
import com.salespro.crm.dto.response.PageResponse;
import com.salespro.crm.entity.Customer;
import com.salespro.crm.entity.Lead;
import com.salespro.crm.enums.LeadStatus;
import com.salespro.crm.exception.BusinessRuleException;
import com.salespro.crm.exception.DuplicateResourceException;
import com.salespro.crm.exception.ResourceNotFoundException;
import com.salespro.crm.repository.ActivityRepository;
import com.salespro.crm.repository.CustomerRepository;
import com.salespro.crm.repository.OpportunityRepository;
import com.salespro.crm.security.CurrentUserProvider;
import com.salespro.crm.service.CustomerService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class CustomerServiceImpl implements CustomerService {

    private static final Logger log = LoggerFactory.getLogger(CustomerServiceImpl.class);

    private final CustomerRepository customerRepository;
    private final OpportunityRepository opportunityRepository;
    private final ActivityRepository activityRepository;
    private final CurrentUserProvider currentUser;

    @Override
    @Transactional
    public CustomerResponse createCustomer(CreateCustomerRequest request) {
        String email = normalizeEmail(request.email());

        // customers.email carries a UNIQUE index (uq_customers_email).
        // Checked here so the caller gets a clear 409 rather than a raw
        // constraint violation. NULL emails are allowed and not unique.
        if (email != null && customerRepository.existsByEmailIgnoreCase(email)) {
            throw new DuplicateResourceException("A customer already exists with email " + email);
        }

        Customer customer = Customer.builder()
                .firstName(request.firstName().trim())
                .lastName(trimToNull(request.lastName()))
                .email(email)
                .phone(trimToNull(request.phone()))
                .company(trimToNull(request.company()))
                .address(trimToNull(request.address()))
                .city(trimToNull(request.city()))
                .state(trimToNull(request.state()))
                .country(trimToNull(request.country()))
                // Null: this customer was entered directly, not converted.
                .convertedFromLead(null)
                .build();

        Customer saved = customerRepository.save(customer);
        log.info("Created customer id={}", saved.getId());
        return CustomerResponse.from(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<CustomerResponse> getCustomers(String search, String city, String state,
                                                       String country, Boolean convertedOnly,
                                                       Pageable pageable) {
        // Customers are shared across the team: the customers table has no
        // assigned-employee column, so both roles see the whole list. Row
        // scoping applies to the opportunities and activities beneath them.
        return PageResponse.from(
                customerRepository.search(
                        StringUtils.hasText(search) ? search.trim() : null,
                        trimToNull(city),
                        trimToNull(state),
                        trimToNull(country),
                        convertedOnly,
                        pageable),
                CustomerResponse::from);
    }

    @Override
    @Transactional(readOnly = true)
    public CustomerResponse getCustomerById(Long id) {
        return CustomerResponse.from(findOrThrow(id));
    }

    @Override
    @Transactional
    public CustomerResponse updateCustomer(Long id, UpdateCustomerRequest request) {
        Customer customer = findOrThrow(id);
        String email = normalizeEmail(request.email());

        // Keeping the same email is fine; taking another customer's is not.
        if (email != null && customerRepository.existsByEmailIgnoreCaseAndIdNot(email, id)) {
            throw new DuplicateResourceException("Another customer already uses email " + email);
        }

        customer.setFirstName(request.firstName().trim());
        customer.setLastName(trimToNull(request.lastName()));
        customer.setEmail(email);
        customer.setPhone(trimToNull(request.phone()));
        customer.setCompany(trimToNull(request.company()));
        customer.setAddress(trimToNull(request.address()));
        customer.setCity(trimToNull(request.city()));
        customer.setState(trimToNull(request.state()));
        customer.setCountry(trimToNull(request.country()));

        log.info("Updated customer id={}", id);
        return CustomerResponse.from(customer);
    }

    /**
     * Deletes a customer, if the business rules permit.
     *
     * Refused when deals or follow-ups exist: those are sales history, and
     * the foreign keys would reject the delete anyway. Checking here turns
     * a raw constraint error into an explanation.
     *
     * When the customer came from a lead, deleting it undoes the
     * conversion: the lead goes back to QUALIFIED so it is neither stuck
     * claiming to be converted nor blocked from converting again.
     */
    @Override
    @Transactional
    public void deleteCustomer(Long id) {
        Customer customer = findOrThrow(id);

        long deals = opportunityRepository.countByCustomerId(id);
        if (deals > 0) {
            throw new BusinessRuleException(
                    "Customer " + id + " has " + deals + " opportunity record(s) and cannot be deleted. "
                            + "Delete or reassign those opportunities first.");
        }

        long activities = activityRepository.countByCustomerId(id);
        if (activities > 0) {
            throw new BusinessRuleException(
                    "Customer " + id + " has " + activities + " activity record(s) and cannot be deleted. "
                            + "Delete those activities first.");
        }

        Lead originatingLead = customer.getConvertedFromLead();

        if (originatingLead != null) {
            // The inverse side must be cleared before the delete.
            // Lead.convertedCustomer is a mappedBy to-one, which Hibernate
            // cannot make truly lazy without bytecode enhancement, so the
            // lead in this session already holds a reference to the
            // customer being removed. Leaving it set makes the flush fail
            // with "persistent instance references an unsaved transient
            // instance of Customer".
            originatingLead.setConvertedCustomer(null);

            // Undo the conversion: the lead goes back to the state it was
            // in just before converting, so it is neither stuck claiming
            // to be converted nor blocked from converting again.
            originatingLead.setStatus(LeadStatus.QUALIFIED);
        }

        customerRepository.delete(customer);

        if (originatingLead != null) {
            log.info("Deleted customer id={} and reverted originating lead id={} to QUALIFIED",
                    id, originatingLead.getId());
        } else {
            log.info("Deleted customer id={}", id);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<OpportunityResponse> getCustomerOpportunities(Long id, Pageable pageable) {
        // 404 rather than an empty page if the customer does not exist.
        findOrThrow(id);

        return PageResponse.from(
                opportunityRepository.findByCustomer(id, assigneeFilter(), pageable),
                OpportunityResponse::from);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ActivityResponse> getCustomerActivities(Long id, Pageable pageable) {
        findOrThrow(id);

        return PageResponse.from(
                activityRepository.findByCustomer(id, assigneeFilter(), pageable),
                ActivityResponse::from);
    }

    // ----------------------------------------------------------------
    // helpers
    // ----------------------------------------------------------------

    private Customer findOrThrow(Long id) {
        return customerRepository.findWithRelationsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Customer", id));
    }

    /**
     * null for an ADMIN (no filter), the caller's own id for a SALES user.
     *
     * Your spec gives SALES access to their assigned opportunities, so a
     * customer profile shows a SALES user only the deals and follow-ups
     * that belong to them, while an ADMIN sees everything.
     */
    private Long assigneeFilter() {
        return currentUser.isAdmin() ? null : currentUser.requireId();
    }

    private String normalizeEmail(String email) {
        String trimmed = trimToNull(email);
        return trimmed == null ? null : trimmed.toLowerCase();
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
