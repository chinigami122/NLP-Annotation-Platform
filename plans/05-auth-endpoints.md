# Step 05 — Authentication Endpoints (Login, Refresh, Logout)

## 🎯 Goal
Create the REST API endpoints for authentication: login (get tokens), refresh (renew expired access token), and logout (invalidate refresh token).

---

## 📖 Understanding the Auth Flow

```
┌─────────────────────────────────────────────────────────────────┐
│                     AUTHENTICATION FLOW                         │
│                                                                 │
│  1. LOGIN                                                       │
│     POST /api/auth/login {username, password}                   │
│     → Verify credentials against DB (BCrypt)                    │
│     → Generate accessToken (15 min) + refreshToken (7 days)     │
│     → Return both tokens + user info                            │
│                                                                 │
│  2. USE ACCESS TOKEN (every request for 15 min)                 │
│     GET /api/admin/datasets                                     │
│     Header: Authorization: Bearer <accessToken>                 │
│     → JwtFilter validates → SecurityContext set → proceed       │
│                                                                 │
│  3. TOKEN EXPIRED (after 15 min)                                │
│     GET /api/admin/datasets → 401 Unauthorized                  │
│     → React detects 401 → auto-calls refresh endpoint           │
│                                                                 │
│  4. REFRESH                                                     │
│     POST /api/auth/refresh {refreshToken}                       │
│     → Verify refreshToken exists in DB + not expired            │
│     → Generate NEW accessToken + NEW refreshToken               │
│     → Delete old refreshToken from DB                           │
│     → Return new tokens                                         │
│     → React retries original request with new accessToken       │
│                                                                 │
│  5. LOGOUT                                                      │
│     POST /api/auth/logout {refreshToken}                        │
│     → Delete refreshToken from DB                               │
│     → Client deletes tokens from localStorage                   │
└─────────────────────────────────────────────────────────────────┘
```

---

## 📁 Files to create

```
src/main/java/com/nlp/annotation/
├── dto/
│   ├── request/
│   │   ├── LoginRequest.java
│   │   └── RefreshTokenRequest.java
│   └── response/
│       └── AuthResponse.java
├── controller/
│   └── AuthController.java
└── exception/
    └── GlobalExceptionHandler.java
```

---

## 🔧 Step 5.1 — DTOs (Data Transfer Objects)

**Why DTOs?** Never expose your JPA entities directly in the API. Reasons:
1. **Security**: Entity has `password` field — you don't want to send it in the response
2. **Flexibility**: API response shape can differ from DB structure
3. **Validation**: DTOs can have `@NotBlank`, `@Size` annotations for input validation
4. **Stability**: If you rename a DB column, the API response doesn't change

### LoginRequest.java

```java
package com.nlp.annotation.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data  // @Getter + @Setter + @ToString + @EqualsAndHashCode
public class LoginRequest {

    @NotBlank(message = "Username is required")
    private String username;

    @NotBlank(message = "Password is required")
    private String password;
}
```

### RefreshTokenRequest.java

```java
package com.nlp.annotation.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class RefreshTokenRequest {

    @NotBlank(message = "Refresh token is required")
    private String refreshToken;
}
```

### AuthResponse.java

```java
package com.nlp.annotation.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
@AllArgsConstructor
public class AuthResponse {
    private String accessToken;
    private String refreshToken;
    private String tokenType;   // Always "Bearer"
    private String username;
    private String role;
    private String nom;
    private String prenom;
}
```

---

## 🔧 Step 5.2 — AuthController

**What**: The REST controller handling all authentication operations.

