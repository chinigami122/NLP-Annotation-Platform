# Step 06 — Admin: Annotator CRUD Endpoints (UC4)

## 🎯 Goal
Build the REST API for managing annotators: list all, create (with auto-generated password), update, and soft-delete. Maps to maquettes UC4, UC4-2, UC4-3, UC4-4.

---

## 📖 Understanding the CRUD pattern

CRUD = **C**reate, **R**ead, **U**pdate, **D**elete. This is the most common pattern in web applications.

| Operation | HTTP Method | URL Pattern | Example |
|-----------|-------------|-------------|---------|
| **C**reate | POST | `/api/admin/annotateurs` | Add new annotator |
| **R**ead (all) | GET | `/api/admin/annotateurs` | List all annotators |
| **R**ead (one) | GET | `/api/admin/annotateurs/{id}` | Get annotator details |
| **U**pdate | PUT | `/api/admin/annotateurs/{id}` | Modify annotator info |
| **D**elete | DELETE | `/api/admin/annotateurs/{id}` | Soft-delete annotator |

**Why these HTTP methods?**
- **GET** = read-only, no side effects, safe to cache
- **POST** = creates new resource, NOT idempotent (calling twice creates two)
- **PUT** = replaces entire resource, idempotent (calling twice = same result)
- **DELETE** = removes resource

---

## 📁 Files to create

```
src/main/java/com/nlp/annotation/
├── dto/
│   ├── request/
│   │   ├── AnnotateurCreateRequest.java
│   │   └── AnnotateurUpdateRequest.java
│   └── response/
│       └── AnnotateurResponse.java
├── service/
│   └── UserAccountService.java
└── controller/
    └── AdminAnnotateurController.java
```

---

## 🔧 Step 6.1 — DTOs

### AnnotateurCreateRequest.java
```java
package com.nlp.annotation.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AnnotateurCreateRequest {
    
    @NotBlank(message = "Nom is required")
    private String nom;
    
    @NotBlank(message = "Prénom is required")
    private String prenom;
    
    @NotBlank(message = "Login is required")
    @Size(min = 3, max = 50, message = "Login must be between 3 and 50 characters")
    private String login;
    
    private String email;
    private String matricule;
}
```

### AnnotateurUpdateRequest.java
```java
package com.nlp.annotation.dto.request;

import lombok.Data;

@Data
public class AnnotateurUpdateRequest {
    private String nom;
    private String prenom;
    private String email;
    private String matricule;
}
```

### AnnotateurResponse.java
```java
package com.nlp.annotation.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
@AllArgsConstructor
public class AnnotateurResponse {
    private Long id;
    private String username;
    private String nom;
    private String prenom;
    private String email;
    private String matricule;
    private boolean active;
    
    // Only included in CREATE response — the auto-generated password
    private String generatedPassword;
}
```

---

## 🔧 Step 6.2 — UserAccountService

**What**: Business logic for annotator management.  
**Why a service?** Controllers should NOT contain business logic. Services are reusable (can be called from other services) and testable (no HTTP dependency).

