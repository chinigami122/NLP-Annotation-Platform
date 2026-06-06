# Step 09 — Annotator: Task List + Annotation Workflow (UC6, UC7)

## 🎯 Goal
Build the annotator-facing endpoints: list assigned tasks with progress, and the core annotation workflow (view example, choose class, navigate next/previous).

---

## 📖 The Annotator Experience

```
1. Login → redirect to /annotateur/taches
2. See table of assigned tasks:
   ┌────┬──────────┬──────────────┬────────────┬────────┬──────────┐
   │ Id │ Dataset  │ Date Limite  │ Avancement │ Taille │ Actions  │
   ├────┼──────────┼──────────────┼────────────┼────────┼──────────┤
   │ 30 │ NLI_AR   │ 22/03/2026   │ 7%         │ 1000   │ Travailler│
   └────┴──────────┴──────────────┴────────────┴────────┴──────────┘

3. Click "Travailler" → annotation workspace:
   ┌──────────────────────────────────────────┐
   │  Id Exemple: 30            Description   │
   │                                          │
   │  Texte 1: ┌────────────────────────────┐ │
   │           │ The cat sits on the mat    │ │
   │           └────────────────────────────┘ │
   │                                          │
   │  Texte 2: ┌────────────────────────────┐ │
   │           │ A feline is resting        │ │
   │           └────────────────────────────┘ │
   │                                          │
   │  Classes: ○ Entails  ○ Contradiction     │
   │           ○ Neutral                      │
   │                                          │
   │  << Précédent   [Valider]   Suivant >>   │
   └──────────────────────────────────────────┘

4. Select class → click Valider → auto-navigate to next example
```

---

## 📁 Files to create

```
src/main/java/com/nlp/annotation/
├── dto/
│   ├── request/
│   │   └── AnnotationRequest.java
│   └── response/
│       ├── TacheResponse.java
│       └── AnnotationResponse.java
├── service/
│   └── AnnotationService.java
└── controller/
    └── AnnotateurController.java
```

---

## 🔧 Step 9.1 — DTOs

### AnnotationRequest.java
```java
package com.nlp.annotation.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AnnotationRequest {
    
    @NotNull(message = "Exemple ID is required")
    private Long exempleId;
    
    @NotBlank(message = "Class choice is required")
    private String classeChoisie;
}
```

### TacheResponse.java
```java
package com.nlp.annotation.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import java.util.Date;

@Data
@Builder
@AllArgsConstructor
public class TacheResponse {
    private Long id;
    private String nomDataset;
    private Date dateLimite;
    private double pourcentageAvancement;
    private int taille;          // Total exemples in this task
    private int annotated;       // Number already annotated
}
```

### AnnotationResponse.java
```java
package com.nlp.annotation.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import java.util.List;

@Data
@Builder
@AllArgsConstructor
public class AnnotationResponse {
    private String message;
    private Long nextExempleId;    // ID of the next unannotated example (null if done)
    private Long previousExempleId; // ID of the previous example
}
```

---

## 🔧 Step 9.2 — AnnotationService

**What**: Core annotation business logic — saving annotations, navigating between examples.

