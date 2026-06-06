# Step 03 — Database Setup & Seed Data

## 🎯 Goal
Create the MariaDB database (empty schema), let JPA auto-generate the tables on first startup, then insert the required seed data.

---

## 📖 Why this 3-step approach?

The spec requires:
1. **Create schema without tables** → just the empty database
2. **Let ORM generate tables** → Hibernate reads your `@Entity` classes and creates matching tables
3. **Insert seed data** → manually add admin/user accounts and roles

This approach is called **"code-first"** — the Java code is the source of truth for the schema. The opposite is "database-first" where you design tables first and generate Java code from them.

**Why code-first?**
- Single source of truth (Java entities)
- Schema always matches code — no drift
- Easy to version control (entities are in Git)
- Refactoring is easy (rename a field → Hibernate updates the column)

---

## 🔧 Step 3.1 — Create the MariaDB database

Open your MariaDB client (HeidiSQL, DBeaver, MySQL Workbench, or the `mysql` CLI) and run:

```sql
-- Create the database with UTF-8 support for multilingual text (Arabic, French, etc.)
CREATE DATABASE IF NOT EXISTS nlp_annotation_db
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;
```

**Why `utf8mb4`?** Standard `utf8` in MySQL/MariaDB only supports 3-byte characters. `utf8mb4` supports full Unicode (4 bytes), including Arabic script, emojis, and all special characters. Since this is an NLP platform dealing with multilingual text, this is essential.

**Why `utf8mb4_unicode_ci`?** `ci` = case-insensitive. Searches like `WHERE nom = 'Boudaa'` will match `boudaa`, `BOUDAA`, etc. This is the most common collation for web applications.

---

## 🔧 Step 3.2 — Start the application (tables auto-generated)

Run:
```bash
mvn spring-boot:run
```

In the console, Hibernate will log the table creation:
```
Hibernate: create table if not exists personne (id bigint not null auto_increment, email varchar(255), matricule varchar(255), nom varchar(255), prenom varchar(255), primary key (id)) engine=InnoDB
Hibernate: create table if not exists role (id bigint not null auto_increment, nom_role varchar(255), primary key (id)) engine=InnoDB
...
```

### Verify tables exist:
```sql
USE nlp_annotation_db;
SHOW TABLES;
```

Expected output:
```
+-------------------------------+
| Tables_in_nlp_annotation_db   |
+-------------------------------+
| annotation                    |
| classe_possible               |
| dataset                       |
| exemple                       |
| exemple_textes                |
| personne                      |
| refresh_token                 |
| role                          |
| tache                         |
| tache_exemple                 |
| useraccount                   |
+-------------------------------+
```

### Inspect a table structure:
```sql
DESCRIBE useraccount;
```

```
+------------------------+--------------+------+-----+---------+----------------+
| Field                  | Type         | Null | Key | Default | Extra          |
+------------------------+--------------+------+-----+---------+----------------+
| id                     | bigint(20)   | NO   | PRI | NULL    | auto_increment |
| username               | varchar(255) | NO   | UNI | NULL    |                |
| password               | varchar(255) | NO   |     | NULL    |                |
| enabled                | bit(1)       | NO   |     | NULL    |                |
| account_non_expired    | bit(1)       | NO   |     | NULL    |                |
| credentials_non_expired| bit(1)       | NO   |     | NULL    |                |
| account_non_locked     | bit(1)       | NO   |     | NULL    |                |
| active                 | bit(1)       | YES  |     | NULL    |                |
| personne_id            | bigint(20)   | YES  | MUL | NULL    |                |
| role_id                | bigint(20)   | YES  | MUL | NULL    |                |
+------------------------+--------------+------+-----+---------+----------------+
```

---

## 🔧 Step 3.3 — Insert seed data

After the application has created the tables, **stop the application** and run these SQL statements:

