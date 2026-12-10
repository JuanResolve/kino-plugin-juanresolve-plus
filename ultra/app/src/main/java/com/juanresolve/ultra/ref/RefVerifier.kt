package com.juanresolve.ultra.ref

/** Forma del ref que entrega el Worker (`jr_` + 32 hex). Un ref inventado no pasa. */
object RefVerifier {
    private val SHAPE = Regex("^jr_[0-9a-f]{32}$")

    fun ok(ref: String): Boolean = SHAPE.matches(ref)
}
