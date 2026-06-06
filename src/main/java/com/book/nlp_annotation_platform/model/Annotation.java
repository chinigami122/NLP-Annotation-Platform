package com.book.nlp_annotation_platform.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "annotation")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class Annotation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String classeChoisie;  // The class the annotator selected

    @ManyToOne
    @JoinColumn(name = "exemple_id")
    private Example exemple;

    @ManyToOne
    @JoinColumn(name = "annotateur_id")
    private UserAccount annotateur;

    private LocalDateTime dateAnnotation;
}