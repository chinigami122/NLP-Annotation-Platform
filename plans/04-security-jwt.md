# Step 04 — JWT Security Layer

## 🎯 Goal
Implement the complete JWT authentication system: token generation, validation, refresh mechanism, and Spring Security filter chain configuration.

---

## 📖 How JWT works — Deep Dive

### What is a JWT?

A JWT (JSON Web Token) is a **self-contained** token that carries user identity information. It has 3 parts separated by dots:

```
eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJhZG1pbiIsInJvbGUiOiJST0xFX0FETUlOIiwiZXhwIjoxNjk5MDAwMDAwfQ.signature
└────── HEADER ──────┘ └──────────────── PAYLOAD ────────────────────────────────────────┘ └─ SIGNATURE ─┘
```

**Header** (Base64):
```json
{ "alg": "HS256" }  // Algorithm: HMAC-SHA256
```

**Payload** (Base64):
```json
{
  "sub": "admin",        // Subject (username)
  "role": "ROLE_ADMIN",  // Custom claim
  "iat": 1699000000,     // Issued At
  "exp": 1699000900      // Expires At (15 min later)
}
```

**Signature**:
```
HMACSHA256(base64(header) + "." + base64(payload), secretKey)
```

The signature guarantees the token hasn't been tampered with. If anyone modifies the payload (e.g., changes role from USER to ADMIN), the signature verification fails.

### Why is JWT "stateless"?

```
Session-based (stateful):
┌──────────┐     Cookie: JSESSIONID=abc123      ┌──────────┐
│  Browser  │ ─────────────────────────────────► │  Server  │
└──────────┘                                     │ Memory:  │
                                                 │ abc123 → │
                                                 │ user=admin│
                                                 └──────────┘
                                                 Server must REMEMBER every session

JWT-based (stateless):
┌──────────┐     Authorization: Bearer eyJ...     ┌──────────┐
│  Browser  │ ─────────────────────────────────► │  Server  │
└──────────┘                                     │ Verifies │
                                                 │ signature│
                                                 │ No memory│
                                                 │ needed!  │
                                                 └──────────┘
                                                 Server validates token = done
```

---

## 📁 Files to create

```
src/main/java/com/nlp/annotation/
├── security/
│   ├── JwtTokenProvider.java         ← Creates & validates tokens
│   ├── JwtAuthenticationFilter.java  ← Intercepts every request
│   ├── JwtAuthEntryPoint.java        ← Handles 401 errors
│   ├── CustomUserDetailsService.java ← Loads user from DB
│   └── RefreshTokenService.java      ← Manages refresh tokens
├── config/
│   ├── SecurityConfig.java           ← Main security configuration
│   └── CorsConfig.java              ← Cross-origin settings
└── exception/
    ├── TokenRefreshException.java
    └── ResourceNotFoundException.java
```

---

## 🔧 Step 4.1 — JwtTokenProvider

**What**: Utility class that creates JWT tokens and extracts data from them.  
**Why a dedicated class?** Separation of concerns — token logic is isolated and testable.

```java
package com.nlp.annotation.security;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.util.Base64;
import java.util.Date;

@Component
public class JwtTokenProvider {

    private final SecretKey key;
    private final long accessTokenExpirationMs;

    /**
     * @Value reads from application.properties
     * Constructor injection (preferred over field injection)
     */
    public JwtTokenProvider(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.access-token-expiration-ms}") long accessTokenExpirationMs) {
        // Decode Base64 secret → create HMAC signing key
        this.key = Keys.hmacShaKeyFor(Base64.getDecoder().decode(secret));
        this.accessTokenExpirationMs = accessTokenExpirationMs;
    }

    /**
     * Generate a JWT access token for a user
     */
    public String generateAccessToken(String username, String role) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + accessTokenExpirationMs);

        return Jwts.builder()
                .subject(username)                    // "sub" claim
                .claim("role", role)                   // Custom claim
                .issuedAt(now)                         // "iat" claim
                .expiration(expiry)                    // "exp" claim
                .signWith(key)                         // Sign with HMAC-SHA256
                .compact();                            // Build the token string
    }

    /**
     * Extract username from token
     */
    public String getUsernameFromToken(String token) {
        return parseToken(token).getPayload().getSubject();
    }

    /**
     * Extract role from token
     */
    public String getRoleFromToken(String token) {
        return parseToken(token).getPayload().get("role", String.class);
    }

    /**
     * Validate token: checks signature + expiry
     * Returns true if valid, false if expired or tampered
     */
    public boolean validateToken(String token) {
        try {
            parseToken(token);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }

    private Jws<Claims> parseToken(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token);
    }
}
```

