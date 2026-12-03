package com.realestate.portal.user.repository;

import com.realestate.portal.user.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * Baseline User repository contract for Member 1 integration.
 */
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);
}
