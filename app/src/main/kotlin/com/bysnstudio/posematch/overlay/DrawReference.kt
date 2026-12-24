package com.bysnstudio.posematch.overlay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint

/**
 * Draws [reference] where [transform] puts it in a [frameWidth] x [frameHeight] frame at the canvas origin.
 * The live view, the compare screen and the saved pair all use this, so they can't disagree.
 */
fun Canvas.drawReference(
    reference: Bitmap,
    transform: OverlayTransform,
    frameWidth: Float,
    frameHeight: Float,
    opacity: Float = 1f,
) {
    val scale = fitScale(reference.width, reference.height, frameWidth, frameHeight) * transform.scale
    val matrix = Matrix().apply {
        postTranslate(-reference.width / 2f, -reference.height / 2f)
        postScale(if (transform.flipped) -scale else scale, scale)
        postRotate(transform.rotation)
        postTranslate(frameWidth / 2 + transform.x * frameWidth, frameHeight / 2 + transform.y * frameWidth)
    }
    val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    paint.alpha = (opacity * 255).toInt().coerceIn(0, 255)
    save()
    clipRect(0f, 0f, frameWidth, frameHeight)
    drawBitmap(reference, matrix, paint)
    restore()
}
