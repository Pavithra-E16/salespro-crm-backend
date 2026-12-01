package com.salespro.crm.repository;

import com.salespro.crm.entity.Lead;
import com.salespro.crm.enums.LeadStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface LeadRepository extends JpaRepository<Lead, Long> {

    /**
     * Search, filter and paginate in one query.
     *
     * Each parameter is optional: passing null skips that condition.
     *
     * assignedToId is how row-level security is enforced. The service
     * passes the caller's own id for a SALES user and null for an ADMIN,
     * so a SALES user physically cannot receive another employee's leads
     * in the result set.
     *
     * The entity graph loads assignedTo and convertedCustomer in the same
     * query. Without it, mapping a 20-row page to DTOs would fire 40
     * extra queries (the N+1 problem).
     */
    @EntityGraph(attributePaths = {"assignedTo", "convertedCustomer"})
    @Query("""
            SELECT l FROM Lead l
            WHERE (:search IS NULL
                   OR LOWER(l.firstName) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%'))
                   OR LOWER(l.lastName)  LIKE LOWER(CONCAT('%', CAST(:search AS String), '%'))
                   OR LOWER(l.email)     LIKE LOWER(CONCAT('%', CAST(:search AS String), '%'))
                   OR LOWER(l.company)   LIKE LOWER(CONCAT('%', CAST(:search AS String), '%'))
                   OR l.phone            LIKE CONCAT('%', CAST(:search AS String), '%'))
              AND (:status IS NULL OR l.status = :status)
              AND (:source IS NULL OR LOWER(l.source) = LOWER(CAST(:source AS String)))
              AND (:assignedToId IS NULL OR l.assignedTo.id = :assignedToId)
            """)
    Page<Lead> search(@Param("search") String search,
                      @Param("status") LeadStatus status,
                      @Param("source") String source,
                      @Param("assignedToId") Long assignedToId,
                      Pageable pageable);

    /** Loads a single lead with its relations already populated. */
    @EntityGraph(attributePaths = {"assignedTo", "convertedCustomer"})
    Optional<Lead> findWithRelationsById(Long id);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);

    // ---------------- dashboard aggregates ----------------
    // All counting happens in SQL. Loading rows into Java to call
    // .size() would pull the whole table across the wire.

    @Query("SELECT COUNT(l) FROM Lead l WHERE (:assignedToId IS NULL OR l.assignedTo.id = :assignedToId)")
    long countScoped(@Param("assignedToId") Long assignedToId);

    /**
     * Lead counts grouped by status.
     * Returns rows of [LeadStatus, Long]. Statuses with no leads are
     * absent, so the service fills the gaps.
     */
    @Query("""
            SELECT l.status, COUNT(l) FROM Lead l
            WHERE (:assignedToId IS NULL OR l.assignedTo.id = :assignedToId)
            GROUP BY l.status
            """)
    List<Object[]> countGroupedByStatus(@Param("assignedToId") Long assignedToId);
}