```java
package com.nlp.annotation.service;

import com.nlp.annotation.dto.request.AnnotateurCreateRequest;
import com.nlp.annotation.dto.request.AnnotateurUpdateRequest;
import com.nlp.annotation.dto.response.AnnotateurResponse;
import com.nlp.annotation.exception.ResourceNotFoundException;
import com.nlp.annotation.model.Personne;
import com.nlp.annotation.model.Role;
import com.nlp.annotation.model.UserAccount;
import com.nlp.annotation.repository.PersonneRepository;
import com.nlp.annotation.repository.RoleRepository;
import com.nlp.annotation.repository.UserAccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UserAccountService {

    private final UserAccountRepository userAccountRepository;
    private final PersonneRepository personneRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    /**
     * List all active annotators (ROLE_USER)
     */
    public List<AnnotateurResponse> getAllAnnotateurs() {
        return userAccountRepository
            .findByRole_NomRoleAndActiveTrue("ROLE_USER")
            .stream()
            .map(this::toResponse)
            .collect(Collectors.toList());
    }

    /**
     * Get a single annotator by ID
     */
    public AnnotateurResponse getAnnotateurById(Long id) {
        UserAccount account = findActiveAnnotateur(id);
        return toResponse(account);
    }

    /**
     * Create a new annotator with auto-generated password.
     * 
     * Flow:
     * 1. Generate random password (8 chars)
     * 2. Create Personne entity
     * 3. Create UserAccount with BCrypt-encoded password
     * 4. Return response WITH the plain-text password (shown once)
     * 
     * Note from maquette UC4-4: "le mot de passe est à générer automatiquement"
     */
    @Transactional
    public AnnotateurResponse createAnnotateur(AnnotateurCreateRequest request) {
        // Check if username already exists
        if (userAccountRepository.existsByUsername(request.getLogin())) {
            throw new RuntimeException("Username '" + request.getLogin() + "' already exists");
        }

        // Generate random password
        String plainPassword = generateRandomPassword(8);

        // Create person
        Personne personne = Personne.builder()
            .nom(request.getNom())
            .prenom(request.getPrenom())
            .email(request.getEmail())
            .matricule(request.getMatricule())
            .build();
        personne = personneRepository.save(personne);

        // Get ROLE_USER
        Role roleUser = roleRepository.findByNomRole("ROLE_USER")
            .orElseThrow(() -> new RuntimeException("ROLE_USER not found in database"));

        // Create user account
        UserAccount account = UserAccount.builder()
            .username(request.getLogin())
            .password(passwordEncoder.encode(plainPassword))
            .enabled(true)
            .accountNonExpired(true)
            .credentialsNonExpired(true)
            .accountNonLocked(true)
            .active(true)
            .personne(personne)
            .role(roleUser)
            .build();
        account = userAccountRepository.save(account);

        // Return response with generated password (shown only once!)
        AnnotateurResponse response = toResponse(account);
        response.setGeneratedPassword(plainPassword);
        return response;
    }

    /**
     * Update annotator info (nom, prenom, email)
     */
    @Transactional
    public AnnotateurResponse updateAnnotateur(Long id, AnnotateurUpdateRequest request) {
        UserAccount account = findActiveAnnotateur(id);
        Personne personne = account.getPersonne();

        if (request.getNom() != null) personne.setNom(request.getNom());
        if (request.getPrenom() != null) personne.setPrenom(request.getPrenom());
        if (request.getEmail() != null) personne.setEmail(request.getEmail());
        if (request.getMatricule() != null) personne.setMatricule(request.getMatricule());

        personneRepository.save(personne);
        return toResponse(account);
    }

    /**
     * Soft-delete: set active=false
     * 
     * From maquette: "la suppression d'un annotateur est une suppression 
     * logique et non pas physique" — existing annotations are preserved.
     */
    @Transactional
    public void deleteAnnotateur(Long id) {
        UserAccount account = findActiveAnnotateur(id);
        account.setActive(false);
        userAccountRepository.save(account);
    }

    // ==================== Helper methods ====================

    private UserAccount findActiveAnnotateur(Long id) {
        UserAccount account = userAccountRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException(
                "Annotateur not found with id: " + id
            ));
        if (!account.isActive()) {
            throw new ResourceNotFoundException("Annotateur has been deactivated");
        }
        return account;
    }

    private AnnotateurResponse toResponse(UserAccount account) {
        return AnnotateurResponse.builder()
            .id(account.getId())
            .username(account.getUsername())
            .nom(account.getPersonne().getNom())
            .prenom(account.getPersonne().getPrenom())
            .email(account.getPersonne().getEmail())
            .matricule(account.getPersonne().getMatricule())
            .active(account.isActive())
            .build();
    }

    /**
     * Generate a random password with uppercase, lowercase, and digits.
     * Uses SecureRandom (cryptographically strong) instead of Math.random().
     */
    private String generateRandomPassword(int length) {
        String chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
        SecureRandom random = new SecureRandom();
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(chars.charAt(random.nextInt(chars.length())));
        }
        return sb.toString();
    }
}
```

### Key concepts:

**`@Transactional`**: Wraps the method in a database transaction. If any step fails, ALL changes are rolled back. For example, if `personneRepository.save()` succeeds but `userAccountRepository.save()` fails, the personne is rolled back too.

**Why `SecureRandom` not `Math.random()`?** `Math.random()` is predictable (pseudorandom). `SecureRandom` uses OS-level entropy for cryptographically strong randomness. This matters for passwords.

**Soft delete pattern**:
```
DELETE request → account.setActive(false) → save
                 ↓
Future queries: findByRole_NomRoleAndActiveTrue() → skips deleted
                 ↓
Existing annotations: STILL in the database, linked by FK to the account
```

---

## 🔧 Step 6.3 — AdminAnnotateurController