```java
package com.nlp.annotation.controller;

import com.nlp.annotation.dto.request.LoginRequest;
import com.nlp.annotation.dto.request.RefreshTokenRequest;
import com.nlp.annotation.dto.response.AuthResponse;
import com.nlp.annotation.model.RefreshToken;
import com.nlp.annotation.model.UserAccount;
import com.nlp.annotation.repository.UserAccountRepository;
import com.nlp.annotation.security.JwtTokenProvider;
import com.nlp.annotation.security.RefreshTokenService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthenticationManager authManager;
    private final JwtTokenProvider tokenProvider;
    private final RefreshTokenService refreshTokenService;
    private final UserAccountRepository userAccountRepository;

    /**
     * POST /api/auth/login
     * 
     * Body: { "username": "admin", "password": "admin" }
     * 
     * Flow:
     * 1. AuthenticationManager calls CustomUserDetailsService.loadUserByUsername()
     * 2. Spring Security verifies password with BCryptPasswordEncoder
     * 3. If valid → generate JWT access token + refresh token
     * 4. Return tokens + user info
     */
    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request) {
        try {
            // Spring Security handles credential verification
            Authentication authentication = authManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                    request.getUsername(), 
                    request.getPassword()
                )
            );

            // Load user from DB to get role and person info
            UserAccount user = userAccountRepository
                .findByUsernameAndActiveTrue(request.getUsername())
                .orElseThrow();

            // Generate JWT access token
            String accessToken = tokenProvider.generateAccessToken(
                user.getUsername(), 
                user.getRole().getNomRole()
            );

            // Generate refresh token (stored in DB)
            RefreshToken refreshToken = refreshTokenService
                .createRefreshToken(user.getId());

            // Build response
            AuthResponse response = AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken.getToken())
                .tokenType("Bearer")
                .username(user.getUsername())
                .role(user.getRole().getNomRole())
                .nom(user.getPersonne().getNom())
                .prenom(user.getPersonne().getPrenom())
                .build();

            return ResponseEntity.ok(response);

        } catch (AuthenticationException e) {
            return ResponseEntity.status(401).body(
                Map.of("message", "Invalid username or password")
            );
        }
    }

    /**
     * POST /api/auth/refresh
     * 
     * Body: { "refreshToken": "uuid-string" }
     * 
     * Flow:
     * 1. Find refreshToken in DB
     * 2. Verify it hasn't expired
     * 3. Generate new accessToken + new refreshToken
     * 4. Delete old refreshToken
     * 5. Return new tokens
     */
    @PostMapping("/refresh")
    public ResponseEntity<?> refreshToken(
            @Valid @RequestBody RefreshTokenRequest request) {
        
        // Find token in DB
        RefreshToken oldToken = refreshTokenService
            .findByToken(request.getRefreshToken());

        // Verify not expired
        refreshTokenService.verifyExpiration(oldToken);

        UserAccount user = oldToken.getUserAccount();

        // Generate new access token
        String newAccessToken = tokenProvider.generateAccessToken(
            user.getUsername(), 
            user.getRole().getNomRole()
        );

        // Generate new refresh token (rotate for security)
        RefreshToken newRefreshToken = refreshTokenService
            .createRefreshToken(user.getId());

        // Delete old refresh token (one-time use)
        refreshTokenService.deleteByToken(oldToken.getToken());

        return ResponseEntity.ok(AuthResponse.builder()
            .accessToken(newAccessToken)
            .refreshToken(newRefreshToken.getToken())
            .tokenType("Bearer")
            .username(user.getUsername())
            .role(user.getRole().getNomRole())
            .nom(user.getPersonne().getNom())
            .prenom(user.getPersonne().getPrenom())
            .build());
    }

    /**
     * POST /api/auth/logout
     * 
     * Body: { "refreshToken": "uuid-string" }
     * 
     * Deletes the refresh token from DB → can't be used anymore.
     */
    @PostMapping("/logout")
    public ResponseEntity<?> logout(
            @Valid @RequestBody RefreshTokenRequest request) {
        
        refreshTokenService.deleteByToken(request.getRefreshToken());
        
        return ResponseEntity.ok(
            Map.of("message", "Logged out successfully")
        );
    }
}
```

### Important concepts:

**Why `@Valid`?** Triggers validation annotations (`@NotBlank`) on the DTO. If validation fails, Spring returns 400 Bad Request automatically.

**Why token rotation on refresh?** When issuing a new access token, we also issue a NEW refresh token and delete the old one. This is called **refresh token rotation** — if an old refresh token is reused (stolen), it won't work because it's been deleted.