### Key concepts:

| Method | Purpose |
|--------|---------|
| `generateAccessToken()` | Creates a signed JWT string |
| `getUsernameFromToken()` | Reads the `sub` claim |
| `getRoleFromToken()` | Reads the custom `role` claim |
| `validateToken()` | Verifies signature + checks if not expired |

**Why `@Component`?** Makes this class a Spring bean — it can be `@Autowired` into other classes.

**Why constructor injection?** 
- Fields are `final` → immutable after construction
- Easier to test (pass values via constructor in tests)
- Spring best practice

---

## 🔧 Step 4.2 — JwtAuthenticationFilter

**What**: A filter that runs BEFORE every controller. Extracts the JWT from the `Authorization` header and sets up Spring Security's authentication context.

**Why extends `OncePerRequestFilter`?** Guarantees the filter runs exactly once per request (not re-triggered by internal forwards/redirects).

```java
package com.nlp.annotation.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtTokenProvider tokenProvider;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) 
            throws ServletException, IOException {

        // 1. Extract token from "Authorization: Bearer <token>" header
        String token = extractTokenFromRequest(request);

        // 2. If token exists and is valid, set authentication in SecurityContext
        if (StringUtils.hasText(token) && tokenProvider.validateToken(token)) {
            String username = tokenProvider.getUsernameFromToken(token);
            String role = tokenProvider.getRoleFromToken(token);

            // Create authentication object with username + role authority
            UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(
                    username,                                    // principal
                    null,                                         // credentials (not needed)
                    List.of(new SimpleGrantedAuthority(role))    // authorities
                );
            authentication.setDetails(
                new WebAuthenticationDetailsSource().buildDetails(request)
            );

            // Set in SecurityContext → controller can access authenticated user
            SecurityContextHolder.getContext().setAuthentication(authentication);
        }

        // 3. Continue the filter chain (even if no token — let SecurityConfig decide)
        filterChain.doFilter(request, response);
    }

    /**
     * Extract Bearer token from Authorization header
     * Header format: "Bearer eyJhbGciOiJIUzI1NiJ9...."
     */
    private String extractTokenFromRequest(HttpServletRequest request) {
        String bearerToken = request.getHeader("Authorization");
        if (StringUtils.hasText(bearerToken) && bearerToken.startsWith("Bearer ")) {
            return bearerToken.substring(7); // Remove "Bearer " prefix
        }
        return null;
    }
}
```

### Request flow through the filter:

```
Client Request
    │
    ▼
┌─────────────────────────────┐
│ JwtAuthenticationFilter     │
│                             │
│ 1. Has Authorization header?│──── No ──→ Continue (unauthenticated)
│ 2. Extract "Bearer xxxx"    │
│ 3. Validate JWT signature   │──── Invalid ──→ Continue (unauthenticated)
│ 4. Extract username + role  │
│ 5. Set SecurityContext      │──── Valid ──→ Continue (authenticated!)
└─────────────────────────────┘
    │
    ▼
┌─────────────────────────────┐
│ Spring Security decides:    │
│ - permitAll? → allow        │
│ - hasRole? → check context  │
│ - else? → 401 Unauthorized  │
└─────────────────────────────┘
    │
    ▼
  Controller
```

---

## 🔧 Step 4.3 — JwtAuthEntryPoint

**What**: Handles unauthenticated requests (returns 401 JSON instead of HTML redirect).

```java
package com.nlp.annotation.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Map;

@Component
public class JwtAuthEntryPoint implements AuthenticationEntryPoint {

    /**
     * Called when an unauthenticated user tries to access a protected resource.
     * Instead of redirecting to a login page (Thymeleaf behavior),
     * we return a JSON error response (REST API behavior).
     */
    @Override
    public void commence(HttpServletRequest request,
                         HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);

        Map<String, Object> body = Map.of(
            "status", 401,
            "error", "Unauthorized",
            "message", "You need to login to access this resource",
            "path", request.getServletPath()
        );

        new ObjectMapper().writeValue(response.getOutputStream(), body);
    }
}
```

**Why not just throw an exception?** The filter runs BEFORE controllers. If we threw an exception, there's no `@ExceptionHandler` to catch it. The `AuthenticationEntryPoint` is Spring Security's mechanism for handling auth failures at the filter level.

---

