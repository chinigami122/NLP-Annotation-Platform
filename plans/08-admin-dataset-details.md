# Step 08 — Admin: Dataset Details + Assign Annotators (UC3-1, UC3-2)

## 🎯 Goal
Build endpoints for viewing dataset details (paginated exemples, assigned annotators) and assigning annotators to a dataset (auto-distributing examples).

---

## 📖 The Assignment Algorithm

When an admin selects annotators and clicks "Valider", the system must:
1. Take all N exemples in the dataset
2. Distribute them among K annotators
3. Each exemple must be assigned to **at least 3 annotators** (for inter-annotator agreement)
4. Distribution should be **random** and **balanced**

### Algorithm:

```
Given: N exemples, K annotators, minAnnotatorsPerExemple = 3

1. Create a list of (exemple, annotator) assignments:
   - For each exemple, pick min(K, 3) random annotators
   
2. Group assignments by annotator → create one Tache per annotator

Example with 6 exemples, 4 annotators (each exemple → 3 annotators):
  E1 → [A1, A2, A3]
  E2 → [A2, A3, A4]
  E3 → [A1, A3, A4]
  E4 → [A1, A2, A4]
  E5 → [A1, A2, A3]
  E6 → [A2, A3, A4]

Resulting Taches:
  Tache 1 (A1): [E1, E3, E4, E5]     → 4 exemples
  Tache 2 (A2): [E1, E2, E4, E5, E6] → 5 exemples
  Tache 3 (A3): [E1, E2, E3, E5, E6] → 5 exemples
  Tache 4 (A4): [E2, E3, E4, E6]     → 4 exemples
```

---

## 📁 Files to create/modify

```
src/main/java/com/nlp/annotation/
├── dto/
│   ├── request/
│   │   └── AssignAnnotateursRequest.java
│   └── response/
│       ├── DatasetDetailResponse.java
│       └── ExempleResponse.java
├── service/
│   └── TacheService.java
└── controller/
    └── AdminDatasetController.java   (ADD endpoints)
```

---

## 🔧 Step 8.1 — New DTOs

### AssignAnnotateursRequest.java
```java
package com.nlp.annotation.dto.request;

import jakarta.validation.constraints.NotEmpty;
import lombok.Data;
import java.util.Date;
import java.util.List;

@Data
public class AssignAnnotateursRequest {
    
    @NotEmpty(message = "At least one annotator must be selected")
    private List<Long> annotateurIds;
    
    private Date dateLimite;  // Optional deadline
}
```

### DatasetDetailResponse.java
```java
package com.nlp.annotation.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import java.util.List;

@Data
@Builder
@AllArgsConstructor
public class DatasetDetailResponse {
    private Long id;
    private String nomDataset;
    private String description;
    private int taille;
    private double pourcentageAvancement;
    private List<String> classes;
    private List<AnnotateurResponse> annotateursAffectes;
}
```

### ExempleResponse.java
```java
package com.nlp.annotation.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import java.util.List;

@Data
@Builder
@AllArgsConstructor
public class ExempleResponse {
    private Long id;
    private List<String> textes;
    private int nombreAnnotations;  // How many annotators have annotated this
}
```

---

## 🔧 Step 8.2 — TacheService

**What**: Handles task creation and the automatic distribution algorithm.

