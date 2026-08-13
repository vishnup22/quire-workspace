import { useMemo, useState } from 'react'
import {
  DndContext,
  PointerSensor,
  useSensor,
  useSensors,
  DragOverlay,
  type DragEndEvent,
  type DragStartEvent,
  closestCenter,
} from '@dnd-kit/core'
import {
  SortableContext,
  useSortable,
  verticalListSortingStrategy,
} from '@dnd-kit/sortable'
import { CSS } from '@dnd-kit/utilities'
import type { TreeNode } from '../api'

type Props = {
  tree: TreeNode[]
  selectedId: string | null
  onSelect: (id: string) => void
  onCreate: (parentId: string | null) => void
  onRename: (id: string, title: string) => void
  onDelete: (id: string) => void
  onMove: (id: string, parentId: string | null, index: number) => void
}

function flatten(nodes: TreeNode[], depth = 0): { node: TreeNode; depth: number }[] {
  const out: { node: TreeNode; depth: number }[] = []
  for (const n of nodes) {
    out.push({ node: n, depth })
    out.push(...flatten(n.children, depth + 1))
  }
  return out
}

function SortableRow({
  node,
  depth,
  selected,
  onSelect,
  onRename,
  onDelete,
  onCreateChild,
}: {
  node: TreeNode
  depth: number
  selected: boolean
  onSelect: () => void
  onRename: (title: string) => void
  onDelete: () => void
  onCreateChild: () => void
}) {
  const { attributes, listeners, setNodeRef, transform, transition, isDragging } = useSortable({
    id: node.id,
  })
  const style = {
    transform: CSS.Transform.toString(transform),
    transition,
    paddingLeft: 12 + depth * 16,
    opacity: isDragging ? 0.4 : 1,
  }

  return (
    <div
      ref={setNodeRef}
      style={style}
      className={`tree-row ${selected ? 'selected' : ''}`}
      onClick={onSelect}
    >
      <button type="button" className="drag-handle" {...attributes} {...listeners} aria-label="Drag">
        ⋮⋮
      </button>
      <input
        className="tree-title"
        value={node.title}
        onClick={(e) => e.stopPropagation()}
        onChange={(e) => onRename(e.target.value)}
      />
      <div className="tree-actions">
        <button type="button" title="Add child" onClick={(e) => { e.stopPropagation(); onCreateChild() }}>+</button>
        <button type="button" title="Delete" onClick={(e) => { e.stopPropagation(); onDelete() }}>×</button>
      </div>
    </div>
  )
}

export function DocumentTree({
  tree,
  selectedId,
  onSelect,
  onCreate,
  onRename,
  onDelete,
  onMove,
}: Props) {
  const flat = useMemo(() => flatten(tree), [tree])
  const ids = flat.map((f) => f.node.id)
  const [activeId, setActiveId] = useState<string | null>(null)
  const sensors = useSensors(useSensor(PointerSensor, { activationConstraint: { distance: 6 } }))

  const onDragStart = (event: DragStartEvent) => setActiveId(String(event.active.id))

  const onDragEnd = (event: DragEndEvent) => {
    setActiveId(null)
    const { active, over } = event
    if (!over || active.id === over.id) return

    const overIndex = flat.findIndex((f) => f.node.id === over.id)
    if (overIndex < 0) return

    const overItem = flat[overIndex]
    const parentId = overItem.node.parentId
    const parentNode = parentId ? findNode(tree, parentId) : null
    const siblingList = parentNode ? parentNode.children : tree
    const index = siblingList.findIndex((c) => c.id === overItem.node.id)
    onMove(String(active.id), parentId, Math.max(0, index))
  }

  const activeTitle = flat.find((f) => f.node.id === activeId)?.node.title

  return (
    <div className="doc-tree">
      <div className="tree-header">
        <span>Pages</span>
        <button type="button" onClick={() => onCreate(null)}>New</button>
      </div>
      <DndContext sensors={sensors} collisionDetection={closestCenter} onDragStart={onDragStart} onDragEnd={onDragEnd}>
        <SortableContext items={ids} strategy={verticalListSortingStrategy}>
          {flat.map(({ node, depth }) => (
            <SortableRow
              key={node.id}
              node={node}
              depth={depth}
              selected={selectedId === node.id}
              onSelect={() => onSelect(node.id)}
              onRename={(title) => onRename(node.id, title)}
              onDelete={() => onDelete(node.id)}
              onCreateChild={() => onCreate(node.id)}
            />
          ))}
        </SortableContext>
        <DragOverlay>
          {activeId ? <div className="tree-row dragging-overlay">{activeTitle}</div> : null}
        </DragOverlay>
      </DndContext>
    </div>
  )
}

function findNode(nodes: TreeNode[], id: string): TreeNode | null {
  for (const n of nodes) {
    if (n.id === id) return n
    const child = findNode(n.children, id)
    if (child) return child
  }
  return null
}
