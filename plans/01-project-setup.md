# Step 01 — Project Setup (Spring Boot Backend)

## 🎯 Goal
Create the Spring Boot project with all dependencies, configure the database connection, and verify the application starts.

---

## 📖 Why Spring Boot?

Spring Boot is a **framework on top of Spring Framework** that eliminates boilerplate configuration. Instead of writing 200 lines of XML config, you write 5 lines of `application.properties`. It follows the principle of **"convention over configuration"** — sensible defaults that you override only when needed.

**Spring Initializr** (start.spring.io) generates the project skeleton for you. But we'll understand every piece.

---

## 📁 What we're creating

```
nlp-annotation-platform/
├── pom.xml                          ← Maven build file (dependencies)
├── src/
│   ├── main/
│   │   ├── java/com/nlp/annotation/
│   │   │   └── NlpAnnotationPlatformApplication.java  ← Entry point
│   │   └── resources/
│   │       └── application.properties                  ← Configuration
│   └── test/
│       └── java/com/nlp/annotation/
│           └── NlpAnnotationPlatformApplicationTests.java
```

---

## 🔧 Step 1.1 — Create the project

Use Spring Initializr or create manually. Here's what goes into `pom.xml`:

### pom.xml — Dependencies explained

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 
         https://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>
    
    <!-- Spring Boot parent: provides default versions for all dependencies -->
    <parent>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-parent</artifactId>
        <version>3.3.5</version>
    </parent>

    <groupId>com.nlp</groupId>
    <artifactId>annotation-platform</artifactId>
    <version>0.0.1-SNAPSHOT</version>
    <name>NLP Annotation Platform</name>

    <properties>
        <java.version>17</java.version>
        <jjwt.version>0.12.6</jjwt.version>
    </properties>

    <dependencies>
        <!-- 1. Spring Web: REST API support (@RestController, @GetMapping, etc.) -->
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-web</artifactId>
        </dependency>

        <!-- 2. Spring Data JPA: ORM layer (Entity → Table mapping) -->
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-data-jpa</artifactId>
        </dependency>

        <!-- 3. Spring Security: Authentication + Authorization -->
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-security</artifactId>
        </dependency>

        <!-- 4. Validation: @NotNull, @Size, @Email annotations -->
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-validation</artifactId>
        </dependency>

        <!-- 5. MariaDB JDBC driver: connects Java to MariaDB -->
        <dependency>
            <groupId>org.mariadb.jdbc</groupId>
            <artifactId>mariadb-java-client</artifactId>
            <scope>runtime</scope>
        </dependency>

        <!-- 6. JWT library: create and validate JSON Web Tokens -->
        <dependency>
            <groupId>io.jsonwebtoken</groupId>
            <artifactId>jjwt-api</artifactId>
            <version>${jjwt.version}</version>
        </dependency>
        <dependency>
            <groupId>io.jsonwebtoken</groupId>
            <artifactId>jjwt-impl</artifactId>
            <version>${jjwt.version}</version>
            <scope>runtime</scope>
        </dependency>
        <dependency>
            <groupId>io.jsonwebtoken</groupId>
            <artifactId>jjwt-jackson</artifactId>
            <version>${jjwt.version}</version>
            <scope>runtime</scope>
        </dependency>

        <!-- 7. Lombok: removes boilerplate (getters, setters, constructors) -->
        <dependency>
            <groupId>org.projectlombok</groupId>
            <artifactId>lombok</artifactId>
            <optional>true</optional>
        </dependency>

        <!-- 8. OpenCSV: parse CSV files for dataset import -->
        <dependency>
            <groupId>com.opencsv</groupId>
            <artifactId>opencsv</artifactId>
            <version>5.9</version>
        </dependency>

        <!-- 9. DevTools: auto-restart on code changes during development -->
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-devtools</artifactId>
            <scope>runtime</scope>
            <optional>true</optional>
        </dependency>

        <!-- 10. Test: JUnit 5 + Spring Test -->
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-test</artifactId>
            <scope>test</scope>
        </dependency>
        <dependency>
            <groupId>org.springframework.security</groupId>
            <artifactId>spring-security-test</artifactId>
            <scope>test</scope>
        </dependency>
    </dependencies>

    <build>
        <plugins>
            <plugin>
                <groupId>org.springframework.boot</groupId>
                <artifactId>spring-boot-maven-plugin</artifactId>
                <configuration>
                    <excludes>
                        <exclude>
                            <groupId>org.projectlombok</groupId>
                            <artifactId>lombok</artifactId>
                        </exclude>
                    </excludes>
                </configuration>
            </plugin>
        </plugins>
    </build>
