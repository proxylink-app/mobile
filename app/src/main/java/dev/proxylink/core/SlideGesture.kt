package dev.proxylink.core

// the numbers of the slide-to-confirm gesture (ProxySlideAction), kept apart from the UI so that they can be tested without a device.
// progress is the share of the track the handle has travelled (0..1)
object SlideGesture {
    const val CONFIRM_FRACTION = 0.9f   // the confirmation is at about 90 % of the track
    const val RETURN_MS = 200           // an early release returns the handle in 150-250 ms

    fun progress(offsetPx: Float, travelPx: Float): Float =
        if (travelPx <= 0f) 0f else (offsetPx / travelPx).coerceIn(0f, 1f)

    fun isConfirmed(progress: Float): Boolean = progress >= CONFIRM_FRACTION

    // the label fades while the handle is dragged and is gone at the confirmation threshold
    fun labelAlpha(progress: Float): Float = (1f - progress / CONFIRM_FRACTION).coerceIn(0f, 1f)
}