```java
package com.nlp.annotation.service;

import com.nlp.annotation.dto.response.TacheResponse;
import com.nlp.annotation.exception.ResourceNotFoundException;
import com.nlp.annotation.model.*;
import com.nlp.annotation.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AnnotationService {

    private final AnnotationRepository annotationRepository;
    private final TacheRepository tacheRepository;
    private final ExempleRepository exempleRepository;
    private final UserAccountRepository userAccountRepository;

    /**
     * Get all tasks assigned to a specific annotator.
     * Called when the annotator logs in.
     */
    public List<TacheResponse> getTachesForAnnotateur(String username) {
        UserAccount annotateur = userAccountRepository
            .findByUsernameAndActiveTrue(username)
            .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        return tacheRepository.findByAnnotateurId(annotateur.getId()).stream()
            .map(tache -> {
                int totalExemples = tache.getExemples().size();
                long annotatedCount = tache.getExemples().stream()
                    .filter(ex -> annotationRepository
                        .findByExempleIdAndAnnotateurId(ex.getId(), annotateur.getId())
                        .isPresent())
                    .count();

                return TacheResponse.builder()
                    .id(tache.getId())
                    .nomDataset(tache.getDataset().getNomDataset())
                    .dateLimite(tache.getDateLimite())
                    .taille(totalExemples)
                    .annotated((int) annotatedCount)
                    .pourcentageAvancement(
                        totalExemples > 0 
                        ? (double) annotatedCount / totalExemples * 100 
                        : 0)
                    .build();
            })
            .collect(Collectors.toList());
    }

    /**
     * Get a specific example within a task for annotation.
     * Returns the example's texts, possible classes, and current annotation (if any).
     */
    public ExempleWorkspaceResponse getExempleForAnnotation(
            Long tacheId, Long exempleId, String username) {
        
        Tache tache = tacheRepository.findById(tacheId)
            .orElseThrow(() -> new ResourceNotFoundException("Tache not found"));
        
        UserAccount annotateur = userAccountRepository
            .findByUsernameAndActiveTrue(username)
            .orElseThrow();

        // Verify this example belongs to this task
        Exemple exemple = tache.getExemples().stream()
            .filter(ex -> ex.getId().equals(exempleId))
            .findFirst()
            .orElseThrow(() -> new ResourceNotFoundException(
                "Exemple not found in this task"));

        // Check if already annotated
        Optional<Annotation> existingAnnotation = annotationRepository
            .findByExempleIdAndAnnotateurId(exempleId, annotateur.getId());

        // Get classes from dataset
        List<String> classesPossibles = tache.getDataset().getClassesPossibles()
            .stream()
            .map(ClassePossible::getIntituleClasse)
            .collect(Collectors.toList());

        // Find previous and next example IDs for navigation
        List<Exemple> orderedExemples = tache.getExemples();
        int currentIndex = -1;
        for (int i = 0; i < orderedExemples.size(); i++) {
            if (orderedExemples.get(i).getId().equals(exempleId)) {
                currentIndex = i;
                break;
            }
        }

        Long previousId = currentIndex > 0 
            ? orderedExemples.get(currentIndex - 1).getId() : null;
        Long nextId = currentIndex < orderedExemples.size() - 1 
            ? orderedExemples.get(currentIndex + 1).getId() : null;

        return ExempleWorkspaceResponse.builder()
            .exempleId(exemple.getId())
            .textes(exemple.getTextes())
            .classesPossibles(classesPossibles)
            .currentAnnotation(existingAnnotation
                .map(Annotation::getClasseChoisie).orElse(null))
            .previousExempleId(previousId)
            .nextExempleId(nextId)
            .currentIndex(currentIndex + 1)
            .totalExemples(orderedExemples.size())
            .build();
    }

    /**
     * Save an annotation (or update if already annotated).
     * Returns the next unannotated example for seamless workflow.
     */
    @Transactional
    public AnnotationResultResponse saveAnnotation(
            Long tacheId, Long exempleId, String classeChoisie, String username) {
        
        Tache tache = tacheRepository.findById(tacheId)
            .orElseThrow(() -> new ResourceNotFoundException("Tache not found"));
        
        UserAccount annotateur = userAccountRepository
            .findByUsernameAndActiveTrue(username)
            .orElseThrow();

        Exemple exemple = exempleRepository.findById(exempleId)
            .orElseThrow(() -> new ResourceNotFoundException("Exemple not found"));

        // Update existing or create new annotation
        Annotation annotation = annotationRepository
            .findByExempleIdAndAnnotateurId(exempleId, annotateur.getId())
            .orElse(Annotation.builder()
                .exemple(exemple)
                .annotateur(annotateur)
                .build());

        annotation.setClasseChoisie(classeChoisie);
        annotation.setDateAnnotation(LocalDateTime.now());
        annotationRepository.save(annotation);

        // Find next unannotated example in this task
        Long nextExempleId = findNextUnannotated(tache, annotateur, exempleId);

        return AnnotationResultResponse.builder()
            .message("Annotation saved successfully")
            .nextExempleId(nextExempleId)
            .build();
    }

    /**
     * Find the next unannotated example after the current one.
     * Returns null if all examples are annotated.
     */
    private Long findNextUnannotated(Tache tache, UserAccount annotateur, Long currentId) {
        List<Exemple> exemples = tache.getExemples();
        
        // Find current index
        int currentIndex = 0;
        for (int i = 0; i < exemples.size(); i++) {
            if (exemples.get(i).getId().equals(currentId)) {
                currentIndex = i;
                break;
            }
        }

        // Search forward from current position
        for (int i = currentIndex + 1; i < exemples.size(); i++) {
            if (!isAnnotated(exemples.get(i).getId(), annotateur.getId())) {
                return exemples.get(i).getId();
            }
        }

        // Wrap around and search from beginning
        for (int i = 0; i < currentIndex; i++) {
            if (!isAnnotated(exemples.get(i).getId(), annotateur.getId())) {
                return exemples.get(i).getId();
            }
        }

        return null; // All annotated!
    }

    private boolean isAnnotated(Long exempleId, Long annotateurId) {
        return annotationRepository
            .findByExempleIdAndAnnotateurId(exempleId, annotateurId)
            .isPresent();
    }
}
```

### Additional DTOs needed:

```java
// ExempleWorkspaceResponse.java
package com.nlp.annotation.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import java.util.List;

@Data
@Builder
@AllArgsConstructor
public class ExempleWorkspaceResponse {
    private Long exempleId;
    private List<String> textes;          // The text(s) to display
    private List<String> classesPossibles; // Available class choices
    private String currentAnnotation;      // Already chosen class (null if not yet)
    private Long previousExempleId;        // For navigation
    private Long nextExempleId;            // For navigation
    private int currentIndex;             // "3 of 100"
    private int totalExemples;
}

// AnnotationResultResponse.java
package com.nlp.annotation.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
@AllArgsConstructor
public class AnnotationResultResponse {
    private String message;
    private Long nextExempleId;
}
```

---

## 🔧 Step 9.3 — AnnotateurController

