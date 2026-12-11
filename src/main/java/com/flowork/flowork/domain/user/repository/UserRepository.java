package com.flowork.flowork.domain.user.repository;

import com.flowork.flowork.domain.user.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;


public interface UserRepository extends JpaRepository<User,Long> {
    Optional<User> findByEmail(String email);

    Optional<User> findByUsername(String username);
    List<User> findByUsernameIn(Collection<String> usernames);

    boolean existsByEmail(String email);

    boolean existsByUsername(String username);
}
