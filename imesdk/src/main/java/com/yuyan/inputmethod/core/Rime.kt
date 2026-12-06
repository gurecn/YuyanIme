package com.yuyan.inputmethod.core

import android.content.Context
import com.yuyan.imemodule.application.CustomConstant
import com.yuyan.imemodule.application.Launcher
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlin.system.measureTimeMillis

class Rime(fullCheck: Boolean) {

    init {
        startup(Launcher.instance.context, fullCheck)
    }

    companion object {
        private var instance: Rime? = null
        private var mContext: RimeContext? = null
        private var mStatus: RimeStatus? = null

        private val notificationFlow_ = MutableSharedFlow<RimeNotification>(
            extraBufferCapacity = 8,
            onBufferOverflow = BufferOverflow.DROP_OLDEST
        )

        /** 部署进度等引擎通知，UI 层通过该 Flow 观察 */
        val notificationFlow = notificationFlow_.asSharedFlow()

        @JvmStatic
        fun getInstance(fullCheck: Boolean = false): Rime {
            if (instance == null) instance = Rime(fullCheck)
            return instance!!
        }

        init {
            System.loadLibrary("yuyanime")
        }

        fun startup(context: Context, fullCheck: Boolean) {
            startupRime(context, CustomConstant.RIME_DICT_PATH, CustomConstant.RIME_DICT_PATH, fullCheck)
            updateStatus()
        }

        @JvmStatic
        fun destroy() {
            exitRime()
            instance = null
        }

        fun updateStatus() {
            measureTimeMillis {
                mStatus = getRimeStatus() ?: RimeStatus()
            }
        }

        fun updateContext() {
            measureTimeMillis {
                mContext = getRimeContext() ?: RimeContext()
            }
            updateStatus()
        }

        @JvmStatic
        val isComposing get() = mStatus?.isComposing == true

        @JvmStatic
        fun hasMenu(): Boolean {
            return isComposing && mContext?.menu?.numCandidates != 0
        }

        @JvmStatic
        fun hasRight(): Boolean {
            return hasMenu() && mContext?.menu?.isLastPage == false
        }

        @JvmStatic
        val composition: RimeComposition?
            get() = mContext?.composition

        @JvmStatic
        val compositionText: String
            get() = composition?.preedit ?: ""

        @JvmStatic
        fun processKey(keycode: Int, mask: Int): Boolean {
            if (keycode <= 0 || keycode == 0xffffff) return false
            setRimePageSize(100)
            return processRimeKey(keycode, mask).also {
                updateContext()
            }
        }

        @JvmStatic
        fun selectPinyin(index: Int): Boolean {
            return selectRimePinyin(index).also {
                updateContext()
            }
        }

        fun pinyins(): Array<String> {
            val result = getRimePinyins()
            return if (result.isEmpty()) emptyArray() else result.split("\n").toTypedArray()
        }

        @JvmStatic
        fun clearComposition() { clearRimeComposition()
            updateContext()
        }

        @JvmStatic
        fun selectCandidate(index: Int): Boolean {
            return selectRimeCandidate(index).also {
                updateContext()
            }
        }

        /**
         * 删除候选词。仅对用户学习词生效，系统词库词在引擎侧会被忽略。
         * 删除后候选列表可能重排，需要刷新上下文。
         */
        @JvmStatic
        fun deleteCandidate(index: Int): Boolean {
            return deleteRimeCandidate(index).also {
                updateContext()
            }
        }

        /**
         * 判断候选词是否来自用户词典（用户自造 / 自动学习词），供 UI 决定是否允许删除。
         */
        @JvmStatic
        fun isUserDictCandidate(index: Int): Boolean {
            return isYuyanUserDictCandidate(index)
        }

        @JvmStatic
        fun setOption(option: String, value: Boolean) {
            setRimeOption(option, value)
        }

        @JvmStatic
        fun selectSchema(schemaId: String): Boolean {
            return selectRimeSchema(schemaId).also {
                updateContext()
            }
        }

        fun getAssociateList(key: String?): Array<String?> {
            return getRimeAssociateList(key)
        }

        fun chooseAssociate(index: Int): Boolean {
            return selectRimeAssociate(index)
        }

        /**
         * 扫描文本尾部的算式并求值。返回 "0" 表示没有算式，"2" 表示需要更大窗口，
         * "1\n<候选>" 表示表达式候选（首行后每行一个候选）。
         */
        fun getExpressionCandidates(text: String, window: Int): String {
            return getYuyanExpressionCandidates(text, window)
        }

        fun getPhrases(): String = getYuyanPhrases()

        fun derivePhraseCode(content: String): String = deriveYuyanPhraseCode(content)

        fun addPhrase(codes: String, content: String, keep: Boolean): Boolean =
            addYuyanPhrase(codes, content, keep)

        fun removePhrase(content: String): Boolean = removeYuyanPhrase(content)

        fun clearPhrases(): Boolean = clearYuyanPhrases()

        @JvmStatic
        external fun startupRime(context: Context, sharedDir: String, userDir: String, fullCheck: Boolean, )

        @JvmStatic
        external fun exitRime()

        @JvmStatic
        external fun setRimePageSize(pageSize:Int)

        @JvmStatic
        external fun processRimeKey(keycode: Int, mask: Int): Boolean

        @JvmStatic
        external fun clearRimeComposition()

        @JvmStatic
        external fun getRimeCommit(): RimeCommit?

        @JvmStatic
        external fun getRimeContext(): RimeContext?

        @JvmStatic
        external fun getRimeStatus(): RimeStatus?

        @JvmStatic
        external fun setRimeOption(option: String, value: Boolean, )

        @JvmStatic
        external fun getCurrentRimeSchema(): String

        @JvmStatic
        external fun selectRimeSchema(schemaId: String): Boolean

        @JvmStatic
        external fun selectRimeCandidate(index: Int): Boolean

        @JvmStatic
        external fun deleteRimeCandidate(index: Int): Boolean

        @JvmStatic
        external fun isYuyanUserDictCandidate(index: Int): Boolean

        @JvmStatic
        external fun getRimeKeycodeByName(name: String): Int

        @JvmStatic
        external fun getRimeAssociateList(key: String?): Array<String?>

        @JvmStatic
        external fun selectRimeAssociate(index: Int): Boolean

        @JvmStatic
        external fun getRimePinyins(): String

        @JvmStatic
        external fun selectRimePinyin(index: Int): Boolean

        @JvmStatic
        external fun getYuyanExpressionCandidates(text: String, window: Int): String

        @JvmStatic
        external fun getYuyanPhrases(): String

        @JvmStatic
        external fun deriveYuyanPhraseCode(content: String): String

        @JvmStatic
        external fun addYuyanPhrase(codes: String, content: String, keep: Boolean): Boolean

        @JvmStatic
        external fun removeYuyanPhrase(content: String): Boolean

        @JvmStatic
        external fun clearYuyanPhrases(): Boolean

        @JvmStatic
        external fun setYuyanPrivacyMode(enabled: Boolean)

        /** 由 native 维护线程回调，只做分发，禁止在此操作 UI */
        @JvmStatic
        fun handleRimeNotification(messageType: String, messageValue: String) {
            notificationFlow_.tryEmit(RimeNotification.create(messageType, messageValue))
        }
    }
}
