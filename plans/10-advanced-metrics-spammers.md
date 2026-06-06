# Step 10 — Advanced: Metrics + Spammer Detection (UC5)

## 🎯 Goal
Implement Fleiss' Kappa metric for inter-annotator agreement and a spammer detection algorithm.

---

## 📖 What is Inter-Annotator Agreement (IAA)?

When multiple annotators label the same examples, they might disagree. IAA measures **how much they agree**.

**Why does it matter?**
- High agreement → task is well-defined, data is reliable
- Low agreement → task is ambiguous, or some annotators are not doing good work (spammers)

### Fleiss' Kappa

Fleiss' Kappa extends Cohen's Kappa to **3+ annotators**. Value ranges:

| Kappa | Interpretation |
|-------|---------------|
| < 0 | Less than chance agreement |
| 0.01–0.20 | Slight agreement |
| 0.21–0.40 | Fair agreement |
| 0.41–0.60 | Moderate agreement |
| 0.61–0.80 | Substantial agreement |
| 0.81–1.00 | Almost perfect agreement |

### Formula (simplified):

```
1. For each example i, count how many annotators chose each class:
   n_ij = number of annotators who chose class j for example i

2. For each example i, compute agreement:
   P_i = (1 / n(n-1)) × Σ(n_ij² - n_ij)   where n = annotators per example

3. Overall observed agreement:
   P̄ = (1/N) × Σ P_i

4. Expected chance agreement:
   p_j = proportion of all assignments to class j
   P̄_e = Σ p_j²

5. Fleiss' Kappa:
   κ = (P̄ - P̄_e) / (1 - P̄_e)
```

---

## 📖 Spammer Detection

A **spammer** is an annotator who annotates randomly (e.g., always choosing the same class, or distributing annotations uniformly regardless of content).

### Detection strategy:

1. **Uniform distribution check**: If an annotator's class distribution is suspiciously uniform (equal proportion for all classes), they might be random.

2. **Agreement with consensus**: Compare each annotator's choices against the majority vote. If an annotator consistently disagrees with the majority, they're likely a spammer.

3. **Entropy check**: High entropy (near-uniform distribution) across many examples suggests random behavior.

---

## 📁 Files to create

```
src/main/java/com/nlp/annotation/
├── dto/response/
│   ├── MetricsResponse.java
│   └── SpammerResponse.java
├── service/
│   ├── MetricsService.java
│   └── SpammerDetectionService.java
└── controller/
    └── AdminAdvancedController.java
```

---

## 🔧 Step 10.1 — DTOs

### MetricsResponse.java
```java
package com.nlp.annotation.dto.response;

import lombok.*;
import java.util.Map;

@Data @Builder @AllArgsConstructor
public class MetricsResponse {
    private Long datasetId;
    private String nomDataset;
    private double fleissKappa;
    private String interpretation;
    private int totalExemples;
    private int annotatedExemples;
    private Map<String, Double> classDistribution;
}
```

### SpammerResponse.java
```java
package com.nlp.annotation.dto.response;

import lombok.*;

@Data @Builder @AllArgsConstructor
public class SpammerResponse {
    private Long annotateurId;
    private String nom;
    private String prenom;
    private String username;
    private double agreementWithConsensus; // 0.0 to 1.0
    private String reason;
    private boolean isSuspected;
}
```

---

## 🔧 Step 10.2 — MetricsService

