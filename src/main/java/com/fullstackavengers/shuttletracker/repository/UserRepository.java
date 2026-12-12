package com.fullstackavengers.shuttletracker.repository;

import com.fullstackavengers.shuttletracker.model.Role;
import com.fullstackavengers.shuttletracker.model.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByUsername(String username);

    boolean existsByUsername(String username);

    List<User> findByRole(Role role);

    List<User> findByRoleAndActiveTrue(Role role);
}
