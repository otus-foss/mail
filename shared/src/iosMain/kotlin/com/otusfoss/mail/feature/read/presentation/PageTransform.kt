package com.otusfoss.mail.feature.read.presentation

/** Where a whole page lies in a bitmap, counted from its bottom left corner as CoreGraphics counts. */
internal data class PageFrame(
    val left: Double,
    val bottom: Double,
    val width: Double,
    val height: Double,
)

/** A PDF page's crop box in points, and how far the file turns it clockwise, in degrees. */
internal data class PageBox(
    val left: Double,
    val bottom: Double,
    val width: Double,
    val height: Double,
    val rotation: Int,
) {
    /** 0, 90, 180, or 270, since a file may give -90 or 450. */
    val turn: Int = rotation.mod(FULL_TURN) / QUARTER_TURN * QUARTER_TURN

    private val sideways: Boolean = turn == QUARTER_TURN || turn == THREE_QUARTER_TURN
    val shownWidth: Double = if (sideways) height else width
    val shownHeight: Double = if (sideways) width else height
}

/** The values of `CGAffineTransformMake`: x' = a x + c y + [tx], and y' = b x + d y + [ty]. */
internal data class PageTransform(
    val a: Double,
    val b: Double,
    val c: Double,
    val d: Double,
    val tx: Double,
    val ty: Double,
)

/**
 * Maps [box], turned as it is shown, onto [frame]. `CGPDFPageGetDrawingTransform` never scales a page
 * up, which zooming needs.
 */
internal fun pageTransform(
    box: PageBox,
    frame: PageFrame,
): PageTransform {
    // The turned page with its bottom left corner at the origin, still in points.
    val turned =
        when (box.turn) {
            QUARTER_TURN -> PageTransform(a = 0.0, b = -1.0, c = 1.0, d = 0.0, tx = 0.0, ty = box.width)
            HALF_TURN -> PageTransform(a = -1.0, b = 0.0, c = 0.0, d = -1.0, tx = box.width, ty = box.height)
            THREE_QUARTER_TURN -> PageTransform(a = 0.0, b = 1.0, c = -1.0, d = 0.0, tx = box.height, ty = 0.0)
            else -> PageTransform(a = 1.0, b = 0.0, c = 0.0, d = 1.0, tx = 0.0, ty = 0.0)
        }
    val acrossScale = frame.width / box.shownWidth
    val upScale = frame.height / box.shownHeight
    val a = turned.a * acrossScale
    val b = turned.b * upScale
    val c = turned.c * acrossScale
    val d = turned.d * upScale
    return PageTransform(
        a = a,
        b = b,
        c = c,
        d = d,
        tx = frame.left + turned.tx * acrossScale - a * box.left - c * box.bottom,
        ty = frame.bottom + turned.ty * upScale - b * box.left - d * box.bottom,
    )
}

private const val QUARTER_TURN = 90
private const val HALF_TURN = 180
private const val THREE_QUARTER_TURN = 270
private const val FULL_TURN = 360
