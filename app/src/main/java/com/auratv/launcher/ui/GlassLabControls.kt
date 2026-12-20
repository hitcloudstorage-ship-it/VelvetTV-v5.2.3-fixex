package com.auratv.launcher.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.auratv.launcher.glass.LiquidGlassView
import kotlin.math.roundToInt

/**
 * Reusable 10-foot Apple Liquid Glass controls shared by GlassLabDialog and modals.
 * Enforces >= 13sp typography, >= 44dp D-pad/pointer targets, single-click touch/mouse responsiveness
 * (isFocusableInTouchMode = false), deterministic confirm-key handling, and TalkBack role delegates.
 */
internal object GlassLabControls {

    // Apple Liquid Glass crystal highlight palette (cool frosted translucency + crisp specular rim)
    private const val SEGMENT_SELECTED_BG: Int = 0x3AFFFFFF
    private const val SEGMENT_SELECTED_STROKE: Int = 0xA6FFFFFF.toInt()
    private const val LIQUID_ACCENT_ICE: Int = 0xFF8FD3FF.toInt()
    private const val LIQUID_SWITCH_ON: Int = 0xFF34C759.toInt()
    private const val LIQUID_SWITCH_ON_FOCUSED: Int = 0xFF28B04B.toInt()

    private fun isConfirmKey(keyCode: Int): Boolean =
        keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
            keyCode == KeyEvent.KEYCODE_ENTER ||
            keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
            keyCode == KeyEvent.KEYCODE_BUTTON_A

    fun createSwitchRow(
        context: Context,
        label: String,
        subtitle: String? = null,
        isChecked: () -> Boolean,
        subtitleProvider: (() -> Pair<String, Int>)? = null,
        topMarginDp: Int = 6,
        isDismissing: () -> Boolean,
        refreshCallbacks: MutableList<() -> Unit>,
        onToggle: () -> Unit
    ): LiquidGlassView {
        fun dp(v: Int) = AuraDesignSystem.dp(context, v)
        val rowHeightDp = if (subtitle != null || subtitleProvider != null) 54 else 46

        val pill = LiquidGlassView(context).apply {
            id = View.generateViewId()
            overrideCornerRadiusDp = 14f
            focusScale = 1.02f
            focusLiftDp = 1.5f
            isNestedPill = true
            showTopSpecularGlint = true
            isFocusable = true
            isFocusableInTouchMode = false
            isClickable = true
            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            setPadding(dp(14), dp(6), dp(14), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(rowHeightDp)
            ).apply { topMargin = dp(topMarginDp) }
        }
        AuraDesignSystem.applyRoleDelegate(pill, "android.widget.Switch")
        pill.nextFocusLeftId = pill.id
        pill.nextFocusRightId = pill.id

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val titleTv = TextView(context).apply {
            text = label
            setTextColor(AuraDesignSystem.TEXT_PRIMARY)
            textSize = 14f
            typeface = AuraDesignSystem.TYPE_MEDIUM
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        textCol.addView(titleTv)

        val subTv = if (subtitle != null || subtitleProvider != null) {
            TextView(context).apply {
                text = subtitle.orEmpty()
                setTextColor(AuraDesignSystem.TEXT_SECONDARY)
                textSize = 13f
                typeface = AuraDesignSystem.TYPE_REGULAR
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }.also { textCol.addView(it) }
        } else {
            null
        }

        val sw = GlassSwitchView(context).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(28)).apply {
                marginStart = dp(10)
            }
        }

        var lastSubRestColor = AuraDesignSystem.TEXT_SECONDARY

        fun sync(animateSwitch: Boolean = false) {
            val checked = isChecked()
            val focused = pill.isFocused
            sw.setChecked(checked, animate = animateSwitch)
            sw.setFocused(focused)
            val subInfo = subtitleProvider?.invoke()
            if (subTv != null) {
                if (subInfo != null) {
                    subTv.text = subInfo.first
                    lastSubRestColor = subInfo.second
                }
                subTv.setTextColor(if (focused) AuraDesignSystem.TEXT_ON_LIGHT_SECONDARY else lastSubRestColor)
            }
            val subDesc = subInfo?.first ?: subtitle
            pill.contentDescription = buildString {
                append(label)
                append(", ")
                append(if (checked) "on" else "off")
                if (!subDesc.isNullOrBlank()) {
                    append(". ")
                    append(subDesc)
                }
            }
        }
        sync(animateSwitch = false)
        refreshCallbacks.add { sync(animateSwitch = false) }