**Why `@RequiredArgsConstructor`?** Lombok generates a constructor for all `final` fields. Spring uses this constructor for dependency injection.

---

## 🔧 Step 5.3 — GlobalExceptionHandler

**What**: Catches exceptions thrown anywhere in the app and returns clean JSON error responses.

```java
package com.nlp.annotation.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@RestControllerAdvice  // Global exception handler for all @RestControllers
public class GlobalExceptionHandler {

    /**
     * Handle validation errors (e.g., @NotBlank failed)
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(
            MethodArgumentNotValidException ex) {
        
        Map<String, String> errors = new HashMap<>();
        ex.getBindingResult().getAllErrors().forEach(error -> {
            String field = ((FieldError) error).getField();
            String message = error.getDefaultMessage();
            errors.put(field, message);
        });

        Map<String, Object> body = Map.of(
            "timestamp", LocalDateTime.now().toString(),
            "status", 400,
            "error", "Validation Failed",
            "details", errors
        );

        return ResponseEntity.badRequest().body(body);
    }

    /**
     * Handle resource not found
     */
    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNotFound(
            ResourceNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(
            "timestamp", LocalDateTime.now().toString(),
            "status", 404,
            "error", "Not Found",
            "message", ex.getMessage()
        ));
    }

    /**
     * Handle token refresh errors
     */
    @ExceptionHandler(TokenRefreshException.class)
    public ResponseEntity<Map<String, Object>> handleTokenRefresh(
            TokenRefreshException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
            "timestamp", LocalDateTime.now().toString(),
            "status", 403,
            "error", "Token Refresh Failed",
            "message", ex.getMessage()
        ));
    }

    /**
     * Handle bad credentials
     */
    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<Map<String, Object>> handleBadCredentials(
            BadCredentialsException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
            "timestamp", LocalDateTime.now().toString(),
            "status", 401,
            "error", "Authentication Failed",
            "message", "Invalid username or password"
        ));
    }

    /**
     * Catch-all for unexpected errors
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleGeneral(Exception ex) {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of(
            "timestamp", LocalDateTime.now().toString(),
            "status", 500,
            "error", "Internal Server Error",
            "message", ex.getMessage()
        ));
    }
}
```

---

## ✅ How to verify this step (with Postman or curl)

### Test 1: Login as admin
```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username": "admin", "password": "admin"}'
```

Expected response:
```json
{
  "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
  "refreshToken": "550e8400-e29b-41d4-a716-446655440000",
  "tokenType": "Bearer",
  "username": "admin",
  "role": "ROLE_ADMIN",
  "nom": "boudaa",
  "prenom": "tarik"
}
```

### Test 2: Access protected endpoint with token
```bash
curl http://localhost:8080/api/admin/datasets \
  -H "Authorization: Bearer eyJhbGciOiJIUzI1NiJ9..."
```

(Will get 404 for now since we haven't created the datasets endpoint yet, but NOT 401 — proving the token works!)

### Test 3: Access without token
```bash
curl http://localhost:8080/api/admin/datasets
```

Expected: `401 Unauthorized`

### Test 4: Refresh token
```bash
curl -X POST http://localhost:8080/api/auth/refresh \
  -H "Content-Type: application/json" \
  -d '{"refreshToken": "550e8400-e29b-41d4-a716-446655440000"}'
```

Expected: New accessToken + new refreshToken

### Test 5: Login with wrong password
```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username": "admin", "password": "wrong"}'
```

Expected: `401 Unauthorized`

---

## 📝 Files created in this step

| File | Purpose | Status |
|------|---------|--------|
| `LoginRequest.java` | Login input DTO | ✅ |
| `RefreshTokenRequest.java` | Refresh input DTO | ✅ |
| `AuthResponse.java` | Auth response DTO | ✅ |
| `AuthController.java` | Login/Refresh/Logout endpoints | ✅ |
| `GlobalExceptionHandler.java` | Clean error responses | ✅ |

**Next step**: [06-admin-annotateur-crud.md](./06-admin-annotateur-crud.md) — Admin CRUD operations for annotators
