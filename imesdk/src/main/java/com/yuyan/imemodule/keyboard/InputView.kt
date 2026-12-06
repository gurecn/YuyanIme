package com.yuyan.imemodule.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RelativeLayout
import androidx.core.graphics.drawable.toDrawable
import androidx.core.graphics.scale
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.get
import androidx.core.view.postDelayed
import com.yuyan.imemodule.R
import com.yuyan.imemodule.application.CustomConstant
import com.yuyan.imemodule.callback.CandidateViewListener
import com.yuyan.imemodule.callback.IKeyboardView
import com.yuyan.imemodule.callback.IResponseKeyEvent
import com.yuyan.imemodule.data.emojicon.EmojiconData.SymbolPreset
import com.yuyan.imemodule.data.theme.ThemeManager
import com.yuyan.imemodule.database.DataBaseKT
import com.yuyan.imemodule.entity.StringQueue
import com.yuyan.imemodule.entity.keyboard.SoftKey
import com.yuyan.imemodule.keyboard.container.BaseContainer
import com.yuyan.imemodule.keyboard.container.CandidatesContainer
import com.yuyan.imemodule.keyboard.container.ClipBoardContainer
import com.yuyan.imemodule.keyboard.container.SettingsContainer
import com.yuyan.imemodule.keyboard.container.SymbolContainer
import com.yuyan.imemodule.keyboard.container.T9TextContainer
import com.yuyan.imemodule.keyboard.target.ImeConnectionTarget
import com.yuyan.imemodule.keyboard.target.PhraseEditTarget
import com.yuyan.imemodule.keyboard.target.TextTarget
import com.yuyan.imemodule.manager.InputModeSwitcher
import com.yuyan.imemodule.prefs.AppPrefs.Companion.getInstance
import com.yuyan.imemodule.prefs.InputFeedbacks
import com.yuyan.imemodule.prefs.behavior.KeyboardOneHandedMod
import com.yuyan.imemodule.prefs.behavior.PopupMenuMode
import com.yuyan.imemodule.prefs.behavior.SkbMenuMode
import com.yuyan.imemodule.service.DictDecoder
import com.yuyan.imemodule.service.ImeService
import com.yuyan.imemodule.service.InputDispatcher
import com.yuyan.imemodule.service.UserDictCandidateDeleter
import com.yuyan.imemodule.singleton.EnvironmentSingleton
import com.yuyan.imemodule.utils.InputMethodUtil
import com.yuyan.imemodule.utils.KeyboardLoaderUtil
import com.yuyan.imemodule.view.CandidatesBar
import com.yuyan.imemodule.view.FullDisplayKeyboardBar
import com.yuyan.imemodule.view.PhraseEditorPanel
import com.yuyan.imemodule.view.popup.PopupComponent
import com.yuyan.imemodule.view.preference.ManagedPreference
import com.yuyan.inputmethod.PhraseStore
import com.yuyan.inputmethod.RimeEngine
import com.yuyan.inputmethod.core.CandidateListItem
import splitties.views.bottomPadding
import splitties.views.rightPadding
import kotlin.math.absoluteValue

/**
 * 输入法主界面。
 * 包含拼音显示、候选词栏、键盘界面等。
 */
@SuppressLint("ViewConstructor")
class InputView(context: Context, private val service: ImeService) : IKeyboardView(context), IResponseKeyEvent {
    private val appPrefs = getInstance()
    private val clipboardItemTimeout = appPrefs.clipboard.clipboardItemTimeout.getValue()
    private var chinesePrediction = true
    private val imeTarget: TextTarget = ImeConnectionTarget(service)
    private var textTarget: TextTarget = imeTarget
    private val phraseEditor: PhraseEditorPanel
    private val mChoiceNotifier = ChoiceNotifier()
    var mSkbRoot: RelativeLayout
    var mSkbCandidatesBarView: CandidatesBar
    private var mHoderLayoutLeft: LinearLayout
    private var mHoderLayoutRight: LinearLayout
    private lateinit var mOnehandHoderLayout: LinearLayout
    private var mLlKeyboardBottomHolder: LinearLayout
    private var mInputKeyboardContainer: RelativeLayout
    private lateinit var mRightPaddingKey: ManagedPreference.PInt
    private lateinit var mBottomPaddingKey: ManagedPreference.PInt
    private var mFullDisplayKeyboardBar: FullDisplayKeyboardBar? = null
    var hasSelection = false
    var hasSelectionAll = false
    // 记录删除内容
    private val textBeforeCursors = StringQueue(50)

