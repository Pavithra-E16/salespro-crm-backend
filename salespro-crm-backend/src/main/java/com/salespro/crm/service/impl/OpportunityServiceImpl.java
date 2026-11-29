package com.salespro.crm.service.impl;

import com.salespro.crm.dto.request.CreateOpportunityRequest;
import com.salespro.crm.dto.request.UpdateOpportunityRequest;
import com.salespro.crm.dto.response.OpportunityResponse;
import com.salespro.crm.dto.response.PageResponse;
import com.salespro.crm.entity.Customer;
import com.salespro.crm.entity.Opportunity;
import com.salespro.crm.entity.User;
import com.salespro.crm.enums.OpportunityStage;
import com.salespro.crm.exception.BusinessRuleException;
import com.salespro.crm.exception.ResourceNotFoundException;
import com.salespro.crm.repository.CustomerRepository;
import com.salespro.crm.repository.OpportunityRepository;
import com.salespro.crm.repository.UserRepository;
import com.salespro.crm.security.CurrentUserProvider;
import com.salespro.crm.service.OpportunityService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class OpportunityServiceImpl implements OpportunityService {

    private static final Logger log = LoggerFactory.getLogger(OpportunityServiceImpl.class);

    private final OpportunityRepository opportunityRepository;
    private final CustomerRepository customerRepository;
    private final UserRepository userRepository;
    private final CurrentUserProvider currentUser;

    @Override
    @Transactional
    public OpportunityResponse createOpportunity(CreateOpportunityRequest request) {
        Customer customer = resolveCustomer(request.customerId());
        BigDecimal amount = validateAmount(request.amount());

        Opportunity opportunity = Opportunity.builder()
                .title(request.title().trim())
                .description(trimToNull(request.description()))
                .customer(customer)
                .amount(amount)
                .expectedCloseDate(request.expectedCloseDate())
                .stage(request.stage() == null ? OpportunityStage.PROSPECTING : request.stage())
                .assignedTo(resolveAssignee(request.assignedToId()))
                .build();

        // A deal can be entered already closed, e.g. when importing history.
        if (opportunity.getStage() != null && opportunity.getStage().isClosed()) {
            opportunity.setClosedAt(LocalDateTime.now());
        }

        Opportunity saved = opportunityRepository.save(opportunity);
        log.info("Created opportunity id={} customer={} amount={} stage={}",
                saved.getId(), customer.getId(), saved.getAmount(), saved.getStage());

        return OpportunityResponse.from(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<OpportunityResponse> getOpportunities(String search, OpportunityStage stage,
                                                              Long customerId, Long assignedToId,
                                                              LocalDate closeFrom, LocalDate closeTo,
                                                              Boolean openOnly, Pageable pageable) {
        // Row-level security: a SALES user is pinned to their own id, so
        // ?assignedToId= cannot be used to widen the result set.
        Long effectiveAssignee = currentUser.isAdmin() ? assignedToId : currentUser.requireId();

        if (closeFrom != null && closeTo != null && closeFrom.isAfter(closeTo)) {
            throw new BusinessRuleException("closeFrom must not be after closeTo.");
        }

        return PageResponse.from(
                opportunityRepository.search(
                        StringUtils.hasText(search) ? search.trim() : null,
                        stage,
                        customerId,
                        effectiveAssignee,
                        closeFrom,
                        closeTo,
                        openOnly,
                        pageable),
                OpportunityResponse::from);
    }

    @Override
    @Transactional(readOnly = true)
    public OpportunityResponse getOpportunityById(Long id) {
        Opportunity opportunity = findOrThrow(id);
        assertCanAccess(opportunity);
        return OpportunityResponse.from(opportunity);
    }

    @Override
    @Transactional
    public OpportunityResponse updateOpportunity(Long id, UpdateOpportunityRequest request) {
        Opportunity opportunity = findOrThrow(id);
        assertCanAccess(opportunity);

        Customer customer = resolveCustomer(request.customerId());

        opportunity.setTitle(request.title().trim());
        opportunity.setDescription(trimToNull(request.description()));
        opportunity.setCustomer(customer);
        opportunity.setAmount(validateAmount(request.amount()));
        opportunity.setExpectedCloseDate(request.expectedCloseDate());
        opportunity.setAssignedTo(resolveAssignee(request.assignedToId()));

        log.info("Updated opportunity id={}", id);
        return OpportunityResponse.from(opportunity);
    }

    /**
     * Moves a deal through the pipeline.
     *
     * Any transition is allowed, including reopening a closed deal: a
     * deal marked WON or LOST by mistake has to be correctable, and your
     * specification does not restrict the order of stages. Every change
     * is logged so the movement is auditable.
     */
    @Override
    @Transactional
    public OpportunityResponse updateStage(Long id, OpportunityStage stage) {
        Opportunity opportunity = findOrThrow(id);
        assertCanAccess(opportunity);

        OpportunityStage previous = opportunity.getStage();
        opportunity.setStage(stage);

        // closed_at drives the dashboard's monthly revenue report, so it
        // has to track the stage exactly: stamped when the deal closes,
        // cleared when it reopens. Without the clearing half, reopening a
        // WON deal would leave its revenue counted in a past month.
        if (stage.isClosed()) {
            if (opportunity.getClosedAt() == null) {
                opportunity.setClosedAt(LocalDateTime.now());
            }
        } else {
            opportunity.setClosedAt(null);
        }

        if (previous != null && previous.isClosed() && !stage.isClosed()) {
            log.info("Opportunity id={} reopened from {} to {}, closedAt cleared", id, previous, stage);
        } else {
            log.info("Opportunity id={} stage changed from {} to {} (closedAt={})",
                    id, previous, stage, opportunity.getClosedAt());
        }

        return OpportunityResponse.from(opportunity);
    }

    @Override
    @Transactional
    public void deleteOpportunity(Long id) {
        Opportunity opportunity = findOrThrow(id);

        // Nothing references an opportunity, so there is no foreign key to
        // guard against here, unlike customers and leads.
        opportunityRepository.delete(opportunity);
        log.info("Deleted opportunity id={}", id);
    }

    // ----------------------------------------------------------------
    // helpers
    // ----------------------------------------------------------------

    private Opportunity findOrThrow(Long id) {
        return opportunityRepository.findWithRelationsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Opportunity", id));
    }

    /** A SALES user may only touch deals assigned to them. ADMIN sees all. */
    private void assertCanAccess(Opportunity opportunity) {
        if (currentUser.isAdmin()) {
            return;
        }
        Long myId = currentUser.requireId();
        Long ownerId = opportunity.getAssignedTo() == null ? null : opportunity.getAssignedTo().getId();

        if (!myId.equals(ownerId)) {
            throw new AccessDeniedException("This opportunity is not assigned to you.");
        }
    }

    private Customer resolveCustomer(Long customerId) {
        return customerRepository.findById(customerId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Cannot save opportunity: customer not found with id " + customerId));
    }

    /**
     * Belt and braces on the money rule.
     *
     * @DecimalMin on the DTO rejects it first and the
     * chk_opportunity_amount_positive constraint rejects it last; this
     * middle check means the rule still holds if the service is ever
     * called from somewhere that does not run Bean Validation.
     */
    private BigDecimal validateAmount(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessRuleException("Opportunity amount must be greater than zero.");
        }
        // Normalised to 2 decimals so the value stored matches the
        // decimal(12,2) column exactly and never surprises on re-read.
        return amount.setScale(2, java.math.RoundingMode.HALF_UP);
    }

    private User resolveAssignee(Long assignedToId) {
        if (assignedToId == null) {
            // A SALES user implicitly owns the deals they create, otherwise
            // the deal would vanish from their own pipeline immediately.
            return currentUser.isAdmin()
                    ? null
                    : userRepository.getReferenceById(currentUser.requireId());
        }

        if (!currentUser.isAdmin() && !assignedToId.equals(currentUser.requireId())) {
            throw new AccessDeniedException("You can only assign opportunities to yourself.");
        }

        User assignee = userRepository.findById(assignedToId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Cannot assign opportunity: user not found with id " + assignedToId));

        if (assignee.getActive() != null && !assignee.getActive()) {
            throw new BusinessRuleException(
                    "Cannot assign an opportunity to a deactivated user (id " + assignedToId + ").");
        }
        return assignee;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