## 🔧 Step 4.4 — CustomUserDetailsService

**What**: Tells Spring Security HOW to load user information from the database.

```java
package com.nlp.annotation.security;

import com.nlp.annotation.model.UserAccount;
import com.nlp.annotation.repository.UserAccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.*;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService {

    private final UserAccountRepository userAccountRepository;

    /**
     * Called by Spring Security during authentication.
     * Loads user from DB and maps to Spring Security's UserDetails.
     */
    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        UserAccount account = userAccountRepository
            .findByUsernameAndActiveTrue(username)
            .orElseThrow(() -> new UsernameNotFoundException(
                "User not found with username: " + username
            ));

        return new User(
            account.getUsername(),
            account.getPassword(),
            account.isEnabled(),
            account.isAccountNonExpired(),
            account.isCredentialsNonExpired(),
            account.isAccountNonLocked(),
            List.of(new SimpleGrantedAuthority(account.getRole().getNomRole()))
        );
    }
}
```

**Why `findByUsernameAndActiveTrue`?** Soft-deleted annotators (`active=false`) should NOT be able to log in. This query automatically filters them out.

---

## 🔧 Step 4.5 — RefreshTokenService

**What**: Manages the refresh token lifecycle (create, verify, delete).

```java
package com.nlp.annotation.security;

import com.nlp.annotation.exception.TokenRefreshException;
import com.nlp.annotation.model.RefreshToken;
import com.nlp.annotation.model.UserAccount;
import com.nlp.annotation.repository.RefreshTokenRepository;
import com.nlp.annotation.repository.UserAccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private final RefreshTokenRepository refreshTokenRepository;
    private final UserAccountRepository userAccountRepository;

    @Value("${app.jwt.refresh-token-expiration-ms}")
    private long refreshTokenExpirationMs;

    /**
     * Create a new refresh token for a user.
     * Token = random UUID, stored in DB with expiry date.
     */
    public RefreshToken createRefreshToken(Long userId) {
        UserAccount user = userAccountRepository.findById(userId)
            .orElseThrow(() -> new RuntimeException("User not found"));

        RefreshToken refreshToken = RefreshToken.builder()
            .userAccount(user)
            .token(UUID.randomUUID().toString())
            .expiryDate(Instant.now().plusMillis(refreshTokenExpirationMs))
            .build();

        return refreshTokenRepository.save(refreshToken);
    }

    /**
     * Find a refresh token by its string value.
     */
    public RefreshToken findByToken(String token) {
        return refreshTokenRepository.findByToken(token)
            .orElseThrow(() -> new TokenRefreshException(
                "Refresh token not found. Please login again."
            ));
    }

    /**
     * Verify that a refresh token hasn't expired.
     * If expired → delete it and throw exception.
     */
    public RefreshToken verifyExpiration(RefreshToken token) {
        if (token.getExpiryDate().isBefore(Instant.now())) {
            refreshTokenRepository.delete(token);
            throw new TokenRefreshException(
                "Refresh token has expired. Please login again."
            );
        }
        return token;
    }

    /**
     * Delete all refresh tokens for a user (logout from all devices).
     */
    @Transactional
    public void deleteByUserId(Long userId) {
        UserAccount user = userAccountRepository.findById(userId)
            .orElseThrow(() -> new RuntimeException("User not found"));
        refreshTokenRepository.deleteByUserAccount(user);
    }
}
```

### Refresh token lifecycle:

```
LOGIN:
  1. User sends credentials
  2. Server creates RefreshToken(UUID, expiry=7days, userId)
  3. Saves to DB
  4. Returns to client

REFRESH:
  1. Client sends expired accessToken → gets 401
  2. Client sends refreshToken to /api/auth/refresh
  3. Server looks up refreshToken in DB
  4. Checks expiry → OK → generates NEW accessToken + NEW refreshToken
  5. Deletes old refreshToken, saves new one
  6. Returns new tokens to client

LOGOUT:
  1. Client sends refreshToken to /api/auth/logout
  2. Server deletes refreshToken from DB
  3. Old refreshToken can never be used again
```

---

## 🔧 Step 4.6 — Exception classes

```java
// TokenRefreshException.java
package com.nlp.annotation.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.FORBIDDEN)
public class TokenRefreshException extends RuntimeException {
    public TokenRefreshException(String message) {
        super(message);
    }
}

// ResourceNotFoundException.java
package com.nlp.annotation.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.NOT_FOUND)
public class ResourceNotFoundException extends RuntimeException {
    public ResourceNotFoundException(String message) {
        super(message);
    }
}
```

