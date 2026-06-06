# Step 07 — Admin: Dataset Creation + CSV Import (UC2)

## 🎯 Goal
Build the endpoint for creating a dataset: upload a CSV/JSON file, specify the dataset name, classes (separated by `;`), and description. Parse the file and create `Exemple` entities.

---

## 📖 How file upload works with REST APIs

In a REST API, file uploads use `multipart/form-data` content type (not `application/json`). The request contains both the file binary data and form fields.

```
POST /api/admin/datasets
Content-Type: multipart/form-data; boundary=----WebKitFormBoundary

------WebKitFormBoundary
Content-Disposition: form-data; name="file"; filename="nli_dataset.csv"
Content-Type: text/csv

id,text1,text2
1,"The cat sits","A cat is resting"
2,"It rains","The weather is sunny"
------WebKitFormBoundary
Content-Disposition: form-data; name="nom"

NLI-AR
------WebKitFormBoundary
Content-Disposition: form-data; name="classes"

Entails;Contradiction;Neutral
------WebKitFormBoundary
Content-Disposition: form-data; name="description"

Arabic NLI dataset
------WebKitFormBoundary--
```

In Spring, `@RequestParam` captures each part.

---

## 📖 CSV format convention

The CSV file should have columns: `id`, followed by one or more text columns.

**Single-text task (Sentiment Analysis):**
```csv
id,text
1,"I love this movie"
2,"This was terrible"
```

**Two-text task (NLI, Similarity):**
```csv
id,text1,text2
1,"The cat sits on the mat","A cat is resting"
2,"It is raining outside","The weather is sunny"
```

**N-text task (flexible):**
```csv
id,text1,text2,text3
1,"first","second","third"
```

Each row becomes one `Exemple` entity. All columns after `id` become entries in `List<String> textes`.

---

## 📁 Files to create

```
src/main/java/com/nlp/annotation/
├── dto/
│   └── response/
│       └── DatasetResponse.java
├── service/
│   ├── DatasetService.java
│   └── FileImportService.java
├── controller/
│   └── AdminDatasetController.java
└── exception/
    └── FileImportException.java
```

---

## 🔧 Step 7.1 — FileImportException

```java
package com.nlp.annotation.exception;

public class FileImportException extends RuntimeException {
    public FileImportException(String message) {
        super(message);
    }
    public FileImportException(String message, Throwable cause) {
        super(message, cause);
    }
}
```

---

## 🔧 Step 7.2 — DatasetResponse DTO

```java
package com.nlp.annotation.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import java.util.List;

@Data
@Builder
@AllArgsConstructor
public class DatasetResponse {
    private Long id;
    private String nomDataset;
    private String description;
    private int taille;                    // Total number of exemples
    private double pourcentageAvancement;  // Annotation progress %
    private List<String> classes;          // List of class names
}
```

---

## 🔧 Step 7.3 — FileImportService

**What**: Parses CSV files and creates `Exemple` entities.

