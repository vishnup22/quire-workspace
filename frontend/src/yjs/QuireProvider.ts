import * as Y from 'yjs'
import { Awareness, encodeAwarenessUpdate, applyAwarenessUpdate, removeAwarenessStates } from 'y-protocols/awareness'

const TYPE_SNAPSHOT = 1
const TYPE_UPDATE = 2
const TYPE_AWARENESS = 3
const TYPE_PERSIST = 4

export type PeerUser = {
  clientId: number
  name: string
  color: string
}

const COLORS = ['#3d8b7a', '#2f5d8a', '#b45a3c', '#6b4f9a', '#2a7a5c', '#8a5a2f']

function colorFor(name: string) {
  let hash = 0
  for (let i = 0; i < name.length; i++) hash = (hash * 31 + name.charCodeAt(i)) | 0
  return COLORS[Math.abs(hash) % COLORS.length]
}

export class QuireProvider {
  readonly doc: Y.Doc
  readonly awareness: Awareness
  private ws: WebSocket | null = null
  private persistTimer: number | null = null
  private destroyed = false
  private peersListeners = new Set<(peers: PeerUser[]) => void>()
  private url: string

  constructor(
    url: string,
    localName: string,
    initialSnapshotBase64?: string | null,
  ) {
    this.url = url
    this.doc = new Y.Doc()
    this.awareness = new Awareness(this.doc)
    this.awareness.setLocalStateField('user', {
      name: localName,
      color: colorFor(localName),
    })

    if (initialSnapshotBase64) {
      const bytes = Uint8Array.from(atob(initialSnapshotBase64), (c) => c.charCodeAt(0))
      Y.applyUpdate(this.doc, bytes)
    }

    this.doc.on('update', this.onDocUpdate)
    this.awareness.on('update', this.onAwarenessUpdate)
    this.awareness.on('change', this.emitPeers)
    this.connect()
  }

  onPeers(cb: (peers: PeerUser[]) => void) {
    this.peersListeners.add(cb)
    cb(this.currentPeers())
    return () => this.peersListeners.delete(cb)
  }

  private emitPeers = () => {
    const peers = this.currentPeers()
    this.peersListeners.forEach((cb) => cb(peers))
  }

  private currentPeers(): PeerUser[] {
    const peers: PeerUser[] = []
    this.awareness.getStates().forEach((state, clientId) => {
      const user = state.user as { name?: string; color?: string } | undefined
      if (!user?.name) return
      peers.push({
        clientId,
        name: user.name,
        color: user.color ?? colorFor(user.name),
      })
    })
    return peers
  }

  private connect() {
    if (this.destroyed) return
    this.ws = new WebSocket(this.url)
    this.ws.binaryType = 'arraybuffer'
    this.ws.onmessage = (event) => this.handleMessage(event.data as ArrayBuffer)
    this.ws.onclose = () => {
      if (!this.destroyed) {
        window.setTimeout(() => this.connect(), 1200)
      }
    }
    this.ws.onopen = () => {
      // announce awareness
      const update = encodeAwarenessUpdate(this.awareness, [this.doc.clientID])
      this.send(TYPE_AWARENESS, update)
    }
  }

  private handleMessage(data: ArrayBuffer) {
    const bytes = new Uint8Array(data)
    if (bytes.length < 1) return
    const type = bytes[0]
    const payload = bytes.slice(1)
    if (type === TYPE_SNAPSHOT || type === TYPE_UPDATE) {
      Y.applyUpdate(this.doc, payload, 'remote')
    } else if (type === TYPE_AWARENESS) {
      applyAwarenessUpdate(this.awareness, payload, 'remote')
    }
  }

  private onDocUpdate = (update: Uint8Array, origin: unknown) => {
    if (origin === 'remote') return
    this.send(TYPE_UPDATE, update)
    this.schedulePersist()
  }

  private onAwarenessUpdate = (
    { added, updated, removed }: { added: number[]; updated: number[]; removed: number[] },
    origin: unknown,
  ) => {
    if (origin === 'remote') return
    const changed = added.concat(updated, removed)
    const update = encodeAwarenessUpdate(this.awareness, changed)
    this.send(TYPE_AWARENESS, update)
  }

  private schedulePersist() {
    if (this.persistTimer) window.clearTimeout(this.persistTimer)
    this.persistTimer = window.setTimeout(() => {
      const state = Y.encodeStateAsUpdate(this.doc)
      this.send(TYPE_PERSIST, state)
    }, 1500)
  }

  private send(type: number, payload: Uint8Array) {
    if (!this.ws || this.ws.readyState !== WebSocket.OPEN) return
    const frame = new Uint8Array(1 + payload.length)
    frame[0] = type
    frame.set(payload, 1)
    this.ws.send(frame)
  }

  destroy() {
    this.destroyed = true
    if (this.persistTimer) window.clearTimeout(this.persistTimer)
    // final persist
    try {
      const state = Y.encodeStateAsUpdate(this.doc)
      this.send(TYPE_PERSIST, state)
    } catch {
      /* ignore */
    }
    removeAwarenessStates(this.awareness, [this.doc.clientID], 'local')
    this.ws?.close()
    this.doc.destroy()
    this.awareness.destroy()
  }
}
