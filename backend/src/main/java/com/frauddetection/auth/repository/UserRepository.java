package com.frauddetection.auth.repository;

import com.frauddetection.auth.domain.User;
import com.frauddetection.auth.domain.UserRole;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByRole(UserRole role);

    List<User> findByIdIn(Collection<UUID> ids);

    @Query("""
            select u.id from User u
            where lower(u.name) like lower(concat('%', :query, '%'))
               or lower(u.email) like lower(concat('%', :query, '%'))
            """)
    List<UUID> findIdsByNameOrEmailContaining(@Param("query") String query, Pageable pageable);

    @Query("""
            select u.id from User u
            where u.role = :role
              and (:enabled is null or u.enabled = :enabled)
              and (:query is null
                   or lower(u.name) like lower(concat('%', :query, '%'))
                   or lower(u.email) like lower(concat('%', :query, '%')))
            """)
    List<UUID> findIdsByRoleAndFilter(
            @Param("role") UserRole role,
            @Param("enabled") Boolean enabled,
            @Param("query") String query);
}
