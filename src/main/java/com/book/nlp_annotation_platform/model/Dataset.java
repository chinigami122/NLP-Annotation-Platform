package com.book.nlp_annotation_platform.model;

import jakarta.persistence.*;
import lombok.*;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "dataset")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class Dataset {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String nomDataset;

    @Column(columnDefinition = "TEXT")
    private String description;

    // A dataset has many possible classes (Entails, Contradiction, Neutral, etc.)
    @OneToMany(mappedBy = "dataset", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<ClassePossible> classesPossibles = new ArrayList<>();

    // A dataset has many examples (text pairs or single texts)
    @OneToMany(mappedBy = "dataset", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<Example> exemples = new ArrayList<>();

    // A dataset has many tasks (one per annotator)
    @OneToMany(mappedBy = "dataset", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<Tache> taches = new ArrayList<>();
}