```sql
USE nlp_annotation_db;

-- =============================================
-- 1. Insert persons (physical identity)
-- =============================================
INSERT INTO personne (id, matricule, email, nom, prenom) VALUES
  (1, 'R1111', 'boudaa@aaa.fr', 'boudaa', 'tarik'),
  (8, 'test', 'test', 'test', 'test');

-- =============================================
-- 2. Insert roles
-- =============================================
INSERT INTO role (id, nom_role) VALUES
  (1, 'ROLE_ADMIN'),
  (4, 'ROLE_USER');

-- =============================================
-- 3. Insert user accounts
-- b'1' = BIT value of 1 (true)
-- Passwords are BCrypt-encoded:
--   admin password: "admin" → $2a$10$62KhdKS/...
--   user password:  "user"  → $2a$10$wuTw9TJP...
-- =============================================
INSERT INTO useraccount (id, account_non_expired, account_non_locked, 
  credentials_non_expired, enabled, username, password, personne_id, role_id) VALUES
  (1, b'1', b'1', b'1', b'1', 'admin',
   '$2a$10$62KhdKS/7z3tpCWTuTSBgumA9yCv/A36zXNldKICXcC9SDuo9EfZC', 1, 1),
  (33, b'1', b'1', b'1', b'1', 'user',
   '$2a$10$wuTw9TJP0Vuhc0iHX/iRRe5VeOQkOvjUhkQ8iisaCF8/KXWPAX1f6', 8, 4);
```

### Understanding the seed data:

| User | Username | Password (plain) | Role | Person |
|------|----------|------------------|------|--------|
| Admin | `admin` | `admin` | ROLE_ADMIN | Tarik Boudaa |
| Annotator | `user` | `user` | ROLE_USER | test test |

### How BCrypt encoding works:

```
Plain password: "admin"
                  ↓
BCrypt.encode("admin", salt, 10 rounds)
                  ↓
"$2a$10$62KhdKS/7z3tpCWTuTSBgumA9yCv/A36zXNldKICXcC9SDuo9EfZC"
  │   │   └─────────────────── Hashed value (60 chars total)
  │   └── Cost factor: 2^10 = 1024 iterations (slow = more secure)
  └── Algorithm: BCrypt version 2a
```

You can NEVER reverse this hash. To verify a password, BCrypt re-hashes the input and compares.

---

## 🔧 Step 3.4 — Create seed.sql file (optional convenience)

Save the seed SQL in a file for easy re-use:

### File: `data/seed.sql`

```sql
-- Seed data for NLP Annotation Platform
-- Run this AFTER the application has auto-generated the tables

USE nlp_annotation_db;

INSERT INTO personne (id, matricule, email, nom, prenom) VALUES
  (1, 'R1111', 'boudaa@aaa.fr', 'boudaa', 'tarik'),
  (8, 'test', 'test', 'test', 'test');

INSERT INTO role (id, nom_role) VALUES
  (1, 'ROLE_ADMIN'),
  (4, 'ROLE_USER');

INSERT INTO useraccount (id, account_non_expired, account_non_locked, 
  credentials_non_expired, enabled, username, password, personne_id, role_id) VALUES
  (1, b'1', b'1', b'1', b'1', 'admin',
   '$2a$10$62KhdKS/7z3tpCWTuTSBgumA9yCv/A36zXNldKICXcC9SDuo9EfZC', 1, 1),
  (33, b'1', b'1', b'1', b'1', 'user',
   '$2a$10$wuTw9TJP0Vuhc0iHX/iRRe5VeOQkOvjUhkQ8iisaCF8/KXWPAX1f6', 8, 4);
```

---

## ✅ How to verify this step

1. Query the data:
```sql
SELECT u.username, u.enabled, p.nom, p.prenom, r.nom_role 
FROM useraccount u
JOIN personne p ON u.personne_id = p.id
JOIN role r ON u.role_id = r.id;
```

Expected:
```
+----------+---------+--------+--------+------------+
| username | enabled | nom    | prenom | nom_role   |
+----------+---------+--------+--------+------------+
| admin    |       1 | boudaa | tarik  | ROLE_ADMIN |
| user     |       1 | test   | test   | ROLE_USER  |
+----------+---------+--------+--------+------------+
```

---

## 📝 Files created in this step

| File | Status |
|------|--------|
| `data/seed.sql` | ✅ Created |
| MariaDB database `nlp_annotation_db` | ✅ Created |
| All 11 tables | ✅ Auto-generated by JPA |
| Seed data (2 users, 2 roles, 2 persons) | ✅ Inserted |

**Next step**: [04-security-jwt.md](./04-security-jwt.md) — Implement JWT authentication
