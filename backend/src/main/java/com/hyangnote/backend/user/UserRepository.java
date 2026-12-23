package com.hyangnote.backend.user;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {

    boolean existsByIdAndRole(Long id, User.Role role);

    Optional<User> findByProviderAndProviderId(User.Provider provider, String providerId);

    /** 회원이 고른 "찾는 향수". 고른 적 없거나 회원이 없으면(userId가 null이어도) 빈 값 */
    @Query("select u.preferredGender from User u where u.id = :userId")
    Optional<PreferredGender> findPreferredGender(@Param("userId") Long userId);
}
