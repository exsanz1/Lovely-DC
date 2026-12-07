package com.ldrwidget.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.LaptopMac
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.VolunteerActivism
import androidx.compose.ui.graphics.vector.ImageVector
import com.ldrwidget.app.data.model.MoodIconKey
import com.ldrwidget.app.data.model.MoodPresets

fun moodOutlinedIcon(moodLabel: String): ImageVector = when (MoodPresets.iconKeyFor(moodLabel)) {
    MoodIconKey.MISS_YOU -> Icons.Outlined.FavoriteBorder
    MoodIconKey.WORK -> Icons.Outlined.LaptopMac
    MoodIconKey.MEAL -> Icons.Outlined.Restaurant
    MoodIconKey.FREE_CALL -> Icons.Outlined.Call
    MoodIconKey.SLEEP -> Icons.Outlined.Bedtime
    MoodIconKey.HUG -> Icons.Outlined.VolunteerActivism
}