    init {
        initNavbarBackground(service)
        mSkbRoot = LayoutInflater.from(context).inflate(R.layout.sdk_skb_container, this, false) as RelativeLayout
        phraseEditor = PhraseEditorPanel(this, mSkbRoot)
        addView(mSkbRoot)
        mSkbCandidatesBarView = mSkbRoot.findViewById(R.id.candidates_bar)
        mHoderLayoutLeft = mSkbRoot.findViewById(R.id.ll_skb_holder_layout_left)
        mHoderLayoutRight = mSkbRoot.findViewById(R.id.ll_skb_holder_layout_right)
        mInputKeyboardContainer = mSkbRoot.findViewById(R.id.ll_input_keyboard_container)
        mLlKeyboardBottomHolder = mSkbRoot.findViewById(R.id.iv_keyboard_holder)
        KeyboardManager.instance.setData(mSkbRoot.findViewById(R.id.skb_input_keyboard_view), this)
        PopupComponent.get().root.let { root ->
            root.parent?.let { (it as ViewGroup).removeView(root) }
            addView(root, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                addRule(ALIGN_BOTTOM, mSkbRoot.id)
                addRule(ALIGN_LEFT, mSkbRoot.id)
            })
        }
        initView(context)
    }

    override fun onCandidateChanged() {
        updateCandidateBar()
        (KeyboardManager.instance.currentContainer as? CandidatesContainer)?.showCandidatesView()
    }

    @SuppressLint("ClickableViewAccessibility")
    fun initView(context: Context) {
        phraseEditor.syncVisibility()
        mSkbCandidatesBarView.initialize(mChoiceNotifier)
        val env = EnvironmentSingleton.instance
        val keyboardSetting = appPrefs.keyboardSetting
        val oneHandedModSwitch = keyboardSetting.oneHandedModSwitch.getValue()
        val oneHandedMod = keyboardSetting.oneHandedMod.getValue()
        if (::mOnehandHoderLayout.isInitialized) mOnehandHoderLayout.visibility = GONE
        if (oneHandedModSwitch) {
            mOnehandHoderLayout = if (oneHandedMod == KeyboardOneHandedMod.LEFT) mHoderLayoutRight else mHoderLayoutLeft
            mOnehandHoderLayout.apply {
                visibility = VISIBLE
                get(0).setOnClickListener { onClick(it) }
                get(1).setOnClickListener { onClick(it) }
                (get(1) as ImageButton).setImageResource(
                    if (oneHandedMod == KeyboardOneHandedMod.LEFT) R.drawable.ic_menu_one_hand_right else R.drawable.ic_menu_one_hand
                )
                layoutParams = layoutParams.apply {
                    width = env.holderWidth
                    height = env.skbHeight
                }
            }
        }
        mLlKeyboardBottomHolder.removeAllViews()
        mLlKeyboardBottomHolder.layoutParams.width = env.skbWidth
        mInputKeyboardContainer.layoutParams.width = env.inputAreaWidth
        if (env.keyboardModeFloat) {
            val isLand = env.isLandscape
            val internal = appPrefs.internal
            mBottomPaddingKey = if (isLand) internal.keyboardBottomPaddingLandscapeFloat else internal.keyboardBottomPaddingFloat
            mRightPaddingKey = if (isLand) internal.keyboardRightPaddingLandscapeFloat else internal.keyboardRightPaddingFloat

            bottomPadding = mBottomPaddingKey.getValue()
            rightPadding = mRightPaddingKey.getValue()
            mSkbRoot.bottomPadding = 0
            mSkbRoot.rightPadding = 0

            val mIvKeyboardMove = ImageView(context).apply {
                setImageResource(R.drawable.ic_horizontal_line)
                isClickable = true
                isEnabled = true
            }
            mLlKeyboardBottomHolder.addView(mIvKeyboardMove)
            mIvKeyboardMove.setOnTouchListener { _, event -> onMoveKeyboardEvent(event) }
        } else {
            val fullDisplayEnable = appPrefs.internal.fullDisplayKeyboardEnable.getValue()
            if (fullDisplayEnable && !env.isLandscape) {
                mFullDisplayKeyboardBar = FullDisplayKeyboardBar(context, this)
                mLlKeyboardBottomHolder.addView(mFullDisplayKeyboardBar)
            }
            bottomPadding = 0
            rightPadding = 0
            mBottomPaddingKey = appPrefs.internal.keyboardBottomPadding
            mRightPaddingKey = appPrefs.internal.keyboardRightPadding
            mSkbRoot.bottomPadding = mBottomPaddingKey.getValue()
            mSkbRoot.rightPadding = mRightPaddingKey.getValue()
        }
        applyBottomHolderHeight()
        KeyboardManager.instance.switchKeyboard()
        updateTheme()
        refreshNavbarInsets()
    }

    private var initialTouchX = 0f
    private var initialTouchY = 0f
    private var rightPaddingValue = 0
    private var bottomPaddingValue = 0
    private var mSkbRootHeight = 0
    private var mSkbRootWidth = 0

    private fun onMoveKeyboardEvent(event: MotionEvent?): Boolean {
        when (event?.action) {
            MotionEvent.ACTION_DOWN -> {
                bottomPaddingValue = mBottomPaddingKey.getValue()
                rightPaddingValue = mRightPaddingKey.getValue()
                initialTouchX = event.rawX
                initialTouchY = event.rawY
                mSkbRootHeight = mSkbRoot.height
                mSkbRootWidth = mSkbRoot.width
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - initialTouchX
                val dy = event.rawY - initialTouchY
                val env = EnvironmentSingleton.instance

                if (dx.absoluteValue > 10) {
                    rightPaddingValue = (rightPaddingValue - dx.toInt()).coerceIn(0, this.width - mSkbRootWidth)
                    initialTouchX = event.rawX
                    if (env.keyboardModeFloat) rightPadding = rightPaddingValue else mSkbRoot.rightPadding = rightPaddingValue
                }
                if (dy.absoluteValue > 10) {
                    bottomPaddingValue = (bottomPaddingValue - dy.toInt()).coerceIn(0, this.height - mSkbRootHeight)
                    initialTouchY = event.rawY
                    if (env.keyboardModeFloat) bottomPadding = bottomPaddingValue else mSkbRoot.bottomPadding = bottomPaddingValue
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                mRightPaddingKey.setValue(rightPaddingValue)
                mBottomPaddingKey.setValue(bottomPaddingValue)
            }
        }
        return false
    }

    override fun updateTheme() {
        setBackgroundResource(android.R.color.transparent)
        val activeTheme = ThemeManager.activeTheme
        // 系统栏外观跟随键盘主题明暗，避免暗色键盘下系统把导航栏画成浅色底
        service.window.window?.let { win ->
            WindowCompat.getInsetsController(win, this).isAppearanceLightNavigationBars = !activeTheme.isDark
        }
        val keyTextColor = activeTheme.keyTextColor
        val env = EnvironmentSingleton.instance
        val background = activeTheme.backgroundDrawable(ThemeManager.prefs.keyBorder.getValue())
        if (background is BitmapDrawable) {
            val scaledBitmap = background.bitmap.scale(env.skbWidth, env.inputAreaHeight)
            mSkbRoot.background = scaledBitmap.toDrawable(context.resources).apply {
                colorFilter = background.colorFilter
            }
        } else {
            mSkbRoot.background = background
        }
        mSkbCandidatesBarView.updateTheme(keyTextColor)
        if (::mOnehandHoderLayout.isInitialized) {
            (mOnehandHoderLayout[0] as ImageButton).drawable?.setTint(keyTextColor)
            (mOnehandHoderLayout[1] as ImageButton).drawable?.setTint(keyTextColor)
        }
        mFullDisplayKeyboardBar?.updateTheme(keyTextColor)
        phraseEditor.updateTheme(activeTheme)
    }

    private fun onClick(view: View) {
        val keyboardSetting = appPrefs.keyboardSetting
        if (view.id == R.id.ib_holder_one_hand_none) {
            keyboardSetting.oneHandedModSwitch.setValue(!keyboardSetting.oneHandedModSwitch.getValue())
        } else {
            val currentMod = keyboardSetting.oneHandedMod.getValue()
            keyboardSetting.oneHandedMod.setValue(if (currentMod == KeyboardOneHandedMod.LEFT) KeyboardOneHandedMod.RIGHT else KeyboardOneHandedMod.LEFT)
        }
        EnvironmentSingleton.instance.initData()
        KeyboardLoaderUtil.instance.clearKeyboardMap()
        KeyboardManager.instance.apply {
            clearKeyboard()
            switchKeyboard()
        }
    }

    override fun responseLongKeyEvent(result: Pair<PopupMenuMode, String>) {
        val (mode, value) = result
        if (mode != PopupMenuMode.None && !DictDecoder.isAssociate && !DictDecoder.isCandidatesEmpty) {
            if (InputModeSwitcher.isChinese || InputModeSwitcher.isEnglish) chooseAndUpdate()
        }

        when (mode) {
            PopupMenuMode.Text -> if (SymbolPreset.containsKey(value)) commitPairSymbol(value) else commitText(value)
            PopupMenuMode.SwitchIME -> InputMethodUtil.showPicker()
            PopupMenuMode.EMOJI -> onSettingsMenuClick(SkbMenuMode.Emojicon)
            PopupMenuMode.EnglishCell -> {
                val pref = appPrefs.input.abcSearchEnglishCell
                pref.setValue(!pref.getValue())
                KeyboardManager.instance.switchKeyboard()
            }
            PopupMenuMode.Clear -> textTarget.clear()?.takeIf { it.isNotEmpty() }?.let { textBeforeCursors.push(it) }
            PopupMenuMode.Revertl -> if (!textTarget.isLocalEditor) {
                textBeforeCursors.popInReverseOrder()?.takeIf { it.isNotEmpty() }?.let {
                    if (!textTarget.restore(it)) textBeforeCursors.push(it)
                }
            }
            PopupMenuMode.Enter -> commitText("\n")
            else -> {}
        }
        if (mode == PopupMenuMode.Clear) resetToIdleState()
    }

    override fun responseHandwritingResultEvent(words: Array<CandidateListItem>) {
        DictDecoder.cacheCandidates(words)
    }

    override fun responseKeyEvent(sKey: SoftKey) {
        val keyCode = sKey.code
        if(sKey.isUserDefKey)processUserDefKey(keyCode, sKey.keyLabel)
        else if(sKey.isUniStrKey){
            if (!DictDecoder.isAssociate && !DictDecoder.isCandidatesEmpty) chooseAndUpdate()
            sKey.label.takeIf(String::isNotEmpty)?.let {
                if (SymbolPreset.containsKey(it)) commitPairSymbol(it) else commitText(it)
            }
        } else if (keyCode in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 && sKey.keyLabel.isNotEmpty()) {
            commitText(sKey.keyLabel)
        } else {
            val metaState = when(InputDispatcher.getCurrentRimeSchema()) {
                CustomConstant.SCHEMA_ZH_T9, CustomConstant.SCHEMA_ZH_STROKE, CustomConstant.SCHEMA_ZH_DOUBLE_LX17 -> KeyEvent.META_CAPS_LOCK_ON
                else -> InputModeSwitcher.mToggleStates.modifiers
            }
            processKeyUp(KeyEvent(0, 0, KeyEvent.ACTION_UP, keyCode, 0, metaState, 0, 0, KeyEvent.FLAG_SOFT_KEYBOARD))
        }
    }


    override fun processKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode >= KeyEvent.KEYCODE_A && keyCode <= KeyEvent.KEYCODE_Z) return true
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_APOSTROPHE, KeyEvent.KEYCODE_SPACE,
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DEL -> return true
            KeyEvent.KEYCODE_BACK -> return service.isInputViewShown
        }
        return false
    }

    override fun processKeyUp(event: KeyEvent): Boolean {
        if(event.isSystem) return processSystemKeys(event)
        else if(isFunctionKey(event.keyCode)){
            processFunctionKey(event)
            return true
        }
        InputModeSwitcher.resetCharCase()
        val englishCellDisable = InputModeSwitcher.isEnglish && !appPrefs.input.abcSearchEnglishCell.getValue()
        return when {
            englishCellDisable -> processEnglishKey(event)
            InputModeSwitcher.isEnglish || InputModeSwitcher.isChinese -> processInput(event)
            else -> processEnglishKey(event)
        }
    }

    private fun processEnglishKey(event: KeyEvent): Boolean {
        val keyCode = event.keyCode
        val keyChar = event.unicodeChar
        val label = keyChar.toChar().toString()
        var result = true
        when {
            keyCode == KeyEvent.KEYCODE_DEL -> deleteTextBeforeCursor()
            keyCode in (KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z) -> {
                textBeforeCursors.clear()
                commitText(label)
            }
            keyCode != 0 -> sendKeyEvent(keyCode)
            label.isNotEmpty() -> if (SymbolPreset.containsKey(label)) commitPairSymbol(label) else commitText(label)
            else -> result = false
        }
        return result
    }

    // 系统按键只处理返回键，当点击返回键且软键盘显示时，隐藏键盘并消费事件
    private fun processSystemKeys(event: KeyEvent): Boolean {
        return when (event.keyCode) {
            KeyEvent.KEYCODE_BACK -> if (service.isInputViewShown) { requestHideSelf(); true } else false
            else -> false
        }
    }

    fun isFunctionKey(keyCode: Int): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_CLEAR, KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT, KeyEvent.KEYCODE_LANGUAGE_SWITCH, KeyEvent.KEYCODE_SYM,
            KeyEvent.KEYCODE_PICTSYMBOLS, KeyEvent.KEYCODE_NUM -> return true
        }
        return false
    }

    private fun processFunctionKey(event: KeyEvent) {
        when (val keyCode = event.keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_SPACE -> {
                if (DictDecoder.isCandidatesEmpty || DictDecoder.isAssociate) {
                    sendKeyEvent(keyCode)
                    resetToIdleState()
                }
                else chooseAndUpdate()
            }
            KeyEvent.KEYCODE_CLEAR -> resetToIdleState()
            KeyEvent.KEYCODE_ENTER -> {
                if (DictDecoder.isCandidatesEmpty || DictDecoder.isAssociate) sendKeyEvent(keyCode)
                else commitDecInfoText(DictDecoder.composingStrForCommit)
                resetToIdleState()
            }
            KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT -> {
                if(InputModeSwitcher.isChinese && !InputDispatcher.isFinish) processInput(KeyEvent(0, 0, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_APOSTROPHE, 0, 0, 0, 0, KeyEvent.FLAG_SOFT_KEYBOARD))
                else InputModeSwitcher.processShiftKey(keyCode)
            }
        }
    }


    private fun processUserDefKey(keyCode: Int, label: String) {
        when {
            keyCode == InputModeSwitcher.USER_KEYCODE_CURSOR_DIRECTION -> {
                resetToIdleState()
                return
            }
            !DictDecoder.isAssociate && !DictDecoder.isCandidatesEmpty -> {
                if (InputModeSwitcher.isChinese || InputModeSwitcher.isEnglish) chooseAndUpdate()
            }
        }

        when (keyCode) {
            InputModeSwitcher.USER_KEYCODE_SYMBOL -> {
                KeyboardManager.instance.switchKeyboard(KeyboardManager.KeyboardType.SYMBOL)
                (KeyboardManager.instance.currentContainer as? SymbolContainer)?.setSymbolsView()
            }
            InputModeSwitcher.USER_KEYCODE_EMOJI -> onSettingsMenuClick(SkbMenuMode.Emojicon)
            in InputModeSwitcher.USER_KEYCODE_RETURN..InputModeSwitcher.USER_KEYCODE_LANG -> InputModeSwitcher.switchModeForUserKey(keyCode)
            in InputModeSwitcher.USER_KEYCODE_PASTE..InputModeSwitcher.USER_KEYCODE_CUT -> commitTextEditMenu(KeyPreset.textEditMenuPreset[keyCode])
            InputModeSwitcher.USER_KEYCODE_MOVE_START -> textTarget.setSelection(0, if (hasSelection) selEnd else 0)
            InputModeSwitcher.USER_KEYCODE_MOVE_END -> {
                if (hasSelection) {
                    val start = selStart
                    commitTextEditMenu(KeyPreset.textEditMenuPreset[InputModeSwitcher.USER_KEYCODE_SELECT_ALL])
                    postDelayed(100) { textTarget.setSelection(start, selEnd) }
                } else {
                    commitTextEditMenu(KeyPreset.textEditMenuPreset[InputModeSwitcher.USER_KEYCODE_SELECT_ALL])
                    postDelayed(100) { textTarget.sendKey(KeyEvent.KEYCODE_DPAD_RIGHT) }
                }
            }
            InputModeSwitcher.USER_KEYCODE_SELECT_MODE -> {
                hasSelection = !hasSelection
                if (!hasSelection) textTarget.sendKey(KeyEvent.KEYCODE_DPAD_RIGHT)
            }
            InputModeSwitcher.USER_KEYCODE_SELECT_ALL -> {
                hasSelectionAll = !hasSelectionAll
                if (!hasSelectionAll) textTarget.sendKey(KeyEvent.KEYCODE_DPAD_RIGHT)
                else commitTextEditMenu(KeyPreset.textEditMenuPreset[keyCode])
            }
            else -> {
                if(label.isNotEmpty()){
                    if (SymbolPreset.containsKey(label)) commitPairSymbol(label) else commitText(label)
                }
            }
        }
    }

    private fun processInput(event: KeyEvent): Boolean {
        val keyCode = event.keyCode
        val keyChar = event.unicodeChar
        val label = keyChar.toChar().toString()

        return when {
            keyCode == KeyEvent.KEYCODE_DEL -> {
                if (DictDecoder.isCandidatesEmpty || DictDecoder.isAssociate) {
                    deleteTextBeforeCursor()
                } else {
                    InputDispatcher.deleteAction()
                    updateCandidate()
                }
                true
            }
            (Character.isLetterOrDigit(keyChar) && keyCode != KeyEvent.KEYCODE_0) || keyCode == KeyEvent.KEYCODE_APOSTROPHE || keyCode == KeyEvent.KEYCODE_SEMICOLON -> {
                textBeforeCursors.clear()
                InputDispatcher.inputKeyCode(event)
                updateCandidate()
                true
            }
            keyCode != 0 -> {
                if (!DictDecoder.isCandidatesEmpty && !DictDecoder.isAssociate) chooseAndUpdate()
                sendKeyEvent(keyCode)
                resetToIdleState()
                true
            }
            label.isNotEmpty() -> {
                if (!DictDecoder.isCandidatesEmpty && !DictDecoder.isAssociate) chooseAndUpdate()
                if (SymbolPreset.containsKey(label)) commitPairSymbol(label) else commitText(label)
                true
            }
            else -> false
        }
    }

    fun resetToIdleState() {
        resetCandidateWindow()
        if (hasSelectionAll) hasSelectionAll = false
    }

    fun chooseAndUpdate(candId: Int = mSkbCandidatesBarView.getActiveCandNo()) {
        val candidate = DictDecoder.getCandidate(candId)
        if (candidate?.comment == SYMBOL_CANDIDATE_MARK) {
            commitDecInfoText(candidate.text)
            if (!DictDecoder.isAssociate) resetToIdleState()
        } else {
            val choice = DictDecoder.chooseDecodingCandidate(candId)
            if (DictDecoder.isCandidatesEmpty || DictDecoder.isAssociate) {
                KeyboardManager.instance.switchKeyboard()
                (KeyboardManager.instance.currentContainer as? T9TextContainer)?.updateSymbolListView()
                commitDecInfoText(choice)
            } else {
                if (!DictDecoder.isCandidatesEmpty) {
                    (KeyboardManager.instance.currentContainer as? T9TextContainer)?.updateSymbolListView()
                    if (InputModeSwitcher.isEnglish) setComposingText(DictDecoder.composingStrForCommit)
                } else {
                    resetToIdleState()
                }
            }
        }
        // 候选已结束就立即查联想，不必等选区回报的防抖
        if (DictDecoder.isCandidatesEmpty && chinesePrediction && InputModeSwitcher.isChinese && !textTarget.isLocalEditor) {
            service.requestTextBeforeCursor(10) { runAssociation(it) }
        }
    }

    private fun updateCandidate() {
        DictDecoder.updateDecodingCandidate()
        if (!DictDecoder.isCandidatesEmpty) {
            (KeyboardManager.instance.currentContainer as? T9TextContainer)?.updateSymbolListView()
        } else {
            resetToIdleState()
        }
        if (InputModeSwitcher.isEnglish) setComposingText(DictDecoder.composingStrForCommit)
    }

    fun updateCandidateBar() = mSkbCandidatesBarView.scheduleShowCandidates()

    private fun resetCandidateWindow() {
        DictDecoder.reset()
        InputDispatcher.reset()
        lastAssociationText = null // 候选已清，记录的联想文本随之失效
        (KeyboardManager.instance.currentContainer as? T9TextContainer)?.updateSymbolListView()
    }

    inner class ChoiceNotifier internal constructor() : CandidateViewListener {
        override fun onClickChoice(choiceId: Int) {
            InputFeedbacks.clickFeedback(KeyboardManager.instance.currentContainer)
            chooseAndUpdate(choiceId)
        }

        override fun onLongClickChoice(choiceId: Int) {
            UserDictCandidateDeleter.confirmDelete(service, this@InputView, choiceId) {
                updateCandidate()
                updateCandidateBar()
            }
        }

        override fun onClickMore(level: Int) {
            if (level == 0) {
                onSettingsMenuClick(SkbMenuMode.CandidatesMore)
            } else {
                KeyboardManager.instance.switchKeyboard()
                (KeyboardManager.instance.currentContainer as? T9TextContainer)?.updateSymbolListView()
            }
        }

        override fun onClickMenu(skbMenuMode: SkbMenuMode) = onSettingsMenuClick(skbMenuMode)

        override fun onClickClearCandidate() {
            resetToIdleState()
            KeyboardManager.instance.switchKeyboard()
        }

        override fun onClickClearClipBoard() {
            DataBaseKT.instance.clipboardDao().deleteAllExceptKeep()
            (KeyboardManager.instance.currentContainer as? ClipBoardContainer)?.showClipBoardView(SkbMenuMode.ClipBoard)
        }

        override fun isCandidatesRefreshPending(): Boolean = pendingAssociationText != null

        override fun onBarMenuChanged() {
            (KeyboardManager.instance.currentContainer as? SettingsContainer)?.refreshBarMenuState()
        }

        override fun onHeaderBack() {
            when (val container = KeyboardManager.instance.currentContainer) {
                is SettingsContainer -> {
                    mSkbCandidatesBarView.setBarMenuEditMode(false)
                    KeyboardManager.instance.switchKeyboard()
                }
                is ClipBoardContainer -> {
                    KeyboardManager.instance.switchKeyboard()
                }
                is BaseContainer -> container.dismissKeyboardHeight()
                else -> Unit
            }
            InputFeedbacks.hapticFeedback(mSkbCandidatesBarView)
            updateCandidateBar()
        }
    }

    fun onSettingsMenuClick(skbMenuMode: SkbMenuMode, extra: PhraseStore.Entry? = null) {
        if (skbMenuMode == SkbMenuMode.AddPhrases) {
            enterPhrasesEditor(extra)
        } else {
            onSettingsMenuClick(this, skbMenuMode)
            mSkbCandidatesBarView.setBarMenuEditMode(skbMenuMode == SkbMenuMode.Custom)
        }
        mSkbCandidatesBarView.initMenuView()
    }

    private fun enterPhrasesEditor(entry: PhraseStore.Entry?) {
        InputModeSwitcher.isPhrasesEditing = true
        resetToIdleState()
        KeyboardManager.instance.switchKeyboard(InputModeSwitcher.skbImeLayout)
        entry?.let { PhraseStore.remove(it.content) }
        val view = phraseEditor.show(entry)
        textTarget = PhraseEditTarget(view) { exitPhrasesEditor(returnToPhrases = true) }
        initView(context)
        view.requestEditorFocus()
    }

    private fun exitPhrasesEditor(returnToPhrases: Boolean) {
        if (!phraseEditor.isShowing) return
        phraseEditor.hideAndSave()
        InputModeSwitcher.isPhrasesEditing = false
        textTarget = imeTarget
        initView(context)
        if (returnToPhrases) onSettingsMenuClick(SkbMenuMode.Phrases)
    }

    fun selectPrefix(position: Int) {
        InputFeedbacks.clickFeedback(this)
        InputDispatcher.selectPrefix(position)
        updateCandidate()
    }

    override fun showSymbols(symbols: Array<String>) {
        val list = symbols.map { CandidateListItem(SYMBOL_CANDIDATE_MARK, it) }.toTypedArray()
        DictDecoder.cacheCandidates(list, true)
    }

    fun requestHideSelf() = service.requestHideSelf(0)

    fun clearDeletedTextHistory() = textBeforeCursors.clear()

    private fun deleteTextBeforeCursor() {
        textTarget.deleteBackward { deleted -> if (deleted.isNotEmpty()) textBeforeCursors.push(deleted) }
    }

    private fun sendKeyEvent(keyCode: Int) {
        textTarget.sendKey(keyCode, shiftSelection = hasSelection)
        if (keyCode in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_RIGHT && hasSelectionAll) {
            hasSelectionAll = false
        }
    }

    private fun setComposingText(text: CharSequence) {
        textTarget.setComposing(text)
    }

    private fun commitText(text: String) {
        textTarget.commit(text)
    }

    private fun commitPairSymbol(text: String) {
        if (appPrefs.input.symbolPairInput.getValue()) {
            textTarget.commit(text + SymbolPreset[text]!!)
            postDelayed(300) { textTarget.sendKey(KeyEvent.KEYCODE_DPAD_LEFT) }
        } else {
            textTarget.commit(text)
        }
    }

    private fun commitTextEditMenu(id: Int?) {
        id?.let { textTarget.commitEditAction(it) }
    }

    fun performEditorAction(editorAction: Int) = textTarget.performEditorAction(editorAction)

    private fun commitDecInfoText(resultText: String?) {
        resultText ?: return
        textTarget.commit(resultText)
        if (!textTarget.isLocalEditor && InputModeSwitcher.isEnglish) {
            textTarget.finishComposing()
            if(appPrefs.input.abcSpaceAuto.getValue()) textTarget.commit(" ")
            resetToIdleState()
        }
    }

    private fun initNavbarBackground(service: ImeService) {
        service.window.window?.also { win ->
            WindowCompat.setDecorFitsSystemWindows(win, false)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                @Suppress("DEPRECATION")
                win.navigationBarColor = Color.TRANSPARENT
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) win.isNavigationBarContrastEnforced = false
        }

        ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
            updateNavbarBottom(insets)
            insets
        }
    }

    private fun updateNavbarBottom(insets: WindowInsetsCompat?) {
        insets ?: return
        val bottom = maxOf(
            insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom,
            insets.getInsets(WindowInsetsCompat.Type.tappableElement()).bottom,
            insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.navigationBars()).bottom
        ).takeIf { it > 0 } ?: navBarHeightFromResources()
        EnvironmentSingleton.instance.systemNavbarWindowsBottom = bottom
        applyBottomHolderHeight()
    }

    @Suppress("DEPRECATION")
    private fun navBarHeightFromResources(): Int {
        val res = resources
        val showId = res.getIdentifier("config_showNavigationBar", "bool", "android")
        if (showId == 0 || !res.getBoolean(showId)) return 0
        val id = res.getIdentifier(
            if (EnvironmentSingleton.instance.isLandscape) "navigation_bar_height_landscape" else "navigation_bar_height",
            "dimen", "android"
        )
        return if (id > 0) res.getDimensionPixelSize(id) else 0
    }

    private fun refreshNavbarInsets() {
        ViewCompat.getRootWindowInsets(this)?.let(::updateNavbarBottom)
        ViewCompat.requestApplyInsets(this)
    }

    private fun applyBottomHolderHeight() {
        val env = EnvironmentSingleton.instance
        mLlKeyboardBottomHolder.minimumHeight = when {
            env.keyboardModeFloat -> 0
            !env.isLandscape && appPrefs.internal.fullDisplayKeyboardEnable.getValue() ->
                env.heightForFullDisplayBar + env.systemNavbarWindowsBottom
            else -> env.systemNavbarWindowsBottom
        }
    }

    override fun onStartInputView(editorInfo: EditorInfo, restarting: Boolean) {
        if (!restarting) {
            resetToIdleState()
            val clipboard = appPrefs.clipboard
            if (clipboard.clipboardSuggestion.getValue()) {
                val latest = DataBaseKT.instance.clipboardDao().getLatest()
                val shownTime = appPrefs.internal.clipboardSuggestShownTime.getValue()
                if (latest != null && latest.time > shownTime
                    && System.currentTimeMillis() - latest.time <= clipboardItemTimeout * 1000L) {
                    showSymbols(arrayOf(latest.content))
                    appPrefs.internal.clipboardSuggestShownTime.setValue(latest.time)
                }
            }
        }
    }

    override fun onWindowShown() {
        chinesePrediction = appPrefs.input.chinesePrediction.getValue()
        refreshNavbarInsets()
    }

    fun applyFloatingWindowLayout() {
        service.applyFloatingWindowLayout()
    }

    override fun onWindowHidden() {
        cancelAssociation()
        expressionToken++
        exitPhrasesEditor(returnToPhrases = false)
        KeyboardManager.instance.switchKeyboard()
        mSkbCandidatesBarView.setBarMenuEditMode(false)
        resetToIdleState()
    }

    override fun updatePosition(anchor: FloatArray) {}

    override fun getKeyboardRect(): IntArray {
        val env = EnvironmentSingleton.instance
        val location = intArrayOf(0, 0)
        (phraseEditor.visibleView ?: mSkbRoot).getLocationInWindow(location)
        val rootLocation = intArrayOf(0, 0)
        mSkbRoot.getLocationInWindow(rootLocation)
        val rootBottom = rootLocation[1] + mSkbRoot.height
        val height = if (mSkbRoot.height > 0 && rootBottom > location[1]) {
            rootBottom - location[1]
        } else {
            env.skbHeight + env.heightForCandidatesArea
        }
        return intArrayOf(location[0], location[1], env.inputAreaWidth, height)
    }

    override fun setConfiguration(newConfig: Configuration) {
        refreshNavbarInsets()
    }

    private var selStart = 0
    private var selEnd = 0
    private var oldCandidatesEnd = 0

    private var pendingAssociationText: String? = null // 排队待查的光标前文本，滑动光标时被覆盖；非空时候选栏得等结果
    private var lastAssociationText: String? = null    // 最近一次已查联想的文本，迟到的选区回报命中时不再重复查
    private val associationTask = Runnable { runAssociation() }
    private var expressionToken = 0 // 公式扩窗的请求序号，产生新选区后旧回调作废

    override fun onUpdateSelection(oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int, candidatesEnd: Int) {
        selStart = newSelStart
        selEnd = newSelEnd
        expressionToken++
        if (InputModeSwitcher.isEnglish ) {
            if (oldCandidatesEnd == candidatesEnd) {
                textTarget.finishComposing()
                resetToIdleState()
            }
            oldCandidatesEnd = candidatesEnd
            return
        }
        if (oldSelStart == newSelStart) return
        when {
            InputModeSwitcher.isNumberSkb -> {
                cancelAssociation()
                requestExpressionCandidates(RimeEngine.EXPRESSION_INITIAL_WINDOW)
            }
            chinesePrediction && InputModeSwitcher.isChinese -> service.requestTextBeforeCursor(10) { textBeforeCursor ->
                scheduleAssociation(textBeforeCursor)
            }
            else -> {
                cancelAssociation()
                resetCandidateWindow()
            }
        }
    }

    /** 光标移动会连续产生选区回报，联想词查询合并到选区稳定后再执行 */
    private fun scheduleAssociation(textBeforeCursor: String) {
        if (textBeforeCursor == lastAssociationText) return
        pendingAssociationText = textBeforeCursor
        removeCallbacks(associationTask)
        postDelayed(associationTask, ASSOCIATION_PREDICT_DELAY)
    }

    private fun cancelAssociation() {
        pendingAssociationText = null
        lastAssociationText = null
        removeCallbacks(associationTask)
    }

    private fun runAssociation(textBeforeCursor: String? = pendingAssociationText) {
        pendingAssociationText = null
        removeCallbacks(associationTask)
        textBeforeCursor ?: return
        if (!chinesePrediction || !InputModeSwitcher.isChinese) {
            updateCandidateBar()
            return
        }
        lastAssociationText = textBeforeCursor
        if (textBeforeCursor.isBlank()) resetCandidateWindow()
        else {
            InputDispatcher.predictAssociationWords(textBeforeCursor)
            updateCandidate()
        }
    }

    /**
     * 从窗口尾部取算式：表达式顶到窗口左边界就扩大窗口再取一次
     */
    private fun requestExpressionCandidates(window: Int) {
        val token = expressionToken
        service.requestTextBeforeCursor(window) { textBeforeCursor ->
            if (token != expressionToken) return@requestTextBeforeCursor // 选区已变化，丢弃过期结果
            when (val response = RimeEngine.getExpressionCandidates(textBeforeCursor, window)) {
                is RimeEngine.ExpressionResponse.Candidates -> showSymbols(response.values.toTypedArray())
                RimeEngine.ExpressionResponse.None -> resetCandidateWindow()
                RimeEngine.ExpressionResponse.NeedMore -> {
                    val next = RimeEngine.nextExpressionWindow(window)
                    if (next == null) resetCandidateWindow() else requestExpressionCandidates(next)
                }
            }
        }
    }

    private companion object {
        const val ASSOCIATION_PREDICT_DELAY = 100L // 选区停止变化多久后才查联想词
        const val SYMBOL_CANDIDATE_MARK = "symbol"
    }
}