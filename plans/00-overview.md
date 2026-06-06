# 📋 Plateforme d'Annotation NLP — Step-by-Step Guide

## 🎯 What are we building?

A web platform where:
- An **Admin** uploads NLP datasets (text examples), creates annotator accounts, assigns tasks, and monitors annotation quality.
- **Annotators** log in, view their assigned tasks, and annotate text examples by choosing a class (category).

---

## 🏗️ Architecture Choices — WHY we chose each technology

### Why Spring Boot (Backend)?
- **Convention over configuration**: Spring Boot auto-configures most things, reducing boilerplate.
- **Mature ecosystem**: Spring Security, Spring Data JPA, validation — all production-tested.
- **REST-first**: `@RestController` makes building JSON APIs trivial.
- **Required by the spec**: The cahier des charges mandates Spring Boot.

### Why React + Vite (Frontend)?
- **Component-based**: Each UI piece is a reusable, testable component.
- **SPA (Single Page Application)**: No full-page reloads — fast, smooth navigation.
- **Vite**: Instant hot module replacement (HMR) during development — 10x faster than Webpack.
- **Rich ecosystem**: React Router for routing, Axios for HTTP, massive community.

### Why JWT instead of Session-based auth?
| Session-based | JWT-based |
|---------------|-----------|
| Server stores session in memory | Server is **stateless** — no memory usage per user |
| Requires sticky sessions for scaling | Any server can validate the token — **scales horizontally** |
| Coupled to server (cookies) | Decoupled — works with mobile apps, SPAs, microservices |
| Vulnerable to CSRF | **Immune to CSRF** (no cookies involved) |

**JWT = Access Token + Refresh Token pattern:**
- `Access Token` (15 min): Short-lived, used for every API request. If stolen, limited damage window.
- `Refresh Token` (7 days): Long-lived, stored in DB, used ONLY to get a new access token. Can be revoked.

### Why MariaDB?
- Required by the spec.
- MySQL-compatible, open source, enterprise-ready.
- JPA/Hibernate generates tables automatically from Java entities.

### Why the decoupled (API + SPA) architecture?
```
┌─────────────────┐       HTTP/JSON        ┌───────────────────┐
│  React Frontend │  ◄──────────────────►  │  Spring Boot API  │
│  (port 5173)    │    Bearer Token         │  (port 8080)      │
└─────────────────┘                         └───────────────────┘
                                                     │
                                                     ▼
                                              ┌─────────────┐
                                              │   MariaDB    │
                                              └─────────────┘
```
- **Separation of concerns**: Backend team and frontend team can work independently.
- **Testability**: API can be tested with Postman/curl without any UI.
- **Reusability**: Same API can serve a mobile app in the future.
- **Modern standard**: This is how Netflix, Spotify, and most SaaS apps are built today.

---

## 📚 Step-by-Step Roadmap

Follow these files **in order**. Each step builds on the previous one.

| Step | File | What you build | Can you test it? |
|------|------|---------------|-----------------|
| 01 | [01-project-setup.md](./01-project-setup.md) | Spring Boot project + pom.xml + application.properties | ✅ App starts |
| 02 | [02-entities-and-repositories.md](./02-entities-and-repositories.md) | All 9 JPA entities + repositories | ✅ Tables auto-created |
| 03 | [03-database-setup.md](./03-database-setup.md) | MariaDB schema + seed data | ✅ Query data in DB |
| 04 | [04-security-jwt.md](./04-security-jwt.md) | JWT provider, filter, security config | ✅ Login returns token |
| 05 | [05-auth-endpoints.md](./05-auth-endpoints.md) | Login, refresh, logout endpoints | ✅ Test with Postman |
| 06 | [06-admin-annotateur-crud.md](./06-admin-annotateur-crud.md) | CRUD endpoints for annotators | ✅ Create/list/update/delete annotators |
| 07 | [07-admin-dataset-endpoints.md](./07-admin-dataset-endpoints.md) | Dataset creation + CSV import + list | ✅ Upload CSV, list datasets |
| 08 | [08-admin-dataset-details.md](./08-admin-dataset-details.md) | Dataset details + assign annotators | ✅ View details, assign tasks |
| 09 | [09-annotateur-endpoints.md](./09-annotateur-endpoints.md) | Annotator task list + annotation workflow | ✅ List tasks, annotate |
| 10 | [10-advanced-metrics-spammers.md](./10-advanced-metrics-spammers.md) | Fleiss' Kappa + spammer detection | ✅ View metrics |
| 11 | [11-export-service.md](./11-export-service.md) | Export annotations as CSV/JSON | ✅ Download file |
| 12 | [12-react-setup.md](./12-react-setup.md) | React project + Axios + Auth context | ✅ Login page works |
| 13 | [13-react-admin-pages.md](./13-react-admin-pages.md) | All admin UI pages | ✅ Full admin flow |
| 14 | [14-react-annotateur-pages.md](./14-react-annotateur-pages.md) | All annotator UI pages | ✅ Full annotation flow |
| 15 | [15-final-polish.md](./15-final-polish.md) | Error handling, UI polish, final testing | ✅ Production-ready |

---

## 🧱 Layered Architecture Pattern

Every feature follows this pattern (understand it once, apply it everywhere):

```
Request → Controller → Service → Repository → Database
                ↑           ↑           ↑
             DTO/Request   Business    JPA Entity
             DTO/Response  Logic       SQL Query
```

**Why layers?**
- **Controller**: Handles HTTP (request parsing, response formatting). Knows nothing about database.
- **Service**: Contains business logic. Can be tested without HTTP.
- **Repository**: Handles SQL/database operations. Generated by Spring Data JPA.
- **DTO (Data Transfer Object)**: Shape of data sent/received via API. Different from entity to avoid exposing internal structure.

---

## 🔑 Key Design Decision: `CoupleTexte` → `Exemple`

The original design had a `CoupleTexte` entity with `texte1` and `texte2` fields. This only works for pair-based tasks (NLI, similarity).

**Problem**: What about Sentiment Analysis (1 text)? What about future tasks with 3+ texts?

**Solution**: `Exemple` with `List<String> textes`:
```
Sentiment Analysis → textes = ["I love this movie"]           (1 text)
NLI                → textes = ["The cat sits", "A cat rests"] (2 texts)
Future task        → textes = ["text1", "text2", "text3"]     (N texts)
```

This is the **Open/Closed Principle**: open for extension (new task types), closed for modification (no code changes needed).
