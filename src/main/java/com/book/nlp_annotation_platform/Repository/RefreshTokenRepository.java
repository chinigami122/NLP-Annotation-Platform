package com.book.nlp_annotation_platform.Repository;

import com.book.nlp_annotation_platform.model.RefreshToken;
import com.book.nlp_annotation_platform.model.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {
	Optional<RefreshToken> findByToken(String token);

	void deleteByUserAccount(UserAccount userAccount);
}
