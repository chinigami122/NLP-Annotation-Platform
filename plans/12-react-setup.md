# Step 12 — React Frontend Setup (Vite + Auth)

## 🎯 Goal
Create the React project with Vite, set up routing, Axios with JWT interceptor, and the authentication context. Build the login page as the first working UI.

---

## 📖 Why Vite?

| Feature | Create React App (old) | Vite (modern) |
|---------|----------------------|---------------|
| Dev server startup | 10-30 seconds | < 1 second |
| Hot Module Replacement | Slow (rebuilds all) | Instant (updates only changed module) |
| Build tool | Webpack | Rollup (smaller bundles) |
| Config | Complex | Minimal |

---

## 🔧 Step 12.1 — Create React project

```bash
# Navigate to project root
cd "c:\Users\bouzi\Desktop\school practice\Academique Projects\Spring\Plateforme d'Annotation NLP"

# Create React project with Vite
npx -y create-vite@latest nlp-annotation-frontend -- --template react

# Install dependencies
cd nlp-annotation-frontend
npm install

# Install additional packages
npm install react-router-dom axios react-icons
```

### Why each package?

| Package | Purpose |
|---------|---------|
| `react-router-dom` | Client-side routing (page navigation without reload) |
| `axios` | HTTP client with interceptor support (for JWT refresh) |
| `react-icons` | Icon library (FontAwesome, Material icons, etc.) |

---

## 🔧 Step 12.2 — Project structure

Clean the default Vite files and organize:

```
src/
├── main.jsx              ← Entry point
├── App.jsx               ← Router setup
├── api/
│   └── axiosInstance.js  ← Axios with JWT interceptor
├── context/
│   └── AuthContext.jsx   ← Global auth state
├── components/
│   ├── layout/
│   │   ├── Sidebar.jsx
│   │   ├── Navbar.jsx
│   │   ├── AdminLayout.jsx
│   │   └── AnnotateurLayout.jsx
│   └── common/
│       ├── ProtectedRoute.jsx
│       └── LoadingSpinner.jsx
├── pages/
│   └── LoginPage.jsx
├── services/
│   └── authService.js
└── styles/
    └── index.css
```

---

## 🔧 Step 12.3 — Axios Instance with JWT Auto-Refresh

**This is the most important frontend file.** It handles:
1. Adding the JWT token to every request
2. Automatically refreshing expired tokens
3. Retrying failed requests after token refresh

```javascript
// src/api/axiosInstance.js
import axios from 'axios';

const API_BASE_URL = 'http://localhost:8080/api';

const api = axios.create({
  baseURL: API_BASE_URL,
  headers: {
    'Content-Type': 'application/json',
  },
});

// Flag to prevent multiple simultaneous refresh calls
let isRefreshing = false;
let failedQueue = [];

const processQueue = (error, token = null) => {
  failedQueue.forEach(prom => {
    if (error) {
      prom.reject(error);
    } else {
      prom.resolve(token);
    }
  });
  failedQueue = [];
};

// REQUEST INTERCEPTOR: Add JWT token to every request
api.interceptors.request.use(
  (config) => {
    const accessToken = localStorage.getItem('accessToken');
    if (accessToken) {
      config.headers.Authorization = `Bearer ${accessToken}`;
    }
    return config;
  },
  (error) => Promise.reject(error)
);

// RESPONSE INTERCEPTOR: Handle 401 → auto-refresh token
api.interceptors.response.use(
  (response) => response, // Success → pass through
  async (error) => {
    const originalRequest = error.config;

    // If 401 and not already retrying and not the refresh endpoint itself
    if (error.response?.status === 401 
        && !originalRequest._retry 
        && !originalRequest.url.includes('/auth/refresh')
        && !originalRequest.url.includes('/auth/login')) {
      
      if (isRefreshing) {
        // Another refresh is in progress → queue this request
        return new Promise((resolve, reject) => {
          failedQueue.push({ resolve, reject });
        }).then(token => {
          originalRequest.headers.Authorization = `Bearer ${token}`;
          return api(originalRequest);
        });
      }

      originalRequest._retry = true;
      isRefreshing = true;

      try {
        const refreshToken = localStorage.getItem('refreshToken');
        
        if (!refreshToken) {
          throw new Error('No refresh token available');
        }

        // Call refresh endpoint (uses plain axios, not our intercepted instance)
        const response = await axios.post(`${API_BASE_URL}/auth/refresh`, {
          refreshToken: refreshToken,
        });

        const { accessToken, refreshToken: newRefreshToken } = response.data;

        // Store new tokens
        localStorage.setItem('accessToken', accessToken);
        localStorage.setItem('refreshToken', newRefreshToken);

        // Retry all queued requests with new token
        processQueue(null, accessToken);

        // Retry the original request
        originalRequest.headers.Authorization = `Bearer ${accessToken}`;
        return api(originalRequest);

      } catch (refreshError) {
        // Refresh failed → clear tokens → redirect to login
        processQueue(refreshError, null);
        localStorage.removeItem('accessToken');
        localStorage.removeItem('refreshToken');
        localStorage.removeItem('user');
        window.location.href = '/login';
        return Promise.reject(refreshError);
      } finally {
        isRefreshing = false;
      }
    }

    return Promise.reject(error);
  }
);

export default api;
```

### How the auto-refresh works:

```
Request → 401 (token expired)
  │
  ├─ Is another refresh in progress?
  │   ├─ YES → Queue this request, wait
  │   └─ NO  → Start refresh:
  │            1. POST /api/auth/refresh {refreshToken}
  │            2. Store new tokens
  │            3. Retry original request + all queued requests
  │
  └─ Refresh failed? → Clear all tokens → Redirect to /login
```