```java
package com.nlp.annotation.controller;

import com.nlp.annotation.dto.request.AnnotateurCreateRequest;
import com.nlp.annotation.dto.request.AnnotateurUpdateRequest;
import com.nlp.annotation.dto.response.AnnotateurResponse;
import com.nlp.annotation.service.UserAccountService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/annotateurs")
@RequiredArgsConstructor
public class AdminAnnotateurController {

    private final UserAccountService userAccountService;

    /**
     * GET /api/admin/annotateurs
     * List all active annotators
     */
    @GetMapping
    public ResponseEntity<List<AnnotateurResponse>> getAllAnnotateurs() {
        return ResponseEntity.ok(userAccountService.getAllAnnotateurs());
    }

    /**
     * GET /api/admin/annotateurs/{id}
     * Get a single annotator
     */
    @GetMapping("/{id}")
    public ResponseEntity<AnnotateurResponse> getAnnotateur(@PathVariable Long id) {
        return ResponseEntity.ok(userAccountService.getAnnotateurById(id));
    }

    /**
     * POST /api/admin/annotateurs
     * Create a new annotator (password auto-generated)
     * Returns 201 Created with the generated password
     */
    @PostMapping
    public ResponseEntity<AnnotateurResponse> createAnnotateur(
            @Valid @RequestBody AnnotateurCreateRequest request) {
        AnnotateurResponse created = userAccountService.createAnnotateur(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /**
     * PUT /api/admin/annotateurs/{id}
     * Update annotator info
     */
    @PutMapping("/{id}")
    public ResponseEntity<AnnotateurResponse> updateAnnotateur(
            @PathVariable Long id,
            @Valid @RequestBody AnnotateurUpdateRequest request) {
        return ResponseEntity.ok(userAccountService.updateAnnotateur(id, request));
    }

    /**
     * DELETE /api/admin/annotateurs/{id}
     * Soft-delete: sets active=false
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, String>> deleteAnnotateur(@PathVariable Long id) {
        userAccountService.deleteAnnotateur(id);
        return ResponseEntity.ok(Map.of("message", "Annotateur deactivated successfully"));
    }
}
```

### Controller annotations explained:

| Annotation | Purpose |
|-----------|---------|
| `@RestController` | = `@Controller` + `@ResponseBody` (auto-converts return to JSON) |
| `@RequestMapping("/api/admin/annotateurs")` | Base URL prefix for all endpoints |
| `@GetMapping` | Handles GET requests |
| `@PostMapping` | Handles POST requests |
| `@PutMapping("/{id}")` | Handles PUT requests, `{id}` is a path variable |
| `@PathVariable Long id` | Extracts `id` from URL path |
| `@RequestBody` | Deserializes JSON body → Java object |
| `@Valid` | Triggers DTO validation |

---

## ✅ How to verify this step

### Test 1: Create annotator
```bash
curl -X POST http://localhost:8080/api/admin/annotateurs \
  -H "Authorization: Bearer <admin-access-token>" \
  -H "Content-Type: application/json" \
  -d '{"nom": "Kamali", "prenom": "Said", "login": "kamali.said"}'
```

Expected (201):
```json
{
  "id": 34,
  "username": "kamali.said",
  "nom": "Kamali",
  "prenom": "Said",
  "active": true,
  "generatedPassword": "xK7mP2nQ"
}
```

### Test 2: List annotators
```bash
curl http://localhost:8080/api/admin/annotateurs \
  -H "Authorization: Bearer <admin-access-token>"
```

### Test 3: Update annotator
```bash
curl -X PUT http://localhost:8080/api/admin/annotateurs/34 \
  -H "Authorization: Bearer <admin-access-token>" \
  -H "Content-Type: application/json" \
  -d '{"nom": "Kamali", "prenom": "Mohamed"}'
```

### Test 4: Delete (soft) annotator
```bash
curl -X DELETE http://localhost:8080/api/admin/annotateurs/34 \
  -H "Authorization: Bearer <admin-access-token>"
```

### Test 5: Verify annotator can't login after soft-delete
```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username": "kamali.said", "password": "xK7mP2nQ"}'
```
Expected: `401 Unauthorized` (because `findByUsernameAndActiveTrue` returns empty)

---

## 📝 Files created in this step

| File | Purpose | Status |
|------|---------|--------|
| `AnnotateurCreateRequest.java` | Create input DTO | ✅ |
| `AnnotateurUpdateRequest.java` | Update input DTO | ✅ |
| `AnnotateurResponse.java` | Response DTO | ✅ |
| `UserAccountService.java` | Business logic | ✅ |
| `AdminAnnotateurController.java` | REST endpoints | ✅ |

**Next step**: [07-admin-dataset-endpoints.md](./07-admin-dataset-endpoints.md) — Dataset creation + CSV import
