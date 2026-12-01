package com.salespro.crm.repository;

import com.salespro.crm.entity.Opportunity;
import com.salespro.crm.enums.OpportunityStage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface OpportunityRepository extends JpaRepository<Opportunity, Long> {

    /** Used before deleting a customer: deals are history worth keeping. */
    boolean existsByCustomerId(Long customerId);

    long countByCustomerId(Long customerId);

    /**
     * The deals belonging to one customer.
     *
     * assignedToId applies row-level security: the service passes the
     * caller's id for a SALES user so they only see their own deals, and
     * null for an ADMIN.
     */
    @EntityGraph(attributePaths = {"customer", "assignedTo"})
    @Query("""
            SELECT o FROM Opportunity o
            WHERE o.customer.id = :customerId
              AND (:assignedToId IS NULL OR o.assignedTo.id = :assignedToId)
            """)
    Page<Opportunity> findByCustomer(@Param("customerId") Long customerId,
                                     @Param("assignedToId") Long assignedToId,
                                     Pageable pageable);

    /**
     * Search, filter and paginate. Every parameter is optional.
     *
     * The search term also matches the customer's name and company, so a
     * user can find a deal by typing who it is with rather than having to
     * remember the deal title.
     *
     * openOnly=true returns deals still in play (not WON or LOST), which
     * is what the pipeline view and the dashboard both need.
     */
    @EntityGraph(attributePaths = {"customer", "assignedTo"})
    @Query("""
            SELECT o FROM Opportunity o
            WHERE (:search IS NULL
                   OR LOWER(o.title)             LIKE LOWER(CONCAT('%', CAST(:search AS String), '%'))
                   OR LOWER(o.description)       LIKE LOWER(CONCAT('%', CAST(:search AS String), '%'))
                   OR LOWER(o.customer.firstName) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%'))
                   OR LOWER(o.customer.lastName)  LIKE LOWER(CONCAT('%', CAST(:search AS String), '%'))
                   OR LOWER(o.customer.company)   LIKE LOWER(CONCAT('%', CAST(:search AS String), '%')))
              AND (:stage        IS NULL OR o.stage = :stage)
              AND (:customerId   IS NULL OR o.customer.id = :customerId)
              AND (:assignedToId IS NULL OR o.assignedTo.id = :assignedToId)
              AND (CAST(:closeFrom AS LocalDate) IS NULL OR o.expectedCloseDate >= :closeFrom)
              AND (CAST(:closeTo AS LocalDate) IS NULL OR o.expectedCloseDate <= :closeTo)
              AND (:openOnly IS NULL
                   OR (:openOnly = TRUE  AND o.stage NOT IN (
                            com.salespro.crm.enums.OpportunityStage.WON,
                            com.salespro.crm.enums.OpportunityStage.LOST))
                   OR (:openOnly = FALSE AND o.stage IN (
                            com.salespro.crm.enums.OpportunityStage.WON,
                            com.salespro.crm.enums.OpportunityStage.LOST)))
            """)
    Page<Opportunity> search(@Param("search") String search,
                            @Param("stage") OpportunityStage stage,
                            @Param("customerId") Long customerId,
                            @Param("assignedToId") Long assignedToId,
                            @Param("closeFrom") LocalDate closeFrom,
                            @Param("closeTo") LocalDate closeTo,
                            @Param("openOnly") Boolean openOnly,
                            Pageable pageable);

    /** Loads a single deal with its customer and assignee already populated. */
    @EntityGraph(attributePaths = {"customer", "assignedTo"})
    Optional<Opportunity> findWithRelationsById(Long id);

    // ---------------- dashboard aggregates ----------------

    @Query("SELECT COUNT(o) FROM Opportunity o WHERE (:assignedToId IS NULL OR o.assignedTo.id = :assignedToId)")
    long countScoped(@Param("assignedToId") Long assignedToId);

    /** Deals still in play: anything not WON or LOST. */
    @Query("""
            SELECT COUNT(o) FROM Opportunity o
            WHERE o.stage NOT IN (com.salespro.crm.enums.OpportunityStage.WON,
                                  com.salespro.crm.enums.OpportunityStage.LOST)
              AND (:assignedToId IS NULL OR o.assignedTo.id = :assignedToId)
            """)
    long countOpen(@Param("assignedToId") Long assignedToId);

    @Query("""
            SELECT COUNT(o) FROM Opportunity o
            WHERE o.stage = :stage
              AND (:assignedToId IS NULL OR o.assignedTo.id = :assignedToId)
            """)
    long countByStageScoped(@Param("stage") OpportunityStage stage,
                            @Param("assignedToId") Long assignedToId);

    /**
     * Revenue actually earned: the sum of WON deals only.
     * COALESCE keeps it 0 rather than null when there are no WON deals,
     * so the dashboard never has to handle a null total.
     */
    @Query("""
            SELECT COALESCE(SUM(o.amount), 0) FROM Opportunity o
            WHERE o.stage = com.salespro.crm.enums.OpportunityStage.WON
              AND (:assignedToId IS NULL OR o.assignedTo.id = :assignedToId)
            """)
    BigDecimal sumWonRevenue(@Param("assignedToId") Long assignedToId);

    /** Value of the open pipeline: everything not yet WON or LOST. */
    @Query("""
            SELECT COALESCE(SUM(o.amount), 0) FROM Opportunity o
            WHERE o.stage NOT IN (com.salespro.crm.enums.OpportunityStage.WON,
                                  com.salespro.crm.enums.OpportunityStage.LOST)
              AND (:assignedToId IS NULL OR o.assignedTo.id = :assignedToId)
            """)
    BigDecimal sumOpenPipeline(@Param("assignedToId") Long assignedToId);

    /**
     * Count and value per stage in a single query.
     * Returns rows of [OpportunityStage, Long, BigDecimal]; empty stages
     * are absent and the service fills them in.
     */
    @Query("""
            SELECT o.stage, COUNT(o), COALESCE(SUM(o.amount), 0) FROM Opportunity o
            WHERE (:assignedToId IS NULL OR o.assignedTo.id = :assignedToId)
            GROUP BY o.stage
            """)
    List<Object[]> countAndSumGroupedByStage(@Param("assignedToId") Long assignedToId);

    /**
     * Monthly won-deal performance, grouped in the database.
     *
     * Grouped by closed_at, the month the deal actually closed, not by
     * expected_close_date (a forecast) or updated_at (which any edit
     * would change).
     *
     * Returns rows of [year, month, count, revenue]. Months with no wins
     * are absent; the service fills the gaps so a chart gets a
     * continuous series.
     */
    @Query("""
            SELECT EXTRACT(YEAR FROM o.closedAt), EXTRACT(MONTH FROM o.closedAt),
                   COUNT(o), COALESCE(SUM(o.amount), 0)
            FROM Opportunity o
            WHERE o.stage = com.salespro.crm.enums.OpportunityStage.WON
              AND o.closedAt IS NOT NULL
              AND o.closedAt >= :from
              AND (:assignedToId IS NULL OR o.assignedTo.id = :assignedToId)
            GROUP BY EXTRACT(YEAR FROM o.closedAt), EXTRACT(MONTH FROM o.closedAt)
            ORDER BY EXTRACT(YEAR FROM o.closedAt), EXTRACT(MONTH FROM o.closedAt)
            """)
    List<Object[]> monthlyWonPerformance(@Param("from") LocalDateTime from,
                                         @Param("assignedToId") Long assignedToId);
}