```java
package com.nlp.annotation.service;

import com.nlp.annotation.exception.FileImportException;
import com.nlp.annotation.model.Exemple;
import com.opencsv.CSVReader;
import com.opencsv.exceptions.CsvException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

@Service
@Slf4j  // Lombok: creates a logger field called "log"
public class FileImportService {

    /**
     * Parse a CSV file into a list of Exemple entities.
     * 
     * CSV format:
     *   id,text1,text2,...,textN    (header row)
     *   1,"some text","other text"  (data rows)
     * 
     * Each row → one Exemple with textes = [text1, text2, ..., textN]
     * The "id" column is ignored (we use auto-generated IDs)
     */
    public List<Exemple> parseCSV(MultipartFile file) {
        if (file.isEmpty()) {
            throw new FileImportException("Uploaded file is empty");
        }

        List<Exemple> exemples = new ArrayList<>();

        try (CSVReader reader = new CSVReader(
                new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            
            List<String[]> rows = reader.readAll();
            
            if (rows.isEmpty()) {
                throw new FileImportException("CSV file has no data");
            }

            // First row = header (id, text1, text2, ...)
            String[] header = rows.get(0);
            int textColumnsStart = 1; // Skip "id" column (index 0)

            log.info("CSV header: {} columns, {} text columns", 
                     header.length, header.length - textColumnsStart);

            // Process data rows (skip header)
            for (int i = 1; i < rows.size(); i++) {
                String[] row = rows.get(i);
                
                // Extract text columns
                List<String> textes = new ArrayList<>();
                for (int j = textColumnsStart; j < row.length; j++) {
                    String text = row[j].trim();
                    if (!text.isEmpty()) {
                        textes.add(text);
                    }
                }

                if (!textes.isEmpty()) {
                    Exemple exemple = Exemple.builder()
                        .textes(textes)
                        .build();
                    exemples.add(exemple);
                }
            }

            log.info("Parsed {} exemples from CSV", exemples.size());
            
        } catch (IOException | CsvException e) {
            throw new FileImportException("Failed to parse CSV file: " + e.getMessage(), e);
        }

        return exemples;
    }

    /**
     * Detect the file type and parse accordingly.
     * Supports: CSV (for now)
     * Future: JSON support can be added here
     */
    public List<Exemple> parseFile(MultipartFile file) {
        String filename = file.getOriginalFilename();
        
        if (filename != null && filename.toLowerCase().endsWith(".csv")) {
            return parseCSV(file);
        }
        // Future: add JSON support
        // else if (filename.endsWith(".json")) return parseJSON(file);
        
        throw new FileImportException(
            "Unsupported file format. Please upload a CSV file."
        );
    }
}
```

---

## 🔧 Step 7.4 — DatasetService

**What**: Business logic for dataset management.

```java
package com.nlp.annotation.service;

import com.nlp.annotation.dto.response.DatasetResponse;
import com.nlp.annotation.exception.ResourceNotFoundException;
import com.nlp.annotation.model.*;
import com.nlp.annotation.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DatasetService {

    private final DatasetRepository datasetRepository;
    private final AnnotationRepository annotationRepository;
    private final FileImportService fileImportService;

    /**
     * Get all datasets with progress info
     */
    public List<DatasetResponse> getAllDatasets() {
        return datasetRepository.findAll().stream()
            .map(this::toResponse)
            .collect(Collectors.toList());
    }

    /**
     * Get a single dataset by ID
     */
    public Dataset getDatasetById(Long id) {
        return datasetRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException(
                "Dataset not found with id: " + id
            ));
    }

    /**
     * Create a new dataset from an uploaded file.
     * 
     * Flow:
     * 1. Parse the CSV file → list of Exemple entities
     * 2. Parse classes string (separated by ";") → ClassePossible entities
     * 3. Create Dataset entity and link everything
     * 4. Save (cascades to exemples + classes)
     * 
     * @param file    The CSV file containing text examples
     * @param nom     Dataset name (e.g., "NLI-AR")
     * @param classes Classes separated by ";" (e.g., "Entails;Contradiction;Neutral")
     * @param description Optional description
     */
    @Transactional
    public DatasetResponse createDataset(MultipartFile file, String nom, 
                                          String classes, String description) {
        // 1. Parse the file
        List<Exemple> exemples = fileImportService.parseFile(file);

        // 2. Create the dataset entity
        Dataset dataset = Dataset.builder()
            .nomDataset(nom)
            .description(description)
            .build();

        // 3. Parse classes (e.g., "N;E;C" → ["N", "E", "C"])
        List<ClassePossible> classesPossibles = Arrays.stream(classes.split(";"))
            .map(String::trim)
            .filter(s -> !s.isEmpty())
            .map(className -> ClassePossible.builder()
                .intituleClasse(className)
                .dataset(dataset)  // Link to parent
                .build())
            .collect(Collectors.toList());
        dataset.setClassesPossibles(classesPossibles);

        // 4. Link exemples to dataset
        exemples.forEach(ex -> ex.setDataset(dataset));
        dataset.setExemples(exemples);

        // 5. Save (cascade saves exemples + classes + textes)
        Dataset saved = datasetRepository.save(dataset);

        return toResponse(saved);
    }

    /**
     * Delete a dataset (cascades to all related entities)
     */
    @Transactional
    public void deleteDataset(Long id) {
        Dataset dataset = getDatasetById(id);
        datasetRepository.delete(dataset);
    }

    /**
     * Calculate annotation progress for a dataset.
     * 
     * Progress = (unique exemples with at least 1 annotation) / (total exemples) × 100
     */
    public double calculateProgress(Dataset dataset) {
        if (dataset.getExemples().isEmpty()) return 0.0;

        long annotatedCount = dataset.getExemples().stream()
            .filter(ex -> !ex.getAnnotations().isEmpty())
            .count();

        return (double) annotatedCount / dataset.getExemples().size() * 100;
    }

    // ==================== Helper ====================

    private DatasetResponse toResponse(Dataset dataset) {
        return DatasetResponse.builder()
            .id(dataset.getId())
            .nomDataset(dataset.getNomDataset())
            .description(dataset.getDescription())
            .taille(dataset.getExemples().size())
            .pourcentageAvancement(calculateProgress(dataset))
            .classes(dataset.getClassesPossibles().stream()
                .map(ClassePossible::getIntituleClasse)
                .collect(Collectors.toList()))
            .build();
    }
}
```

