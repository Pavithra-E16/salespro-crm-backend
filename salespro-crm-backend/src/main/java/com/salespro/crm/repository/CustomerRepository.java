package com.salespro.crm.repository;

import com.salespro.crm.entity.Customer;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CustomerRepository extends JpaRepository<Customer, Long> {

    boolean existsByEmailIgnoreCase(String email);

    /** True if another customer (not this id) already uses the email. */
    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);

    /**
     * Guards the conversion rule "a lead may become only one customer".
     * The UNIQUE index on the column is the real enforcement; this lets
     * the service return a clear 409 instead of a raw constraint error.
     */
    boolean existsByConvertedFromLeadId(Long leadId);

    Optional<Customer> findByConvertedFromLeadId(Long leadId);

    /**
     * Search, filter and paginate. Null parameters are skipped.
     *
     * The entity graph pulls in the originating lead so that mapping a
     * page of customers to DTOs does not fire one extra query per row.
     */
    @EntityGraph(attributePaths = {"convertedFromLead"})
    @Query("""
            SELECT c FROM Customer c
            WHERE (:search IS NULL
                   OR LOWER(c.firstName) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%'))
                   OR LOWER(c.lastName)  LIKE LOWER(CONCAT('%', CAST(:search AS String), '%'))
                   OR LOWER(c.email)     LIKE LOWER(CONCAT('%', CAST(:search AS String), '%'))
                   OR LOWER(c.company)   LIKE LOWER(CONCAT('%', CAST(:search AS String), '%'))
                   OR c.phone            LIKE CONCAT('%', CAST(:search AS String), '%'))
              AND (:city    IS NULL OR LOWER(c.city)    = LOWER(CAST(:city AS String)))
              AND (:state   IS NULL OR LOWER(c.state)   = LOWER(CAST(:state AS String)))
              AND (:country IS NULL OR LOWER(c.country) = LOWER(CAST(:country AS String)))
              AND (:convertedOnly IS NULL
                   OR (:convertedOnly = TRUE  AND c.convertedFromLead IS NOT NULL)
                   OR (:convertedOnly = FALSE AND c.convertedFromLead IS NULL))
            """)
    Page<Customer> search(@Param("search") String search,
                          @Param("city") String city,
                          @Param("state") String state,
                          @Param("country") String country,
                          @Param("convertedOnly") Boolean convertedOnly,
                          Pageable pageable);

    @EntityGraph(attributePaths = {"convertedFromLead"})
    Optional<Customer> findWithRelationsById(Long id);
}
