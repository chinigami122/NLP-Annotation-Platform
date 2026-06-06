# Step 11 — Export Service (CSV/JSON)

## 🎯 Goal
Build the endpoint to export annotations as downloadable CSV or JSON files.

---

## 🔧 ExportService.java

```java
package com.nlp.annotation.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nlp.annotation.model.*;
import com.nlp.annotation.repository.AnnotationRepository;
import com.nlp.annotation.repository.DatasetRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.io.*;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ExportService {

    private final DatasetRepository datasetRepository;
    private final AnnotationRepository annotationRepository;
    private final ObjectMapper objectMapper;

    /**
     * Export annotations as CSV string.
     * Columns: id, text1, text2, ..., classeChoisie, annotateur, dateAnnotation
     */
    public String exportAsCSV(Long datasetId) {
        Dataset dataset = datasetRepository.findById(datasetId)
            .orElseThrow(() -> new RuntimeException("Dataset not found"));

        List<Annotation> annotations = annotationRepository
            .findByExemple_Dataset_Id(datasetId);

        // Determine max number of text columns
        int maxTextes = dataset.getExemples().stream()
            .mapToInt(e -> e.getTextes().size())
            .max().orElse(1);

        StringBuilder csv = new StringBuilder();

        // Header
        csv.append("id");
        for (int i = 1; i <= maxTextes; i++) {
            csv.append(",text").append(i);
        }
        csv.append(",classeChoisie,annotateur,dateAnnotation\n");

        // Data rows
        for (Annotation ann : annotations) {
            Exemple ex = ann.getExemple();
            csv.append(ex.getId());

            for (int i = 0; i < maxTextes; i++) {
                csv.append(",\"");
                if (i < ex.getTextes().size()) {
                    csv.append(ex.getTextes().get(i).replace("\"", "\"\""));
                }
                csv.append("\"");
            }

            csv.append(",\"").append(ann.getClasseChoisie()).append("\"");
            csv.append(",\"").append(ann.getAnnotateur().getUsername()).append("\"");
            csv.append(",\"").append(ann.getDateAnnotation()).append("\"");
            csv.append("\n");
        }

        return csv.toString();
    }

    /**
     * Export annotations as JSON string.
     */
    public String exportAsJSON(Long datasetId) throws Exception {
        List<Annotation> annotations = annotationRepository
            .findByExemple_Dataset_Id(datasetId);

        List<Map<String, Object>> result = annotations.stream()
            .map(ann -> {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", ann.getExemple().getId());
                row.put("textes", ann.getExemple().getTextes());
                row.put("classeChoisie", ann.getClasseChoisie());
                row.put("annotateur", ann.getAnnotateur().getUsername());
                row.put("dateAnnotation", ann.getDateAnnotation().toString());
                return row;
            })
            .collect(Collectors.toList());

        return objectMapper.writerWithDefaultPrettyPrinter()
            .writeValueAsString(result);
    }
}
```

## 🔧 Add to AdminDatasetController

```java
    /**
     * GET /api/admin/datasets/{id}/export?format=csv
     * Download annotations as file
     */
    @GetMapping("/{id}/export")
    public ResponseEntity<byte[]> exportDataset(
            @PathVariable Long id,
            @RequestParam(defaultValue = "csv") String format) throws Exception {
        
        String content;
        String contentType;
        String filename;

        if ("json".equalsIgnoreCase(format)) {
            content = exportService.exportAsJSON(id);
            contentType = "application/json";
            filename = "annotations_" + id + ".json";
        } else {
            content = exportService.exportAsCSV(id);
            contentType = "text/csv";
            filename = "annotations_" + id + ".csv";
        }

        return ResponseEntity.ok()
            .header("Content-Disposition", "attachment; filename=" + filename)
            .header("Content-Type", contentType)
            .body(content.getBytes(StandardCharsets.UTF_8));
    }
```

---

## ✅ Verify

```bash
# CSV export
curl -o annotations.csv \
  "http://localhost:8080/api/admin/datasets/1/export?format=csv" \
  -H "Authorization: Bearer <admin-token>"

# JSON export
curl -o annotations.json \
  "http://localhost:8080/api/admin/datasets/1/export?format=json" \
  -H "Authorization: Bearer <admin-token>"
```

---

**Next step**: [12-react-setup.md](./12-react-setup.md) — React frontend setup
