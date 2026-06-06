package com.book.nlp_annotation_platform.model;

import jakarta.persistence.*;
import lombok.*;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "exemple")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class Example {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Flexible text storage:
     * - Sentiment Analysis: ["I love this movie"]               → 1 text
     * - NLI:                ["The cat sits", "A cat is resting"] → 2 texts
     * - Custom task:        ["text1", "text2", "text3"]          → N texts
     *
     * Stored in a separate table `exemple_textes` with columns:
     * - exemple_id (FK)
     * - texte (TEXT)
     * - texte_order (INT) — preserves insertion order
     */
    @ElementCollection
    @CollectionTable(
            name = "exemple_textes",
            joinColumns = @JoinColumn(name = "exemple_id")
    )
    @Column(name = "texte", columnDefinition = "TEXT")
    @OrderColumn(name = "texte_order")
    @Builder.Default
    private List<String> textes = new ArrayList<>();

    @ManyToOne
    @JoinColumn(name = "dataset_id")
    private Dataset dataset;

    @OneToMany(mappedBy = "exemple", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<Annotation> annotations = new ArrayList<>();

    @ManyToMany(mappedBy = "exemples")
    @Builder.Default
    private List<Tache> taches = new ArrayList<>();
}