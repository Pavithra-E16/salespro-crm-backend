package com.salespro.crm.service;

import com.salespro.crm.dto.request.CreateActivityRequest;
import com.salespro.crm.dto.request.UpdateActivityRequest;
import com.salespro.crm.dto.response.ActivityResponse;
import com.salespro.crm.entity.Activity;
import com.salespro.crm.entity.Customer;
import com.salespro.crm.entity.Lead;
import com.salespro.crm.entity.User;
import com.salespro.crm.enums.ActivityStatus;
import com.salespro.crm.enums.ActivityType;
import com.salespro.crm.enums.Role;
import com.salespro.crm.exception.BusinessRuleException;
import com.salespro.crm.repository.ActivityRepository;
import com.salespro.crm.repository.CustomerRepository;
import com.salespro.crm.repository.LeadRepository;
import com.salespro.crm.repository.UserRepository;
import com.salespro.crm.security.CurrentUserProvider;
import com.salespro.crm.service.impl.ActivityServiceImpl;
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
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDateTime;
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
class ActivityServiceImplTest {

    private static final long ADMIN_ID = 1L;
    private static final long SALES_ID = 2L;
    private static final long LEAD_ID = 10L;
    private static final long CUSTOMER_ID = 20L;

    @Mock private ActivityRepository activityRepository;
    @Mock private LeadRepository leadRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private UserRepository userRepository;
    @Mock private CurrentUserProvider currentUser;

    @InjectMocks private ActivityServiceImpl service;

    private Lead lead;
    private Customer customer;
    private User salesUser;
    private LocalDateTime future;

