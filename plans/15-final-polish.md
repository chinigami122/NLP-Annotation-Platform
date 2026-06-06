# Step 15 — Final Polish: CSS, Error Handling, Testing

## 🎯 Goal
Add professional CSS styling, global error handling, and run final end-to-end tests.

---

## 🔧 Step 15.1 — Global CSS Design System

Create a comprehensive CSS file with design tokens and component styles:

```css
/* src/styles/index.css */

/* ==========================================
   DESIGN TOKENS (CSS Custom Properties)
   ========================================== */
:root {
  /* Colors */
  --color-primary: #3b82f6;
  --color-primary-dark: #2563eb;
  --color-secondary: #64748b;
  --color-success: #10b981;
  --color-danger: #ef4444;
  --color-warning: #f59e0b;
  
  /* Dark theme */
  --bg-primary: #0f172a;
  --bg-secondary: #1e293b;
  --bg-card: #1e293b;
  --bg-input: #334155;
  --text-primary: #f1f5f9;
  --text-secondary: #94a3b8;
  --border-color: #334155;
  
  /* Spacing */
  --spacing-xs: 0.25rem;
  --spacing-sm: 0.5rem;
  --spacing-md: 1rem;
  --spacing-lg: 1.5rem;
  --spacing-xl: 2rem;
  
  /* Border radius */
  --radius-sm: 0.375rem;
  --radius-md: 0.5rem;
  --radius-lg: 0.75rem;
  
  /* Shadows */
  --shadow-sm: 0 1px 2px rgba(0,0,0,0.3);
  --shadow-md: 0 4px 6px rgba(0,0,0,0.3);
  --shadow-lg: 0 10px 15px rgba(0,0,0,0.3);
  
  /* Typography */
  --font-family: 'Inter', -apple-system, sans-serif;
  --font-size-sm: 0.875rem;
  --font-size-md: 1rem;
  --font-size-lg: 1.25rem;
  --font-size-xl: 1.5rem;
  --font-size-2xl: 2rem;
  
  /* Transitions */
  --transition-fast: 150ms ease;
  --transition-normal: 250ms ease;
}

/* Import Google Font */
@import url('https://fonts.googleapis.com/css2?family=Inter:wght@300;400;500;600;700&display=swap');

/* ==========================================
   GLOBAL RESET & BASE
   ========================================== */
* { margin: 0; padding: 0; box-sizing: border-box; }

body {
  font-family: var(--font-family);
  background: var(--bg-primary);
  color: var(--text-primary);
  line-height: 1.6;
}

/* ==========================================
   LAYOUT
   ========================================== */
.app-layout {
  display: flex;
  min-height: 100vh;
}

.sidebar {
  width: 260px;
  background: var(--bg-secondary);
  border-right: 1px solid var(--border-color);
  display: flex;
  flex-direction: column;
  position: fixed;
  height: 100vh;
}

.main-content {
  margin-left: 260px;
  flex: 1;
  padding: var(--spacing-xl);
  min-height: 100vh;
}

/* Sidebar navigation links */
.sidebar nav a {
  display: block;
  padding: var(--spacing-md) var(--spacing-lg);
  color: var(--text-secondary);
  text-decoration: none;
  transition: all var(--transition-fast);
}

.sidebar nav a:hover,
.sidebar nav a.active {
  background: rgba(59, 130, 246, 0.1);
  color: var(--color-primary);
  border-left: 3px solid var(--color-primary);
}

/* ==========================================
   COMPONENTS
   ========================================== */

/* Cards */
.card {
  background: var(--bg-card);
  border: 1px solid var(--border-color);
  border-radius: var(--radius-lg);
  padding: var(--spacing-lg);
  box-shadow: var(--shadow-md);
}

/* Tables */
.data-table {
  width: 100%;
  border-collapse: collapse;
  background: var(--bg-card);
  border-radius: var(--radius-lg);
  overflow: hidden;
}

.data-table th {
  background: rgba(59, 130, 246, 0.1);
  padding: var(--spacing-md);
  text-align: left;
  font-weight: 600;
  color: var(--color-primary);
}

.data-table td {
  padding: var(--spacing-md);
  border-bottom: 1px solid var(--border-color);
}

.data-table tr:hover td {
  background: rgba(255,255,255,0.02);
}

/* Buttons */
.btn {
  padding: var(--spacing-sm) var(--spacing-lg);
  border: none;
  border-radius: var(--radius-md);
  font-size: var(--font-size-sm);
  font-weight: 500;
  cursor: pointer;
  transition: all var(--transition-fast);
}

.btn-primary { background: var(--color-primary); color: white; }
.btn-primary:hover { background: var(--color-primary-dark); transform: translateY(-1px); }
.btn-success { background: var(--color-success); color: white; }
.btn-danger { background: var(--color-danger); color: white; }

/* Progress bar */
.progress-bar {
  background: var(--bg-input);
  border-radius: 9999px;
  height: 24px;
  position: relative;
  overflow: hidden;
}

.progress-fill {
  height: 100%;
  background: linear-gradient(90deg, var(--color-primary), var(--color-success));
  border-radius: 9999px;
  transition: width 0.5s ease;
}

/* Forms */
.form-group {
  margin-bottom: var(--spacing-lg);
}

.form-group label {
  display: block;
  margin-bottom: var(--spacing-xs);
  font-weight: 500;
  color: var(--text-secondary);
}

.form-group input,
.form-group textarea,
.form-group select {
  width: 100%;
  padding: var(--spacing-sm) var(--spacing-md);
  background: var(--bg-input);
  border: 1px solid var(--border-color);
  border-radius: var(--radius-md);
  color: var(--text-primary);
  font-size: var(--font-size-md);
  transition: border-color var(--transition-fast);
}

.form-group input:focus {
  outline: none;
  border-color: var(--color-primary);
  box-shadow: 0 0 0 3px rgba(59, 130, 246, 0.2);
}

/* Annotation workspace */
.annotation-workspace {
  max-width: 800px;
  margin: 0 auto;
}

.texte-block {
  margin-bottom: var(--spacing-lg);
}

.texte-label {
  font-weight: 600;
  color: var(--color-primary);
  margin-bottom: var(--spacing-xs);
  display: block;
}

.texte-content {
  background: var(--bg-input);
  padding: var(--spacing-lg);
  border-radius: var(--radius-md);
  border-left: 4px solid var(--color-primary);
  font-size: var(--font-size-lg);
  line-height: 1.8;
}

.class-buttons {
  display: flex;
  gap: var(--spacing-md);
  flex-wrap: wrap;
}

.class-btn {
  padding: var(--spacing-md) var(--spacing-xl);
  border: 2px solid var(--border-color);
  border-radius: var(--radius-lg);
  background: var(--bg-input);
  color: var(--text-primary);
  cursor: pointer;
  transition: all var(--transition-fast);
  font-size: var(--font-size-md);
}

.class-btn:hover {
  border-color: var(--color-primary);
}

.class-btn.selected {
  background: var(--color-primary);
  border-color: var(--color-primary);
  color: white;
  transform: scale(1.05);
}

/* Login page */
.login-container {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 100vh;
  background: linear-gradient(135deg, #0f172a, #1e293b);
}

.login-card {
  background: var(--bg-card);
  padding: var(--spacing-xl);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-lg);
  width: 100%;
  max-width: 420px;
  border: 1px solid var(--border-color);
}

/* Alerts */
.alert { padding: var(--spacing-md); border-radius: var(--radius-md); margin-bottom: var(--spacing-md); }
.alert-error { background: rgba(239, 68, 68, 0.1); border: 1px solid var(--color-danger); color: var(--color-danger); }
.alert-success { background: rgba(16, 185, 129, 0.1); border: 1px solid var(--color-success); color: var(--color-success); }
```

