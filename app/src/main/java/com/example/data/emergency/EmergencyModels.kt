package com.example.data.emergency

import com.squareup.moshi.JsonClass

enum class UrgencyLevel {
    CRITICAL, HIGH, MODERATE
}

@JsonClass(generateAdapter = true)
data class EmergencyCategory(
    val id: String,
    val title: String,
    val iconName: String,
    val description: String
)

@JsonClass(generateAdapter = true)
data class EmergencyItem(
    val id: String,
    val categoryId: String,
    val title: String,
    val subtitle: String,
    val targetArea: String,
    val urgency: UrgencyLevel,
    val specialWarning: String? = null,
    val immediateSteps: List<String>,
    val forbiddenActions: List<String> = emptyList(),
    val doNotList: List<String> = emptyList(),
    val washTimerMinutes: Int? = null,
    val timerSeconds: Int? = null,
    val timerLabel: String = "Wash / Treatment Timer",
    val antidoteInfo: String? = null,
    val keywords: List<String> = emptyList(),
    val emsInfoTip: String? = null
) {
    val effectiveTimerSeconds: Int
        get() = timerSeconds ?: ((washTimerMinutes ?: 0) * 60)
}

@JsonClass(generateAdapter = true)
data class EmergencyDatabase(
    val categories: List<EmergencyCategory>,
    val items: List<EmergencyItem>
)