</project>
```

### Why each dependency?

| Dependency | Purpose | Without it... |
|-----------|---------|--------------|
| `spring-boot-starter-web` | Embeds Tomcat server, provides `@RestController` | No way to handle HTTP requests |
| `spring-boot-starter-data-jpa` | Hibernate ORM, auto-generates SQL from Java classes | You'd write raw SQL for everything |
| `spring-boot-starter-security` | Authentication/authorization framework | Anyone can access any endpoint |
| `jjwt-*` | Create/validate JWT tokens | You'd have to implement token logic from scratch |
| `mariadb-java-client` | JDBC driver for MariaDB | Java can't connect to MariaDB |
| `lombok` | `@Getter`, `@Setter`, `@Builder`, `@NoArgsConstructor` | Write 50+ lines of boilerplate per entity |
| `opencsv` | Parse CSV files into Java objects | Manual CSV parsing (error-prone) |

---

## 🔧 Step 1.2 — Application entry point

### NlpAnnotationPlatformApplication.java

```java
package com.nlp.annotation;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication  // = @Configuration + @EnableAutoConfiguration + @ComponentScan
public class NlpAnnotationPlatformApplication {
    public static void main(String[] args) {
        SpringApplication.run(NlpAnnotationPlatformApplication.class, args);
    }
}
```

**What `@SpringBootApplication` does:**
1. `@Configuration`: This class can define beans (Spring-managed objects)
2. `@EnableAutoConfiguration`: Auto-configures beans based on dependencies (found JPA? → configure Hibernate. Found Security? → configure filters.)
3. `@ComponentScan`: Scans `com.nlp.annotation` and sub-packages for `@Component`, `@Service`, `@Controller`, `@Repository`

---

## 🔧 Step 1.3 — Configuration

### application.properties

```properties
# ==========================================
# DATABASE CONFIGURATION
# ==========================================
# JDBC URL format: jdbc:mariadb://host:port/database_name
spring.datasource.url=jdbc:mariadb://localhost:3306/nlp_annotation_db
spring.datasource.username=root
spring.datasource.password=
spring.datasource.driver-class-name=org.mariadb.jdbc.Driver

# ==========================================
# JPA / HIBERNATE
# ==========================================
# "update" = Hibernate compares entities with DB schema and adds missing tables/columns
# It NEVER drops data. Safe for development.
# In production, use "validate" + Flyway/Liquibase for migrations.
spring.jpa.hibernate.ddl-auto=update

# Print SQL queries in the console (helpful for debugging)
spring.jpa.show-sql=true

# Tell Hibernate we're using MariaDB (optimizes SQL generation)
spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.MariaDBDialect

# ==========================================
# JWT CONFIGURATION
# ==========================================
# Secret key for signing tokens (MUST be at least 256 bits / 32 bytes for HS256)
# In production, use environment variables, not hardcoded values!
app.jwt.secret=dGhpcyBpcyBhIHZlcnkgc2VjdXJlIHNlY3JldCBrZXkgZm9yIEpXVCB0b2tlbnM=

# Access token expires in 15 minutes (900,000 ms)
app.jwt.access-token-expiration-ms=900000

# Refresh token expires in 7 days (604,800,000 ms)
app.jwt.refresh-token-expiration-ms=604800000

# ==========================================
# FILE UPLOAD
# ==========================================
spring.servlet.multipart.max-file-size=50MB
spring.servlet.multipart.max-request-size=50MB

# ==========================================
# SERVER
# ==========================================
server.port=8080
```

### Why these JWT timings?

```
Access Token (15 min)     Refresh Token (7 days)
┌─────────────────────┐   ┌─────────────────────┐
│ Used in EVERY        │   │ Used ONLY when       │
│ API request          │   │ access token expires │
│                     │   │                     │
│ If stolen:          │   │ If stolen:          │
│ Attacker has 15 min │   │ Can be revoked from  │
│ window max          │   │ database             │
└─────────────────────┘   └─────────────────────┘
```

Short access tokens limit the damage of token theft. Refresh tokens provide convenience (user doesn't re-login every 15 minutes) while remaining revocable.

---

## ✅ How to verify this step

1. Make sure MariaDB is running
2. Run: `mvn spring-boot:run`
3. You should see in the console:
   ```
   Started NlpAnnotationPlatformApplication in X.XXX seconds
   ```
4. The app will fail to start if MariaDB isn't running — that's expected. We fix that in Step 03.

> **Note**: At this point, Spring Security will auto-secure all endpoints with a random password printed in the console. That's normal — we'll customize it in Step 04.

---

## 📝 Files created in this step

| File | Status |
|------|--------|
| `pom.xml` | ✅ Created |
| `NlpAnnotationPlatformApplication.java` | ✅ Created |
| `application.properties` | ✅ Created |

**Next step**: [02-entities-and-repositories.md](./02-entities-and-repositories.md) — Define the data model
