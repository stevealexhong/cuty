package com.steve.myapplication

import android.animation.ValueAnimator
import android.view.animation.DecelerateInterpolator

/**
 * 界面背景的“不透明 → 半透明”渐隐控制器。
 *
 * 每次界面回到前台（onResume）时调用 [start]，背景都会先恢复为完全不透明，
 * 保持 [holdMs] 毫秒的浅色不透明背景后，再逐渐渐隐到半透明；
 * 不区分“第一次打开”和之后每次进入页面，行为完全一致。
 * 界面不可见（onPause）时调用 [cancel]，停止动画，避免在后台白白占用资源。
 */
class TranslucentBackgroundFade(
    private val applyAlpha: (Float) -> Unit,
    private val targetAlpha: Float = DEFAULT_TARGET_ALPHA,
    private val holdMs: Long = DEFAULT_HOLD_MS,
    private val durationMs: Long = DEFAULT_DURATION_MS
) {
    private var animator: ValueAnimator? = null

    fun start() {
        cancel()
        applyAlpha(1f)
        animator = ValueAnimator.ofFloat(1f, targetAlpha).apply {
            // 进入页面后先保持 1 秒完全不透明的浅色背景，再开始渐隐
            startDelay = holdMs
            duration = durationMs
            interpolator = DecelerateInterpolator(1.4f)
            addUpdateListener { applyAlpha(it.animatedValue as Float) }
            start()
        }
    }

    fun cancel() {
        animator?.cancel()
        animator = null
    }

    companion object {
        /** 进入页面后保持完全不透明背景的时长（1 秒）。 */
        const val DEFAULT_HOLD_MS = 1000L
        /** 渐隐结束后背景的最终不透明度（约 42%，半透明）。 */
        const val DEFAULT_TARGET_ALPHA = 0.42f
        /** 从完全不透明渐隐到半透明所用的时长。 */
        const val DEFAULT_DURATION_MS = 1600L
    }
}
