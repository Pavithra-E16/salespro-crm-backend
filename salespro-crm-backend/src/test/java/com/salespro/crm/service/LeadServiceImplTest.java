package com.salespro.crm.service;

import com.salespro.crm.dto.request.ConvertLeadRequest;
import com.salespro.crm.dto.request.CreateLeadRequest;
import com.salespro.crm.dto.request.UpdateLeadRequest;
import com.salespro.crm.dto.response.CustomerResponse;
import com.salespro.crm.dto.response.LeadResponse;
import com.salespro.crm.entity.Customer;
import com.salespro.crm.entity.Lead;
import com.salespro.crm.entity.User;
import com.salespro.crm.enums.LeadStatus;
import com.salespro.crm.enums.Role;
import com.salespro.crm.exception.BusinessRuleException;
import com.salespro.crm.exception.DuplicateResourceException;
import com.salespro.crm.exception.ResourceNotFoundException;
import com.salespro.crm.repository.ActivityRepository;
import com.salespro.crm.repository.CustomerRepository;
import com.salespro.crm.repository.LeadRepository;
import com.salespro.crm.repository.UserRepository;
import com.salespro.crm.security.CrmUserPrincipal;
import com.salespro.crm.security.CurrentUserProvider;
import com.salespro.crm.service.impl.LeadServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Business rules for lead management.
 *
 * These are unit tests: no Spring context and no database, so they run
 * in under a second and fail for exactly one reason.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LeadServiceImplTest {

    private static final long ADMIN_ID = 1L;
    private static final long SALES_ID = 2L;

    @Mock private LeadRepository leadRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private UserRepository userRepository;
    @Mock private ActivityRepository activityRepository;
    @Mock private CurrentUserProvider currentUser;

    @InjectMocks private LeadServiceImpl service;

    private User salesUser;
    private Pageable pageable;

    @BeforeEach
    void setUp() {
        salesUser = User.builder()
                .id(SALES_ID).fullName("Ravi Kumar").email("ravi@salespro.com")
                .role(Role.SALES).active(true).build();

        pageable = PageRequest.of(0, 20);

        // Default: the caller is an ADMIN. Individual tests switch this.
        when(currentUser.isAdmin()).thenReturn(true);
        when(currentUser.requireId()).thenReturn(ADMIN_ID);
        when(leadRepository.save(any(Lead.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private void actAsSales() {
        when(currentUser.isAdmin()).thenReturn(false);
        when(currentUser.requireId()).thenReturn(SALES_ID);
        when(currentUser.require()).thenReturn(new CrmUserPrincipal(salesUser));
    }

    private Lead leadWith(LeadStatus status, User assignee) {
        return Lead.builder()
                .id(10L).firstName("Anita").lastName("Sharma")
                .email("anita@acme.com").company("Acme")
                .status(status).assignedTo(assignee).build();
    }

    // ----------------------------------------------------------------

    @Nested
    @DisplayName("Creating a lead")
    class Creating {

        @Test
        @DisplayName("defaults to NEW when no status is given")
        void defaultsToNew() {
            CreateLeadRequest request = new CreateLeadRequest(
                    "Anita", null, null, null, null, null, null, null, null);

            LeadResponse response = service.createLead(request);

            assertThat(response.status()).isEqualTo(LeadStatus.NEW);
        }

        @Test
        @DisplayName("refuses to create a lead already marked CONVERTED")
        void refusesConvertedOnCreate() {
            CreateLeadRequest request = new CreateLeadRequest(
                    "Anita", null, null, null, null, null, null, LeadStatus.CONVERTED, null);

            assertThatThrownBy(() -> service.createLead(request))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("convert");

            verify(leadRepository, never()).save(any());
        }

        @Test
        @DisplayName("normalises email to lowercase and blanks to null")
        void normalisesInput() {
            CreateLeadRequest request = new CreateLeadRequest(
                    "  Anita  ", "   ", "ANITA@ACME.COM", null, "   ", null, null, null, null);

            LeadResponse response = service.createLead(request);

            assertThat(response.firstName()).isEqualTo("Anita");
            assertThat(response.email()).isEqualTo("anita@acme.com");
            // Blank strings must not be stored as empty text.
            assertThat(response.lastName()).isNull();
            assertThat(response.company()).isNull();
        }

        @Test
        @DisplayName("auto-assigns to the SALES user who created it")
        void salesLeadIsSelfAssigned() {
            actAsSales();
            when(userRepository.getReferenceById(SALES_ID)).thenReturn(salesUser);

            CreateLeadRequest request = new CreateLeadRequest(
                    "Anita", null, null, null, null, null, null, null, null);

            LeadResponse response = service.createLead(request);

            // Without this the lead would be invisible to its own creator.
            assertThat(response.assignedTo()).isNotNull();
            assertThat(response.assignedTo().id()).isEqualTo(SALES_ID);
        }

        @Test
        @DisplayName("stops a SALES user assigning a lead to someone else")
        void salesCannotAssignToOthers() {
            actAsSales();

            CreateLeadRequest request = new CreateLeadRequest(
                    "Anita", null, null, null, null, null, null, null, ADMIN_ID);

            assertThatThrownBy(() -> service.createLead(request))
                    .isInstanceOf(AccessDeniedException.class)
                    .hasMessageContaining("only assign leads to yourself");
        }

        @Test
        @DisplayName("rejects an unknown assignee")
        void unknownAssignee() {
            when(userRepository.findById(999L)).thenReturn(Optional.empty());

            CreateLeadRequest request = new CreateLeadRequest(
                    "Anita", null, null, null, null, null, null, null, 999L);

            assertThatThrownBy(() -> service.createLead(request))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("rejects a deactivated assignee")
        void deactivatedAssignee() {
            User inactive = User.builder().id(5L).fullName("Gone")
                    .email("gone@x.com").role(Role.SALES).active(false).build();
            when(userRepository.findById(5L)).thenReturn(Optional.of(inactive));

            CreateLeadRequest request = new CreateLeadRequest(
                    "Anita", null, null, null, null, null, null, null, 5L);

            assertThatThrownBy(() -> service.createLead(request))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("deactivated");
        }
    }

    @Nested
    @DisplayName("Row-level security")
    class RowLevelSecurity {

        @Test
        @DisplayName("forces a SALES user onto their own id, ignoring the requested filter")
        void salesCannotWidenTheFilter() {
            actAsSales();
            when(leadRepository.search(isNull(), isNull(), isNull(), anyLong(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of()));

            // The caller asks for the ADMIN's leads.
            service.getLeads(null, null, null, ADMIN_ID, pageable);

            // The query must still be scoped to the caller's own id.
            verify(leadRepository).search(isNull(), isNull(), isNull(), eq(SALES_ID), any(Pageable.class));
        }

        @Test
        @DisplayName("lets an ADMIN filter by any employee")
        void adminFilterIsHonoured() {
            when(leadRepository.search(isNull(), isNull(), isNull(), anyLong(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of()));

            service.getLeads(null, null, null, SALES_ID, pageable);

            verify(leadRepository).search(isNull(), isNull(), isNull(), eq(SALES_ID), any(Pageable.class));
        }

        @Test
        @DisplayName("blank search is treated as no filter")
        void blankSearchIsNoFilter() {
            when(leadRepository.search(isNull(), isNull(), isNull(), isNull(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of()));

            service.getLeads("   ", null, null, null, pageable);

            verify(leadRepository).search(isNull(), isNull(), isNull(), isNull(), any(Pageable.class));
        }

        @Test
        @DisplayName("denies a SALES user reading a lead assigned to someone else")
        void salesCannotReadOthersLead() {
            actAsSales();
            Lead otherPersons = leadWith(LeadStatus.NEW,
                    User.builder().id(ADMIN_ID).fullName("Admin").email("a@x.com").role(Role.ADMIN).build());
            when(leadRepository.findWithRelationsById(10L)).thenReturn(Optional.of(otherPersons));

            assertThatThrownBy(() -> service.getLeadById(10L))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @DisplayName("denies a SALES user reading an unassigned lead")
        void salesCannotReadUnassignedLead() {
            actAsSales();
            when(leadRepository.findWithRelationsById(10L))
                    .thenReturn(Optional.of(leadWith(LeadStatus.NEW, null)));

            assertThatThrownBy(() -> service.getLeadById(10L))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @DisplayName("allows a SALES user to read their own lead")
        void salesCanReadOwnLead() {
            actAsSales();
            when(leadRepository.findWithRelationsById(10L))
                    .thenReturn(Optional.of(leadWith(LeadStatus.NEW, salesUser)));

            assertThat(service.getLeadById(10L).id()).isEqualTo(10L);
        }

        @Test
        @DisplayName("404 for a lead that does not exist")
        void missingLead() {
            when(leadRepository.findWithRelationsById(404L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.getLeadById(404L))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }

    @Nested
    @DisplayName("Status transitions")
    class StatusTransitions {

        @Test
        @DisplayName("CONVERTED cannot be set directly, only through conversion")
        void convertedIsNotSettable() {
            assertThatThrownBy(() -> service.updateStatus(10L, LeadStatus.CONVERTED))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("/convert");

            // Rejected before the lead is even loaded.
            verify(leadRepository, never()).findWithRelationsById(anyLong());
        }

        @Test
        @DisplayName("an ordinary transition is applied")
        void ordinaryTransition() {
            Lead lead = leadWith(LeadStatus.NEW, salesUser);
            when(leadRepository.findWithRelationsById(10L)).thenReturn(Optional.of(lead));

            assertThat(service.updateStatus(10L, LeadStatus.QUALIFIED).status())
                    .isEqualTo(LeadStatus.QUALIFIED);
            assertThat(lead.getStatus()).isEqualTo(LeadStatus.QUALIFIED);
        }

        @Test
        @DisplayName("a converted lead's status is frozen")
        void convertedLeadStatusIsFrozen() {
            Lead lead = leadWith(LeadStatus.CONVERTED, salesUser);
            when(leadRepository.findWithRelationsById(10L)).thenReturn(Optional.of(lead));

            assertThatThrownBy(() -> service.updateStatus(10L, LeadStatus.LOST))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("no longer change");
        }
    }

    @Nested
    @DisplayName("Updating a lead")
    class Updating {

        @Test
        @DisplayName("a converted lead is read-only")
        void convertedLeadIsReadOnly() {
            Lead lead = leadWith(LeadStatus.CONVERTED, salesUser);
            when(leadRepository.findWithRelationsById(10L)).thenReturn(Optional.of(lead));

            UpdateLeadRequest request = new UpdateLeadRequest(
                    "Changed", null, null, null, null, null, null, null);

            assertThatThrownBy(() -> service.updateLead(10L, request))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("can no longer be edited");
        }

        @Test
        @DisplayName("an open lead updates normally")
        void openLeadUpdates() {
            Lead lead = leadWith(LeadStatus.CONTACTED, salesUser);
            when(leadRepository.findWithRelationsById(10L)).thenReturn(Optional.of(lead));

            UpdateLeadRequest request = new UpdateLeadRequest(
                    "Anita", "Sharma-Rao", "NEW@ACME.COM", null, "Acme Ltd", "Referral", "note", null);

            LeadResponse response = service.updateLead(10L, request);

            assertThat(response.lastName()).isEqualTo("Sharma-Rao");
            assertThat(response.email()).isEqualTo("new@acme.com");
            // Status is deliberately untouched by a plain update.
            assertThat(response.status()).isEqualTo(LeadStatus.CONTACTED);
        }
    }

    @Nested
    @DisplayName("Conversion")
    class Conversion {

        @BeforeEach
        void stubCustomerSave() {
            when(customerRepository.save(any(Customer.class))).thenAnswer(inv -> {
                Customer saved = inv.getArgument(0);
                saved.setId(99L);
                return saved;
            });
        }

        @Test
        @DisplayName("only a QUALIFIED lead can convert")
        void onlyQualifiedConverts() {
            when(leadRepository.findWithRelationsById(10L))
                    .thenReturn(Optional.of(leadWith(LeadStatus.NEW, salesUser)));

            assertThatThrownBy(() -> service.convertLead(10L, null))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("Only a QUALIFIED lead");

            verify(customerRepository, never()).save(any());
        }

        @Test
        @DisplayName("a lead already marked CONVERTED cannot convert again")
        void noDoubleConversionByStatus() {
            when(leadRepository.findWithRelationsById(10L))
                    .thenReturn(Optional.of(leadWith(LeadStatus.CONVERTED, salesUser)));

            assertThatThrownBy(() -> service.convertLead(10L, null))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("already been converted");
        }

        @Test
        @DisplayName("a lead that already has a customer row cannot convert again")
        void noDoubleConversionByExistingCustomer() {
            // Status says QUALIFIED but a customer already points at it:
            // the second, independent check must still catch it.
            when(leadRepository.findWithRelationsById(10L))
                    .thenReturn(Optional.of(leadWith(LeadStatus.QUALIFIED, salesUser)));
            when(customerRepository.existsByConvertedFromLeadId(10L)).thenReturn(true);

            assertThatThrownBy(() -> service.convertLead(10L, null))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("already been converted");
        }

        @Test
        @DisplayName("refuses when a customer already uses the lead's email")
        void duplicateCustomerEmail() {
            when(leadRepository.findWithRelationsById(10L))
                    .thenReturn(Optional.of(leadWith(LeadStatus.QUALIFIED, salesUser)));
            when(customerRepository.existsByEmailIgnoreCase("anita@acme.com")).thenReturn(true);

            assertThatThrownBy(() -> service.convertLead(10L, null))
                    .isInstanceOf(DuplicateResourceException.class)
                    .hasMessageContaining("already exists with email");
        }

        @Test
        @DisplayName("copies the lead, applies the address, and preserves the lead record")
        void happyPath() {
            Lead lead = leadWith(LeadStatus.QUALIFIED, salesUser);
            when(leadRepository.findWithRelationsById(10L)).thenReturn(Optional.of(lead));

            ConvertLeadRequest request =
                    new ConvertLeadRequest("12 MG Road", "Hyderabad", "Telangana", "India");

            CustomerResponse response = service.convertLead(10L, request);

            ArgumentCaptor<Customer> captor = ArgumentCaptor.forClass(Customer.class);
            verify(customerRepository).save(captor.capture());
            Customer created = captor.getValue();

            // Identity is copied from the lead.
            assertThat(created.getFirstName()).isEqualTo("Anita");
            assertThat(created.getEmail()).isEqualTo("anita@acme.com");
            assertThat(created.getCompany()).isEqualTo("Acme");
            // Address comes from the request.
            assertThat(created.getCity()).isEqualTo("Hyderabad");
            assertThat(created.getCountry()).isEqualTo("India");
            // The link back to the originating lead.
            assertThat(created.getConvertedFromLead()).isSameAs(lead);
            assertThat(response.convertedFromLeadId()).isEqualTo(10L);

            // The lead is kept, only its status changes.
            assertThat(lead.getStatus()).isEqualTo(LeadStatus.CONVERTED);
            assertThat(lead.getFirstName()).isEqualTo("Anita");
            verify(leadRepository, never()).delete(any());
        }

        @Test
        @DisplayName("works with no body at all")
        void nullRequestBodyIsAllowed() {
            when(leadRepository.findWithRelationsById(10L))
                    .thenReturn(Optional.of(leadWith(LeadStatus.QUALIFIED, salesUser)));

            CustomerResponse response = service.convertLead(10L, null);

            assertThat(response.city()).isNull();
            assertThat(response.firstName()).isEqualTo("Anita");
        }
    }

    @Nested
    @DisplayName("Deleting a lead")
    class Deleting {

        @Test
        @DisplayName("refuses a converted lead")
        void refusesConverted() {
            when(leadRepository.findWithRelationsById(10L))
                    .thenReturn(Optional.of(leadWith(LeadStatus.CONVERTED, salesUser)));

            assertThatThrownBy(() -> service.deleteLead(10L))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("cannot be deleted");

            verify(leadRepository, never()).delete(any());
        }

        @Test
        @DisplayName("refuses a lead that still has activities")
        void refusesWithActivities() {
            when(leadRepository.findWithRelationsById(10L))
                    .thenReturn(Optional.of(leadWith(LeadStatus.NEW, salesUser)));
            when(activityRepository.existsByLeadId(10L)).thenReturn(true);

            assertThatThrownBy(() -> service.deleteLead(10L))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("activity records");

            verify(leadRepository, never()).delete(any());
        }

        @Test
        @DisplayName("deletes a clean lead")
        void deletesCleanLead() {
            Lead lead = leadWith(LeadStatus.NEW, salesUser);
            when(leadRepository.findWithRelationsById(10L)).thenReturn(Optional.of(lead));
            when(activityRepository.existsByLeadId(10L)).thenReturn(false);

            service.deleteLead(10L);

            verify(leadRepository).delete(lead);
        }
    }
}
