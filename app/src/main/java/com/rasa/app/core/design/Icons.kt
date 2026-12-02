package com.rasa.app.core.design

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.graphics.vector.ImageVector

/** مجموعه آیکون‌های قابل انتخاب برای عادت‌ها و شاخص‌ها (کلید متنی در پایگاه داده ذخیره می‌شود) */
object RasaIcons {
    val all: Map<String, ImageVector> = linkedMapOf(
        "star" to Icons.Rounded.Star,
        "check" to Icons.Rounded.CheckCircle,
        "book" to Icons.Rounded.MenuBook,
        "water" to Icons.Rounded.WaterDrop,
        "fitness" to Icons.Rounded.FitnessCenter,
        "walk" to Icons.Rounded.DirectionsWalk,
        "meditate" to Icons.Rounded.SelfImprovement,
        "sleep" to Icons.Rounded.Bedtime,
        "night" to Icons.Rounded.Nightlight,
        "sun" to Icons.Rounded.WbSunny,
        "tea" to Icons.Rounded.LocalCafe,
        "coffee" to Icons.Rounded.Coffee,
        "phone" to Icons.Rounded.Smartphone,
        "heart" to Icons.Rounded.Favorite,
        "mood" to Icons.Rounded.Mood,
        "work" to Icons.Rounded.Work,
        "school" to Icons.Rounded.School,
        "food" to Icons.Rounded.Restaurant,
        "spa" to Icons.Rounded.Spa,
        "code" to Icons.Rounded.Code,
        "music" to Icons.Rounded.MusicNote,
        "brush" to Icons.Rounded.Brush,
        "money" to Icons.Rounded.Savings,
        "alarm" to Icons.Rounded.Alarm,
        "bolt" to Icons.Rounded.Bolt,
        "brain" to Icons.Rounded.Psychology,
        "park" to Icons.Rounded.Park,
        "pets" to Icons.Rounded.Pets,
        "home" to Icons.Rounded.Home,
        "timer" to Icons.Rounded.Timer
    )

    fun get(key: String): ImageVector = all[key] ?: Icons.Rounded.Star
}