---

## 🔧 Step 15.2 — Error Handling Checklist

Add to `GlobalExceptionHandler.java` if not already done:

- ✅ `MethodArgumentNotValidException` → 400 (validation errors)
- ✅ `ResourceNotFoundException` → 404
- ✅ `TokenRefreshException` → 403
- ✅ `BadCredentialsException` → 401
- ✅ `FileImportException` → 400
- ✅ `MaxUploadSizeExceededException` → 413 (file too large)
- ✅ General `Exception` → 500 (catch-all)

---

## 🔧 Step 15.3 — End-to-End Testing Checklist

### Backend Tests (Postman / curl)

| # | Test | Expected | ✅ |
|---|------|----------|---|
| 1 | POST `/api/auth/login` (valid) | 200 + tokens | |
| 2 | POST `/api/auth/login` (invalid) | 401 | |
| 3 | POST `/api/auth/refresh` | 200 + new tokens | |
| 4 | POST `/api/auth/logout` | 200 | |
| 5 | GET `/api/admin/datasets` (no token) | 401 | |
| 6 | GET `/api/admin/datasets` (user token) | 403 | |
| 7 | GET `/api/admin/datasets` (admin token) | 200 | |
| 8 | POST `/api/admin/datasets` (CSV upload) | 201 | |
| 9 | GET `/api/admin/datasets/1` | 200 + details | |
| 10 | POST `/api/admin/datasets/1/assign` | 200 | |
| 11 | POST `/api/admin/annotateurs` | 201 + password | |
| 12 | PUT `/api/admin/annotateurs/1` | 200 | |
| 13 | DELETE `/api/admin/annotateurs/1` (soft) | 200 | |
| 14 | GET `/api/annotateur/taches` | 200 + tasks | |
| 15 | POST `/api/annotateur/taches/1/annotate` | 200 + nextId | |
| 16 | GET `/api/admin/advanced/datasets/1/metrics` | 200 + kappa | |
| 17 | GET `/api/admin/advanced/datasets/1/spammers` | 200 + list | |
| 18 | GET `/api/admin/datasets/1/export?format=csv` | File download | |

