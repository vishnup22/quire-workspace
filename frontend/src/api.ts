const API_BASE = import.meta.env.VITE_API_URL ?? ''

export type AuthResponse = {
  token: string
  userId: string
  email: string
  displayName: string
}

export type Workspace = {
  id: string
  name: string
  role: string
  ownerId: string
}

export type TreeNode = {
  id: string
  title: string
  parentId: string | null
  position: number
  children: TreeNode[]
}

export type DocumentDetail = {
  id: string
  workspaceId: string
  title: string
  parentId: string | null
  position: number
  yjsSnapshotBase64: string | null
  updatedAt: string
}

function authHeaders(token?: string | null): HeadersInit {
  const headers: Record<string, string> = { 'Content-Type': 'application/json' }
  if (token) headers.Authorization = `Bearer ${token}`
  return headers
}

async function request<T>(path: string, options: RequestInit = {}, token?: string | null): Promise<T> {
  const res = await fetch(`${API_BASE}${path}`, {
    ...options,
    headers: {
      ...authHeaders(token),
      ...(options.headers ?? {}),
    },
  })
  if (!res.ok) {
    let message = res.statusText
    try {
      const body = await res.json()
      message = body.message ?? message
    } catch {
      /* ignore */
    }
    throw new Error(message)
  }
  if (res.status === 204) return undefined as T
  return res.json()
}

export const api = {
  register: (body: { email: string; password: string; displayName: string }) =>
    request<AuthResponse>('/api/auth/register', { method: 'POST', body: JSON.stringify(body) }),

  login: (body: { email: string; password: string }) =>
    request<AuthResponse>('/api/auth/login', { method: 'POST', body: JSON.stringify(body) }),

  workspaces: (token: string) => request<Workspace[]>('/api/workspaces', {}, token),

  createWorkspace: (token: string, name: string) =>
    request<Workspace>('/api/workspaces', { method: 'POST', body: JSON.stringify({ name }) }, token),

  tree: (token: string, workspaceId: string) =>
    request<TreeNode[]>(`/api/workspaces/${workspaceId}/tree`, {}, token),

  getDocument: (token: string, documentId: string) =>
    request<DocumentDetail>(`/api/documents/${documentId}`, {}, token),

  createDocument: (token: string, body: { workspaceId: string; title: string; parentId?: string | null }) =>
    request<DocumentDetail>('/api/documents', { method: 'POST', body: JSON.stringify(body) }, token),

  updateDocument: (token: string, documentId: string, title: string) =>
    request<DocumentDetail>(`/api/documents/${documentId}`, {
      method: 'PATCH',
      body: JSON.stringify({ title }),
    }, token),

  deleteDocument: (token: string, documentId: string) =>
    request<void>(`/api/documents/${documentId}`, { method: 'DELETE' }, token),

  moveDocument: (token: string, documentId: string, body: { parentId: string | null; position: number }) =>
    request<DocumentDetail>(`/api/documents/${documentId}/move`, {
      method: 'POST',
      body: JSON.stringify(body),
    }, token),
}

export function wsUrl(documentId: string, token: string): string {
  const proto = window.location.protocol === 'https:' ? 'wss' : 'ws'
  const host = import.meta.env.VITE_WS_HOST ?? window.location.host
  // Dev: vite proxies /ws to backend when using same host
  if (!import.meta.env.VITE_WS_HOST) {
    return `${proto}://${window.location.host}/ws/docs?documentId=${documentId}&token=${encodeURIComponent(token)}`
  }
  return `${proto}://${host}/ws/docs?documentId=${documentId}&token=${encodeURIComponent(token)}`
}