```java
package com.nlp.annotation.service;

import com.nlp.annotation.dto.response.MetricsResponse;
import com.nlp.annotation.model.*;
import com.nlp.annotation.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MetricsService {

    private final DatasetRepository datasetRepository;
    private final AnnotationRepository annotationRepository;

    /**
     * Compute Fleiss' Kappa for a dataset.
     */
    public MetricsResponse computeMetrics(Long datasetId) {
        Dataset dataset = datasetRepository.findById(datasetId)
            .orElseThrow(() -> new RuntimeException("Dataset not found"));

        List<String> classes = dataset.getClassesPossibles().stream()
            .map(ClassePossible::getIntituleClasse)
            .collect(Collectors.toList());

        List<Annotation> allAnnotations = annotationRepository
            .findByExemple_Dataset_Id(datasetId);

        // Group annotations by exemple
        Map<Long, List<Annotation>> byExemple = allAnnotations.stream()
            .collect(Collectors.groupingBy(a -> a.getExemple().getId()));

        // Filter: only exemples with 2+ annotations (need multiple for agreement)
        List<Map.Entry<Long, List<Annotation>>> multiAnnotated = byExemple.entrySet()
            .stream()
            .filter(e -> e.getValue().size() >= 2)
            .collect(Collectors.toList());

        if (multiAnnotated.isEmpty()) {
            return MetricsResponse.builder()
                .datasetId(datasetId)
                .nomDataset(dataset.getNomDataset())
                .fleissKappa(0.0)
                .interpretation("Not enough data (need examples with 2+ annotations)")
                .totalExemples(dataset.getExemples().size())
                .annotatedExemples(0)
                .build();
        }

        // Compute Fleiss' Kappa
        int N = multiAnnotated.size();  // Number of examples
        int k = classes.size();          // Number of classes

        // For each example, count assignments per class
        double[][] matrix = new double[N][k]; // matrix[i][j] = count of class j for example i
        int[] nPerExample = new int[N];        // annotators per example

        for (int i = 0; i < N; i++) {
            List<Annotation> annotations = multiAnnotated.get(i).getValue();
            nPerExample[i] = annotations.size();

            for (Annotation ann : annotations) {
                int classIndex = classes.indexOf(ann.getClasseChoisie());
                if (classIndex >= 0) {
                    matrix[i][classIndex]++;
                }
            }
        }

        // Compute P_i for each example
        double sumPi = 0;
        double totalAssignments = 0;
        double[] classTotal = new double[k];

        for (int i = 0; i < N; i++) {
            int n = nPerExample[i];
            if (n <= 1) continue;

            double pi = 0;
            for (int j = 0; j < k; j++) {
                pi += matrix[i][j] * matrix[i][j];
                classTotal[j] += matrix[i][j];
            }
            pi = (pi - n) / (n * (n - 1));
            sumPi += pi;
            totalAssignments += n;
        }

        double pBar = sumPi / N;  // Mean observed agreement

        // Compute P_e (chance agreement)
        double pBarE = 0;
        for (int j = 0; j < k; j++) {
            double pj = classTotal[j] / totalAssignments;
            pBarE += pj * pj;
        }

        // Fleiss' Kappa
        double kappa;
        if (Math.abs(1 - pBarE) < 1e-10) {
            kappa = 1.0; // Perfect agreement
        } else {
            kappa = (pBar - pBarE) / (1 - pBarE);
        }

        // Class distribution
        Map<String, Double> classDistribution = new HashMap<>();
        for (int j = 0; j < k; j++) {
            classDistribution.put(classes.get(j), 
                totalAssignments > 0 ? classTotal[j] / totalAssignments : 0);
        }

        return MetricsResponse.builder()
            .datasetId(datasetId)
            .nomDataset(dataset.getNomDataset())
            .fleissKappa(Math.round(kappa * 1000.0) / 1000.0) // Round to 3 decimals
            .interpretation(interpretKappa(kappa))
            .totalExemples(dataset.getExemples().size())
            .annotatedExemples(multiAnnotated.size())
            .classDistribution(classDistribution)
            .build();
    }

    private String interpretKappa(double kappa) {
        if (kappa < 0) return "Less than chance agreement";
        if (kappa < 0.21) return "Slight agreement";
        if (kappa < 0.41) return "Fair agreement";
        if (kappa < 0.61) return "Moderate agreement";
        if (kappa < 0.81) return "Substantial agreement";
        return "Almost perfect agreement";
    }
}
```

---

## 🔧 Step 10.3 — SpammerDetectionService