    @BeforeEach
    void setUp() {
        lead = Lead.builder().id(LEAD_ID).firstName("Anita").build();
        customer = Customer.builder().id(CUSTOMER_ID).firstName("Meera").build();
        salesUser = User.builder().id(SALES_ID).fullName("Ravi").email("ravi@x.com")
                .role(Role.SALES).active(true).build();
        future = LocalDateTime.now().plusDays(5);

        when(currentUser.isAdmin()).thenReturn(true);
        when(currentUser.requireId()).thenReturn(ADMIN_ID);
        when(leadRepository.findById(LEAD_ID)).thenReturn(Optional.of(lead));
        when(customerRepository.findById(CUSTOMER_ID)).thenReturn(Optional.of(customer));
        when(activityRepository.save(any(Activity.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private CreateActivityRequest create(Long leadId, Long customerId) {
        return new CreateActivityRequest("Call", null, ActivityType.CALL, future, leadId, customerId, null);
    }

    private Activity existing(ActivityStatus status, LocalDateTime due, User assignee) {
        return Activity.builder()
                .id(30L).title("Call").type(ActivityType.CALL)
                .dueDate(due).status(status).customer(customer).assignedTo(assignee).build();
    }

    // ----------------------------------------------------------------

    @Nested
    @DisplayName("Exactly one owner")
    class OneOwner {

        @Test
        @DisplayName("refuses both a lead and a customer, naming the mistake")
        void refusesBoth() {
            assertThatThrownBy(() -> service.createActivity(create(LEAD_ID, CUSTOMER_ID)))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("not both");

            verify(activityRepository, never()).save(any());
        }

        @Test
        @DisplayName("refuses neither, naming the mistake differently")
        void refusesNeither() {
            assertThatThrownBy(() -> service.createActivity(create(null, null)))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("either leadId or customerId");

            verify(activityRepository, never()).save(any());
        }

        @Test
        @DisplayName("accepts a lead owner and leaves customer null")
        void leadOnly() {
            ActivityResponse response = service.createActivity(create(LEAD_ID, null));

            assertThat(response.lead()).isNotNull();
            assertThat(response.lead().id()).isEqualTo(LEAD_ID);
            assertThat(response.customer()).isNull();
        }

        @Test
        @DisplayName("accepts a customer owner and leaves lead null")
        void customerOnly() {
            ActivityResponse response = service.createActivity(create(null, CUSTOMER_ID));

            assertThat(response.customer()).isNotNull();
            assertThat(response.lead()).isNull();
        }

        @Test
        @DisplayName("moving to a customer clears the lead side")
        void movingClearsTheOtherSide() {
            Activity activity = existing(ActivityStatus.PENDING, future, null);
            activity.setLead(lead);
            activity.setCustomer(null);
            when(activityRepository.findWithRelationsById(30L)).thenReturn(Optional.of(activity));

            UpdateActivityRequest request = new UpdateActivityRequest(
                    "Call", null, ActivityType.CALL, future, null, CUSTOMER_ID, null);

            ActivityResponse response = service.updateActivity(30L, request);

            // If the lead were left set, the row would carry two owners and
            // break the chk_activity_owner constraint.
            assertThat(response.lead()).isNull();
            assertThat(response.customer().id()).isEqualTo(CUSTOMER_ID);
        }

        @Test
        @DisplayName("an update with both owners is refused too")
        void updateRefusesBoth() {
            when(activityRepository.findWithRelationsById(30L))
                    .thenReturn(Optional.of(existing(ActivityStatus.PENDING, future, null)));

            UpdateActivityRequest request = new UpdateActivityRequest(
                    "Call", null, ActivityType.CALL, future, LEAD_ID, CUSTOMER_ID, null);

            assertThatThrownBy(() -> service.updateActivity(30L, request))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("not both");
        }
    }

    @Nested
    @DisplayName("Completion timestamps")
    class Completion {

        @Test
        @DisplayName("a new activity is PENDING with no completion time")
        void startsPending() {
            ActivityResponse response = service.createActivity(create(null, CUSTOMER_ID));

            assertThat(response.status()).isEqualTo(ActivityStatus.PENDING);
            assertThat(response.completedAt()).isNull();
        }

        @Test
        @DisplayName("completing stamps the time")
        void completingStamps() {
            Activity activity = existing(ActivityStatus.PENDING, future, null);
            when(activityRepository.findWithRelationsById(30L)).thenReturn(Optional.of(activity));

            ActivityResponse response = service.completeActivity(30L);

            assertThat(response.status()).isEqualTo(ActivityStatus.COMPLETED);
            assertThat(response.completedAt()).isNotNull();
        }

        @Test
        @DisplayName("completing twice is refused, so the first timestamp survives")
        void noDoubleCompletion() {
            Activity activity = existing(ActivityStatus.COMPLETED, future, null);
            activity.setCompletedAt(LocalDateTime.now().minusHours(2));
            when(activityRepository.findWithRelationsById(30L)).thenReturn(Optional.of(activity));

            assertThatThrownBy(() -> service.completeActivity(30L))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("already completed");
        }

        @Test
        @DisplayName("a cancelled activity must be reopened before completing")
        void cancelledMustBeReopened() {
            when(activityRepository.findWithRelationsById(30L))
                    .thenReturn(Optional.of(existing(ActivityStatus.CANCELLED, future, null)));

            assertThatThrownBy(() -> service.completeActivity(30L))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("Reopen it");
        }

        @Test
        @DisplayName("reopening clears the completion time")
        void reopeningClears() {
            Activity activity = existing(ActivityStatus.COMPLETED, future, null);
            activity.setCompletedAt(LocalDateTime.now().minusHours(1));
            when(activityRepository.findWithRelationsById(30L)).thenReturn(Optional.of(activity));

            ActivityResponse response = service.updateStatus(30L, ActivityStatus.PENDING);

            // A PENDING row must never still claim to have been finished.
            assertThat(response.completedAt()).isNull();
        }

        @Test
        @DisplayName("cancelling clears the completion time")
        void cancellingClears() {
            Activity activity = existing(ActivityStatus.COMPLETED, future, null);
            activity.setCompletedAt(LocalDateTime.now().minusHours(1));
            when(activityRepository.findWithRelationsById(30L)).thenReturn(Optional.of(activity));

            assertThat(service.updateStatus(30L, ActivityStatus.CANCELLED).completedAt()).isNull();
        }

        @Test
        @DisplayName("setting COMPLETED through the status endpoint also stamps")
        void statusEndpointStamps() {
            when(activityRepository.findWithRelationsById(30L))
                    .thenReturn(Optional.of(existing(ActivityStatus.PENDING, future, null)));

            assertThat(service.updateStatus(30L, ActivityStatus.COMPLETED).completedAt()).isNotNull();
        }
    }

    @Nested
    @DisplayName("Overdue is derived, never stored")
    class Overdue {

        @Test
        @DisplayName("pending and past due is overdue")
        void pendingPastDue() {
            Activity activity = existing(ActivityStatus.PENDING, LocalDateTime.now().minusDays(3), null);

            assertThat(activity.isOverdue()).isTrue();
        }

        @Test
        @DisplayName("pending and due later is not overdue")
        void pendingFuture() {
            assertThat(existing(ActivityStatus.PENDING, future, null).isOverdue()).isFalse();
        }

        @Test
        @DisplayName("completing an overdue activity makes it not overdue, with no stored flag to update")
        void completingRemovesOverdue() {
            Activity activity = existing(ActivityStatus.PENDING, LocalDateTime.now().minusDays(3), null);
            when(activityRepository.findWithRelationsById(30L)).thenReturn(Optional.of(activity));
            assertThat(activity.isOverdue()).isTrue();

            assertThat(service.completeActivity(30L).overdue()).isFalse();
        }

        @Test
        @DisplayName("a cancelled past-due activity is not overdue")
        void cancelledIsNotOverdue() {
            assertThat(existing(ActivityStatus.CANCELLED, LocalDateTime.now().minusDays(3), null)
                    .isOverdue()).isFalse();
        }

        @Test
        @DisplayName("withinDays must be at least 1")
        void withinDaysFloor() {
            assertThatThrownBy(() -> service.getUpcoming(0, PageRequest.of(0, 20)))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("at least 1");
        }

        @Test
        @DisplayName("rejects a reversed due-date range")
        void reversedRange() {
            assertThatThrownBy(() -> service.getActivities(null, null, null, null, null, null,
                    future, LocalDateTime.now(), null, PageRequest.of(0, 20)))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("dueFrom");
        }
    }

    @Nested
    @DisplayName("Row-level security")
    class RowLevelSecurity {

        @Test
        @DisplayName("a SALES user cannot complete someone else's follow-up")
        void cannotCompleteOthers() {
            when(currentUser.isAdmin()).thenReturn(false);
            when(currentUser.requireId()).thenReturn(SALES_ID);

            User admin = User.builder().id(ADMIN_ID).fullName("Admin").email("a@x.com")
                    .role(Role.ADMIN).build();
            when(activityRepository.findWithRelationsById(30L))
                    .thenReturn(Optional.of(existing(ActivityStatus.PENDING, future, admin)));

            assertThatThrownBy(() -> service.completeActivity(30L))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @DisplayName("upcoming is scoped to the SALES caller")
        void upcomingIsScoped() {
            when(currentUser.isAdmin()).thenReturn(false);
            when(currentUser.requireId()).thenReturn(SALES_ID);
            when(activityRepository.findUpcoming(any(), any(), anyLong(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of()));

            service.getUpcoming(null, PageRequest.of(0, 20));

            verify(activityRepository).findUpcoming(any(), isNull(), eq(SALES_ID), any(Pageable.class));
        }

        @Test
        @DisplayName("overdue is scoped to the SALES caller")
        void overdueIsScoped() {
            when(currentUser.isAdmin()).thenReturn(false);
            when(currentUser.requireId()).thenReturn(SALES_ID);
            when(activityRepository.findOverdue(any(), anyLong(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of()));

            service.getOverdue(PageRequest.of(0, 20));

            // Easy to forget: these are separate queries from the main list.
            verify(activityRepository).findOverdue(any(), eq(SALES_ID), any(Pageable.class));
        }

        @Test
        @DisplayName("an ADMIN sees everything, so the filter is null")
        void adminIsUnscoped() {
            when(activityRepository.findOverdue(any(), isNull(), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of()));

            service.getOverdue(PageRequest.of(0, 20));

            verify(activityRepository).findOverdue(any(), isNull(), any(Pageable.class));
        }
    }
}
