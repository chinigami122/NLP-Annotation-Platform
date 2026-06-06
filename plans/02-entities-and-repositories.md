# Step 02 — JPA Entities & Repositories

## 🎯 Goal
Define all 9 Java entity classes that map to database tables. Spring Data JPA will auto-generate the tables and provide CRUD operations.

---

## 📖 Understanding JPA (Java Persistence API)

### What is ORM (Object-Relational Mapping)?

Without ORM:
```java
// You write raw SQL everywhere
String sql = "INSERT INTO personne (matricule, email, nom, prenom) VALUES (?, ?, ?, ?)";
PreparedStatement ps = connection.prepareStatement(sql);
ps.setString(1, "R1111");
// ... tedious and error-prone
```

With JPA/Hibernate:
```java
// You work with Java objects, Hibernate generates SQL
Personne p = new Personne();
p.setMatricule("R1111");
personneRepository.save(p);  // Hibernate generates INSERT SQL
```

### Key JPA Annotations

| Annotation | Purpose | Example |
|-----------|---------|---------|
| `@Entity` | Marks a class as a database table | `@Entity class Personne` |
| `@Table(name="x")` | Custom table name | `@Table(name="personne")` |
| `@Id` | Primary key | `@Id Long id` |
| `@GeneratedValue` | Auto-increment ID | `@GeneratedValue(strategy=IDENTITY)` |
| `@Column` | Custom column config | `@Column(name="nom_role")` |
| `@OneToMany` | 1-to-N relationship | A Dataset has many Exemples |
| `@ManyToOne` | N-to-1 relationship | An Exemple belongs to one Dataset |
| `@ManyToMany` | N-to-N relationship | A Tache has many Exemples, an Exemple can be in many Taches |
| `@ElementCollection` | Collection of basic types | `List<String> textes` stored in a separate table |

### Lombok Annotations (reduce boilerplate)

| Annotation | What it generates |
|-----------|-----------------|
| `@Getter` | All getter methods |
| `@Setter` | All setter methods |
| `@NoArgsConstructor` | Empty constructor (required by JPA) |
| `@AllArgsConstructor` | Constructor with all fields |
| `@Builder` | Builder pattern for object creation |
| `@Data` | `@Getter` + `@Setter` + `@ToString` + `@EqualsAndHashCode` |

---

## 📁 Files to create

```
src/main/java/com/nlp/annotation/
├── model/
│   ├── Personne.java
│   ├── Role.java
│   ├── UserAccount.java
│   ├── RefreshToken.java
│   ├── Dataset.java
│   ├── ClassePossible.java
│   ├── Exemple.java
│   ├── Tache.java
│   └── Annotation.java
└── repository/
    ├── PersonneRepository.java
    ├── RoleRepository.java
    ├── UserAccountRepository.java
    ├── RefreshTokenRepository.java
    ├── DatasetRepository.java
    ├── ClassePossibleRepository.java
    ├── ExempleRepository.java
    ├── TacheRepository.java
    └── AnnotationRepository.java
```

---

## 🔧 Step 2.1 — Entity: Personne

**What**: Represents a physical person (admin or annotator).  
**Why separate from UserAccount?**: A person's identity (name, email) is independent from their login credentials. This follows **normalization** — if you need to change login info, the person data stays intact.

```java
package com.nlp.annotation.model;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "personne")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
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
```

