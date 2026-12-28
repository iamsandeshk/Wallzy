package com.the1ux.wallzy.engine.mask

/** The mask being edited, plus enough snapshots to undo recent strokes. */
class MaskHistory(initial: Mask, private val limit: Int = 12) {
    private val undo = ArrayDeque<Mask>()

    var current: Mask = initial
        private set

    val canUndo: Boolean get() = undo.isNotEmpty()

    fun beginStroke() = push()

    fun undo() {
        undo.removeLastOrNull()?.let { current = it }
    }

    /** Replaces the whole mask as one undoable step. */
    fun replace(mask: Mask) {
        push()
        current = mask
    }

    private fun push() {
        if (undo.size == limit) undo.removeFirst()
        undo.addLast(current.copy())
    }
}