### Frontend Tests (Browser)

| # | Test | Expected | ✅ |
|---|------|----------|---|
| 1 | Login as admin | Redirect to /admin/datasets | |
| 2 | Login as user | Redirect to /annotateur/taches | |
| 3 | Wrong password | Error message shown | |
| 4 | Navigate admin sidebar | All pages load | |
| 5 | Create dataset (CSV upload) | Success, appears in list | |
| 6 | View dataset details | Info + exemples table shown | |
| 7 | Assign annotators | Modal works, confirmation | |
| 8 | Create annotator | Password shown in modal | |
| 9 | Delete annotator | Soft delete, disappears from list | |
| 10 | Annotator sees tasks | Table with progress bars | |
| 11 | Annotation workspace | Texts displayed, class buttons work | |
| 12 | Submit annotation | Auto-navigates to next | |
| 13 | Complete all annotations | "All done!" message | |
| 14 | Token expiry | Auto-refreshes, no login needed | |
| 15 | Export CSV/JSON | File downloads | |
| 16 | View metrics | Kappa value displayed | |
| 17 | View spammers | List with flags | |

---

## 🎉 You're done!

Congratulations! You've built a complete NLP Annotation Platform with:

- ✅ **Backend**: Spring Boot REST API with 20+ endpoints
- ✅ **Security**: JWT with access/refresh token rotation
- ✅ **Database**: MariaDB with 9 entities, auto-generated by JPA
- ✅ **Frontend**: React SPA with role-based routing
- ✅ **Features**: Dataset CRUD, annotator management, annotation workflow, metrics, spammer detection, export
- ✅ **Architecture**: Clean separation of concerns (Controller → Service → Repository → Entity)
