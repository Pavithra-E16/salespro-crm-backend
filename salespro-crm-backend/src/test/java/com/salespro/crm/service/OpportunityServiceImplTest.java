package com.salespro.crm.service;

import com.salespro.crm.dto.request.CreateOpportunityRequest;
import com.salespro.crm.dto.request.UpdateOpportunityRequest;
import com.salespro.crm.dto.response.OpportunityResponse;
import com.salespro.crm.entity.Customer;
import com.salespro.crm.entity.Opportunity;
import com.salespro.crm.entity.User;
import com.salespro.crm.enums.OpportunityStage;
import com.salespro.crm.enums.Role;
import com.salespro.crm.exception.BusinessRuleException;
import com.salespro.crm.exception.ResourceNotFoundException;
import com.salespro.crm.repository.CustomerRepository;
import com.salespro.crm.repository.OpportunityRepository;
import com.salespro.crm.repository.UserRepository;
import com.salespro.crm.security.CurrentUserProvider;
import com.salespro.crm.service.impl.OpportunityServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class OpportunityServiceImplTest {

    private static final long ADMIN_ID = 1L;
    private static final long SALES_ID = 2L;
    private static final long CUSTOMER_ID = 7L;

    @Mock private OpportunityRepository opportunityRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private UserRepository userRepository;
    @Mock private CurrentUserProvider currentUser;

    @InjectMocks private OpportunityServiceImpl service;

    private Customer customer;
    private User salesUser;

    @BeforeEach
    void setUp() {
        customer = Customer.builder().id(CUSTOMER_ID).firstName("Meera").company("Zenith").build();
        salesUser = User.builder().id(SALES_ID).fullName("Ravi").email("ravi@x.com")
                .role(Role.SALES).active(true).build();

        when(currentUser.isAdmin()).thenReturn(true);
        when(currentUser.requireId()).thenReturn(ADMIN_ID);
        when(customerRepository.findById(CUSTOMER_ID)).thenReturn(Optional.of(customer));
        when(opportunityRepository.save(any(Opportunity.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private CreateOpportunityRequest create(BigDecimal amount, OpportunityStage stage) {
        return new CreateOpportunityRequest("Deal", null, CUSTOMER_ID, amount,
                LocalDate.now().plusDays(30), stage, null);
    }

    private Opportunity existing(OpportunityStage stage, User assignee) {
        return Opportunity.builder()
                .id(20L).title("Deal").customer(customer)
                .amount(new BigDecimal("1000.00")).stage(stage).assignedTo(assignee).build();
    }

    // ----------------------------------------------------------------

    @Nested
    @DisplayName("Amount handling")
    class Amounts {

        @ParameterizedTest(name = "amount {0} is rejected")
        @ValueSource(strings = {"0", "0.00", "-1", "-0.01", "-250000.50"})
        @DisplayName("refuses anything not greater than zero")
        void refusesNonPositive(String amount) {
            assertThatThrownBy(() -> service.createOpportunity(create(new BigDecimal(amount), null)))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("greater than zero");

            verify(opportunityRepository, never()).save(any());
        }

        @Test
        @DisplayName("refuses a null amount even without bean validation")
        void refusesNull() {
            // The DTO annotation would normally catch this first; the
            // service check means the rule still holds if the service is
            // called from somewhere that does not run validation.
            assertThatThrownBy(() -> service.createOpportunity(create(null, null)))
                    .isInstanceOf(BusinessRuleException.class);
        }

        @Test
        @DisplayName("normalises scale to two decimals so stored and returned values match")
        void normalisesScale() {
            OpportunityResponse response =
                    service.createOpportunity(create(new BigDecimal("1000"), null));

            // DECIMAL(12,2) in the database: without setScale the value
            // read back would differ from the value just returned.
            assertThat(response.amount()).isEqualTo(new BigDecimal("1000.00"));
            assertThat(response.amount().scale()).isEqualTo(2);
        }

        @Test
        @DisplayName("rounds half up rather than truncating")
        void roundsHalfUp() {
            assertThat(service.createOpportunity(create(new BigDecimal("10.005"), null)).amount())
                    .isEqualTo(new BigDecimal("10.01"));
        }

        @Test
        @DisplayName("keeps an exact two-decimal amount untouched")
        void keepsExactAmount() {
            assertThat(service.createOpportunity(create(new BigDecimal("250000.50"), null)).amount())
                    .isEqualByComparingTo(new BigDecimal("250000.50"));
        }
    }

    @Nested
    @DisplayName("closedAt tracks the stage")
    class ClosedAt {

        @Test
        @DisplayName("an open deal has no closedAt")
        void openHasNoClosedAt() {
            assertThat(service.createOpportunity(create(new BigDecimal("100.00"), null)).closedAt())
                    .isNull();
        }

        @Test
        @DisplayName("a deal created already WON is stamped")
        void createdWonIsStamped() {
            assertThat(service.createOpportunity(
                    create(new BigDecimal("100.00"), OpportunityStage.WON)).closedAt()).isNotNull();
        }

        @ParameterizedTest(name = "moving to {0} stamps closedAt")
        @ValueSource(strings = {"WON", "LOST"})
        void closingStamps(String stage) {
            Opportunity deal = existing(OpportunityStage.PROPOSAL, null);
            when(opportunityRepository.findWithRelationsById(20L)).thenReturn(Optional.of(deal));

            service.updateStage(20L, OpportunityStage.valueOf(stage));

            assertThat(deal.getClosedAt()).isNotNull();
        }

        @Test
        @DisplayName("reopening clears closedAt, so revenue leaves the old month")
        void reopeningClears() {
            Opportunity deal = existing(OpportunityStage.WON, null);
            deal.setClosedAt(java.time.LocalDateTime.now().minusDays(40));
            when(opportunityRepository.findWithRelationsById(20L)).thenReturn(Optional.of(deal));

            service.updateStage(20L, OpportunityStage.NEGOTIATION);

            // Without this the dashboard would keep counting the deal in a
            // month where it is no longer won.
            assertThat(deal.getClosedAt()).isNull();
        }

        @Test
        @DisplayName("re-closing an already closed deal keeps the original timestamp")
        void reClosingKeepsOriginal() {
            Opportunity deal = existing(OpportunityStage.WON, null);
            java.time.LocalDateTime original = java.time.LocalDateTime.now().minusDays(10);
            deal.setClosedAt(original);
            when(opportunityRepository.findWithRelationsById(20L)).thenReturn(Optional.of(deal));

            service.updateStage(20L, OpportunityStage.LOST);

            assertThat(deal.getClosedAt()).isEqualTo(original);
        }

        @Test
        @DisplayName("reopening then re-winning produces a fresh timestamp")
        void reopenThenReWin() {
            Opportunity deal = existing(OpportunityStage.WON, null);
            deal.setClosedAt(java.time.LocalDateTime.now().minusDays(40));
            when(opportunityRepository.findWithRelationsById(20L)).thenReturn(Optional.of(deal));

            service.updateStage(20L, OpportunityStage.NEGOTIATION);
            service.updateStage(20L, OpportunityStage.WON);

            assertThat(deal.getClosedAt()).isAfter(java.time.LocalDateTime.now().minusMinutes(1));
        }
    }

    @Nested
    @DisplayName("Stage and update behaviour")
    class StageAndUpdate {

        @Test
        @DisplayName("defaults to PROSPECTING")
        void defaultsToProspecting() {
            assertThat(service.createOpportunity(create(new BigDecimal("100.00"), null)).stage())
                    .isEqualTo(OpportunityStage.PROSPECTING);
        }

        @Test
        @DisplayName("a plain update never changes the stage")
        void updateDoesNotTouchStage() {
            Opportunity deal = existing(OpportunityStage.WON, null);
            when(opportunityRepository.findWithRelationsById(20L)).thenReturn(Optional.of(deal));

            UpdateOpportunityRequest request = new UpdateOpportunityRequest(
                    "Renamed", "desc", CUSTOMER_ID, new BigDecimal("500.00"), null, null);

            assertThat(service.updateOpportunity(20L, request).stage())
                    .isEqualTo(OpportunityStage.WON);
        }

        @Test
        @DisplayName("a past close date is allowed on update, because deals slip")
        void pastCloseDateAllowedOnUpdate() {
            Opportunity deal = existing(OpportunityStage.PROPOSAL, null);
            when(opportunityRepository.findWithRelationsById(20L)).thenReturn(Optional.of(deal));

            LocalDate past = LocalDate.now().minusMonths(2);
            UpdateOpportunityRequest request = new UpdateOpportunityRequest(
                    "Deal", null, CUSTOMER_ID, new BigDecimal("500.00"), past, null);

            assertThat(service.updateOpportunity(20L, request).expectedCloseDate()).isEqualTo(past);
        }

        @Test
        @DisplayName("rejects an unknown customer")
        void unknownCustomer() {
            when(customerRepository.findById(999L)).thenReturn(Optional.empty());

            CreateOpportunityRequest request = new CreateOpportunityRequest(
                    "Deal", null, 999L, new BigDecimal("100.00"), null, null, null);

            assertThatThrownBy(() -> service.createOpportunity(request))
                    .isInstanceOf(ResourceNotFoundException.class)
                    .hasMessageContaining("customer not found");
        }

        @Test
        @DisplayName("rejects a reversed close-date range")
        void reversedDateRange() {
            assertThatThrownBy(() -> service.getOpportunities(
                    null, null, null, null,
                    LocalDate.now().plusDays(30), LocalDate.now(), null, PageRequest.of(0, 20)))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("closeFrom");
        }
    }

    @Nested
    @DisplayName("Row-level security")
    class RowLevelSecurity {

        @Test
        @DisplayName("a SALES user cannot widen the assignee filter")
        void cannotWidenFilter() {
            when(currentUser.isAdmin()).thenReturn(false);
            when(currentUser.requireId()).thenReturn(SALES_ID);
            when(opportunityRepository.search(any(), any(), any(), anyLong(), any(), any(), any(),
                    any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));

            service.getOpportunities(null, null, null, ADMIN_ID, null, null, null, PageRequest.of(0, 20));

            verify(opportunityRepository).search(null, null, null, SALES_ID, null, null, null,
                    PageRequest.of(0, 20));
        }

        @Test
        @DisplayName("a SALES user cannot read a deal assigned to someone else")
        void cannotReadOthersDeal() {
            when(currentUser.isAdmin()).thenReturn(false);
            when(currentUser.requireId()).thenReturn(SALES_ID);

            User admin = User.builder().id(ADMIN_ID).fullName("Admin").email("a@x.com")
                    .role(Role.ADMIN).build();
            when(opportunityRepository.findWithRelationsById(20L))
                    .thenReturn(Optional.of(existing(OpportunityStage.PROPOSAL, admin)));

            assertThatThrownBy(() -> service.getOpportunityById(20L))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @DisplayName("a SALES user cannot assign a deal to someone else")
        void cannotAssignToOthers() {
            when(currentUser.isAdmin()).thenReturn(false);
            when(currentUser.requireId()).thenReturn(SALES_ID);

            CreateOpportunityRequest request = new CreateOpportunityRequest(
                    "Deal", null, CUSTOMER_ID, new BigDecimal("100.00"), null, null, ADMIN_ID);

            assertThatThrownBy(() -> service.createOpportunity(request))
                    .isInstanceOf(AccessDeniedException.class)
                    .hasMessageContaining("only assign opportunities to yourself");
        }

        @Test
        @DisplayName("a SALES user's own deal is auto-assigned to them")
        void selfAssigned() {
            when(currentUser.isAdmin()).thenReturn(false);
            when(currentUser.requireId()).thenReturn(SALES_ID);
            when(userRepository.getReferenceById(SALES_ID)).thenReturn(salesUser);

            OpportunityResponse response =
                    service.createOpportunity(create(new BigDecimal("100.00"), null));

            assertThat(response.assignedTo()).isNotNull();
            assertThat(response.assignedTo().id()).isEqualTo(SALES_ID);
        }
    }
}
