# Free Cloud Deployment Guide (No Credit Card Required)

Architecture:
- **Database (Free Forever):** Neon PostgreSQL (`neon.tech`)
- **Backend (Free Tier):** Render Web Service via Docker (`render.yaml` / `backend/Dockerfile`) — or Koyeb (`koyeb.com`)
- **Frontend (Free Forever):** GitHub Pages (`.github/workflows/deploy-pages.yml`)

---

## Step 1 — Create Free PostgreSQL Database (Neon)
1. Sign up free at **https://neon.tech** (Sign in with GitHub).
2. Create a project named `khmer-card-arena`.
3. Click **Connect** → copy the connection string (`postgresql://neondb_owner:...@.../neondb?sslmode=require`).

*(Render Free Postgres works too, though Neon's free Postgres never expires after 30 days.)*

---

## Step 2 — Deploy Free Spring Boot Backend (Render)
1. Push your repo to GitHub (`git push origin main`).
2. Sign in at **https://dashboard.render.com** with GitHub.
3. Click **New +** → **Blueprint** (or **Web Service** → select repo → Docker runtime, Root Directory `backend`).
   - If using Blueprint (`render.yaml`), Render reads `backend/Dockerfile` automatically on the **Free** plan.
4. Add environment variable **`DATABASE_URL`** = your Neon PostgreSQL connection string from Step 1.
   - `DatabaseUrlSupport` inside `KhmerCardArenaApplication` converts `postgresql://...` / `postgres://...` into JDBC + credentials automatically.
5. Wait ~3–4 minutes for Docker build. Once live, copy your backend URL (e.g. `https://khmer-card-arena-api.onrender.com`) and check `/api/health`.

---

## Step 3 — Connect Frontend on GitHub Pages
1. Open your GitHub repository → **Settings** → **Pages** → Source: **GitHub Actions**.
2. Go to **Settings** → **Secrets and variables** → **Actions** → **Variables** tab → **New repository variable**:
   - Name: `BACKEND_URL`
   - Value: your Render backend URL from Step 2 (e.g. `https://khmer-card-arena-api.onrender.com`, no trailing slash).
3. Go to **Actions** → **Deploy Frontend to GitHub Pages** → **Run workflow** (or push any commit to `main`).
4. Open `https://kimliheng95-smos.github.io/khmer-card-arena/`.

> Note: Render Free tier sleeps after ~15 minutes of inactivity, so the first Login/Register request after idle wakes the server in ~30–50 seconds.