---

## 🔧 Step 7.5 — AdminDatasetController (partial — creation + list)

```java
package com.nlp.annotation.controller;

import com.nlp.annotation.dto.response.DatasetResponse;
import com.nlp.annotation.service.DatasetService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/datasets")
@RequiredArgsConstructor
public class AdminDatasetController {

    private final DatasetService datasetService;

    /**
     * GET /api/admin/datasets
     * List all datasets with progress
     * Maps to: UC3 (Liste des datasets)
     */
    @GetMapping
    public ResponseEntity<List<DatasetResponse>> getAllDatasets() {
        return ResponseEntity.ok(datasetService.getAllDatasets());
    }

    /**
     * POST /api/admin/datasets
     * Create a new dataset from CSV upload
     * Maps to: UC2 (Création d'un dataset)
     * 
     * Uses multipart/form-data:
     * - file: the CSV file
     * - nom: dataset name
     * - classes: semicolon-separated class names
     * - description: optional description
     */
    @PostMapping
    public ResponseEntity<DatasetResponse> createDataset(
            @RequestParam("file") MultipartFile file,
            @RequestParam("nom") String nom,
            @RequestParam("classes") String classes,
            @RequestParam(value = "description", required = false) String description) {
        
        DatasetResponse created = datasetService.createDataset(
            file, nom, classes, description
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /**
     * DELETE /api/admin/datasets/{id}
     * Delete a dataset and all related data
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, String>> deleteDataset(@PathVariable Long id) {
        datasetService.deleteDataset(id);
        return ResponseEntity.ok(Map.of("message", "Dataset deleted successfully"));
    }
}
```

---

## ✅ How to verify this step

### Prepare a test CSV file

Create a file `test_nli.csv`:
```csv
id,text1,text2
1,"A man is eating food","A man is eating something"
2,"A black dog is jumping","A dog is running"
3,"A woman is playing piano","Someone is making music"
4,"It is raining","The weather is sunny"
5,"The cat sleeps","A feline is resting"
```

### Test: Create dataset
```bash
curl -X POST http://localhost:8080/api/admin/datasets \
  -H "Authorization: Bearer <admin-token>" \
  -F "file=@test_nli.csv" \
  -F "nom=NLI-AR" \
  -F "classes=Entails;Contradiction;Neutral" \
  -F "description=Arabic NLI dataset"
```

Expected response (201):
```json
{
  "id": 1,
  "nomDataset": "NLI-AR",
  "description": "Arabic NLI dataset",
  "taille": 5,
  "pourcentageAvancement": 0.0,
  "classes": ["Entails", "Contradiction", "Neutral"]
}
```

### Verify in database:
```sql
SELECT * FROM dataset;
SELECT * FROM classe_possible;
SELECT e.id, et.texte, et.texte_order FROM exemple e 
  JOIN exemple_textes et ON e.id = et.exemple_id;
```

---

## 📝 Files created in this step

| File | Purpose | Status |
|------|---------|--------|
| `DatasetResponse.java` | Response DTO | ✅ |
| `FileImportService.java` | CSV parsing | ✅ |
| `DatasetService.java` | Business logic | ✅ |
| `AdminDatasetController.java` | REST endpoints (partial) | ✅ |
| `FileImportException.java` | Custom exception | ✅ |

**Next step**: [08-admin-dataset-details.md](./08-admin-dataset-details.md) — Dataset details + assign annotators
