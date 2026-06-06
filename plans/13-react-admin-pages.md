# Step 13 — React Admin Pages

## 🎯 Goal
Build all admin-facing React pages: datasets list, dataset creation, dataset details, annotator management, and advanced options.

---

## 📖 Page-to-Endpoint Mapping

| Page | Route | API Endpoint | UC |
|------|-------|-------------|-----|
| DatasetsPage | `/admin/datasets` | GET `/api/admin/datasets` | UC3 |
| DatasetCreatePage | `/admin/datasets/create` | POST `/api/admin/datasets` | UC2 |
| DatasetDetailsPage | `/admin/datasets/:id` | GET `/api/admin/datasets/:id` | UC3-1 |
| AnnotateursPage | `/admin/annotateurs` | GET `/api/admin/annotateurs` | UC4 |
| AnnotateurCreatePage | `/admin/annotateurs/create` | POST `/api/admin/annotateurs` | UC4-4 |
| AdvancedOptionsPage | `/admin/advanced` | GET `/api/admin/advanced/datasets` | UC5 |
| MetricsPage | `/admin/advanced/:id/metrics` | GET `/api/admin/advanced/datasets/:id/metrics` | UC5-1 |
| SpammersPage | `/admin/advanced/:id/spammers` | GET `/api/admin/advanced/datasets/:id/spammers` | UC5-2 |

---

## 🔧 Key Component: AdminLayout

```jsx
// src/components/layout/AdminLayout.jsx
import { Outlet, NavLink, useNavigate } from 'react-router-dom';
import { useAuth } from '../../context/AuthContext';

export default function AdminLayout() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();

  const handleLogout = async () => {
    await logout();
    navigate('/login');
  };

  return (
    <div className="app-layout">
      <aside className="sidebar">
        <div className="sidebar-header">
          <h2>NLP Platform</h2>
          <p>Admin Panel</p>
        </div>
        <nav>
          <NavLink to="/admin/datasets">📊 Datasets</NavLink>
          <NavLink to="/admin/annotateurs">👥 Annotateurs</NavLink>
          <NavLink to="/admin/advanced">⚙️ Advanced</NavLink>
        </nav>
        <div className="sidebar-footer">
          <p>{user?.prenom} {user?.nom}</p>
          <button onClick={handleLogout}>Logout</button>
        </div>
      </aside>
      <main className="main-content">
        <Outlet />  {/* Child routes render here */}
      </main>
    </div>
  );
}
```

---

## 🔧 Service Layer (API calls)

```javascript
// src/services/datasetService.js
import api from '../api/axiosInstance';

export const datasetService = {
  getAll: () => api.get('/admin/datasets'),
  getById: (id) => api.get(`/admin/datasets/${id}`),
  create: (formData) => api.post('/admin/datasets', formData, {
    headers: { 'Content-Type': 'multipart/form-data' }
  }),
  delete: (id) => api.delete(`/admin/datasets/${id}`),
  getExemples: (id, page, size) => 
    api.get(`/admin/datasets/${id}/exemples?page=${page}&size=${size}`),
  assignAnnotateurs: (id, data) => 
    api.post(`/admin/datasets/${id}/assign`, data),
  getAnnotateurs: (id) => api.get(`/admin/datasets/${id}/annotateurs`),
  removeAnnotateur: (id, annotateurId) => 
    api.delete(`/admin/datasets/${id}/annotateurs/${annotateurId}`),
  export: (id, format) => 
    api.get(`/admin/datasets/${id}/export?format=${format}`, { responseType: 'blob' }),
};

// src/services/annotateurService.js
import api from '../api/axiosInstance';

export const annotateurService = {
  getAll: () => api.get('/admin/annotateurs'),
  getById: (id) => api.get(`/admin/annotateurs/${id}`),
  create: (data) => api.post('/admin/annotateurs', data),
  update: (id, data) => api.put(`/admin/annotateurs/${id}`, data),
  delete: (id) => api.delete(`/admin/annotateurs/${id}`),
};

// src/services/advancedService.js
import api from '../api/axiosInstance';

export const advancedService = {
  getDatasets: () => api.get('/admin/advanced/datasets'),
  getMetrics: (id) => api.get(`/admin/advanced/datasets/${id}/metrics`),
  getSpammers: (id) => api.get(`/admin/advanced/datasets/${id}/spammers`),
};
```

---

## 🔧 Key Pages (Structure)

### DatasetsPage — Dataset list with progress

```jsx
// src/pages/admin/DatasetsPage.jsx
// Displays a table with: nom, % avancement (progress bar), taille, actions
// Actions: "Détails" (navigate), "Ajouter Annotateurs" (navigate), "Export", "Delete"
// "Créer Dataset" button at top → navigates to /admin/datasets/create
```

### DatasetCreatePage — CSV upload form

```jsx
// src/pages/admin/DatasetCreatePage.jsx  
// Form fields:
// - File upload input (drag & drop zone)
// - "Nom" text input
// - "Classes" text input (placeholder: "N;E;C")
// - "Description" textarea (optional)
// - Annuler / Créer buttons
//
// On submit: creates FormData with file + fields, calls datasetService.create()
```

