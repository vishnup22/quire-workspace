# Quire

Real-time collaborative document workspace (Notion-style) built to demonstrate CRDT editing, tree hierarchies, and an event-driven Spring Boot backend.

**Stack:** React + Tiptap + Yjs · Spring Boot 3 · PostgreSQL closure table · Redis Pub/Sub · JWT auth

## Why it stands out on a resume

- **Yjs CRDTs** over WebSockets with live cursors/presence — conflict-free multi-user editing
- **Closure table** document tree — efficient subtree queries and safe drag-and-drop moves
- **Redis Pub/Sub** fan-out so WebSocket nodes stay consistent horizontally
- Clean split: REST for metadata/hydration, binary WS for realtime deltas + snapshot persistence

## Architecture

```text
Browser (Tiptap + Y.Doc)
   │ REST (tree, auth, hydrate)
   │ WS  (updates, awareness, persist)
   ▼
Spring Boot
   ├─ JPA / Postgres (users, workspaces, documents, document_closure)
   └─ Redis Pub/Sub (quire:doc:{id}) ──► other app instances
```

### Realtime protocol (custom, Yjs-friendly)

| Byte | Direction | Meaning |
|------|-----------|---------|
| 1 | server → client | Full Yjs snapshot |
| 2 | both | Yjs update (relayed) |
| 3 | both | Awareness / cursors |
| 4 | client → server | Persist full state to Postgres |

## Project layout

```text
/
  docker-compose.yml     # Postgres 16 + Redis 7
  backend/               # Spring Boot API + WebSocket hub
  frontend/              # Vite + React + TypeScript
```

## Prerequisites

- Java 17+, Maven 3.9+
- Node 20+
- Docker Desktop (for Postgres + Redis)

## Run locally

```bash
# 1. Infrastructure
docker compose up -d

# 2. Backend
cd backend
mvn spring-boot:run

# 3. Frontend (new terminal)
cd frontend
npm install
npm run dev
```

Open http://localhost:5173

### Demo accounts (seeded on first boot)

| Email | Password | Role |
|-------|----------|------|
| ada@quire.dev | password123 | Owner |
| alan@quire.dev | password123 | Editor |

Sign in as Ada and Alan in two browsers (or normal + incognito) on the same page to see live cursors.

## API surface (high level)

- `POST /api/auth/register|login`
- `GET/POST /api/workspaces`
- `GET /api/workspaces/{id}/tree`
- `POST/PATCH/DELETE /api/documents`
- `POST /api/documents/{id}/move`
- `GET /api/documents/{id}` (includes base64 Yjs snapshot)
- `WS /ws/docs?documentId=&token=`

## Interview talking points

1. **Why CRDTs (Yjs) instead of OT?** Merges commute; clients can edit offline-ish and converge without a central transform server.
2. **Why a closure table?** `ancestor/descendant/depth` makes “move subtree” and “load tree” explicit SQL operations instead of recursive CTEs on every request.
3. **Why Redis with WebSockets?** Sticky sessions alone do not scale broadcasts; pub/sub bridges instances.
4. **Optimistic UI on the tree** keeps DnD snappy; server closure updates remain the source of truth after move.

## Out of scope (v1)

Comments, full-text search, templates, OAuth, file uploads, Linear-style boards.
