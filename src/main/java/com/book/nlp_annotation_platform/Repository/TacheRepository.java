package com.book.nlp_annotation_platform.Repository;

import com.book.nlp_annotation_platform.model.Tache;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TacheRepository extends JpaRepository<Tache, Long> {
	List<Tache> findByAnnotateurId(Long annotateurId);

	List<Tache> findByDatasetId(Long datasetId);
}
