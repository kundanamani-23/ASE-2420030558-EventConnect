package com.eventconnect.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.eventconnect.model.User;

public interface UserRepository extends JpaRepository<User, Long> {

    /** Used by Module 1 (User Management) for login / authentication. */
    Optional<User> findByEmail(String email);
}