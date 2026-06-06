package com.book.nlp_annotation_platform.Repository;

import com.book.nlp_annotation_platform.model.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserAccountRepository extends JpaRepository<UserAccount, Long> {
	Optional<UserAccount> findByUsername(String username);

	Optional<UserAccount> findByUsernameAndActiveTrue(String username);

	List<UserAccount> findByRole_NomRoleAndActiveTrue(String nomRole);

	boolean existsByUsername(String username);
}
