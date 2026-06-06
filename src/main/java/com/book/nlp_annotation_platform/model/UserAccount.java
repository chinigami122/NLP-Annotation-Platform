package com.book.nlp_annotation_platform.model;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "useraccount")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class UserAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false)
    private String username;

    @Column(nullable = false)
    private String password;  // BCrypt-encoded, NEVER plain text

    private boolean enabled;
    private boolean accountNonExpired;
    private boolean credentialsNonExpired;
    private boolean accountNonLocked;

    @Builder.Default
    private boolean active = true;  // For soft delete

    // One person → one account
    @OneToOne
    @JoinColumn(name = "personne_id")
    private Personne personne;

    // Many accounts share the same role
    @ManyToOne
    @JoinColumn(name = "role_id")
    private Role role;
}