---

## 🔧 Step 4.7 — SecurityConfig (Main configuration)

**What**: The central security configuration that ties everything together.

```java
package com.nlp.annotation.config;

import com.nlp.annotation.security.JwtAuthEntryPoint;
import com.nlp.annotation.security.JwtAuthenticationFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity   // Enables @PreAuthorize annotations on methods
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtFilter;
    private final JwtAuthEntryPoint jwtEntryPoint;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            // 1. Disable CSRF — JWT tokens are immune to CSRF attacks
            //    CSRF only affects cookie-based auth (sessions)
            .csrf(csrf -> csrf.disable())

            // 2. Enable CORS — React (port 5173) calls API (port 8080)
            .cors(cors -> cors.configure(http))

            // 3. Exception handling — return 401 JSON instead of redirect
            .exceptionHandling(ex -> ex.authenticationEntryPoint(jwtEntryPoint))

            // 4. Stateless sessions — no JSESSIONID cookie, no server-side session
            .sessionManagement(session -> 
                session.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            )

            // 5. Route-level authorization
            .authorizeHttpRequests(auth -> auth
                // Public endpoints (no token needed)
                .requestMatchers("/api/auth/**").permitAll()
                
                // Admin-only endpoints
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                
                // Annotator-only endpoints
                .requestMatchers("/api/annotateur/**").hasRole("USER")
                
                // Everything else requires authentication
                .anyRequest().authenticated()
            )

            // 6. Add JWT filter BEFORE Spring's default auth filter
            .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    /**
     * Password encoder for BCrypt
     * Used to verify passwords during login
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * Authentication manager — used in AuthController for login
     */
    @Bean
    public AuthenticationManager authenticationManager(
            AuthenticationConfiguration authConfig) throws Exception {
        return authConfig.getAuthenticationManager();
    }
}
```

### Why each configuration choice:

| Configuration | Why |
|--------------|-----|
| `csrf.disable()` | CSRF attacks exploit cookies. JWT doesn't use cookies → CSRF is impossible |
| `SessionCreationPolicy.STATELESS` | No server-side session = true stateless REST API |
| `hasRole("ADMIN")` | Only users with `ROLE_ADMIN` can access `/api/admin/**` |
| `addFilterBefore(jwt, UsernamePassword...)` | JWT filter runs first → validates token → sets auth context → then Spring's filter checks roles |

---

## 🔧 Step 4.8 — CorsConfig

**What**: Allows the React frontend (running on port 5173) to call the Spring Boot API (running on port 8080).

**Why is CORS needed?** Browsers block cross-origin requests by default (Same-Origin Policy). Without CORS config, the browser will reject all API calls from your React app.

```java
package com.nlp.annotation.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
public class CorsConfig {

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        
        // Allow React dev server
        config.setAllowedOrigins(List.of("http://localhost:5173"));
        
        // Allow these HTTP methods
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        
        // Allow these headers (Authorization = JWT token)
        config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        
        // Allow credentials (cookies, auth headers)
        config.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}
```

---

## ✅ How to verify this step

At this point, the security layer is configured but we haven't created the login endpoint yet (that's Step 05). To verify:

1. Start the application: `mvn spring-boot:run`
2. Try accessing any endpoint:
   ```
   GET http://localhost:8080/api/admin/datasets
   ```
3. You should get a **401 Unauthorized** JSON response:
   ```json
   {
     "status": 401,
     "error": "Unauthorized",
     "message": "You need to login to access this resource",
     "path": "/api/admin/datasets"
   }
   ```

This confirms the security filter chain is working!

---

## 📝 Files created in this step

| File | Purpose | Status |
|------|---------|--------|
| `JwtTokenProvider.java` | Token creation & validation | ✅ |
| `JwtAuthenticationFilter.java` | Request interception & auth | ✅ |
| `JwtAuthEntryPoint.java` | 401 error handler | ✅ |
| `CustomUserDetailsService.java` | Load user from DB | ✅ |
| `RefreshTokenService.java` | Refresh token CRUD | ✅ |
| `SecurityConfig.java` | Main security config | ✅ |
| `CorsConfig.java` | Cross-origin settings | ✅ |
| `TokenRefreshException.java` | Custom exception | ✅ |
| `ResourceNotFoundException.java` | Custom exception | ✅ |

**Next step**: [05-auth-endpoints.md](./05-auth-endpoints.md) — Create login, refresh, and logout endpoints
