package com.foxhole.vpn.ui

internal fun globeDragOrientation(
    orientation: GlobeOrientation,
    deltaX: Float,
    deltaY: Float,
    widthPixels: Int,
): GlobeOrientation {
    if (widthPixels <= 0 || !orientation.isFinite) return orientation
    if (!deltaX.isFinite() || !deltaY.isFinite()) return orientation
    return orientation.turn(globeAngularVelocity(deltaX, widthPixels), globeAngularVelocity(deltaY, widthPixels))
}
