package com.salespro.crm.service;

import com.salespro.crm.dto.request.CreateCustomerRequest;
import com.salespro.crm.dto.request.UpdateCustomerRequest;
import com.salespro.crm.dto.response.CustomerResponse;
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
import com.salespro.crm.service.impl.CustomerServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CustomerServiceImplTest {

    private static final long SALES_ID = 2L;
    private static final long CUSTOMER_ID = 20L;

    @Mock private CustomerRepository customerRepository;
    @Mock private OpportunityRepository opportunityRepository;
    @Mock private ActivityRepository activityRepository;
    @Mock private CurrentUserProvider currentUser;

    @InjectMocks private CustomerServiceImpl service;

    @BeforeEach
    void setUp() {
        when(currentUser.isAdmin()).thenReturn(true);
        when(currentUser.requireId()).thenReturn(1L);
        when(customerRepository.save(any(Customer.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private CreateCustomerRequest create(String email) {
        return new CreateCustomerRequest("Meera", "Iyer", email, null, "Zenith",
                "45 Park Street", "Pune", "Maharashtra", "India");
    }

    private Customer customer(Lead originatingLead) {
        return Customer.builder()
                .id(CUSTOMER_ID).firstName("Meera").email("meera@zenith.com")
                .convertedFromLead(originatingLead).build();
    }

    // ----------------------------------------------------------------

    @Nested
    @DisplayName("Creating and updating")
    class CreateUpdate {

        @Test
        @DisplayName("stores every address field separately")
        void storesAddressFields() {
            CustomerResponse response = service.createCustomer(create("meera@zenith.com"));

            assertThat(response.address()).isEqualTo("45 Park Street");
            assertThat(response.city()).isEqualTo("Pune");
            assertThat(response.state()).isEqualTo("Maharashtra");
            assertThat(response.country()).isEqualTo("India");
        }

        @Test
        @DisplayName("a directly created customer has no originating lead")
        void noOriginatingLead() {
            assertThat(service.createCustomer(create("meera@zenith.com")).convertedFromLeadId())
                    .isNull();
        }

        @Test
        @DisplayName("refuses a duplicate email")
        void refusesDuplicateEmail() {
            when(customerRepository.existsByEmailIgnoreCase("meera@zenith.com")).thenReturn(true);

            assertThatThrownBy(() -> service.createCustomer(create("meera@zenith.com")))
                    .isInstanceOf(DuplicateResourceException.class)
                    .hasMessageContaining("already exists with email");
        }

        @Test
        @DisplayName("allows a customer with no email, and does not treat null as a duplicate")
        void allowsNullEmail() {
            CustomerResponse response = service.createCustomer(create(null));

            assertThat(response.email()).isNull();
            // PostgreSQL permits many NULLs in a unique index, so the uniqueness
            // check must be skipped entirely rather than run against null.
            verify(customerRepository, never()).existsByEmailIgnoreCase(isNull());
        }

        @Test
        @DisplayName("lowercases the email")
        void lowercasesEmail() {
            assertThat(service.createCustomer(create("MEERA@ZENITH.COM")).email())
                    .isEqualTo("meera@zenith.com");
        }

        @Test
        @DisplayName("lets a customer keep its own email on update")
        void keepsOwnEmail() {
            when(customerRepository.findWithRelationsById(CUSTOMER_ID))
                    .thenReturn(Optional.of(customer(null)));
            when(customerRepository.existsByEmailIgnoreCaseAndIdNot("meera@zenith.com", CUSTOMER_ID))
                    .thenReturn(false);

            UpdateCustomerRequest request = new UpdateCustomerRequest(
                    "Meera", "Iyer-Nair", "meera@zenith.com", null, "Zenith",
                    null, "Mumbai", null, "India");

            assertThat(service.updateCustomer(CUSTOMER_ID, request).city()).isEqualTo("Mumbai");
        }

        @Test
        @DisplayName("refuses taking another customer's email")
        void refusesStealingEmail() {
            when(customerRepository.findWithRelationsById(CUSTOMER_ID))
                    .thenReturn(Optional.of(customer(null)));
            when(customerRepository.existsByEmailIgnoreCaseAndIdNot("taken@zenith.com", CUSTOMER_ID))
                    .thenReturn(true);

            UpdateCustomerRequest request = new UpdateCustomerRequest(
                    "Meera", null, "taken@zenith.com", null, null, null, null, null, null);

            assertThatThrownBy(() -> service.updateCustomer(CUSTOMER_ID, request))
                    .isInstanceOf(DuplicateResourceException.class)
                    .hasMessageContaining("Another customer");
        }

        @Test
        @DisplayName("404 for a customer that does not exist")
        void missingCustomer() {
            when(customerRepository.findWithRelationsById(404L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.getCustomerById(404L))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }

    @Nested
    @DisplayName("Delete guards")
    class Deleting {

        @Test
        @DisplayName("refuses a customer that has opportunities, naming the count")
        void refusesWithOpportunities() {
            when(customerRepository.findWithRelationsById(CUSTOMER_ID))
                    .thenReturn(Optional.of(customer(null)));
            when(opportunityRepository.countByCustomerId(CUSTOMER_ID)).thenReturn(3L);

            assertThatThrownBy(() -> service.deleteCustomer(CUSTOMER_ID))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("3 opportunity record(s)");

            verify(customerRepository, never()).delete(any());
        }

        @Test
        @DisplayName("refuses a customer that has activities")
        void refusesWithActivities() {
            when(customerRepository.findWithRelationsById(CUSTOMER_ID))
                    .thenReturn(Optional.of(customer(null)));
            when(opportunityRepository.countByCustomerId(CUSTOMER_ID)).thenReturn(0L);
            when(activityRepository.countByCustomerId(CUSTOMER_ID)).thenReturn(2L);

            assertThatThrownBy(() -> service.deleteCustomer(CUSTOMER_ID))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("2 activity record(s)");
        }

        @Test
        @DisplayName("deletes a clean customer")
        void deletesClean() {
            Customer clean = customer(null);
            when(customerRepository.findWithRelationsById(CUSTOMER_ID)).thenReturn(Optional.of(clean));

            service.deleteCustomer(CUSTOMER_ID);

            verify(customerRepository).delete(clean);
        }
    }

    @Nested
    @DisplayName("Deleting a converted customer undoes the conversion")
    class ConversionUndo {

        @Test
        @DisplayName("reverts the originating lead to QUALIFIED so it can convert again")
        void revertsLead() {
            Lead originating = Lead.builder()
                    .id(10L).firstName("Anita").status(LeadStatus.CONVERTED).build();
            Customer converted = customer(originating);
            originating.setConvertedCustomer(converted);

            when(customerRepository.findWithRelationsById(CUSTOMER_ID))
                    .thenReturn(Optional.of(converted));

            service.deleteCustomer(CUSTOMER_ID);

            assertThat(originating.getStatus()).isEqualTo(LeadStatus.QUALIFIED);
            verify(customerRepository).delete(converted);
        }

        @Test
        @DisplayName("clears the lead's inverse reference before the delete")
        void clearsInverseReference() {
            Lead originating = Lead.builder()
                    .id(10L).firstName("Anita").status(LeadStatus.CONVERTED).build();
            Customer converted = customer(originating);
            originating.setConvertedCustomer(converted);

            when(customerRepository.findWithRelationsById(CUSTOMER_ID))
                    .thenReturn(Optional.of(converted));

            service.deleteCustomer(CUSTOMER_ID);

            // Leaving this set made Hibernate fail the flush with
            // TransientObjectException, because a mappedBy to-one cannot
            // be truly lazy without bytecode enhancement.
            assertThat(originating.getConvertedCustomer()).isNull();
            assertThat(originating.isConverted()).isFalse();
        }
    }

    @Nested
    @DisplayName("Sub-resource scoping")
    class SubResources {

        @Test
        @DisplayName("a SALES user sees only their own deals under a customer")
        void dealsAreScoped() {
            when(currentUser.isAdmin()).thenReturn(false);
            when(currentUser.requireId()).thenReturn(SALES_ID);
            when(customerRepository.findWithRelationsById(CUSTOMER_ID))
                    .thenReturn(Optional.of(customer(null)));
            when(opportunityRepository.findByCustomer(anyLong(), anyLong(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of()));

            service.getCustomerOpportunities(CUSTOMER_ID, PageRequest.of(0, 20));

            verify(opportunityRepository).findByCustomer(eq(CUSTOMER_ID), eq(SALES_ID), any(Pageable.class));
        }

        @Test
        @DisplayName("an ADMIN sees all deals under a customer")
        void adminSeesAllDeals() {
            when(customerRepository.findWithRelationsById(CUSTOMER_ID))
                    .thenReturn(Optional.of(customer(null)));
            when(opportunityRepository.findByCustomer(anyLong(), isNull(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of()));

            service.getCustomerOpportunities(CUSTOMER_ID, PageRequest.of(0, 20));

            verify(opportunityRepository).findByCustomer(eq(CUSTOMER_ID), isNull(), any(Pageable.class));
        }

        @Test
        @DisplayName("a sub-resource on a missing customer is 404, not an empty page")
        void missingCustomerIs404() {
            when(customerRepository.findWithRelationsById(404L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.getCustomerActivities(404L, PageRequest.of(0, 20)))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("the customer list itself is not narrowed for SALES, because customers are shared")
        void customerListIsShared() {
            when(currentUser.isAdmin()).thenReturn(false);
            when(currentUser.requireId()).thenReturn(SALES_ID);
            when(customerRepository.search(any(), any(), any(), any(), any(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of()));

            service.getCustomers(null, null, null, null, null, PageRequest.of(0, 20));

            // No assignee argument exists on this query at all: the
            // customers table has no assigned-employee column.
            verify(customerRepository).search(isNull(), isNull(), isNull(), isNull(), isNull(),
                    any(Pageable.class));
        }
    }
}
