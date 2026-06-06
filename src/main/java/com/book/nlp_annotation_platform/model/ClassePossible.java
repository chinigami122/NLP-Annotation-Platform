package com.book.nlp_annotation_platform.model;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "classe_possible")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class ClassePossible {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String intituleClasse;  // e.g., "Entails", "Contradiction", "Neutral"

    @ManyToOne
    @JoinColumn(name = "dataset_id")
    private Dataset dataset;
}