package com.trektalk.maps.view.util

import java.util.Locale

internal fun megabytes(bytes: Long): String =
    String.format(Locale.getDefault(), "%.0f MB", (bytes / 1e6).coerceAtLeast(1.0))
