package com.yuyan.imemodule.manager

import com.yuyan.imemodule.application.CustomConstant
import com.yuyan.imemodule.database.DataBaseKT
import com.yuyan.imemodule.prefs.AppPrefs
import com.yuyan.imemodule.prefs.behavior.PrivacyMode
import com.yuyan.imemodule.service.InputDispatcher
import com.yuyan.imemodule.utils.thread.ThreadPoolUtils
import com.yuyan.inputmethod.RimeEngine
import com.yuyan.inputmethod.core.Rime
import java.io.File

/**
 * 隐私档位切换与清理。
 * 隐私(轻)：停用户词库学习 + 清 userdb + 重启。
 * 无痕(重)：在轻档基础上再清剪切板历史、清常用语，并在档位期间停止捕获剪切板、禁止新增常用语。
 */
object PrivacyManager {

    fun mode(): PrivacyMode = AppPrefs.getInstance().other.privacyMode.getValue()

    /** 是否为无痕(重)档：剪切板与常用语一并停用与清理 */
    fun isIncognito(): Boolean = mode().isIncognito

    fun applyMode() {
        val mode = mode()
        ThreadPoolUtils.executeSingleton {
            when (mode) {
                PrivacyMode.normal -> Rime.setYuyanPrivacyMode(false)
                PrivacyMode.privacy -> restartWithCleanup(incognito = false)
                PrivacyMode.incognito -> restartWithCleanup(incognito = true)
            }
        }
    }

    private fun restartWithCleanup(incognito: Boolean) {
        RimeEngine.destroy()
        clearUserVocabulary()
        if (incognito) clearClipboard()
        InputDispatcher.resetIme()
        if (incognito) clearPhrases()
    }

    private fun clearUserVocabulary() {
        val dir = File(CustomConstant.RIME_DICT_PATH)
        if (!dir.exists()) return
        deleteUserDbEntries(dir)
    }

    private fun deleteUserDbEntries(dir: File) {
        val children = dir.listFiles() ?: return
        for (child in children) {
            if (child.name.contains(".userdb")) {
                child.deleteRecursively()
            } else if (child.isDirectory) {
                deleteUserDbEntries(child)
            }
        }
    }

    private fun clearClipboard() {
        DataBaseKT.instance.clipboardDao().deleteAll()
        AppPrefs.getInstance().internal.clipboardSuggestShownTime.setValue(0L)
    }

    private fun clearPhrases() {
        Rime.clearPhrases()
        DataBaseKT.instance.phraseDao().deleteAll()
    }
}
