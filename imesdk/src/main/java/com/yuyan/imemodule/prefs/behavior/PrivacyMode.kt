package com.yuyan.imemodule.prefs.behavior

import com.yuyan.imemodule.view.preference.ManagedPreference

enum class PrivacyMode {
    normal,
    privacy,
    incognito;

    val recordsUserDict: Boolean
        get() = this != normal

    val isIncognito: Boolean
        get() = this == incognito

    companion object : ManagedPreference.StringLikeCodec<PrivacyMode> {
        override fun decode(raw: String) = PrivacyMode.valueOf(raw)
    }
}