```java
package com.nlp.annotation.controller;

import com.nlp.annotation.dto.request.AnnotationRequest;
import com.nlp.annotation.dto.response.*;
import com.nlp.annotation.service.AnnotationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/annotateur")
@RequiredArgsConstructor
public class AnnotateurController {

    private final AnnotationService annotationService;

    /**
     * GET /api/annotateur/taches
     * List all tasks assigned to the logged-in annotator
     * Maps to: UC6 (Liste des tâches)
     * 
     * Note: We get the username from the JWT token via Authentication object.
     * No need to pass userId as parameter — the token tells us who is logged in.
     */
    @GetMapping("/taches")
    public ResponseEntity<List<TacheResponse>> getMyTaches(Authentication auth) {
        String username = auth.getName(); // Extracted from JWT by JwtAuthFilter
        return ResponseEntity.ok(annotationService.getTachesForAnnotateur(username));
    }

    /**
     * GET /api/annotateur/taches/{tacheId}/exemples/{exempleId}
     * Get a specific example for annotation (with navigation context)
     * Maps to: UC7 (Travailler une tâche)
     */
    @GetMapping("/taches/{tacheId}/exemples/{exempleId}")
    public ResponseEntity<ExempleWorkspaceResponse> getExemple(
            @PathVariable Long tacheId,
            @PathVariable Long exempleId,
            Authentication auth) {
        
        return ResponseEntity.ok(
            annotationService.getExempleForAnnotation(
                tacheId, exempleId, auth.getName())
        );
    }

    /**
     * GET /api/annotateur/taches/{tacheId}/first
     * Get the first unannotated example in a task (starting point)
     */
    @GetMapping("/taches/{tacheId}/first")
    public ResponseEntity<ExempleWorkspaceResponse> getFirstExemple(
            @PathVariable Long tacheId,
            Authentication auth) {
        
        // Get the first example of the task
        return ResponseEntity.ok(
            annotationService.getFirstExempleForTask(tacheId, auth.getName())
        );
    }

    /**
     * POST /api/annotateur/taches/{tacheId}/annotate
     * Submit an annotation for an example
     * Maps to: UC7 (Valider button)
     * 
     * Body: { "exempleId": 30, "classeChoisie": "Entails" }
     * Response includes nextExempleId for auto-navigation
     */
    @PostMapping("/taches/{tacheId}/annotate")
    public ResponseEntity<AnnotationResultResponse> annotate(
            @PathVariable Long tacheId,
            @Valid @RequestBody AnnotationRequest request,
            Authentication auth) {
        
        return ResponseEntity.ok(
            annotationService.saveAnnotation(
                tacheId,
                request.getExempleId(),
                request.getClasseChoisie(),
                auth.getName())
        );
    }
}
```

### Key concept: `Authentication auth`

Spring Security injects the `Authentication` object automatically. Since our `JwtAuthenticationFilter` sets the principal to the username, `auth.getName()` returns the username extracted from the JWT.

```
Client → "Authorization: Bearer eyJ..." 
  → JwtFilter extracts username from token
  → Sets SecurityContext.authentication.name = "admin"
  → Controller receives Authentication.getName() = "admin"
```

This means: **the annotator can only see their OWN tasks**. No one can access another user's data by changing a URL parameter.

---

## ✅ How to verify this step

### Setup: Make sure you have:
1. A dataset with exemples (Step 07)
2. An annotator assigned to the dataset (Step 08)

### Test 1: List annotator's tasks
```bash
curl http://localhost:8080/api/annotateur/taches \
  -H "Authorization: Bearer <annotator-access-token>"
```

### Test 2: Get first example
```bash
curl http://localhost:8080/api/annotateur/taches/1/first \
  -H "Authorization: Bearer <annotator-access-token>"
```

### Test 3: Submit annotation
```bash
curl -X POST http://localhost:8080/api/annotateur/taches/1/annotate \
  -H "Authorization: Bearer <annotator-access-token>" \
  -H "Content-Type: application/json" \
  -d '{"exempleId": 1, "classeChoisie": "Entails"}'
```

Expected:
```json
{
  "message": "Annotation saved successfully",
  "nextExempleId": 2
}
```

### Verify in database:
```sql
SELECT a.id, e.id as exemple_id, a.classe_choisie, u.username, a.date_annotation
FROM annotation a
JOIN exemple e ON a.exemple_id = e.id
JOIN useraccount u ON a.annotateur_id = u.id;
```

---

## 📝 Files created in this step

| File | Purpose | Status |
|------|---------|--------|
| `AnnotationRequest.java` | Input DTO | ✅ |
| `TacheResponse.java` | Task list DTO | ✅ |
| `ExempleWorkspaceResponse.java` | Annotation workspace DTO | ✅ |
| `AnnotationResultResponse.java` | Annotation result DTO | ✅ |
| `AnnotationService.java` | Annotation business logic | ✅ |
| `AnnotateurController.java` | REST endpoints | ✅ |

**Next step**: [10-advanced-metrics-spammers.md](./10-advanced-metrics-spammers.md) — Inter-annotator agreement + spammer detection
