import { useCallback, useEffect, useMemo, useState } from 'react'
import { api, type DocumentDetail, type TreeNode, type Workspace } from '../api'
import { useAuth } from '../auth'
import { DocumentTree } from '../components/DocumentTree'
import { CollaborativeEditor } from '../components/CollaborativeEditor'

function cloneTree(nodes: TreeNode[]): TreeNode[] {
  return nodes.map((n) => ({ ...n, children: cloneTree(n.children) }))
}

function removeNode(nodes: TreeNode[], id: string): TreeNode[] {
  return nodes
    .filter((n) => n.id !== id)
    .map((n) => ({ ...n, children: removeNode(n.children, id) }))
}

function updateTitle(nodes: TreeNode[], id: string, title: string): TreeNode[] {
  return nodes.map((n) =>
    n.id === id ? { ...n, title } : { ...n, children: updateTitle(n.children, id, title) },
  )
}

function findNode(nodes: TreeNode[], id: string): TreeNode | null {
  for (const n of nodes) {
    if (n.id === id) return n
    const c = findNode(n.children, id)
    if (c) return c
  }
  return null
}

export function WorkspacePage() {
  const { auth, logout } = useAuth()
  const token = auth!.token
  const [workspaces, setWorkspaces] = useState<Workspace[]>([])
  const [workspaceId, setWorkspaceId] = useState<string | null>(null)
  const [tree, setTree] = useState<TreeNode[]>([])
  const [selectedId, setSelectedId] = useState<string | null>(null)
  const [doc, setDoc] = useState<DocumentDetail | null>(null)
  const [error, setError] = useState('')
  const [newWsName, setNewWsName] = useState('')

  const role = workspaces.find((w) => w.id === workspaceId)?.role
  const readOnly = role === 'VIEWER'

  const refreshWorkspaces = useCallback(async () => {
    const list = await api.workspaces(token)
    setWorkspaces(list)
    if (!workspaceId && list[0]) setWorkspaceId(list[0].id)
  }, [token, workspaceId])

  const refreshTree = useCallback(async (wsId: string) => {
    const t = await api.tree(token, wsId)
    setTree(t)
    if (!selectedId && t[0]) setSelectedId(t[0].id)
  }, [token, selectedId])

  useEffect(() => {
    refreshWorkspaces().catch((e) => setError(e.message))
  }, [refreshWorkspaces])

  useEffect(() => {
    if (!workspaceId) return
    setSelectedId(null)
    setDoc(null)
    refreshTree(workspaceId).catch((e) => setError(e.message))
  }, [workspaceId]) // eslint-disable-line react-hooks/exhaustive-deps

  useEffect(() => {
    if (!selectedId) return
    let cancelled = false
    api.getDocument(token, selectedId)
      .then((d) => { if (!cancelled) setDoc(d) })
      .catch((e) => setError(e.message))
    return () => { cancelled = true }
  }, [selectedId, token])

  const selectedTitle = useMemo(
    () => (selectedId ? findNode(tree, selectedId)?.title : null),
    [tree, selectedId],
  )

  async function createWorkspace() {
    if (!newWsName.trim()) return
    const ws = await api.createWorkspace(token, newWsName.trim())
    setNewWsName('')
    await refreshWorkspaces()
    setWorkspaceId(ws.id)
  }

  async function onCreate(parentId: string | null) {
    if (!workspaceId) return
    const created = await api.createDocument(token, {
      workspaceId,
      title: 'Untitled',
      parentId,
    })
    await refreshTree(workspaceId)
    setSelectedId(created.id)
  }

  async function onRename(id: string, title: string) {
    setTree((prev) => updateTitle(prev, id, title))
    try {
      await api.updateDocument(token, id, title)
    } catch (e) {
      if (workspaceId) await refreshTree(workspaceId)
      setError(e instanceof Error ? e.message : 'Rename failed')
    }
  }

  async function onDelete(id: string) {
    const snapshot = cloneTree(tree)
    setTree((prev) => removeNode(prev, id))
    if (selectedId === id) {
      setSelectedId(null)
      setDoc(null)
    }
    try {
      await api.deleteDocument(token, id)
      if (workspaceId) await refreshTree(workspaceId)
    } catch (e) {
      setTree(snapshot)
      setError(e instanceof Error ? e.message : 'Delete failed')
    }
  }

  async function onMove(id: string, parentId: string | null, index: number) {
    if (!workspaceId) return
    const snapshot = cloneTree(tree)
    // Optimistic: refresh from server after move for correctness with closure table
    try {
      await api.moveDocument(token, id, { parentId, position: index + 1 })
      await refreshTree(workspaceId)
    } catch (e) {
      setTree(snapshot)
      setError(e instanceof Error ? e.message : 'Move failed')
    }
  }

  return (
    <div className="app-shell">
      <header className="topbar">
        <div className="topbar-brand">
          <span className="brand">Quire</span>
          <select
            value={workspaceId ?? ''}
            onChange={(e) => setWorkspaceId(e.target.value)}
            aria-label="Workspace"
          >
            {workspaces.map((w) => (
              <option key={w.id} value={w.id}>{w.name} ({w.role})</option>
            ))}
          </select>
        </div>
        <div className="topbar-actions">
          <form
            className="new-ws"
            onSubmit={(e) => {
              e.preventDefault()
              createWorkspace().catch((err) => setError(err.message))
            }}
          >
            <input
              placeholder="New workspace"
              value={newWsName}
              onChange={(e) => setNewWsName(e.target.value)}
            />
            <button type="submit">Add</button>
          </form>
          <span className="user-pill">{auth!.displayName}</span>
          <button type="button" className="ghost" onClick={logout}>Sign out</button>
        </div>
      </header>

      {error && (
        <div className="banner" role="alert">
          {error}
          <button type="button" onClick={() => setError('')}>Dismiss</button>
        </div>
      )}

      <div className="workspace-body">
        <aside className="sidebar">
          {workspaceId && (
            <DocumentTree
              tree={tree}
              selectedId={selectedId}
              onSelect={setSelectedId}
              onCreate={(pid) => onCreate(pid).catch((e) => setError(e.message))}
              onRename={(id, title) => onRename(id, title)}
              onDelete={(id) => onDelete(id)}
              onMove={(id, parentId, index) => onMove(id, parentId, index)}
            />
          )}
        </aside>
        <main className="main-pane">
          {doc ? (
            <>
              <h1 className="doc-title">{selectedTitle ?? doc.title}</h1>
              <CollaborativeEditor
                key={doc.id + (doc.yjsSnapshotBase64 ?? '')}
                documentId={doc.id}
                token={token}
                displayName={auth!.displayName}
                snapshotBase64={doc.yjsSnapshotBase64}
                readOnly={readOnly}
              />
            </>
          ) : (
            <div className="empty-editor">
              <p className="brand">Quire</p>
              <p>Select or create a page to begin.</p>
            </div>
          )}
        </main>
      </div>
    </div>
  )
}
