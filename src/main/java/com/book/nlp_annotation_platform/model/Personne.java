package com.book.nlp_annotation_platform.model;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "personne")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Personne {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String matricule;
    private String email;
    private String nom;
    private String prenom;
}