package com.hyangnote.backend.user;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {

    boolean existsByIdAndRole(Long id, User.Role role);

    Optional<User> findByProviderAndProviderId(User.Provider provider, String providerId);
}
