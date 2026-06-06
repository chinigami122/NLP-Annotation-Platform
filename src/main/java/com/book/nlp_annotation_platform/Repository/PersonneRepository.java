package com.book.nlp_annotation_platform.Repository;

import com.book.nlp_annotation_platform.model.Personne;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PersonneRepository extends JpaRepository<Personne, Long> {
}
