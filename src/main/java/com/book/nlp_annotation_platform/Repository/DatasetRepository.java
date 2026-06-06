package com.book.nlp_annotation_platform.Repository;

import com.book.nlp_annotation_platform.model.Dataset;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DatasetRepository extends JpaRepository<Dataset, Long> {
}