### DatasetDetailsPage — Details + assign annotators

```jsx
// src/pages/admin/DatasetDetailsPage.jsx
// Shows:
// - Dataset info card (nom, taille, avancement, description, classes)
// - Paginated table of exemples (Id, Texte 1, Texte 2, ...)
// - Section: "Annotateurs Affectés" with table + remove button
// - Button: "Affecter Annotateurs" → opens modal
//
// The AssignAnnotateursModal shows checkbox list of all annotators
// + date limite input → submit calls datasetService.assignAnnotateurs()
```

### AnnotateursPage — CRUD table

```jsx
// src/pages/admin/AnnotateursPage.jsx
// Table: nom, prénom, username, email, active, actions (Modifier, Supprimer)
// "Ajouter" button → navigates to /admin/annotateurs/create
// Delete = soft delete with confirmation dialog
```

### AnnotateurCreatePage — Create form with auto-password

```jsx
// src/pages/admin/AnnotateurCreatePage.jsx
// Form: nom, prénom, login, email (optional), matricule (optional)
// On success: shows modal with the generated password
// "The password will only be shown once. Please save it."
```

### AdvancedOptionsPage — Metrics + Spammer list

```jsx
// src/pages/admin/AdvancedOptionsPage.jsx
// Table: Id, nom dataset, actions (Afficher Métrique, Spammeurs)
// Clicking actions navigates to /admin/advanced/:id/metrics or /spammers
```

### MetricsPage — Fleiss' Kappa display

```jsx
// src/pages/admin/MetricsPage.jsx
// Card showing:
// - Dataset name
// - Fleiss' Kappa value (large number)
// - Interpretation badge (color-coded)
// - Class distribution chart (optional: bar chart)
// - Total annotated examples / total examples
```

### SpammersPage — Spammer detection results

```jsx
// src/pages/admin/SpammersPage.jsx
// Table: nom, prénom, username, agreement rate, suspected (yes/no badge), reason
// Suspected spammers highlighted in red
```

---

## 🔧 Update App.jsx Routes

```jsx
// Add to App.jsx
import AdminLayout from './components/layout/AdminLayout';
import DatasetsPage from './pages/admin/DatasetsPage';
import DatasetCreatePage from './pages/admin/DatasetCreatePage';
import DatasetDetailsPage from './pages/admin/DatasetDetailsPage';
import AnnotateursPage from './pages/admin/AnnotateursPage';
import AnnotateurCreatePage from './pages/admin/AnnotateurCreatePage';
import AdvancedOptionsPage from './pages/admin/AdvancedOptionsPage';
import MetricsPage from './pages/admin/MetricsPage';
import SpammersPage from './pages/admin/SpammersPage';

// Inside <Routes>:
<Route path="/admin" element={
  <ProtectedRoute role="ROLE_ADMIN"><AdminLayout /></ProtectedRoute>
}>
  <Route index element={<Navigate to="datasets" />} />
  <Route path="datasets" element={<DatasetsPage />} />
  <Route path="datasets/create" element={<DatasetCreatePage />} />
  <Route path="datasets/:id" element={<DatasetDetailsPage />} />
  <Route path="annotateurs" element={<AnnotateursPage />} />
  <Route path="annotateurs/create" element={<AnnotateurCreatePage />} />
  <Route path="advanced" element={<AdvancedOptionsPage />} />
  <Route path="advanced/:id/metrics" element={<MetricsPage />} />
  <Route path="advanced/:id/spammers" element={<SpammersPage />} />
</Route>
```

---

## 🎨 Styling Guidelines

Each page should follow these principles:
- **Card-based layout**: Wrap content in cards with shadows
- **Tables**: Zebra striping, hover highlight, responsive
- **Action buttons**: Color-coded (blue=details, green=create, red=delete)
- **Progress bars**: Animated fill with percentage text
- **Forms**: Floating labels, validation error messages below inputs
- **Loading states**: Skeleton loaders while fetching data
- **Empty states**: Friendly message when no data ("No datasets yet. Create one!")

---

## 📝 Files created

| File | Status |
|------|--------|
| `AdminLayout.jsx` | ✅ |
| `datasetService.js` | ✅ |
| `annotateurService.js` | ✅ |
| `advancedService.js` | ✅ |
| `DatasetsPage.jsx` | ✅ |
| `DatasetCreatePage.jsx` | ✅ |
| `DatasetDetailsPage.jsx` | ✅ |
| `AnnotateursPage.jsx` | ✅ |
| `AnnotateurCreatePage.jsx` | ✅ |
| `AdvancedOptionsPage.jsx` | ✅ |
| `MetricsPage.jsx` | ✅ |
| `SpammersPage.jsx` | ✅ |

**Next step**: [14-react-annotateur-pages.md](./14-react-annotateur-pages.md) — Annotator UI pages
