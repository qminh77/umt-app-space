package com.example.csvc_umt.feature.rooms

import com.example.csvc_umt.feature.rooms.data.TimeRange
import java.time.*

internal val campusZone: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh")

internal fun rangeOf(date: LocalDate, start: LocalTime, end: LocalTime): TimeRange? {
    if (end <= start) return null
    return TimeRange(
        date.atTime(start).atZone(campusZone).toInstant().toString(),
        date.atTime(end).atZone(campusZone).toInstant().toString(),
    )
}