---

## 🔧 Step 12.4 — AuthContext

```jsx
// src/context/AuthContext.jsx
import { createContext, useContext, useState, useEffect } from 'react';
import api from '../api/axiosInstance';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(true);

  // On mount: check if tokens exist in localStorage
  useEffect(() => {
    const storedUser = localStorage.getItem('user');
    if (storedUser) {
      setUser(JSON.parse(storedUser));
    }
    setLoading(false);
  }, []);

  const login = async (username, password) => {
    const response = await api.post('/auth/login', { username, password });
    const data = response.data;

    // Store tokens
    localStorage.setItem('accessToken', data.accessToken);
    localStorage.setItem('refreshToken', data.refreshToken);

    // Store user info
    const userData = {
      username: data.username,
      role: data.role,
      nom: data.nom,
      prenom: data.prenom,
    };
    localStorage.setItem('user', JSON.stringify(userData));
    setUser(userData);

    return userData;
  };

  const logout = async () => {
    try {
      const refreshToken = localStorage.getItem('refreshToken');
      if (refreshToken) {
        await api.post('/auth/logout', { refreshToken });
      }
    } catch (e) {
      // Ignore logout errors
    } finally {
      localStorage.removeItem('accessToken');
      localStorage.removeItem('refreshToken');
      localStorage.removeItem('user');
      setUser(null);
    }
  };

  const isAuthenticated = !!user;
  const isAdmin = user?.role === 'ROLE_ADMIN';
  const isAnnotateur = user?.role === 'ROLE_USER';

  return (
    <AuthContext.Provider value={{
      user, login, logout, loading,
      isAuthenticated, isAdmin, isAnnotateur
    }}>
      {children}
    </AuthContext.Provider>
  );
}

export const useAuth = () => useContext(AuthContext);
```

---

## 🔧 Step 12.5 — ProtectedRoute

```jsx
// src/components/common/ProtectedRoute.jsx
import { Navigate } from 'react-router-dom';
import { useAuth } from '../../context/AuthContext';

export default function ProtectedRoute({ children, role }) {
  const { isAuthenticated, user, loading } = useAuth();

  if (loading) return <div>Loading...</div>;

  if (!isAuthenticated) {
    return <Navigate to="/login" replace />;
  }

  if (role && user.role !== role) {
    return <Navigate to="/login" replace />;
  }

  return children;
}
```

---

## 🔧 Step 12.6 — App.jsx (Router)

```jsx
// src/App.jsx
import { BrowserRouter, Routes, Route, Navigate } from 'react-router-dom';
import { AuthProvider } from './context/AuthContext';
import ProtectedRoute from './components/common/ProtectedRoute';
import LoginPage from './pages/LoginPage';

// These will be created in steps 13-14:
// import AdminLayout from './components/layout/AdminLayout';
// import AnnotateurLayout from './components/layout/AnnotateurLayout';
// ... all page imports

function App() {
  return (
    <AuthProvider>
      <BrowserRouter>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/" element={<Navigate to="/login" />} />
          
          {/* Admin routes (Step 13) */}
          {/* <Route path="/admin/*" element={...} /> */}

          {/* Annotateur routes (Step 14) */}
          {/* <Route path="/annotateur/*" element={...} /> */}
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  );
}

export default App;
```

---

## 🔧 Step 12.7 — LoginPage

```jsx
// src/pages/LoginPage.jsx
import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';

export default function LoginPage() {
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  const { login } = useAuth();
  const navigate = useNavigate();

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');
    setLoading(true);

    try {
      const user = await login(username, password);
      
      // Redirect based on role
      if (user.role === 'ROLE_ADMIN') {
        navigate('/admin/datasets');
      } else {
        navigate('/annotateur/taches');
      }
    } catch (err) {
      setError('Invalid username or password');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="login-container">
      <div className="login-card">
        <h1>NLP Annotation Platform</h1>
        <p>Sign in to your account</p>
        
        {error && <div className="alert alert-error">{error}</div>}
        
        <form onSubmit={handleSubmit}>
          <div className="form-group">
            <label htmlFor="username">Username</label>
            <input
              id="username"
              type="text"
              value={username}
              onChange={(e) => setUsername(e.target.value)}
              required
            />
          </div>
          
          <div className="form-group">
            <label htmlFor="password">Password</label>
            <input
              id="password"
              type="password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              required
            />
          </div>
          
          <button type="submit" disabled={loading}>
            {loading ? 'Signing in...' : 'Sign In'}
          </button>
        </form>
      </div>
    </div>
  );
}
```

---

## 🔧 Step 12.8 — vite.config.js

```javascript
import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    // Proxy API calls to Spring Boot during development (optional alternative to CORS)
    // proxy: {
    //   '/api': 'http://localhost:8080'
    // }
  },
});
```

---

## ✅ How to verify

```bash
cd nlp-annotation-frontend
npm run dev
```

1. Open `http://localhost:5173`
2. See login form
3. Enter `admin` / `admin` → redirects to `/admin/datasets`
4. Enter `user` / `user` → redirects to `/annotateur/taches`
5. Wrong password → error message appears

Check browser DevTools > Network tab to see JWT tokens in the login response.

---

## 📝 Files created

| File | Status |
|------|--------|
| `axiosInstance.js` | ✅ JWT interceptor with auto-refresh |
| `AuthContext.jsx` | ✅ Global auth state |
| `ProtectedRoute.jsx` | ✅ Route guard |
| `App.jsx` | ✅ Router setup |
| `LoginPage.jsx` | ✅ Login form |
| `vite.config.js` | ✅ Dev server config |

**Next step**: [13-react-admin-pages.md](./13-react-admin-pages.md) — Admin UI pages
