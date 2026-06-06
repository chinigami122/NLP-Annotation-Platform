# Step 14 — React Annotator Pages (UC6, UC7)

## 🎯 Goal
Build the annotator-facing React pages: task list and the annotation workspace with dynamic text display and class selection.

---

## 🔧 AnnotateurLayout

```jsx
// src/components/layout/AnnotateurLayout.jsx
import { Outlet, NavLink, useNavigate } from 'react-router-dom';
import { useAuth } from '../../context/AuthContext';

export default function AnnotateurLayout() {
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
          <p>Annotateur</p>
        </div>
        <nav>
          <NavLink to="/annotateur/taches">📋 Mes Tâches</NavLink>
        </nav>
        <div className="sidebar-footer">
          <p>{user?.prenom} {user?.nom}</p>
          <button onClick={handleLogout}>Logout</button>
        </div>
      </aside>
      <main className="main-content">
        <Outlet />
      </main>
    </div>
  );
}
```

---

## 🔧 Service Layer

```javascript
// src/services/tacheService.js
import api from '../api/axiosInstance';

export const tacheService = {
  getMyTaches: () => api.get('/annotateur/taches'),
  getFirstExemple: (tacheId) => api.get(`/annotateur/taches/${tacheId}/first`),
  getExemple: (tacheId, exempleId) => 
    api.get(`/annotateur/taches/${tacheId}/exemples/${exempleId}`),
  annotate: (tacheId, data) => 
    api.post(`/annotateur/taches/${tacheId}/annotate`, data),
};
```

---

## 🔧 TachesPage (UC6)

```jsx
// src/pages/annotateur/TachesPage.jsx
import { useState, useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import { tacheService } from '../../services/tacheService';

export default function TachesPage() {
  const [taches, setTaches] = useState([]);
  const [loading, setLoading] = useState(true);
  const navigate = useNavigate();

  useEffect(() => {
    loadTaches();
  }, []);

  const loadTaches = async () => {
    try {
      const response = await tacheService.getMyTaches();
      setTaches(response.data);
    } catch (error) {
      console.error('Failed to load tasks', error);
    } finally {
      setLoading(false);
    }
  };

  if (loading) return <div className="loading">Loading tasks...</div>;

  return (
    <div className="page-container">
      <h1>Mes Tâches</h1>
      <p>Votre avancement dans vos tâches d'annotation</p>

      {taches.length === 0 ? (
        <div className="empty-state">
          <p>Aucune tâche assignée pour le moment.</p>
        </div>
      ) : (
        <table className="data-table">
          <thead>
            <tr>
              <th>Id</th>
              <th>Dataset</th>
              <th>Date Limite</th>
              <th>Avancement</th>
              <th>Taille</th>
              <th>Actions</th>
            </tr>
          </thead>
          <tbody>
            {taches.map(tache => (
              <tr key={tache.id}>
                <td>{tache.id}</td>
                <td>{tache.nomDataset}</td>
                <td>{tache.dateLimite ? new Date(tache.dateLimite).toLocaleDateString() : '—'}</td>
                <td>
                  <div className="progress-bar">
                    <div 
                      className="progress-fill"
                      style={{ width: `${tache.pourcentageAvancement}%` }}
                    />
                    <span>{Math.round(tache.pourcentageAvancement)}%</span>
                  </div>
                </td>
                <td>{tache.taille}</td>
                <td>
                  <button 
                    className="btn btn-primary"
                    onClick={() => navigate(`/annotateur/taches/${tache.id}/work`)}
                  >
                    Travailler
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </div>
  );
}
```

---

## 🔧 TravaillerTachePage (UC7) — The Core Annotation Workspace

This is the most interactive page. It dynamically displays texts based on the `Exemple.textes` list.

