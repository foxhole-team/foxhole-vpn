package com.foxhole.vpn.flags

internal fun countryFlagSizePx(capitalHeightPx: Float, imageWidth: Int, imageHeight: Int): CountryFlagSizePx? {
    if (!capitalHeightPx.isFinite() || capitalHeightPx <= 0f) return null
    if (imageWidth <= 0 || imageHeight <= 0) return null
    return CountryFlagSizePx(capitalHeightPx * imageWidth / imageHeight, capitalHeightPx)
}
