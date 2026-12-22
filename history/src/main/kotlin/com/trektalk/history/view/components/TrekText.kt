package com.trektalk.history.view.components

import com.trektalk.shared.domain.trek.Trek
import java.text.DateFormat
import java.util.Date

internal fun Trek.startText(): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(startedAt))
