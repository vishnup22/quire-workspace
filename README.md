# Quire

Collaborative docs with live cursors — React/Tiptap/Yjs on the client, Spring Boot + Postgres + Redis on the server.

## Run

```bash
docker compose up -d

cd backend && mvn spring-boot:run
cd frontend && npm install && npm run dev
```

UI: http://localhost:5173 · API: http://localhost:8080

Demo accounts (seeded on first boot): `ada@quire.dev` / `alan@quire.dev` — password `password123`. Open the same page in two browsers to try realtime.

## Layout

- `backend/` — REST + WebSocket hub (`/ws/docs`)
- `frontend/` — Vite React app
- `docker-compose.yml` — Postgres + Redis
