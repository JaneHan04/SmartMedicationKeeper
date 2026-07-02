package com.example.smartmedication.reminder

import android.content.Context

object SoundPrefs {
    private const val PREFS = "sound_settings"
    private const val KEY_TYPE = "sound_type"

    fun getSoundType(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getString(KEY_TYPE, "dingdong") ?: "dingdong"

    fun setSoundType(ctx: Context, type: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_TYPE, type).apply()
    }
}
