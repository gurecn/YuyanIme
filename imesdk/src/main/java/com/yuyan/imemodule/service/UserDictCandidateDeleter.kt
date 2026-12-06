package com.yuyan.imemodule.service

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import android.widget.Toast
import com.yuyan.imemodule.R
import com.yuyan.imemodule.data.theme.ThemeManager

/**
 * 用户词典词删除的前置校验与确认弹窗。
 */
object UserDictCandidateDeleter {

    /**
     * 长按候选词时调用：可删除则弹出确认框，确认后删除并回调 [onDeleted]。
     * @param anchor 键盘视图（InputView/CandidateView），用于确定弹窗挂载的窗口令牌
     */
    fun confirmDelete(service: ImeService, anchor: View, index: Int, onDeleted: () -> Unit) {
        if (DictDecoder.isCandidatesEmpty) return
        if (DictDecoder.isAssociate) return
        if (index !in 0 until DictDecoder.candidateSize) return

        val word = DictDecoder.getCandidate(index)?.text.orEmpty()
        val isUser = InputDispatcher.isUserDictCandidate(index)
        if (!isUser) {
            Toast.makeText(service, R.string.user_dict_candidate_not_deletable, Toast.LENGTH_SHORT).show()
            return
        }
        val theme = ThemeManager.activeTheme
        val density = service.resources.displayMetrics.density
        fun dp(value: Int) = (value * density + 0.5f).toInt()

        val textColor = theme.keyTextColor
        val accentColor = theme.accentKeyBackgroundColor
        var popup: PopupWindow? = null

        val title = TextView(service).apply {
            text = service.getString(R.string.user_dict_candidate_delete_title)
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.DEFAULT_BOLD
        }
        val message = TextView(service).apply {
            text = service.getString(R.string.user_dict_candidate_delete_message, word)
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(0, dp(8), dp(8), dp(16))
        }
        val cancel = TextView(service).apply {
            text = service.getString(R.string.cancel)
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setPadding(dp(16), dp(8), dp(16), dp(8))
            setOnClickListener { popup?.dismiss() }
        }
        val confirm = TextView(service).apply {
            text = service.getString(R.string.delete)
            setTextColor(accentColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setPadding(dp(16), dp(8), dp(16), dp(8))
            setOnClickListener {
                val deleted = InputDispatcher.deleteUserDictCandidate(index)
                if (deleted) {
                    Toast.makeText(service, R.string.user_dict_candidate_deleted, Toast.LENGTH_SHORT).show()
                }
                popup?.dismiss()
                onDeleted()
            }
        }
        val buttonRow = LinearLayout(service).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            addView(cancel)
            addView(confirm)
        }
        val card = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(12), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(theme.keyboardColor)
                setStroke(dp(1), (textColor and 0x00FFFFFF) or 0x33000000)
            }
            addView(title, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(message, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(buttonRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }

        popup = PopupWindow(card, dp(300), ViewGroup.LayoutParams.WRAP_CONTENT, false).apply {
            isOutsideTouchable = true
            isFocusable = false
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            elevation = dp(8).toFloat()
        }
        popup.showAtLocation(anchor, Gravity.CENTER, 0, 0)
    }
}