**What `GenerationType.IDENTITY` means**: The database auto-increments the ID (MariaDB's `AUTO_INCREMENT`). JPA doesn't control the ID — the DB does.

---

## 🔧 Step 2.2 — Entity: Role

**What**: Represents a security role (ROLE_ADMIN or ROLE_USER).  
**Why a separate table?**: Following Spring Security conventions. Roles can be reused across many users. If you hardcoded roles as strings in UserAccount, you'd have inconsistency (typos like "ADMIN" vs "ROLE_ADMIN").

```java
package com.nlp.annotation.model;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "role")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class Role {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "nom_role")
    private String nomRole;  // "ROLE_ADMIN" or "ROLE_USER"
}
```

**Why "ROLE_" prefix?** Spring Security convention. When you write `hasRole('ADMIN')`, Spring automatically prepends `ROLE_`. So in DB: `ROLE_ADMIN`, in code: `hasRole('ADMIN')`.

---

## 🔧 Step 2.3 — Entity: UserAccount

**What**: Login credentials + account status, linked to a Personne and a Role.  
**Why boolean flags?** Spring Security's `UserDetails` interface requires these 4 boolean methods. They let you lock/disable accounts without deleting them.

```java
package com.nlp.annotation.model;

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
```

**Why `active` field?** The maquette specifies: *"la suppression d'un annotateur est une suppression logique et non pas physique"*. Soft delete means we set `active=false` instead of `DELETE FROM`. This preserves the annotator's existing annotations.

**Why BCrypt for password?** BCrypt is a one-way hash. Even if the database is breached, passwords can't be reversed. The `$2a$10$...` prefix you see in the seed SQL means: BCrypt version 2a, with 10 rounds of salting.

---

## 🔧 Step 2.4 — Entity: RefreshToken

**What**: Stores refresh tokens in the database for revocation support.  
**Why store in DB?** Unlike access tokens (which are stateless and validated by signature only), refresh tokens MUST be revocable. If a user logs out, we delete their refresh token from DB. If someone steals a refresh token, the admin can invalidate it.

```java
package com.nlp.annotation.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity
@Table(name = "refresh_token")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class RefreshToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String token;  // UUID string

    @Column(nullable = false)
    private Instant expiryDate;

    @ManyToOne
    @JoinColumn(name = "user_account_id", nullable = false)
    private UserAccount userAccount;
}
```

**Why `@ManyToOne` (not `@OneToOne`)?** A user can have multiple refresh tokens — one per device (phone, laptop, tablet). This supports multi-device login.

---

## 🔧 Step 2.5 — Entity: Dataset

**What**: A collection of text examples to be annotated, with defined classes.  
**Why `CascadeType.ALL`?** When you delete a dataset, you want to delete its classes, examples, and tasks too. Cascade propagates operations from parent to children.

```java
package com.nlp.annotation.model;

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
    private List<Exemple> exemples = new ArrayList<>();

    // A dataset has many tasks (one per annotator)
    @OneToMany(mappedBy = "dataset", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<Tache> taches = new ArrayList<>();
}
```

**What is `orphanRemoval = true`?** If you remove a `ClassePossible` from the list, Hibernate will DELETE it from the database. Without this, removing from the list only breaks the relationship but leaves orphan rows.

**What is `mappedBy`?** It tells JPA: "The foreign key is in the OTHER table." For `@OneToMany(mappedBy = "dataset")`, the FK `dataset_id` is in the `classe_possible` table, not in `dataset`.

---

## 🔧 Step 2.6 — Entity: ClassePossible

**What**: A possible annotation class/category for a dataset (e.g., "Entails", "Contradiction", "Neutral").

```java
package com.nlp.annotation.model;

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
```

---

## 🔧 Step 2.7 — Entity: Exemple ⭐ (KEY DESIGN CHANGE)

**What**: A single annotation example containing 1 or more texts.  
**Why `List<String>` instead of `texte1`/`texte2`?** Flexibility. See the overview for the full explanation.

```java
package com.nlp.annotation.model;

import jakarta.persistence.*;
import lombok.*;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "exemple")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class Exemple {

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
```

### How `@ElementCollection` works under the hood

JPA creates a **separate table** for the collection:

```
Table: exemple
┌────┬────────────┐
│ id │ dataset_id │
├────┼────────────┤
│  1 │          1 │
│  2 │          1 │
└────┴────────────┘

Table: exemple_textes
┌────────────┬──────────────────────────┬─────────────┐
│ exemple_id │ texte                    │ texte_order │
├────────────┼──────────────────────────┼─────────────┤
│          1 │ "The cat sits on mat"    │           0 │
│          1 │ "A cat is resting"       │           1 │
│          2 │ "I love this movie"      │           0 │
└────────────┴──────────────────────────┴─────────────┘
```

**Why `@OrderColumn`?** Without it, the order of texts is not guaranteed. For NLI, the order matters: index 0 = Premise, index 1 = Hypothesis.

---

## 🔧 Step 2.8 — Entity: Tache

**What**: An assignment of a subset of examples to a specific annotator with a deadline.  
**Why `@ManyToMany` with Exemple?** One task contains many examples, and one example can be in multiple tasks (assigned to different annotators for inter-annotator agreement).

```java
package com.nlp.annotation.model;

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
     * @JoinTable creates a bridge table: tache_exemple(tache_id, exemple_id)
     */
    @ManyToMany
    @JoinTable(
        name = "tache_exemple",
        joinColumns = @JoinColumn(name = "tache_id"),
        inverseJoinColumns = @JoinColumn(name = "exemple_id")
    )
    @Builder.Default
    private List<Exemple> exemples = new ArrayList<>();
}
```

### The `@ManyToMany` join table

```
Table: tache_exemple (auto-generated by JPA)
┌──────────┬────────────┐
│ tache_id │ exemple_id │
├──────────┼────────────┤
│        1 │          1 │  ← Task 1 (annotator A) has exemple 1
│        1 │          2 │  ← Task 1 (annotator A) has exemple 2
│        2 │          1 │  ← Task 2 (annotator B) also has exemple 1
│        2 │          3 │  ← Task 2 (annotator B) has exemple 3
└──────────┴────────────┘
```

This enables **inter-annotator overlap**: example 1 is assigned to both annotator A and B, which is needed for computing agreement metrics.

---

## 🔧 Step 2.9 — Entity: Annotation

**What**: A single annotation — one annotator's class choice for one example.

```java
package com.nlp.annotation.model;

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
    private Exemple exemple;

    @ManyToOne
    @JoinColumn(name = "annotateur_id")
    private UserAccount annotateur;

    private LocalDateTime dateAnnotation;
}
```

---

## 🔧 Step 2.10 — Repositories

**What**: Spring Data JPA repositories provide CRUD operations automatically.  
**Why?** You declare an interface, and Spring generates the implementation at runtime. No SQL, no boilerplate.

### How Spring Data JPA magic works:

```java
// You write this:
public interface PersonneRepository extends JpaRepository<Personne, Long> {
}

// Spring generates this at runtime (simplified):
public class PersonneRepositoryImpl {
    public Personne save(Personne p) { /* INSERT/UPDATE SQL */ }
    public Optional<Personne> findById(Long id) { /* SELECT SQL */ }
    public List<Personne> findAll() { /* SELECT * SQL */ }
    public void deleteById(Long id) { /* DELETE SQL */ }
    // ... 20+ methods auto-generated
}
```

### All repositories to create:

```java
// PersonneRepository.java
package com.nlp.annotation.repository;
import com.nlp.annotation.model.Personne;
import org.springframework.data.jpa.repository.JpaRepository;
public interface PersonneRepository extends JpaRepository<Personne, Long> {
}

// RoleRepository.java
package com.nlp.annotation.repository;
import com.nlp.annotation.model.Role;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
public interface RoleRepository extends JpaRepository<Role, Long> {
    Optional<Role> findByNomRole(String nomRole);
}

// UserAccountRepository.java
package com.nlp.annotation.repository;
import com.nlp.annotation.model.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
public interface UserAccountRepository extends JpaRepository<UserAccount, Long> {
    Optional<UserAccount> findByUsername(String username);
    Optional<UserAccount> findByUsernameAndActiveTrue(String username);
    List<UserAccount> findByRole_NomRoleAndActiveTrue(String nomRole);
    boolean existsByUsername(String username);
}

// RefreshTokenRepository.java
package com.nlp.annotation.repository;
import com.nlp.annotation.model.RefreshToken;
import com.nlp.annotation.model.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {
    Optional<RefreshToken> findByToken(String token);
    void deleteByUserAccount(UserAccount userAccount);
}

// DatasetRepository.java
package com.nlp.annotation.repository;
import com.nlp.annotation.model.Dataset;
import org.springframework.data.jpa.repository.JpaRepository;
public interface DatasetRepository extends JpaRepository<Dataset, Long> {
}

// ClassePossibleRepository.java
package com.nlp.annotation.repository;
import com.nlp.annotation.model.ClassePossible;
import org.springframework.data.jpa.repository.JpaRepository;
public interface ClassePossibleRepository extends JpaRepository<ClassePossible, Long> {
}

// ExempleRepository.java
package com.nlp.annotation.repository;
import com.nlp.annotation.model.Exemple;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
public interface ExempleRepository extends JpaRepository<Exemple, Long> {
    Page<Exemple> findByDatasetId(Long datasetId, Pageable pageable);
    long countByDatasetId(Long datasetId);
}

// TacheRepository.java
package com.nlp.annotation.repository;
import com.nlp.annotation.model.Tache;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface TacheRepository extends JpaRepository<Tache, Long> {
    List<Tache> findByAnnotateurId(Long annotateurId);
    List<Tache> findByDatasetId(Long datasetId);
}

// AnnotationRepository.java
package com.nlp.annotation.repository;
import com.nlp.annotation.model.Annotation;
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
```

### Custom query method naming convention

Spring Data JPA parses method names to generate SQL:

| Method Name | Generated SQL |
|------------|---------------|
| `findByUsername(String u)` | `WHERE username = ?` |
| `findByUsernameAndActiveTrue(String u)` | `WHERE username = ? AND active = true` |
| `findByRole_NomRole(String r)` | `JOIN role ON ... WHERE role.nom_role = ?` |
| `countByAnnotateurId(Long id)` | `SELECT COUNT(*) WHERE annotateur_id = ?` |
| `findByExemple_Dataset_Id(Long id)` | Navigates: `annotation → exemple → dataset` |

This is called **derived query methods** — no `@Query` annotation needed!

---

## ✅ How to verify this step

1. Start the application: `mvn spring-boot:run`
2. Check the console for Hibernate's auto-generated SQL:
   ```sql
   Hibernate: create table personne (id bigint not null auto_increment, ...)
   Hibernate: create table role (id bigint not null auto_increment, ...)
   Hibernate: create table useraccount (id bigint not null auto_increment, ...)
   ...
   ```
3. Connect to MariaDB and verify tables exist:
   ```sql
   USE nlp_annotation_db;
   SHOW TABLES;
   ```
   You should see: `personne`, `role`, `useraccount`, `refresh_token`, `dataset`, `classe_possible`, `exemple`, `exemple_textes`, `tache`, `tache_exemple`, `annotation`

---

## 📝 Files created in this step

| File | Type | Status |
|------|------|--------|
| `Personne.java` | Entity | ✅ |
| `Role.java` | Entity | ✅ |
| `UserAccount.java` | Entity | ✅ |
| `RefreshToken.java` | Entity | ✅ |
| `Dataset.java` | Entity | ✅ |
| `ClassePossible.java` | Entity | ✅ |
| `Exemple.java` | Entity | ✅ |
| `Tache.java` | Entity | ✅ |
| `Annotation.java` | Entity | ✅ |
| All 9 `*Repository.java` | Repository | ✅ |

**Next step**: [03-database-setup.md](./03-database-setup.md) — Create the database and insert seed data