```java
package com.nlp.annotation.service;

import com.nlp.annotation.exception.ResourceNotFoundException;
import com.nlp.annotation.model.*;
import com.nlp.annotation.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class TacheService {

    private final TacheRepository tacheRepository;
    private final DatasetRepository datasetRepository;
    private final UserAccountRepository userAccountRepository;

    // Minimum number of annotators per example (for inter-annotator agreement)
    private static final int MIN_ANNOTATORS_PER_EXEMPLE = 3;

    /**
     * Assign annotators to a dataset.
     * 
     * Algorithm:
     * 1. Load dataset and its exemples
     * 2. Load selected annotators
     * 3. For each exemple, randomly select min(K, 3) annotators
     * 4. Group assignments by annotator → create Tache per annotator
     * 5. Save all taches
     * 
     * @param datasetId The dataset to assign
     * @param annotateurIds List of annotator IDs to assign
     * @param dateLimite Optional deadline for the tasks
     * @return Number of tasks created
     */
    @Transactional
    public int assignAnnotateurs(Long datasetId, List<Long> annotateurIds, Date dateLimite) {
        // Load dataset with exemples
        Dataset dataset = datasetRepository.findById(datasetId)
            .orElseThrow(() -> new ResourceNotFoundException("Dataset not found"));

        List<Exemple> exemples = dataset.getExemples();
        if (exemples.isEmpty()) {
            throw new RuntimeException("Dataset has no exemples to assign");
        }

        // Load annotators
        List<UserAccount> annotateurs = annotateurIds.stream()
            .map(id -> userAccountRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Annotateur not found: " + id)))
            .collect(Collectors.toList());

        if (annotateurs.isEmpty()) {
            throw new RuntimeException("No valid annotators selected");
        }

        // Determine how many annotators per example
        int annotatorsPerExemple = Math.min(annotateurs.size(), MIN_ANNOTATORS_PER_EXEMPLE);

        log.info("Assigning {} exemples to {} annotators ({} per exemple)",
            exemples.size(), annotateurs.size(), annotatorsPerExemple);

        // Create assignment map: annotateurId → list of exemples
        Map<Long, List<Exemple>> assignments = new HashMap<>();
        annotateurs.forEach(a -> assignments.put(a.getId(), new ArrayList<>()));

        Random random = new Random();

        for (Exemple exemple : exemples) {
            // Shuffle annotators and pick first N
            List<UserAccount> shuffled = new ArrayList<>(annotateurs);
            Collections.shuffle(shuffled, random);

            for (int i = 0; i < annotatorsPerExemple; i++) {
                assignments.get(shuffled.get(i).getId()).add(exemple);
            }
        }

        // Create Tache for each annotator
        int tachesCreated = 0;
        for (UserAccount annotateur : annotateurs) {
            List<Exemple> assignedExemples = assignments.get(annotateur.getId());
            
            if (!assignedExemples.isEmpty()) {
                Tache tache = Tache.builder()
                    .dataset(dataset)
                    .annotateur(annotateur)
                    .dateLimite(dateLimite)
                    .exemples(new ArrayList<>(assignedExemples))
                    .build();
                tacheRepository.save(tache);
                tachesCreated++;

                log.info("Created task for {} with {} exemples",
                    annotateur.getUsername(), assignedExemples.size());
            }
        }

        return tachesCreated;
    }

    /**
     * Remove an annotator from a dataset.
     * Deletes their task but preserves their existing annotations.
     */
    @Transactional
    public void removeAnnotateurFromDataset(Long datasetId, Long annotateurId) {
        List<Tache> taches = tacheRepository.findByDatasetId(datasetId).stream()
            .filter(t -> t.getAnnotateur().getId().equals(annotateurId))
            .collect(Collectors.toList());
        
        tacheRepository.deleteAll(taches);
        // Annotations are NOT deleted (preserved as per spec)
    }

    /**
     * Get annotators assigned to a dataset
     */
    public List<UserAccount> getAnnotateursForDataset(Long datasetId) {
        return tacheRepository.findByDatasetId(datasetId).stream()
            .map(Tache::getAnnotateur)
            .distinct()
            .collect(Collectors.toList());
    }
}
```

---

## 🔧 Step 8.3 — Add endpoints to AdminDatasetController

Add these methods to the existing `AdminDatasetController`:

```java
    // ==================== Injections (add to existing) ====================
    private final TacheService tacheService;
    private final ExempleRepository exempleRepository;

    /**
     * GET /api/admin/datasets/{id}
     * Dataset details with classes and assigned annotators
     * Maps to: UC3-1 (Afficher détails dataset)
     */
    @GetMapping("/{id}")
    public ResponseEntity<DatasetDetailResponse> getDatasetDetails(@PathVariable Long id) {
        Dataset dataset = datasetService.getDatasetById(id);
        
        List<AnnotateurResponse> annotateurs = tacheService
            .getAnnotateursForDataset(id).stream()
            .map(a -> AnnotateurResponse.builder()
                .id(a.getId())
                .username(a.getUsername())
                .nom(a.getPersonne().getNom())
                .prenom(a.getPersonne().getPrenom())
                .build())
            .collect(Collectors.toList());

        DatasetDetailResponse response = DatasetDetailResponse.builder()
            .id(dataset.getId())
            .nomDataset(dataset.getNomDataset())
            .description(dataset.getDescription())
            .taille(dataset.getExemples().size())
            .pourcentageAvancement(datasetService.calculateProgress(dataset))
            .classes(dataset.getClassesPossibles().stream()
                .map(ClassePossible::getIntituleClasse)
                .collect(Collectors.toList()))
            .annotateursAffectes(annotateurs)
            .build();

        return ResponseEntity.ok(response);
    }

    /**
     * GET /api/admin/datasets/{id}/exemples?page=0&size=10
     * Paginated list of exemples in a dataset
     * Maps to: UC3-1 (table of exemples with pagination)
     */
    @GetMapping("/{id}/exemples")
    public ResponseEntity<Page<ExempleResponse>> getExemples(
            @PathVariable Long id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        
        Page<Exemple> exemplesPage = exempleRepository
            .findByDatasetId(id, PageRequest.of(page, size));

        Page<ExempleResponse> responsePage = exemplesPage.map(ex -> 
            ExempleResponse.builder()
                .id(ex.getId())
                .textes(ex.getTextes())
                .nombreAnnotations(ex.getAnnotations().size())
                .build()
        );

        return ResponseEntity.ok(responsePage);
    }

    /**
     * POST /api/admin/datasets/{id}/assign
     * Assign annotators to a dataset (triggers automatic distribution)
     * Maps to: UC3-2 (Ajouter/Affecter annotateurs)
     */
    @PostMapping("/{id}/assign")
    public ResponseEntity<Map<String, Object>> assignAnnotateurs(
            @PathVariable Long id,
            @Valid @RequestBody AssignAnnotateursRequest request) {
        
        int tachesCreated = tacheService.assignAnnotateurs(
            id, request.getAnnotateurIds(), request.getDateLimite()
        );

        return ResponseEntity.ok(Map.of(
            "message", "Annotateurs assigned successfully",
            "tachesCreees", tachesCreated
        ));
    }

    /**
     * GET /api/admin/datasets/{id}/annotateurs
     * List annotators assigned to a dataset
     */
    @GetMapping("/{id}/annotateurs")
    public ResponseEntity<List<AnnotateurResponse>> getDatasetAnnotateurs(
            @PathVariable Long id) {
        
        List<AnnotateurResponse> annotateurs = tacheService
            .getAnnotateursForDataset(id).stream()
            .map(a -> AnnotateurResponse.builder()
                .id(a.getId())
                .username(a.getUsername())
                .nom(a.getPersonne().getNom())
                .prenom(a.getPersonne().getPrenom())
                .build())
            .collect(Collectors.toList());

        return ResponseEntity.ok(annotateurs);
    }

    /**
     * DELETE /api/admin/datasets/{id}/annotateurs/{annotateurId}
     * Remove an annotator from a dataset (preserve their annotations)
     */
    @DeleteMapping("/{id}/annotateurs/{annotateurId}")
    public ResponseEntity<Map<String, String>> removeAnnotateur(
            @PathVariable Long id,
            @PathVariable Long annotateurId) {
        
        tacheService.removeAnnotateurFromDataset(id, annotateurId);
        return ResponseEntity.ok(Map.of(
            "message", "Annotateur removed from dataset"
        ));
    }
```

**Don't forget** to add necessary imports: `Page`, `PageRequest`, `Collectors`, etc.

---

## 📖 Understanding Pagination

**Why pagination?** A dataset can have 100,000+ exemples. Loading all into memory = crash. Pagination loads only N at a time.

```
GET /api/admin/datasets/1/exemples?page=0&size=10

Response:
{
  "content": [ ... 10 exemples ... ],
  "totalElements": 50000,
  "totalPages": 5000,
  "number": 0,          // Current page (0-indexed)
  "size": 10,           // Items per page
  "first": true,
  "last": false
}
```

Spring Data's `Page<T>` wraps the result with all metadata automatically.

---

## ✅ How to verify this step

### Test 1: Get dataset details
```bash
curl http://localhost:8080/api/admin/datasets/1 \
  -H "Authorization: Bearer <admin-token>"
```

### Test 2: Get paginated exemples
```bash
curl "http://localhost:8080/api/admin/datasets/1/exemples?page=0&size=5" \
  -H "Authorization: Bearer <admin-token>"
```

### Test 3: Assign annotators
```bash
curl -X POST http://localhost:8080/api/admin/datasets/1/assign \
  -H "Authorization: Bearer <admin-token>" \
  -H "Content-Type: application/json" \
  -d '{"annotateurIds": [33], "dateLimite": "2026-06-30"}'
```

### Verify in database:
```sql
SELECT t.id, u.username, COUNT(te.exemple_id) as nb_exemples
FROM tache t
JOIN useraccount u ON t.annotateur_id = u.id
JOIN tache_exemple te ON t.id = te.tache_id
GROUP BY t.id, u.username;
```

---

## 📝 Files created/modified in this step

| File | Action | Status |
|------|--------|--------|
| `AssignAnnotateursRequest.java` | NEW | ✅ |
| `DatasetDetailResponse.java` | NEW | ✅ |
| `ExempleResponse.java` | NEW | ✅ |
| `TacheService.java` | NEW | ✅ |
| `AdminDatasetController.java` | MODIFIED (added 5 endpoints) | ✅ |

**Next step**: [09-annotateur-endpoints.md](./09-annotateur-endpoints.md) — Annotator task list + annotation workflow
