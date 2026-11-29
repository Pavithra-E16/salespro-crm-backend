package com.salespro.crm.service.impl;

import com.salespro.crm.dto.response.ActivityResponse;
import com.salespro.crm.dto.response.DashboardSummaryResponse;
import com.salespro.crm.dto.response.LeadResponse;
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
import com.salespro.crm.service.DashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class DashboardServiceImpl implements DashboardService {

    /**
     * Every monetary figure leaves this service with exactly two decimal
     * places, matching the decimal(12,2) column.
     *
     * Without this, a stage holding deals returned 750000.25 while an
     * empty stage returned 0 - the same field with two different scales.
     * A currency formatter or a strict decimal parser on the frontend
     * treats those differently, so the scale is normalised here rather
     * than left to each client to paper over.
     */
    private static final int MONEY_SCALE = 2;

    private final LeadRepository leadRepository;
    private final CustomerRepository customerRepository;
    private final OpportunityRepository opportunityRepository;
    private final ActivityRepository activityRepository;
    private final CurrentUserProvider currentUser;

    @Override
    @Transactional(readOnly = true)
    public DashboardSummaryResponse getSummary(int recentLimit) {
        Long scope = assigneeScope();
        LocalDateTime now = LocalDateTime.now();

        // Recent leads and activities reuse the module search queries, so
        // they come back with their relations already fetched and respect
        // the same row-level scoping as the modules themselves.
        var recentLeads = leadRepository
                .search(null, null, null, scope,
                        PageRequest.of(0, recentLimit, Sort.by(Sort.Direction.DESC, "createdAt")))
                .getContent().stream()
                .map(LeadResponse::from)
                .toList();

        var recentActivities = activityRepository
                .search(null, null, null, scope, null, null, null, null, null, now,
                        PageRequest.of(0, recentLimit, Sort.by(Sort.Direction.DESC, "createdAt")))
                .getContent().stream()
                .map(ActivityResponse::from)
                .toList();

        return new DashboardSummaryResponse(
                leadRepository.countScoped(scope),
                // Customers are shared across the team, so this figure is
                // not narrowed for a SALES user.
                customerRepository.count(),
                opportunityRepository.countScoped(scope),
                opportunityRepository.countOpen(scope),
                opportunityRepository.countByStageScoped(OpportunityStage.WON, scope),
                opportunityRepository.countByStageScoped(OpportunityStage.LOST, scope),
                money(opportunityRepository.sumWonRevenue(scope)),
                money(opportunityRepository.sumOpenPipeline(scope)),
                activityRepository.countPending(scope),
                activityRepository.countOverdue(now, scope),
                recentLeads,
                recentActivities);
    }

    /**
     * Won deals per month over a trailing window.
     *
     * The window is built in Java and the query results merged into it,
     * so a month with no sales appears as zero rather than being missing.
     * A chart fed straight from the query would otherwise silently skip
     * quiet months and distort the trend line.
     */
    @Override
    @Transactional(readOnly = true)
    public SalesPerformanceResponse getSalesPerformance(int months) {
        Long scope = assigneeScope();

        YearMonth currentMonth = YearMonth.now();
        YearMonth firstMonth = currentMonth.minusMonths(months - 1L);
        LocalDateTime from = firstMonth.atDay(1).atStartOfDay();

        // Key: "year-month", value: [count, revenue]
        Map<String, Object[]> byMonth = new HashMap<>();
        for (Object[] row : opportunityRepository.monthlyWonPerformance(from, scope)) {
            int year = toInt(row[0]);
            int month = toInt(row[1]);
            byMonth.put(year + "-" + month, new Object[]{toLong(row[2]), toDecimal(row[3])});
        }

        List<MonthlySalesPointResponse> points = new ArrayList<>(months);
        long totalDeals = 0;
        BigDecimal totalRevenue = BigDecimal.ZERO;

        for (int i = 0; i < months; i++) {
            YearMonth ym = firstMonth.plusMonths(i);
            Object[] found = byMonth.get(ym.getYear() + "-" + ym.getMonthValue());

            long deals = found == null ? 0L : (Long) found[0];
            BigDecimal revenue = money(found == null ? BigDecimal.ZERO : (BigDecimal) found[1]);

            totalDeals += deals;
            totalRevenue = totalRevenue.add(revenue);

            points.add(new MonthlySalesPointResponse(
                    ym.getYear(),
                    ym.getMonthValue(),
                    // ISO-like "2026-11" so clients sort and label consistently.
                    String.format("%04d-%02d", ym.getYear(), ym.getMonthValue()),
                    deals,
                    revenue));
        }

        return new SalesPerformanceResponse(months, totalDeals, money(totalRevenue), points);
    }

    @Override
    @Transactional(readOnly = true)
    public List<LeadStatusCountResponse> getLeadsByStatus() {
        Map<LeadStatus, Long> counts = new EnumMap<>(LeadStatus.class);
        for (Object[] row : leadRepository.countGroupedByStatus(assigneeScope())) {
            counts.put((LeadStatus) row[0], toLong(row[1]));
        }

        // Zero-fill so the chart always shows all five statuses.
        return Arrays.stream(LeadStatus.values())
                .map(status -> new LeadStatusCountResponse(status, counts.getOrDefault(status, 0L)))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<StageSummaryResponse> getOpportunitiesByStage() {
        Map<OpportunityStage, Object[]> byStage = new EnumMap<>(OpportunityStage.class);
        for (Object[] row : opportunityRepository.countAndSumGroupedByStage(assigneeScope())) {
            byStage.put((OpportunityStage) row[0], new Object[]{toLong(row[1]), toDecimal(row[2])});
        }

        // Zero-fill so the pipeline always shows all five stages in order.
        return Arrays.stream(OpportunityStage.values())
                .map(stage -> {
                    Object[] found = byStage.get(stage);
                    return new StageSummaryResponse(
                            stage,
                            found == null ? 0L : (Long) found[0],
                            money(found == null ? BigDecimal.ZERO : (BigDecimal) found[1]));
                })
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ActivityResponse> getRecentActivities(int limit) {
        return activityRepository
                .search(null, null, null, assigneeScope(), null, null, null, null, null,
                        LocalDateTime.now(),
                        PageRequest.of(0, limit, Sort.by(Sort.Direction.DESC, "createdAt")))
                .getContent().stream()
                .map(ActivityResponse::from)
                .toList();
    }

    // ----------------------------------------------------------------
    // helpers
    // ----------------------------------------------------------------

    /** null for an ADMIN (whole organisation), own id for a SALES user. */
    private Long assigneeScope() {
        return currentUser.isAdmin() ? null : currentUser.requireId();
    }

    /*
     * The grouped queries return Object[] rather than a typed projection.
     * Aggregate column types vary by database and JPA provider - a COUNT
     * may arrive as Long or BigInteger, and EXTRACT as Integer or Long -
     * so each value is converted explicitly instead of being cast and
     * hoping. These helpers are the single place that has to know.
     */

    private long toLong(Object value) {
        return value == null ? 0L : ((Number) value).longValue();
    }

    private int toInt(Object value) {
        return value == null ? 0 : ((Number) value).intValue();
    }

    /** Normalises any monetary figure to the column scale. */
    private BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    private BigDecimal toDecimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        return BigDecimal.valueOf(((Number) value).doubleValue());
    }
}