```java
package com.nlp.annotation.service;

import com.nlp.annotation.dto.response.SpammerResponse;
import com.nlp.annotation.model.*;
import com.nlp.annotation.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SpammerDetectionService {

    private final DatasetRepository datasetRepository;
    private final AnnotationRepository annotationRepository;
    private final TacheRepository tacheRepository;

    // Threshold: if agreement with consensus < 50%, flag as spammer
    private static final double SPAMMER_THRESHOLD = 0.5;

    /**
     * Detect potential spammers for a dataset.
     * 
     * Strategy: Compare each annotator's annotations against the majority 
     * vote (consensus). Annotators who frequently disagree with the 
     * consensus are flagged.
     */
    public List<SpammerResponse> detectSpammers(Long datasetId) {
        Dataset dataset = datasetRepository.findById(datasetId)
            .orElseThrow(() -> new RuntimeException("Dataset not found"));

        List<Annotation> allAnnotations = annotationRepository
            .findByExemple_Dataset_Id(datasetId);

        // Group by exemple to find consensus (majority vote)
        Map<Long, List<Annotation>> byExemple = allAnnotations.stream()
            .collect(Collectors.groupingBy(a -> a.getExemple().getId()));

        // Compute majority vote for each example
        Map<Long, String> consensus = new HashMap<>();
        for (var entry : byExemple.entrySet()) {
            // Count votes for each class
            Map<String, Long> votes = entry.getValue().stream()
                .collect(Collectors.groupingBy(
                    Annotation::getClasseChoisie, Collectors.counting()));
            // Majority = most voted class
            consensus.put(entry.getKey(), 
                votes.entrySet().stream()
                    .max(Map.Entry.comparingByValue())
                    .map(Map.Entry::getKey)
                    .orElse(""));
        }

        // Group annotations by annotator
        Map<Long, List<Annotation>> byAnnotateur = allAnnotations.stream()
            .collect(Collectors.groupingBy(a -> a.getAnnotateur().getId()));

        // For each annotator, compute agreement with consensus
        List<SpammerResponse> results = new ArrayList<>();

        for (var entry : byAnnotateur.entrySet()) {
            List<Annotation> annotations = entry.getValue();
            UserAccount annotateur = annotations.get(0).getAnnotateur();

            long agreementCount = annotations.stream()
                .filter(a -> {
                    String majorityVote = consensus.get(a.getExemple().getId());
                    return a.getClasseChoisie().equals(majorityVote);
                })
                .count();

            double agreementRate = (double) agreementCount / annotations.size();
            boolean isSuspected = agreementRate < SPAMMER_THRESHOLD;

            String reason = isSuspected 
                ? String.format("Low agreement with consensus: %.1f%% (threshold: %.1f%%)",
                    agreementRate * 100, SPAMMER_THRESHOLD * 100)
                : "Agreement within acceptable range";

            results.add(SpammerResponse.builder()
                .annotateurId(annotateur.getId())
                .nom(annotateur.getPersonne().getNom())
                .prenom(annotateur.getPersonne().getPrenom())
                .username(annotateur.getUsername())
                .agreementWithConsensus(
                    Math.round(agreementRate * 1000.0) / 1000.0)
                .reason(reason)
                .isSuspected(isSuspected)
                .build());
        }

        // Sort: suspected spammers first
        results.sort((a, b) -> Boolean.compare(b.isSuspected(), a.isSuspected()));
        return results;
    }
}
```

---

## 🔧 Step 10.4 — AdminAdvancedController

```java
package com.nlp.annotation.controller;

import com.nlp.annotation.dto.response.*;
import com.nlp.annotation.service.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/advanced")
@RequiredArgsConstructor
public class AdminAdvancedController {

    private final MetricsService metricsService;
    private final SpammerDetectionService spammerDetectionService;
    private final DatasetService datasetService;

    /**
     * GET /api/admin/advanced/datasets
     * List datasets available for advanced analysis
     */
    @GetMapping("/datasets")
    public ResponseEntity<List<DatasetResponse>> getDatasets() {
        return ResponseEntity.ok(datasetService.getAllDatasets());
    }

    /**
     * GET /api/admin/advanced/datasets/{id}/metrics
     * Compute and return Fleiss' Kappa for a dataset
     * Maps to: UC5-1
     */
    @GetMapping("/datasets/{id}/metrics")
    public ResponseEntity<MetricsResponse> getMetrics(@PathVariable Long id) {
        return ResponseEntity.ok(metricsService.computeMetrics(id));
    }

    /**
     * GET /api/admin/advanced/datasets/{id}/spammers
     * Detect potential spammers for a dataset
     * Maps to: UC5-2
     */
    @GetMapping("/datasets/{id}/spammers")
    public ResponseEntity<List<SpammerResponse>> getSpammers(@PathVariable Long id) {
        return ResponseEntity.ok(spammerDetectionService.detectSpammers(id));
    }
}
```

---

## ✅ How to verify

Test metrics after creating some annotations:
```bash
curl http://localhost:8080/api/admin/advanced/datasets/1/metrics \
  -H "Authorization: Bearer <admin-token>"
```

Test spammer detection:
```bash
curl http://localhost:8080/api/admin/advanced/datasets/1/spammers \
  -H "Authorization: Bearer <admin-token>"
```

---

## 📝 Files created in this step

| File | Status |
|------|--------|
| `MetricsResponse.java` | ✅ |
| `SpammerResponse.java` | ✅ |
| `MetricsService.java` | ✅ |
| `SpammerDetectionService.java` | ✅ |
| `AdminAdvancedController.java` | ✅ |

**Next step**: [11-export-service.md](./11-export-service.md) — Export annotations as CSV/JSON
