package com.book.nlp_annotation_platform.Repository;

import com.book.nlp_annotation_platform.model.Annotation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AnnotationRepository extends JpaRepository<Annotation, Long> {
	List<Annotation> findByExempleId(Long exempleId);

	List<Annotation> findByAnnotateurId(Long annotateurId);

	Optional<Annotation> findByExempleIdAndAnnotateurId(Long exempleId, Long annotateurId);

	long countByAnnotateurId(Long annotateurId);

	List<Annotation> findByExemple_Dataset_Id(Long datasetId);
}
