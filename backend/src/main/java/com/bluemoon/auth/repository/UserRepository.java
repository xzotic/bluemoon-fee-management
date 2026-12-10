package com.bluemoon.auth.repository;

import com.bluemoon.auth.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByUsername(String username);
    boolean existsByUsername(String username);
    boolean existsByEmail(String email);
    long countByStatus(String status);
    List<User> findAllByOrderByCreatedAtDescIdDesc();
    List<User> findByStatusOrderByCreatedAtDescIdDesc(String status);
}