```jsx
// src/pages/annotateur/TravaillerTachePage.jsx
import { useState, useEffect } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { tacheService } from '../../services/tacheService';

export default function TravaillerTachePage() {
  const { tacheId } = useParams();
  const navigate = useNavigate();
  const [exemple, setExemple] = useState(null);
  const [selectedClass, setSelectedClass] = useState(null);
  const [loading, setLoading] = useState(true);
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => {
    loadFirstExemple();
  }, [tacheId]);

  const loadFirstExemple = async () => {
    try {
      const response = await tacheService.getFirstExemple(tacheId);
      setExemple(response.data);
      setSelectedClass(response.data.currentAnnotation || null);
    } catch (error) {
      console.error('Failed to load example', error);
    } finally {
      setLoading(false);
    }
  };

  const loadExemple = async (exempleId) => {
    setLoading(true);
    try {
      const response = await tacheService.getExemple(tacheId, exempleId);
      setExemple(response.data);
      setSelectedClass(response.data.currentAnnotation || null);
    } catch (error) {
      console.error('Failed to load example', error);
    } finally {
      setLoading(false);
    }
  };

  const handleSubmit = async () => {
    if (!selectedClass) return;
    setSubmitting(true);

    try {
      const response = await tacheService.annotate(tacheId, {
        exempleId: exemple.exempleId,
        classeChoisie: selectedClass,
      });

      // Auto-navigate to next unannotated example
      if (response.data.nextExempleId) {
        loadExemple(response.data.nextExempleId);
      } else {
        // All done!
        alert('🎉 All examples have been annotated!');
        navigate('/annotateur/taches');
      }
    } catch (error) {
      console.error('Failed to save annotation', error);
    } finally {
      setSubmitting(false);
    }
  };

  if (loading) return <div className="loading">Loading...</div>;
  if (!exemple) return <div>No examples found</div>;

  return (
    <div className="annotation-workspace">
      {/* Header with progress */}
      <div className="workspace-header">
        <h2>Annotation Workspace</h2>
        <span className="progress-badge">
          {exemple.currentIndex} / {exemple.totalExemples}
        </span>
      </div>

      {/* Example display */}
      <div className="exemple-card">
        <div className="exemple-id">Exemple #{exemple.exempleId}</div>

        {/* Dynamic text display — adapts to number of texts */}
        <div className="textes-container">
          {exemple.textes.map((texte, index) => (
            <div key={index} className="texte-block">
              <label className="texte-label">
                {exemple.textes.length === 1 
                  ? 'Texte' 
                  : `Texte ${index + 1}`}
              </label>
              <div className="texte-content">
                {texte}
              </div>
            </div>
          ))}
        </div>
      </div>

      {/* Class selection */}
      <div className="class-selection">
        <h3>Choisir une classe :</h3>
        <div className="class-buttons">
          {exemple.classesPossibles.map(classe => (
            <button
              key={classe}
              className={`class-btn ${selectedClass === classe ? 'selected' : ''}`}
              onClick={() => setSelectedClass(classe)}
            >
              {classe}
            </button>
          ))}
        </div>
      </div>

      {/* Navigation + Submit */}
      <div className="workspace-actions">
        <button
          className="btn btn-secondary"
          disabled={!exemple.previousExempleId}
          onClick={() => loadExemple(exemple.previousExempleId)}
        >
          ← Précédent
        </button>

        <button
          className="btn btn-success"
          disabled={!selectedClass || submitting}
          onClick={handleSubmit}
        >
          {submitting ? 'Saving...' : 'Valider'}
        </button>

        <button
          className="btn btn-secondary"
          disabled={!exemple.nextExempleId}
          onClick={() => loadExemple(exemple.nextExempleId)}
        >
          Suivant →
        </button>
      </div>
    </div>
  );
}
```

### Dynamic text display behavior:

```
Sentiment Analysis (1 text):
┌──────────────────────────────┐
│ Texte:                       │
│ ┌──────────────────────────┐ │
│ │ I love this movie        │ │
│ └──────────────────────────┘ │
└──────────────────────────────┘

NLI / Similarity (2 texts):
┌──────────────────────────────┐
│ Texte 1:                     │
│ ┌──────────────────────────┐ │
│ │ The cat sits on the mat  │ │
│ └──────────────────────────┘ │
│                              │
│ Texte 2:                     │
│ ┌──────────────────────────┐ │
│ │ A feline is resting      │ │
│ └──────────────────────────┘ │
└──────────────────────────────┘
```

---

## 🔧 Update App.jsx

```jsx
import AnnotateurLayout from './components/layout/AnnotateurLayout';
import TachesPage from './pages/annotateur/TachesPage';
import TravaillerTachePage from './pages/annotateur/TravaillerTachePage';

// Add inside <Routes>:
<Route path="/annotateur" element={
  <ProtectedRoute role="ROLE_USER"><AnnotateurLayout /></ProtectedRoute>
}>
  <Route index element={<Navigate to="taches" />} />
  <Route path="taches" element={<TachesPage />} />
  <Route path="taches/:tacheId/work" element={<TravaillerTachePage />} />
</Route>
```

---

## 📝 Files created

| File | Status |
|------|--------|
| `AnnotateurLayout.jsx` | ✅ |
| `tacheService.js` | ✅ |
| `TachesPage.jsx` | ✅ |
| `TravaillerTachePage.jsx` | ✅ |

**Next step**: [15-final-polish.md](./15-final-polish.md) — Error handling, CSS styling, final testing
