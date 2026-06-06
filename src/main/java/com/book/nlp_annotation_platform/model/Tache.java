package com.book.nlp_annotation_platform.model;

import jakarta.persistence.*;
import lombok.*;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

@Entity
@Table(name = "tache")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class Tache {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Temporal(TemporalType.DATE)
    private Date dateLimite;

    @ManyToOne
    @JoinColumn(name = "dataset_id")
    private Dataset dataset;

    @ManyToOne
    @JoinColumn(name = "annotateur_id")
    private UserAccount annotateur;

    /**
     * The examples assigned to this annotator for this dataset.
     *
     * @JoinTable creates a bridge table: tache_exemple(tache_id, exemple_id)
     */
    @ManyToMany
    @JoinTable(
            name = "tache_exemple",
            joinColumns = @JoinColumn(name = "tache_id"),
            inverseJoinColumns = @JoinColumn(name = "exemple_id")
    )
    @Builder.Default
    private List<Example> exemples = new ArrayList<>();
}