        pill.setOnFocusChangeListener { _, hasFocus ->
            pill.isLuminousPill = hasFocus
            titleTv.setTextColor(if (hasFocus) AuraDesignSystem.TEXT_ON_LIGHT else AuraDesignSystem.TEXT_PRIMARY)
            titleTv.typeface = if (hasFocus) AuraDesignSystem.TYPE_BOLD else AuraDesignSystem.TYPE_MEDIUM
            subTv?.setTextColor(if (hasFocus) AuraDesignSystem.TEXT_ON_LIGHT_SECONDARY else lastSubRestColor)
            sw.setFocused(hasFocus)
            pill.invalidate()
        }

        pill.setOnClickListener {
            if (isDismissing()) return@setOnClickListener
            AuraSoundFeedback.playConfirm(context)
            onToggle()
            sync(animateSwitch = true)
        }

        row.addView(textCol)
        row.addView(sw)
        pill.addView(row)
        return pill
    }

    @SuppressLint("ClickableViewAccessibility")
    fun createSliderRow(
        context: Context,
        label: String,
        unit: String,
        minVal: Int,
        maxVal: Int,
        step: Int,
        getter: () -> Int,
        setter: (Int) -> Unit,
        topMarginDp: Int = 8,
        isDismissing: () -> Boolean,
        refreshCallbacks: MutableList<() -> Unit>,
        onFocusChanged: ((Boolean) -> Unit)? = null
    ): LiquidGlassView {
        fun dp(v: Int) = AuraDesignSystem.dp(context, v)
        val rowPill = LiquidGlassView(context).apply {
            id = View.generateViewId()
            overrideCornerRadiusDp = 14f
            focusScale = 1.02f
            focusLiftDp = 1.5f
            isNestedPill = true
            showTopSpecularGlint = true
            isFocusable = true
            isFocusableInTouchMode = false
            isClickable = true
            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            setPadding(dp(14), dp(6), dp(14), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(48)
            ).apply { topMargin = dp(topMarginDp) }
        }
        AuraDesignSystem.applyRoleDelegate(rowPill, "android.widget.SeekBar")
        rowPill.nextFocusLeftId = rowPill.id
        rowPill.nextFocusRightId = rowPill.id

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        val titleTv = TextView(context).apply {
            text = label
            setTextColor(AuraDesignSystem.TEXT_PRIMARY)
            textSize = 13.5f
            typeface = AuraDesignSystem.TYPE_MEDIUM
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            layoutParams = LinearLayout.LayoutParams(dp(106), ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        val sliderBar = GlassSliderBar(context).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            layoutParams = LinearLayout.LayoutParams(0, dp(28), 1f).apply {
                marginStart = dp(6)
                marginEnd = dp(8)
            }
        }
        val valueTv = TextView(context).apply {
            setTextColor(AuraDesignSystem.TEXT_PRIMARY)
            textSize = 13.5f
            typeface = AuraDesignSystem.TYPE_MEDIUM
            gravity = Gravity.END
            maxLines = 1
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            layoutParams = LinearLayout.LayoutParams(dp(84), ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        fun syncSlider(focused: Boolean = rowPill.isFocused) {
            val cur = getter().coerceIn(minVal, maxVal)
            val frac = (cur - minVal).toFloat() / (maxVal - minVal).coerceAtLeast(1).toFloat()
            sliderBar.setProgress(frac)
            valueTv.text = if (focused) "◀ $cur$unit ▶" else "$cur$unit"
            rowPill.contentDescription = "$label: $cur$unit. Press left or right to adjust."
        }
        syncSlider(focused = false)
        refreshCallbacks.add { syncSlider() }

        fun stepValue(delta: Int) {
            val cur = getter()
            val next = (cur + delta).coerceIn(minVal, maxVal)
            if (next != cur) {
                AuraSoundFeedback.playConfirm(context)
                setter(next)
                syncSlider()
            } else {
                AuraSoundFeedback.playBoundaryBump(context)
            }
        }

        fun applyFromPointerX(rawXInPill: Float) {
            val barLeft = sliderBar.left.toFloat()
            val barWidth = sliderBar.width.toFloat()
            if (barWidth <= 1f) return
            val frac = ((rawXInPill - barLeft) / barWidth).coerceIn(0f, 1f)
            val rawVal = minVal + frac * (maxVal - minVal)
            val stepped = (minVal + (((rawVal - minVal) / step).roundToInt() * step)).coerceIn(minVal, maxVal)
            if (stepped != getter()) {
                setter(stepped)
                syncSlider()
            }
        }

        rowPill.setOnFocusChangeListener { _, hasFocus ->
            rowPill.isLuminousPill = hasFocus
            sliderBar.setHighlighted(hasFocus)
            titleTv.setTextColor(if (hasFocus) AuraDesignSystem.TEXT_ON_LIGHT else AuraDesignSystem.TEXT_PRIMARY)
            titleTv.typeface = if (hasFocus) AuraDesignSystem.TYPE_BOLD else AuraDesignSystem.TYPE_MEDIUM
            valueTv.setTextColor(if (hasFocus) AuraDesignSystem.TEXT_ON_LIGHT else AuraDesignSystem.TEXT_PRIMARY)
            valueTv.typeface = if (hasFocus) AuraDesignSystem.TYPE_BOLD else AuraDesignSystem.TYPE_MEDIUM
            syncSlider(focused = hasFocus)
            onFocusChanged?.invoke(hasFocus)
        }

        rowPill.setOnKeyListener { _, keyCode, event ->
            if (isDismissing()) return@setOnKeyListener true
            when {
                keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    if (event.action == KeyEvent.ACTION_UP) return@setOnKeyListener true
                    if (event.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
                    stepValue(if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) -step else step)
                    true
                }
                isConfirmKey(keyCode) -> {
                    if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) return@setOnKeyListener true
                    if (event.action == KeyEvent.ACTION_UP) {
                        rowPill.performClick()
                        return@setOnKeyListener true
                    }
                    false
                }
                else -> false
            }
        }

        rowPill.setOnClickListener {
            if (isDismissing()) return@setOnClickListener
            val cur = getter()
            val next = when {
                cur >= maxVal -> minVal
                cur + step > maxVal -> maxVal
                else -> cur + step
            }
            if (next != cur) {
                AuraSoundFeedback.playConfirm(context)
                setter(next)
                syncSlider()
            }
        }

        // Direct air-mouse / mouse / touch scrubbing across the slider bar area
        var draggingSlider = false
        rowPill.setOnTouchListener { v, event ->
            if (isDismissing()) return@setOnTouchListener true
            val xInRow = event.x - v.paddingLeft
            val inBarBounds = xInRow >= sliderBar.left - dp(10) && xInRow <= sliderBar.right + dp(10)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (inBarBounds) {
                        draggingSlider = true
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                        applyFromPointerX(xInRow)
                        return@setOnTouchListener true
                    }
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    if (draggingSlider) {
                        applyFromPointerX(xInRow)
                        return@setOnTouchListener true
                    }
                    false
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (draggingSlider) {
                        draggingSlider = false
                        v.parent?.requestDisallowInterceptTouchEvent(false)
                        AuraSoundFeedback.playConfirm(context)
                        return@setOnTouchListener true
                    }
                    false
                }
                else -> false
            }
        }

        row.addView(titleTv)
        row.addView(sliderBar)
        row.addView(valueTv)
        rowPill.addView(row)
        return rowPill
    }

    fun <T> createSegmentedTrack(
        context: Context,
        options: List<T>,
        labelOf: (T) -> String,
        selectedValue: () -> T,
        isDismissing: () -> Boolean,
        refreshCallbacks: MutableList<() -> Unit>,
        prismaticPredicate: (T) -> Boolean = { false },
        selectOnFocusMove: Boolean = false,
        onSelected: (T) -> Unit
    ): Pair<LiquidGlassView, List<LiquidGlassView>> {
        fun dp(v: Int) = AuraDesignSystem.dp(context, v)
        fun dpf(v: Float) = AuraDesignSystem.dpf(context, v)
        val track = LiquidGlassView(context).apply {
            overrideCornerRadiusDp = 999f
            enableFocusScale = false
            isNestedPill = true
            showTopSpecularGlint = true
            setPadding(dp(3), dp(3), dp(3), dp(3))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(44)
            )
        }
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        val segments = ArrayList<LiquidGlassView>(options.size)
        for (opt in options) {
            val labelText = labelOf(opt)
            val selectedPillDrawable = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpf(999f)
                setColor(SEGMENT_SELECTED_BG)
                setStroke(dp(1).coerceAtLeast(1), SEGMENT_SELECTED_STROKE)
            }
            val seg = LiquidGlassView(context).apply {
                id = View.generateViewId()
                overrideCornerRadiusDp = 999f
                drawGlassBackdrop = false
                restingBorderAlphaOverride = 0
                focusScale = 1.05f
                focusLiftDp = 1.5f
                showTopSpecularGlint = false
                isFocusable = true
                isFocusableInTouchMode = false
                isClickable = true
                descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                prismaticEdgeOnActive = prismaticPredicate(opt)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            }
            AuraDesignSystem.applyRoleDelegate(seg, "android.widget.Button")
            val labelTv = TextView(context).apply {
                text = labelText
                textSize = 13f
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(dp(4), 0, dp(4), 0)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
            seg.addView(labelTv)
            fun sync(focused: Boolean = seg.isFocused) {
                val selected = selectedValue() == opt
                seg.isLuminousPill = focused
                seg.background = if (selected && !focused) selectedPillDrawable else null
                when {
                    focused -> {
                        labelTv.setTextColor(AuraDesignSystem.TEXT_ON_LIGHT)
                        labelTv.typeface = AuraDesignSystem.TYPE_BOLD
                    }
                    selected -> {
                        labelTv.setTextColor(Color.WHITE)
                        labelTv.typeface = AuraDesignSystem.TYPE_BOLD
                    }
                    else -> {
                        labelTv.setTextColor(AuraDesignSystem.TEXT_SECONDARY)
                        labelTv.typeface = AuraDesignSystem.TYPE_MEDIUM
                    }
                }
                seg.contentDescription = "$labelText${if (selected) ", selected" else ""}"
                seg.invalidate()
            }
            sync(focused = false)
            refreshCallbacks.add { sync() }
            seg.setOnFocusChangeListener { _, hasFocus ->
                sync(focused = hasFocus)
            }
            seg.setOnClickListener {
                if (!isDismissing()) {
                    AuraSoundFeedback.playConfirm(context)
                    onSelected(opt)
                }
            }
            segments.add(seg)
            row.addView(seg)
        }
        for (idx in segments.indices) {
            val seg = segments[idx]
            seg.nextFocusLeftId = if (idx > 0) segments[idx - 1].id else seg.id
            seg.nextFocusRightId = if (idx < segments.lastIndex) segments[idx + 1].id else seg.id
            seg.setOnKeyListener { _, keyCode, event ->
                if (isDismissing()) return@setOnKeyListener true
                when {
                    keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (event.action == KeyEvent.ACTION_UP) return@setOnKeyListener true
                        if (event.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
                        val targetIdx = if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                            (idx - 1).coerceAtLeast(0)
                        } else {
                            (idx + 1).coerceAtMost(segments.lastIndex)
                        }
                        if (targetIdx != idx) {
                            segments[targetIdx].requestFocus()
                            if (selectOnFocusMove) {
                                onSelected(options[targetIdx])
                            }
                        } else {
                            AuraSoundFeedback.playBoundaryBump(context)
                        }
                        true
                    }
                    isConfirmKey(keyCode) -> {
                        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) return@setOnKeyListener true
                        if (event.action == KeyEvent.ACTION_UP) {
                            seg.performClick()
                            return@setOnKeyListener true
                        }
                        false
                    }
                    else -> false
                }
            }
        }
        track.addView(row)
        return track to segments
    }

    fun createCycleRow(
        context: Context,
        label: String,
        valueText: () -> String,
        topMarginDp: Int = 6,
        isDismissing: () -> Boolean,
        refreshCallbacks: MutableList<() -> Unit>,
        onCycle: (delta: Int) -> Unit
    ): LiquidGlassView {
        fun dp(v: Int) = AuraDesignSystem.dp(context, v)
        val pill = LiquidGlassView(context).apply {
            id = View.generateViewId()
            overrideCornerRadiusDp = 14f
            focusScale = 1.02f
            focusLiftDp = 1.5f
            isNestedPill = true
            showTopSpecularGlint = true
            isFocusable = true
            isFocusableInTouchMode = false
            isClickable = true
            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            setPadding(dp(14), dp(6), dp(14), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(46)
            ).apply { topMargin = dp(topMarginDp) }
        }
        AuraDesignSystem.applyRoleDelegate(pill, "android.widget.Button")
        pill.nextFocusLeftId = pill.id
        pill.nextFocusRightId = pill.id

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        val titleTv = TextView(context).apply {
            text = label
            setTextColor(AuraDesignSystem.TEXT_PRIMARY)
            textSize = 14f
            typeface = AuraDesignSystem.TYPE_MEDIUM
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val valTv = TextView(context).apply {
            setTextColor(LIQUID_ACCENT_ICE)
            textSize = 13.5f
            typeface = AuraDesignSystem.TYPE_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(10)
            }
        }
        fun sync() {
            val v = valueText()
            valTv.text = "‹ $v ›"
            pill.contentDescription = "$label: $v. Press OK, left, or right to change."
        }
        sync()
        refreshCallbacks.add { sync() }
        pill.setOnFocusChangeListener { _, hasFocus ->
            pill.isLuminousPill = hasFocus
            titleTv.setTextColor(if (hasFocus) AuraDesignSystem.TEXT_ON_LIGHT else AuraDesignSystem.TEXT_PRIMARY)
            titleTv.typeface = if (hasFocus) AuraDesignSystem.TYPE_BOLD else AuraDesignSystem.TYPE_MEDIUM
            valTv.setTextColor(if (hasFocus) AuraDesignSystem.TEXT_ON_LIGHT else LIQUID_ACCENT_ICE)
            pill.invalidate()
        }
        pill.setOnClickListener {
            if (!isDismissing()) {
                AuraSoundFeedback.playConfirm(context)
                onCycle(1)
                sync()
            }
        }
        pill.setOnKeyListener { _, keyCode, event ->
            if (isDismissing()) return@setOnKeyListener true
            when {
                keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    if (event.action == KeyEvent.ACTION_UP) return@setOnKeyListener true
                    if (event.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
                    AuraSoundFeedback.playConfirm(context)
                    onCycle(if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1)
                    sync()
                    true
                }
                isConfirmKey(keyCode) -> {
                    if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) return@setOnKeyListener true
                    if (event.action == KeyEvent.ACTION_UP) {
                        pill.performClick()
                        return@setOnKeyListener true
                    }
                    false
                }
                else -> false
            }
        }
        row.addView(titleTv)
        row.addView(valTv)
        pill.addView(row)
        return pill
    }

    fun createActionPill(
        context: Context,
        labelText: String,
        marginEndDp: Int,
        iconType: PrismIcons.Type? = null,
        contentDescriptionOverride: String? = null,
        horizontalPadDp: Int = 12,
        isDismissing: () -> Boolean,
        onClick: () -> Unit
    ): LiquidGlassView {
        fun dp(v: Int) = AuraDesignSystem.dp(context, v)
        val pill = LiquidGlassView(context).apply {
            id = View.generateViewId()
            overrideCornerRadiusDp = 999f
            focusScale = 1.03f
            focusLiftDp = 1.5f
            isNestedPill = true
            showTopSpecularGlint = true
            isFocusable = true
            isFocusableInTouchMode = false
            isClickable = true
            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            contentDescription = contentDescriptionOverride ?: labelText
            setPadding(dp(horizontalPadDp), 0, dp(horizontalPadDp), 0)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                marginEnd = dp(marginEndDp)
            }
        }
        AuraDesignSystem.applyRoleDelegate(pill, "android.widget.Button")

        val inner = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        val iconDrawable = iconType?.let { PrismIcons.drawable(it, AuraDesignSystem.TEXT_PRIMARY, dp(15)) }
        val iconView = iconDrawable?.let { d ->
            ImageView(context).apply {
                setImageDrawable(d)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                layoutParams = LinearLayout.LayoutParams(dp(15), dp(15)).apply {
                    marginEnd = dp(if (horizontalPadDp < 10) 4 else 6)
                }
            }
        }
        val tv = TextView(context).apply {
            text = labelText
            setTextColor(AuraDesignSystem.TEXT_PRIMARY)
            textSize = 13.5f
            typeface = AuraDesignSystem.TYPE_MEDIUM
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        pill.setOnFocusChangeListener { _, hasFocus ->
            pill.isLuminousPill = hasFocus
            val fg = if (hasFocus) AuraDesignSystem.TEXT_ON_LIGHT else AuraDesignSystem.TEXT_PRIMARY
            tv.setTextColor(fg)
            tv.typeface = if (hasFocus) AuraDesignSystem.TYPE_BOLD else AuraDesignSystem.TYPE_MEDIUM
            iconDrawable?.setTint(fg)
            iconView?.invalidate()
            pill.invalidate()
        }
        pill.setOnClickListener {
            if (!isDismissing()) {
                AuraSoundFeedback.playConfirm(context)
                onClick()
            }
        }
        if (iconView != null) inner.addView(iconView)
        inner.addView(tv)
        pill.addView(inner)
        return pill
    }

    private fun lerpColor(start: Int, end: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        val a = (Color.alpha(start) + (Color.alpha(end) - Color.alpha(start)) * f).roundToInt()
        val r = (Color.red(start) + (Color.red(end) - Color.red(start)) * f).roundToInt()
        val g = (Color.green(start) + (Color.green(end) - Color.green(start)) * f).roundToInt()
        val b = (Color.blue(start) + (Color.blue(end) - Color.blue(start)) * f).roundToInt()
        return Color.argb(a, r, g, b)
    }

    /**
     * Apple Liquid Glass horizontal slider with frosted specular track, luminous crystalline fill,
     * and tactile liquid-crystal thumb with animated focus halo.
     */
    class GlassSliderBar(context: Context) : View(context) {
        private var progress = 0.5f
        private var highlighted = false
        private var haloProgress = 0f
        private var haloAnimator: ValueAnimator? = null
        private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(54, 255, 255, 255)
            style = Paint.Style.FILL
        }
        private val trackRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(72, 255, 255, 255)
            style = Paint.Style.STROKE
        }
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(235, 245, 250, 255)
            style = Paint.Style.FILL
        }
        private val thumbHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(90, 143, 211, 255)
            style = Paint.Style.FILL
        }
        private val thumbShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(66, 0, 8, 20)
            style = Paint.Style.FILL
        }
        private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        private val thumbRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(190, 255, 255, 255)
            style = Paint.Style.STROKE
        }
        private val trackRect = RectF()
        private val fillRect = RectF()
        private var cachedFillW = -1f
        private var cachedFillH = -1f
        private var cachedFocusFillShader: LinearGradient? = null

        fun setProgress(frac: Float) {
            progress = frac.coerceIn(0f, 1f)
            invalidate()
        }

        fun setHighlighted(active: Boolean) {
            if (highlighted == active) return
            highlighted = active
            haloAnimator?.cancel()
            val target = if (active) 1f else 0f
            val dur = TvDisplayMotion.effectiveDuration(TvDisplayMotion.DUR_MICRO)
            if (dur <= 0L || !isAttachedToWindow) {
                haloProgress = target
                invalidate()
                return
            }
            haloAnimator = ValueAnimator.ofFloat(haloProgress, target).apply {
                duration = dur
                interpolator = TvDisplayMotion.EASE_OUT_QUINT
                addUpdateListener { anim ->
                    haloProgress = anim.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        override fun onDetachedFromWindow() {
            super.onDetachedFromWindow()
            haloAnimator?.cancel()
            haloAnimator = null
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val d = resources.displayMetrics.density
            val hp = haloProgress.coerceIn(0f, 1f)
            val thumbR = (6.8f + 1.4f * hp) * d
            val maxHaloR = 8.4f * 1.55f * d
            val trackH = 5.4f * d
            val cy = h * 0.5f
            val startX = maxHaloR
            val endX = (w - maxHaloR).coerceAtLeast(startX + 1f)
            val thumbX = startX + (endX - startX) * progress

            trackPaint.color = if (hp > 0.5f) Color.argb(46, 14, 17, 24) else Color.argb(56, 255, 255, 255)
            trackRimPaint.strokeWidth = 0.85f * d
            trackRimPaint.color = if (hp > 0.5f) Color.argb(48, 14, 17, 24) else Color.argb(76, 255, 255, 255)

            trackRect.set(startX, cy - trackH * 0.5f, endX, cy + trackH * 0.5f)
            canvas.drawRoundRect(trackRect, trackH * 0.5f, trackH * 0.5f, trackPaint)
            canvas.drawRoundRect(trackRect, trackH * 0.5f, trackH * 0.5f, trackRimPaint)

            if (hp > 0.5f) {
                if (cachedFocusFillShader == null || cachedFillW != w || cachedFillH != h) {
                    cachedFillW = w
                    cachedFillH = h
                    cachedFocusFillShader = LinearGradient(
                        startX, cy, endX, cy,
                        intArrayOf(0xFF0A84FF.toInt(), 0xFF5AC8FA.toInt()),
                        null,
                        Shader.TileMode.CLAMP
                    )
                }
                fillPaint.shader = cachedFocusFillShader
            } else {
                fillPaint.shader = null
                fillPaint.color = Color.argb(236, 242, 248, 255)
            }

            fillRect.set(startX, cy - trackH * 0.5f, thumbX, cy + trackH * 0.5f)
            canvas.drawRoundRect(fillRect, trackH * 0.5f, trackH * 0.5f, fillPaint)

            if (hp > 0.01f) {
                thumbHaloPaint.alpha = (92f * hp).roundToInt()
                val haloR = thumbR * (1.0f + 0.52f * hp)
                canvas.drawCircle(thumbX, cy, haloR, thumbHaloPaint)
            }
            canvas.drawCircle(thumbX, cy + 1.0f * d, thumbR, thumbShadowPaint)
            thumbPaint.color = Color.WHITE
            canvas.drawCircle(thumbX, cy, thumbR, thumbPaint)
            thumbRimPaint.strokeWidth = 1.0f * d
            thumbRimPaint.color = if (hp > 0.5f) Color.argb(140, 10, 132, 255) else Color.argb(180, 255, 255, 255)
            canvas.drawCircle(thumbX, cy, thumbR - 0.5f * d, thumbRimPaint)
        }
    }

    /**
     * Apple Liquid Glass pill switch (iOS 26 / tvOS 26 style) with emerald active fill,
     * frosted glass off-track, specular rim, and floating white thumb.
     */
    class GlassSwitchView(context: Context) : View(context) {
        private var checked = true
        private var focused = false
        private var checkedProgress = 1f
        private var progressAnimator: ValueAnimator? = null
        private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.argb(128, 255, 255, 255)
        }
        private val thumbShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(64, 0, 8, 20)
        }
        private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.WHITE
        }
        private val rect = RectF()

        fun setChecked(isChecked: Boolean, animate: Boolean = false) {
            if (checked == isChecked && (!animate || checkedProgress == (if (isChecked) 1f else 0f))) return
            checked = isChecked
            val target = if (isChecked) 1f else 0f
            progressAnimator?.cancel()
            val dur = if (animate) TvDisplayMotion.effectiveDuration(TvDisplayMotion.DUR_MICRO) else 0L
            if (dur <= 0L || !isAttachedToWindow) {
                checkedProgress = target
                invalidate()
                return
            }
            progressAnimator = ValueAnimator.ofFloat(checkedProgress, target).apply {
                duration = dur
                interpolator = TvDisplayMotion.EASE_OUT_QUINT
                addUpdateListener { anim ->
                    checkedProgress = anim.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        fun setFocused(isFocused: Boolean) {
            if (focused != isFocused) {
                focused = isFocused
                invalidate()
            }
        }

        override fun onDetachedFromWindow() {
            super.onDetachedFromWindow()
            progressAnimator?.cancel()
            progressAnimator = null
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val d = resources.displayMetrics.density
            val p = checkedProgress.coerceIn(0f, 1f)

            val strokeW = (if (focused) 1.5f else 1f) * d
            borderPaint.strokeWidth = strokeW
            val inset = strokeW * 0.5f
            rect.set(inset, inset, w - inset, h - inset)

            val uncheckedTrack = if (focused) Color.argb(54, 14, 17, 24) else Color.argb(54, 255, 255, 255)
            val checkedTrack = if (focused) LIQUID_SWITCH_ON_FOCUSED else LIQUID_SWITCH_ON
            trackPaint.color = lerpColor(uncheckedTrack, checkedTrack, p)

            val restBorder = lerpColor(Color.argb(120, 255, 255, 255), Color.argb(160, 175, 255, 200), p)
            borderPaint.color = if (focused) Color.argb(140, 14, 17, 24) else restBorder

            canvas.drawRoundRect(rect, h * 0.5f, h * 0.5f, trackPaint)
            canvas.drawRoundRect(rect, h * 0.5f, h * 0.5f, borderPaint)

            val pad = 3.0f * d
            val thumbR = (h * 0.5f - pad).coerceAtLeast(2f)
            val leftCx = pad + thumbR
            val rightCx = w - pad - thumbR
            val cx = leftCx + (rightCx - leftCx) * p
            canvas.drawCircle(cx, h * 0.5f + 0.8f * d, thumbR, thumbShadowPaint)
            thumbPaint.color = Color.WHITE
            canvas.drawCircle(cx, h * 0.5f, thumbR, thumbPaint)
        }
    }
}
