package com.salespro.crm.repository;

import com.salespro.crm.entity.User;
import com.salespro.crm.enums.Role;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    /** Used by login (Phase 5) and by the duplicate-email check. */
    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    /** The user requests run as when authentication is switched off. */
    Optional<User> findFirstByRoleAndActiveTrueOrderByIdAsc(Role role);

    /** True if another user (not this id) already uses the email. */
    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);

    /**
     * Search + filter + paginate in one query.
     *
     * Every filter is optional: when a parameter is null that condition
     * is skipped, so one method serves GET /api/users with any
     * combination of search, role and active.
     */
    @Query("""
            SELECT u FROM User u
            WHERE (:search IS NULL
                   OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%'))
                   OR LOWER(u.email)    LIKE LOWER(CONCAT('%', CAST(:search AS String), '%')))
              AND (:role IS NULL OR u.role = :role)
              AND (:active IS NULL OR u.active = :active)
            """)
    Page<User> search(@Param("search") String search,
                      @Param("role") Role role,
                      @Param("active") Boolean active,
                      Pageable pageable);
}
