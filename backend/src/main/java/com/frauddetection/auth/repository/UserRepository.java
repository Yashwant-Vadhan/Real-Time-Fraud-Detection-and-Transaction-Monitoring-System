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

    @Query("select u.id from User u where u.role = :role")
    List<UUID> findIdsByRole(@Param("role") UserRole role);

    @Query("select u.id from User u where u.role = :role and u.enabled = :enabled")
    List<UUID> findIdsByRoleAndEnabled(@Param("role") UserRole role, @Param("enabled") boolean enabled);

    @Query("""
            select u.id from User u
            where u.role = :role
              and (lower(u.name) like lower(concat('%', :query, '%'))
                   or lower(u.email) like lower(concat('%', :query, '%')))
            """)
    List<UUID> findIdsByRoleAndNameOrEmailContaining(
            @Param("role") UserRole role,
            @Param("query") String query);

    @Query("""
            select u.id from User u
            where u.role = :role
              and u.enabled = :enabled
              and (lower(u.name) like lower(concat('%', :query, '%'))
                   or lower(u.email) like lower(concat('%', :query, '%')))
            """)
    List<UUID> findIdsByRoleAndEnabledAndNameOrEmailContaining(
            @Param("role") UserRole role,
            @Param("enabled") boolean enabled,
            @Param("query") String query);
}
