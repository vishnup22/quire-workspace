import { useEffect, useState } from 'react'
import { useEditor, EditorContent } from '@tiptap/react'
import StarterKit from '@tiptap/starter-kit'
import Collaboration from '@tiptap/extension-collaboration'
import CollaborationCursor from '@tiptap/extension-collaboration-cursor'
import Placeholder from '@tiptap/extension-placeholder'
import Link from '@tiptap/extension-link'
import { QuireProvider, type PeerUser } from '../yjs/QuireProvider'
import { wsUrl } from '../api'

type Props = {
  documentId: string
  token: string
  displayName: string
  snapshotBase64: string | null
  readOnly?: boolean
}

export function CollaborativeEditor({
  documentId,
  token,
  displayName,
  snapshotBase64,
  readOnly = false,
}: Props) {
  const [provider, setProvider] = useState<QuireProvider | null>(null)
  const [peers, setPeers] = useState<PeerUser[]>([])

  useEffect(() => {
    const p = new QuireProvider(wsUrl(documentId, token), displayName, snapshotBase64)
    setProvider(p)
    const unsub = p.onPeers(setPeers)
    return () => {
      unsub()
      p.destroy()
      setProvider(null)
    }
  }, [documentId, token, displayName, snapshotBase64])

  const editor = useEditor(
    {
      editable: !readOnly,
      extensions: provider
        ? [
            StarterKit.configure({ history: false }),
            Link.configure({ openOnClick: false }),
            Placeholder.configure({ placeholder: 'Start writing…' }),
            Collaboration.configure({ document: provider.doc }),
            CollaborationCursor.configure({
              provider: {
                awareness: provider.awareness,
              } as never,
              user: {
                name: displayName,
                color: peers.find((p) => p.name === displayName)?.color ?? '#3d8b7a',
              },
            }),
          ]
        : [],
      editorProps: {
        attributes: {
          class: 'quire-prose',
        },
      },
    },
    [provider, readOnly],
  )

  if (!provider || !editor) {
    return <div className="editor-loading">Connecting to live session…</div>
  }

  return (
    <div className="editor-shell">
      <div className="presence-bar">
        {peers.map((p) => (
          <span key={p.clientId} className="presence-chip" style={{ ['--chip' as string]: p.color }}>
            {p.name}
          </span>
        ))}
      </div>
      {!readOnly && (
        <div className="toolbar">
          <button type="button" onClick={() => editor.chain().focus().toggleBold().run()} className={editor.isActive('bold') ? 'active' : ''}>Bold</button>
          <button type="button" onClick={() => editor.chain().focus().toggleItalic().run()} className={editor.isActive('italic') ? 'active' : ''}>Italic</button>
          <button type="button" onClick={() => editor.chain().focus().toggleHeading({ level: 1 }).run()} className={editor.isActive('heading', { level: 1 }) ? 'active' : ''}>H1</button>
          <button type="button" onClick={() => editor.chain().focus().toggleHeading({ level: 2 }).run()} className={editor.isActive('heading', { level: 2 }) ? 'active' : ''}>H2</button>
          <button type="button" onClick={() => editor.chain().focus().toggleBulletList().run()} className={editor.isActive('bulletList') ? 'active' : ''}>List</button>
          <button type="button" onClick={() => editor.chain().focus().toggleCodeBlock().run()} className={editor.isActive('codeBlock') ? 'active' : ''}>Code</button>
        </div>
      )}
      <EditorContent editor={editor} />
    </div>
  )
}
