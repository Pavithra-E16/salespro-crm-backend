package com.salespro.crm.service.impl;

import com.salespro.crm.dto.request.ConvertLeadRequest;
import com.salespro.crm.dto.request.CreateLeadRequest;
import com.salespro.crm.dto.request.UpdateLeadRequest;
import com.salespro.crm.dto.response.CustomerResponse;
import com.salespro.crm.dto.response.LeadResponse;
import com.salespro.crm.dto.response.PageResponse;
import com.salespro.crm.entity.Customer;
import com.salespro.crm.entity.Lead;
import com.salespro.crm.entity.User;
import com.salespro.crm.enums.LeadStatus;
import com.salespro.crm.exception.BusinessRuleException;
import com.salespro.crm.exception.DuplicateResourceException;
import com.salespro.crm.exception.ResourceNotFoundException;
import com.salespro.crm.repository.ActivityRepository;
import com.salespro.crm.repository.CustomerRepository;
import com.salespro.crm.repository.LeadRepository;
import com.salespro.crm.repository.UserRepository;
import com.salespro.crm.security.CurrentUserProvider;
import com.salespro.crm.service.LeadService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class LeadServiceImpl implements LeadService {

    private static final Logger log = LoggerFactory.getLogger(LeadServiceImpl.class);

    private final LeadRepository leadRepository;
    private final CustomerRepository customerRepository;
    private final UserRepository userRepository;
    private final ActivityRepository activityRepository;
    private final CurrentUserProvider currentUser;

    @Override
    @Transactional
    public LeadResponse createLead(CreateLeadRequest request) {
        if (request.status() == LeadStatus.CONVERTED) {
            throw new BusinessRuleException(
                    "A lead cannot be created as CONVERTED. Create it first, then use POST /api/leads/{id}/convert.");
        }

        Lead lead = Lead.builder()
                .firstName(request.firstName().trim())
                .lastName(trimToNull(request.lastName()))
                .email(normalizeEmail(request.email()))
                .phone(trimToNull(request.phone()))
                .company(trimToNull(request.company()))
                .source(trimToNull(request.source()))
                .notes(trimToNull(request.notes()))
                .status(request.status() == null ? LeadStatus.NEW : request.status())
                .assignedTo(resolveAssignee(request.assignedToId()))
                .build();

        Lead saved = leadRepository.save(lead);
        log.info("Created lead id={} status={} assignedTo={}",
                saved.getId(), saved.getStatus(),
                saved.getAssignedTo() == null ? null : saved.getAssignedTo().getId());

        return LeadResponse.from(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<LeadResponse> getLeads(String search, LeadStatus status, String source,
                                               Long assignedToId, Pageable pageable) {
        // Row-level security. A SALES user is forced onto their own id, so
        // the filter cannot be widened by passing ?assignedToId= in the URL.
        Long effectiveAssignee = currentUser.isAdmin()
                ? assignedToId
                : currentUser.requireId();

        return PageResponse.from(
                leadRepository.search(
                        StringUtils.hasText(search) ? search.trim() : null,
                        status,
                        StringUtils.hasText(source) ? source.trim() : null,
                        effectiveAssignee,
                        pageable),
                LeadResponse::from);
    }

    @Override
    @Transactional(readOnly = true)
    public LeadResponse getLeadById(Long id) {
        Lead lead = findOrThrow(id);
        assertCanAccess(lead);
        return LeadResponse.from(lead);
    }

    @Override
    @Transactional
    public LeadResponse updateLead(Long id, UpdateLeadRequest request) {
        Lead lead = findOrThrow(id);
        assertCanAccess(lead);

        // Editing a converted lead would let its details drift away from
        // the customer record it produced, so the history stays read-only.
        if (lead.isConverted()) {
            throw new BusinessRuleException(
                    "This lead has been converted to a customer and can no longer be edited. "
                            + "Update the customer record instead.");
        }

        lead.setFirstName(request.firstName().trim());
        lead.setLastName(trimToNull(request.lastName()));
        lead.setEmail(normalizeEmail(request.email()));
        lead.setPhone(trimToNull(request.phone()));
        lead.setCompany(trimToNull(request.company()));
        lead.setSource(trimToNull(request.source()));
        lead.setNotes(trimToNull(request.notes()));
        lead.setAssignedTo(resolveAssignee(request.assignedToId()));

        log.info("Updated lead id={}", id);
        return LeadResponse.from(lead);
    }

    @Override
    @Transactional
    public LeadResponse updateStatus(Long id, LeadStatus status) {
        if (status == LeadStatus.CONVERTED) {
            throw new BusinessRuleException(
                    "Status CONVERTED cannot be set directly. Use POST /api/leads/{id}/convert "
                            + "so the customer record is created too.");
        }

        Lead lead = findOrThrow(id);
        assertCanAccess(lead);

        if (lead.isConverted()) {
            throw new BusinessRuleException(
                    "This lead has been converted to a customer and its status can no longer change.");
        }

        lead.setStatus(status);
        log.info("Lead id={} status changed to {}", id, status);
        return LeadResponse.from(lead);
    }

    /**
     * Turns a qualified lead into a customer.
     *
     * Single transaction, so either both the customer insert and the lead
     * status update succeed, or neither does. The lead row itself is
     * preserved as required: only its status changes.
     */
    @Override
    @Transactional
    public CustomerResponse convertLead(Long id, ConvertLeadRequest request) {
        Lead lead = findOrThrow(id);
        assertCanAccess(lead);

        // Rule: never convert twice. Checked two ways because the status
        // and the customer row are separate pieces of state.
        if (lead.getStatus() == LeadStatus.CONVERTED || lead.getConvertedCustomer() != null
                || customerRepository.existsByConvertedFromLeadId(id)) {
            throw new BusinessRuleException("Lead " + id + " has already been converted to a customer.");
        }

        // Rule: only a qualified lead is ready to become a customer.
        if (lead.getStatus() != LeadStatus.QUALIFIED) {
            throw new BusinessRuleException(
                    "Only a QUALIFIED lead can be converted. Lead " + id + " is currently "
                            + lead.getStatus() + ".");
        }

        // customers.email carries a UNIQUE index. Checked here so the
        // caller gets an explanation rather than a constraint error.
        if (lead.getEmail() != null && customerRepository.existsByEmailIgnoreCase(lead.getEmail())) {
            throw new DuplicateResourceException(
                    "A customer already exists with email " + lead.getEmail()
                            + ". Link or merge that customer instead of converting this lead.");
        }

        Customer customer = Customer.builder()
                .firstName(lead.getFirstName())
                .lastName(lead.getLastName())
                .email(lead.getEmail())
                .phone(lead.getPhone())
                .company(lead.getCompany())
                .address(trimToNull(request == null ? null : request.address()))
                .city(trimToNull(request == null ? null : request.city()))
                .state(trimToNull(request == null ? null : request.state()))
                .country(trimToNull(request == null ? null : request.country()))
                .convertedFromLead(lead)
                .build();

        Customer savedCustomer = customerRepository.save(customer);

        // The lead is kept, not deleted, so the sales history survives.
        lead.setStatus(LeadStatus.CONVERTED);

        log.info("Converted lead id={} into customer id={}", id, savedCustomer.getId());
        return CustomerResponse.from(savedCustomer);
    }

    @Override
    @Transactional
    public void deleteLead(Long id) {
        Lead lead = findOrThrow(id);

        // A converted lead is the origin record of a customer. Deleting it
        // would break that history, and the foreign key would refuse anyway.
        if (lead.isConverted() || customerRepository.existsByConvertedFromLeadId(id)) {
            throw new BusinessRuleException(
                    "Lead " + id + " has been converted to a customer and cannot be deleted.");
        }

        // Activities reference leads by foreign key. Checked here so the
        // caller is told what is blocking the delete, instead of getting
        // a generic constraint-violation 409 from the database.
        if (activityRepository.existsByLeadId(id)) {
            throw new BusinessRuleException(
                    "Lead " + id + " has activity records and cannot be deleted. "
                            + "Delete those activities first.");
        }

        leadRepository.delete(lead);
        log.info("Deleted lead id={}", id);
    }

    // ----------------------------------------------------------------
    // helpers
    // ----------------------------------------------------------------

    private Lead findOrThrow(Long id) {
        return leadRepository.findWithRelationsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Lead", id));
    }

    /**
     * A SALES user may only touch leads assigned to them. ADMIN sees all.
     *
     * List endpoints filter in SQL instead; this covers the single-record
     * endpoints, where guessing an id would otherwise expose another
     * employee's lead.
     */
    private void assertCanAccess(Lead lead) {
        if (currentUser.isAdmin()) {
            return;
        }
        Long myId = currentUser.requireId();
        Long ownerId = lead.getAssignedTo() == null ? null : lead.getAssignedTo().getId();

        if (!myId.equals(ownerId)) {
            // Same message whether the lead belongs to someone else or to
            // nobody, so ids cannot be probed for ownership.
            throw new AccessDeniedException("This lead is not assigned to you.");
        }
    }

    /**
     * Validates the assignee and enforces who may assign to whom.
     * A SALES user can only hold their own leads; an ADMIN can assign
     * a lead to any active employee.
     */
    private User resolveAssignee(Long assignedToId) {
        if (assignedToId == null) {
            // A SALES user creating a lead implicitly owns it; otherwise
            // the lead would immediately become invisible to them.
            return currentUser.isAdmin()
                    ? null
                    : userRepository.getReferenceById(currentUser.requireId());
        }

        if (!currentUser.isAdmin() && !assignedToId.equals(currentUser.requireId())) {
            throw new AccessDeniedException("You can only assign leads to yourself.");
        }

        User assignee = userRepository.findById(assignedToId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Cannot assign lead: user not found with id " + assignedToId));

        if (assignee.getActive() != null && !assignee.getActive()) {
            throw new BusinessRuleException(
                    "Cannot assign a lead to a deactivated user (id " + assignedToId + ").");
        }
        return assignee;
    }

    private String normalizeEmail(String email) {
        String trimmed = trimToNull(email);
        return trimmed == null ? null : trimmed.toLowerCase();
    }

    /** Turns "" and "   " into null so blank input is not stored as empty text. */
    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
