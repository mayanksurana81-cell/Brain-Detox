package com.example.braindetox.domain

import com.example.braindetox.domain.model.PresetSocialApp

object SocialMediaApps {
    val PRESETS = listOf(
        PresetSocialApp("com.instagram.android", "Instagram"),
        PresetSocialApp("com.zhiliaoapp.musically", "TikTok"),
        PresetSocialApp("com.twitter.android", "Twitter/X"),
        PresetSocialApp("com.facebook.katana", "Facebook"),
        PresetSocialApp("com.snapchat.android", "Snapchat"),
        PresetSocialApp("com.google.android.youtube", "YouTube"),
        PresetSocialApp("com.reddit.frontpage", "Reddit"),
        PresetSocialApp("com.pinterest", "Pinterest")
    )

    val TIMER_PRESETS = listOf(1, 15, 30, 45, 60, 90, 120)
    val QUESTION_COUNTS = listOf(3, 5, 7, 10)
    val REWARD_MINUTES = listOf(5, 10, 15, 20, 30)
}
