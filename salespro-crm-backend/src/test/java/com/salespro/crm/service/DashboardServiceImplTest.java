package com.salespro.crm.service;

import com.salespro.crm.dto.response.DashboardSummaryResponse;
import com.salespro.crm.dto.response.LeadStatusCountResponse;
import com.salespro.crm.dto.response.MonthlySalesPointResponse;
import com.salespro.crm.dto.response.SalesPerformanceResponse;
import com.salespro.crm.dto.response.StageSummaryResponse;
import com.salespro.crm.enums.LeadStatus;
import com.salespro.crm.enums.OpportunityStage;
import com.salespro.crm.repository.ActivityRepository;
import com.salespro.crm.repository.CustomerRepository;
import com.salespro.crm.repository.LeadRepository;
import com.salespro.crm.repository.OpportunityRepository;
import com.salespro.crm.security.CurrentUserProvider;
import com.salespro.crm.service.impl.DashboardServiceImpl;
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
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DashboardServiceImplTest {

    private static final long SALES_ID = 2L;

    @Mock private LeadRepository leadRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private OpportunityRepository opportunityRepository;
    @Mock private ActivityRepository activityRepository;
    @Mock private CurrentUserProvider currentUser;

    @InjectMocks private DashboardServiceImpl service;

    @BeforeEach
    void setUp() {
        when(currentUser.isAdmin()).thenReturn(true);
        when(currentUser.requireId()).thenReturn(1L);

        // Empty by default; individual tests fill in what they care about.
        when(leadRepository.search(any(), any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));
        when(activityRepository.search(any(), any(), any(), any(), any(), any(), any(), any(),
                any(), any(LocalDateTime.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));
        when(leadRepository.countGroupedByStatus(any())).thenReturn(List.of());
        when(opportunityRepository.countAndSumGroupedByStage(any())).thenReturn(List.of());
        when(opportunityRepository.monthlyWonPerformance(any(), any())).thenReturn(List.of());
        when(opportunityRepository.sumWonRevenue(any())).thenReturn(BigDecimal.ZERO);
        when(opportunityRepository.sumOpenPipeline(any())).thenReturn(BigDecimal.ZERO);
    }

    // ----------------------------------------------------------------

    @Nested
    @DisplayName("Sales performance")
    class Performance {

        @Test
        @DisplayName("returns one point per requested month, even with no sales at all")
        void fillsEveryMonth() {
            SalesPerformanceResponse response = service.getSalesPerformance(12);

            // A chart fed straight from the query would silently skip quiet
            // months and distort the trend line.
            assertThat(response.points()).hasSize(12);
            assertThat(response.months()).isEqualTo(12);
            assertThat(response.totalWonDeals()).isZero();
        }

        @Test
        @DisplayName("months are contiguous and end with the current month")
        void monthsAreContiguous() {
            List<MonthlySalesPointResponse> points = service.getSalesPerformance(6).points();

            YearMonth expected = YearMonth.now().minusMonths(5);
            for (MonthlySalesPointResponse point : points) {
                assertThat(point.year()).isEqualTo(expected.getYear());
                assertThat(point.month()).isEqualTo(expected.getMonthValue());
                expected = expected.plusMonths(1);
            }
            assertThat(points.get(points.size() - 1).label())
                    .isEqualTo(String.format("%04d-%02d",
                            YearMonth.now().getYear(), YearMonth.now().getMonthValue()));
        }

        @Test
        @DisplayName("labels are zero-padded yyyy-MM so clients sort them as strings")
        void labelsAreIsoLike() {
            assertThat(service.getSalesPerformance(12).points())
                    .allSatisfy(point -> assertThat(point.label()).matches("\\d{4}-\\d{2}"));
        }

        @Test
        @DisplayName("merges query rows into the right month and leaves the rest at zero")
        void mergesQueryRows() {
            YearMonth thisMonth = YearMonth.now();
            when(opportunityRepository.monthlyWonPerformance(any(), any())).thenReturn(List.<Object[]>of(
                    new Object[]{thisMonth.getYear(), thisMonth.getMonthValue(), 3L,
                            new BigDecimal("150000.25")}));

            SalesPerformanceResponse response = service.getSalesPerformance(3);

            MonthlySalesPointResponse current = response.points().get(2);
            assertThat(current.wonDeals()).isEqualTo(3L);
            assertThat(current.revenue()).isEqualByComparingTo("150000.25");

            assertThat(response.points().get(0).wonDeals()).isZero();
            assertThat(response.points().get(0).revenue()).isEqualByComparingTo("0.00");

            assertThat(response.totalWonDeals()).isEqualTo(3L);
            assertThat(response.totalRevenue()).isEqualByComparingTo("150000.25");
        }

        @Test
        @DisplayName("copes with aggregate columns arriving as any Number type")
        void toleratesNumberTypes() {
            YearMonth thisMonth = YearMonth.now();
            // EXTRACT and COUNT come back as Integer, Long or BigInteger
            // depending on the database and provider.
            when(opportunityRepository.monthlyWonPerformance(any(), any())).thenReturn(List.<Object[]>of(
                    new Object[]{java.math.BigInteger.valueOf(thisMonth.getYear()),
                            Integer.valueOf(thisMonth.getMonthValue()),
                            java.math.BigInteger.valueOf(2),
                            new BigDecimal("100.00")}));

            assertThat(service.getSalesPerformance(1).points().get(0).wonDeals()).isEqualTo(2L);
        }

        @Test
        @DisplayName("every revenue figure carries two decimals, including the zeros")
        void moneyScaleIsConsistent() {
            YearMonth thisMonth = YearMonth.now();
            when(opportunityRepository.monthlyWonPerformance(any(), any())).thenReturn(List.<Object[]>of(
                    new Object[]{thisMonth.getYear(), thisMonth.getMonthValue(), 1L,
                            new BigDecimal("500")}));

            SalesPerformanceResponse response = service.getSalesPerformance(2);

            // Mixed scales in one field break currency formatters and
            // strict decimal parsers on the frontend.
            assertThat(response.points()).allSatisfy(point ->
                    assertThat(point.revenue().scale()).isEqualTo(2));
            assertThat(response.totalRevenue().scale()).isEqualTo(2);
        }
    }

    @Nested
    @DisplayName("Chart series are always complete")
    class ZeroFilling {

        @Test
        @DisplayName("all five lead statuses are returned in declaration order")
        void allLeadStatuses() {
            when(leadRepository.countGroupedByStatus(any())).thenReturn(List.<Object[]>of(
                    new Object[]{LeadStatus.NEW, 4L},
                    new Object[]{LeadStatus.CONVERTED, 2L}));

            List<LeadStatusCountResponse> result = service.getLeadsByStatus();

            assertThat(result).hasSize(5);
            assertThat(result).extracting(LeadStatusCountResponse::status)
                    .containsExactly(LeadStatus.NEW, LeadStatus.CONTACTED,
                            LeadStatus.QUALIFIED, LeadStatus.LOST, LeadStatus.CONVERTED);

            assertThat(result.get(0).count()).isEqualTo(4L);
            assertThat(result.get(1).count()).isZero();   // CONTACTED, absent from the query
            assertThat(result.get(4).count()).isEqualTo(2L);
        }

        @Test
        @DisplayName("all five opportunity stages are returned, zero-filled with 0.00")
        void allStages() {
            when(opportunityRepository.countAndSumGroupedByStage(any())).thenReturn(List.<Object[]>of(
                    new Object[]{OpportunityStage.WON, 3L, new BigDecimal("750000.25")}));

            List<StageSummaryResponse> result = service.getOpportunitiesByStage();

            assertThat(result).hasSize(5);
            assertThat(result).extracting(StageSummaryResponse::stage)
                    .containsExactly(OpportunityStage.PROSPECTING, OpportunityStage.PROPOSAL,
                            OpportunityStage.NEGOTIATION, OpportunityStage.WON, OpportunityStage.LOST);

            StageSummaryResponse won = result.get(3);
            assertThat(won.count()).isEqualTo(3L);
            assertThat(won.totalAmount()).isEqualByComparingTo("750000.25");

            // The empty stage must not come back as a bare 0.
            StageSummaryResponse empty = result.get(2);
            assertThat(empty.count()).isZero();
            assertThat(empty.totalAmount().scale()).isEqualTo(2);
        }
    }

    @Nested
    @DisplayName("Summary")
    class Summary {

        @Test
        @DisplayName("passes each figure through from its own aggregate query")
        void figuresComeFromQueries() {
            when(leadRepository.countScoped(any())).thenReturn(14L);
            when(customerRepository.count()).thenReturn(30L);
            when(opportunityRepository.countScoped(any())).thenReturn(29L);
            when(opportunityRepository.countOpen(any())).thenReturn(13L);
            when(opportunityRepository.countByStageScoped(eq(OpportunityStage.WON), any())).thenReturn(12L);
            when(opportunityRepository.countByStageScoped(eq(OpportunityStage.LOST), any())).thenReturn(4L);
            when(opportunityRepository.sumWonRevenue(any())).thenReturn(new BigDecimal("1800001.00"));
            when(opportunityRepository.sumOpenPipeline(any())).thenReturn(new BigDecimal("368600.00"));
            when(activityRepository.countPending(any())).thenReturn(25L);
            when(activityRepository.countOverdue(any(), any())).thenReturn(4L);

            DashboardSummaryResponse summary = service.getSummary(5);

            assertThat(summary.totalLeads()).isEqualTo(14L);
            assertThat(summary.totalCustomers()).isEqualTo(30L);
            assertThat(summary.totalOpportunities()).isEqualTo(29L);
            assertThat(summary.openOpportunities()).isEqualTo(13L);
            assertThat(summary.wonOpportunities()).isEqualTo(12L);
            assertThat(summary.lostOpportunities()).isEqualTo(4L);
            assertThat(summary.wonRevenue()).isEqualByComparingTo("1800001.00");
            assertThat(summary.openPipelineValue()).isEqualByComparingTo("368600.00");
            assertThat(summary.pendingFollowUps()).isEqualTo(25L);
            assertThat(summary.overdueFollowUps()).isEqualTo(4L);
        }

        @Test
        @DisplayName("money is never null, even with no deals at all")
        void moneyIsNeverNull() {
            when(opportunityRepository.sumWonRevenue(any())).thenReturn(null);
            when(opportunityRepository.sumOpenPipeline(any())).thenReturn(null);

            DashboardSummaryResponse summary = service.getSummary(5);

            // The frontend should never have to null-check a total.
            assertThat(summary.wonRevenue()).isEqualByComparingTo("0.00");
            assertThat(summary.openPipelineValue()).isEqualByComparingTo("0.00");
        }

        @Test
        @DisplayName("recent lists are present rather than null")
        void recentListsArePresent() {
            DashboardSummaryResponse summary = service.getSummary(5);

            assertThat(summary.recentLeads()).isNotNull().isEmpty();
            assertThat(summary.recentActivities()).isNotNull().isEmpty();
        }
    }

    @Nested
    @DisplayName("Role scoping")
    class Scoping {

        @Test
        @DisplayName("an ADMIN gets organisation-wide figures, so the scope is null")
        void adminIsUnscoped() {
            service.getSummary(5);

            verify(leadRepository).countScoped(isNull());
            verify(opportunityRepository).sumWonRevenue(isNull());
            verify(activityRepository).countPending(isNull());
        }

        @Test
        @DisplayName("a SALES user's figures are scoped to their own id")
        void salesIsScoped() {
            when(currentUser.isAdmin()).thenReturn(false);
            when(currentUser.requireId()).thenReturn(SALES_ID);

            service.getSummary(5);

            verify(leadRepository).countScoped(SALES_ID);
            verify(opportunityRepository).countOpen(SALES_ID);
            verify(opportunityRepository).sumWonRevenue(SALES_ID);
            verify(activityRepository).countPending(SALES_ID);
            verify(activityRepository).countOverdue(any(LocalDateTime.class), eq(SALES_ID));
        }

        @Test
        @DisplayName("the customer count is shared, so it is never scoped")
        void customerCountIsShared() {
            when(currentUser.isAdmin()).thenReturn(false);
            when(currentUser.requireId()).thenReturn(SALES_ID);

            service.getSummary(5);

            // customers has no assigned-employee column, so there is no
            // scoped variant of this count to call.
            verify(customerRepository).count();
        }

        @Test
        @DisplayName("the chart endpoints are scoped too")
        void chartsAreScoped() {
            when(currentUser.isAdmin()).thenReturn(false);
            when(currentUser.requireId()).thenReturn(SALES_ID);

            service.getLeadsByStatus();
            service.getOpportunitiesByStage();
            service.getSalesPerformance(3);

            verify(leadRepository).countGroupedByStatus(SALES_ID);
            verify(opportunityRepository).countAndSumGroupedByStage(SALES_ID);
            verify(opportunityRepository).monthlyWonPerformance(any(LocalDateTime.class), eq(SALES_ID));
        }

        @Test
        @DisplayName("recent activities are scoped for a SALES user")
        void recentActivitiesAreScoped() {
            when(currentUser.isAdmin()).thenReturn(false);
            when(currentUser.requireId()).thenReturn(SALES_ID);

            service.getRecentActivities(10);

            verify(activityRepository).search(isNull(), isNull(), isNull(), eq(SALES_ID),
                    isNull(), isNull(), isNull(), isNull(), isNull(),
                    any(LocalDateTime.class), any(Pageable.class));
        }
    }
}
