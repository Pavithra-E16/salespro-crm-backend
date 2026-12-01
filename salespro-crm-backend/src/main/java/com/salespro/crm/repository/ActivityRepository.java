package com.salespro.crm.repository;

import com.salespro.crm.entity.Activity;
import com.salespro.crm.enums.ActivityStatus;
import com.salespro.crm.enums.ActivityType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface ActivityRepository extends JpaRepository<Activity, Long> {

    boolean existsByCustomerId(Long customerId);

    boolean existsByLeadId(Long leadId);

    long countByCustomerId(Long customerId);

    /** The activity history of one customer. */
    @EntityGraph(attributePaths = {"customer", "lead", "assignedTo"})
    @Query("""
            SELECT a FROM Activity a
            WHERE a.customer.id = :customerId
              AND (:assignedToId IS NULL OR a.assignedTo.id = :assignedToId)
            """)
    Page<Activity> findByCustomer(@Param("customerId") Long customerId,
                                  @Param("assignedToId") Long assignedToId,
                                  Pageable pageable);

    /**
     * Search, filter and paginate. Every parameter is optional.
     *
     * The overdue flag is expressed as a condition rather than a stored
     * column: overdue means still PENDING with the due date already past,
     * so it can never become stale.
     */
    @EntityGraph(attributePaths = {"customer", "lead", "assignedTo"})
    @Query("""
            SELECT a FROM Activity a
            WHERE (:search IS NULL
                   OR LOWER(a.title)       LIKE LOWER(CONCAT('%', CAST(:search AS String), '%'))
                   OR LOWER(a.description) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%')))
              AND (:type         IS NULL OR a.type = :type)
              AND (:status       IS NULL OR a.status = :status)
              AND (:assignedToId IS NULL OR a.assignedTo.id = :assignedToId)
              AND (:leadId       IS NULL OR a.lead.id = :leadId)
              AND (:customerId   IS NULL OR a.customer.id = :customerId)
              AND (CAST(:dueFrom AS LocalDateTime) IS NULL OR a.dueDate >= :dueFrom)
              AND (CAST(:dueTo AS LocalDateTime) IS NULL OR a.dueDate <= :dueTo)
              AND (:overdue IS NULL
                   OR (:overdue = TRUE  AND a.status = com.salespro.crm.enums.ActivityStatus.PENDING
                                        AND a.dueDate < :now)
                   OR (:overdue = FALSE AND NOT (a.status = com.salespro.crm.enums.ActivityStatus.PENDING
                                        AND a.dueDate < :now)))
            """)
    Page<Activity> search(@Param("search") String search,
                          @Param("type") ActivityType type,
                          @Param("status") ActivityStatus status,
                          @Param("assignedToId") Long assignedToId,
                          @Param("leadId") Long leadId,
                          @Param("customerId") Long customerId,
                          @Param("dueFrom") LocalDateTime dueFrom,
                          @Param("dueTo") LocalDateTime dueTo,
                          @Param("overdue") Boolean overdue,
                          @Param("now") LocalDateTime now,
                          Pageable pageable);

    /**
     * Follow-ups still to come: PENDING and due now or later.
     * until is optional and narrows the window to the next N days.
     */
    @EntityGraph(attributePaths = {"customer", "lead", "assignedTo"})
    @Query("""
            SELECT a FROM Activity a
            WHERE a.status = com.salespro.crm.enums.ActivityStatus.PENDING
              AND a.dueDate >= :now
              AND (CAST(:until AS LocalDateTime) IS NULL OR a.dueDate <= :until)
              AND (:assignedToId IS NULL OR a.assignedTo.id = :assignedToId)
            ORDER BY a.dueDate ASC
            """)
    Page<Activity> findUpcoming(@Param("now") LocalDateTime now,
                                @Param("until") LocalDateTime until,
                                @Param("assignedToId") Long assignedToId,
                                Pageable pageable);

    /**
     * Follow-ups that slipped: PENDING with the due date in the past.
     * Oldest first, because that is the one most urgently overdue.
     */
    @EntityGraph(attributePaths = {"customer", "lead", "assignedTo"})
    @Query("""
            SELECT a FROM Activity a
            WHERE a.status = com.salespro.crm.enums.ActivityStatus.PENDING
              AND a.dueDate < :now
              AND (:assignedToId IS NULL OR a.assignedTo.id = :assignedToId)
            ORDER BY a.dueDate ASC
            """)
    Page<Activity> findOverdue(@Param("now") LocalDateTime now,
                               @Param("assignedToId") Long assignedToId,
                               Pageable pageable);

    @EntityGraph(attributePaths = {"customer", "lead", "assignedTo"})
    Optional<Activity> findWithRelationsById(Long id);

    // ---------------- dashboard aggregates ----------------

    /** Follow-ups still outstanding, regardless of due date. */
    @Query("""
            SELECT COUNT(a) FROM Activity a
            WHERE a.status = com.salespro.crm.enums.ActivityStatus.PENDING
              AND (:assignedToId IS NULL OR a.assignedTo.id = :assignedToId)
            """)
    long countPending(@Param("assignedToId") Long assignedToId);

    /**
     * Follow-ups that slipped: PENDING with the due date already past.
     * Overdue is computed from the data every time it is asked for, so it
     * cannot drift the way a stored flag would.
     */
    @Query("""
            SELECT COUNT(a) FROM Activity a
            WHERE a.status = com.salespro.crm.enums.ActivityStatus.PENDING
              AND a.dueDate < :now
              AND (:assignedToId IS NULL OR a.assignedTo.id = :assignedToId)
            """)
    long countOverdue(@Param("now") LocalDateTime now,
                      @Param("assignedToId") Long assignedToId);
}
