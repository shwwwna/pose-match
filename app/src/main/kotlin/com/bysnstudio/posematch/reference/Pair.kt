package com.bysnstudio.posematch.reference

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.bysnstudio.posematch.overlay.Frame
import com.bysnstudio.posematch.overlay.Placement
import kotlin.math.max

private const val GAP = 16

/** Reference on the left and photo on the right, or one above the other when they are wider than tall. */
fun pairPicture(reference: Bitmap, placement: Placement, photo: Bitmap): Bitmap {
    val stacked = photo.width > photo.height
    val result = Bitmap.createBitmap(
        if (stacked) photo.width else photo.width * 2 + GAP,
        if (stacked) photo.height * 2 + GAP else photo.height,
        Bitmap.Config.ARGB_8888,
    )
    val canvas = Canvas(result)
    canvas.drawColor(Color.BLACK)
    canvas.drawReference(reference, placement, Frame(photo.width.toFloat(), photo.height.toFloat()))
    val left = if (stacked) 0 else photo.width + GAP
    val top = if (stacked) photo.height + GAP else 0
    canvas.drawBitmap(photo, left.toFloat(), top.toFloat(), null)
    return result
}

/** Draws the reference where the overlay had it, cropped to a [frame] at the canvas origin. */
private fun Canvas.drawReference(reference: Bitmap, placement: Placement, frame: Frame) {
    val drawn = placement.drawnIn(frame, reference.width.toFloat() / max(1, reference.height))
    save()
    clipRect(0f, 0f, frame.width, frame.height)
    translate(frame.width / 2 + drawn.center.x, frame.height / 2 + drawn.center.y)
    rotate(drawn.rotation)
    scale(drawn.scaleX, drawn.scaleY)
    val area = RectF(-drawn.width / 2, -drawn.height / 2, drawn.width / 2, drawn.height / 2)
    drawBitmap(reference, null, area, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
    restore()
}
