package com.book.nlp_annotation_platform.Repository;

import com.book.nlp_annotation_platform.model.Example;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ExampleRepository extends JpaRepository<Example, Long> {
	Page<Example> findByDatasetId(Long datasetId, Pageable pageable);

	long countByDatasetId(Long datasetId);
}
