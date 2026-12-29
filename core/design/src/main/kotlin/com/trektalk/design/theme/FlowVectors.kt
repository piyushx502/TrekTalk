package com.trektalk.design.theme

import androidx.compose.animation.core.AnimationVector
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.AnimationVector3D
import androidx.compose.animation.core.AnimationVector4D

/** Compose keeps the parts of its vectors to itself, so each size is taken apart here. */
internal fun AnimationVector.part(index: Int): Float = when (this) {
    is AnimationVector1D -> value
    is AnimationVector2D -> if (index == 0) v1 else v2
    is AnimationVector3D -> listOf(v1, v2, v3)[index]
    is AnimationVector4D -> listOf(v1, v2, v3, v4)[index]
}

/** Another vector of the same size as [a] and [b], worked out for each of their parts. */
@Suppress("UNCHECKED_CAST") // It is made from the same kind that came in.
internal fun <V : AnimationVector> vector(a: V, b: V, part: (Float, Float, Int) -> Float): V {
    fun at(i: Int) = part(a.part(i), b.part(i), i)
    return when (a as AnimationVector) {
        is AnimationVector1D -> AnimationVector1D(at(0))
        is AnimationVector2D -> AnimationVector2D(at(0), at(1))
        is AnimationVector3D -> AnimationVector3D(at(0), at(1), at(2))
        is AnimationVector4D -> AnimationVector4D(at(0), at(1), at(2), at(3))
    } as V
}
