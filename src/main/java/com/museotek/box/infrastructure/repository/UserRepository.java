package com.museotek.box.infrastructure.repository;

import com.museotek.box.domain.user.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findBySubject(String subject);

    // Everyone who logged in with one of these emails, in any letter case. Pass the emails in lower case.
    @Query("select u from User u where lower(u.email) in :emails")
    List<User> findByLowerCaseEmailIn(@Param("emails") Collection<String> emails);
}
