package com.steve.myapplication

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.Keyframe
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.os.Vibrator
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.*
import androidx.core.content.ContextCompat
import androidx.core.graphics.toColorInt
import com.bumptech.glide.Glide
import kotlin.math.*
import kotlin.random.Random

class PetService : Service() {

    companion object {
        const val EXTRA_MODE = "extra_mode"
        const val ACTION_TRIGGER_MOTION = "com.steve.myapplication.TRIGGER_MOTION"
        const val EXTRA_MOTION = "extra_motion" // WANDER / SPRINT / JUMP / MINE / ATTACK

        @Volatile
        var isRunning: Boolean = false
            private set

        private const val CLICK_ANIM_MS = 640L
        private const val IDLE_SWAY_MS = 2600L
    }

    private lateinit var wm: WindowManager
    private lateinit var params: WindowManager.LayoutParams
    private lateinit var container: FrameLayout
    private lateinit var pet: View
    private var is3DMode = false
    /** 2D 自定义外观 Bitmap。由本服务持有，替换/销毁桌宠视图时负责回收。 */
    private var lookBitmap: Bitmap? = null

    /** 桌宠窗口的固定尺寸：左右各留 28dp 给点击回弹/拖拽形变，避免缩放时被窗口裁剪。 */
    private val petSize: Int get() = 128.px()
    private val petMargin: Int get() = 40.px()
    private val windowWidth: Int get() = 184.px()
    private fun windowHeight(): Int = petSize + petMargin * 2

    private val tickerHandler = Handler(Looper.getMainLooper())
    private var globalTime = 0f
    private var lastTickNanos = 0L
    private var clickFeedbackUntil = 0L
    private val animationTicker = object : Runnable {
        override fun run() {
            val view = pet
            if (!is3DMode || view !is Minecraft3DView) return

            val now = System.nanoTime()
            val dt = if (lastTickNanos == 0L) {
                0.016f
            } else {
                ((now - lastTickNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
            }
            lastTickNanos = now
            globalTime += dt
            view.animTime = globalTime

            val nowUptime = SystemClock.uptimeMillis()
            if (actionState != "IDLE" && nowUptime >= actionUntil) {
                actionState = "IDLE"
                isSprinting = false
            }

            val clicking = isInteracting || nowUptime < clickFeedbackUntil
            val sprintingNow = actionState == "SPRINT" && nowUptime < actionUntil
            val actingNow = actionState != "IDLE" && nowUptime < actionUntil && !sprintingNow
            val walkingNow = isWandering && !sprintingNow &&
                    (wanderAnim?.isRunning == true || nowUptime < wanderStepUntil)

            view.motionState = when {
                clicking -> "CLICKED"
                actingNow -> actionState
                sprintingNow -> "SPRINT"
                walkingNow -> "WANDER"
                else -> "IDLE"
            }

            if (!isInteracting) {
                val targetYaw = when {
                    clicking -> 0.6f
                    sprintingNow -> 0.6f + sin(globalTime * 2.2f) * 0.12f
                    actionState == "JUMP" || actionState == "ATTACK" -> 0.6f + sin(globalTime * 1.5f) * 0.08f
                    actingNow -> 0.6f
                    walkingNow -> 0.6f + sin(globalTime * 2.0f) * 0.12f
                    else -> 0.6f + sin(globalTime * 0.8f) * 0.18f
                }
                val targetPitch = when {
                    clicking -> -0.2f
                    sprintingNow -> -0.23f
                    actionState == "JUMP" -> -0.24f
                    actingNow -> -0.25f
                    walkingNow -> -0.2f + sin(globalTime * 3.5f) * 0.02f
                    else -> -0.2f + sin(globalTime * 0.55f) * 0.03f
                }
                val smooth = 1f - exp(-dt * 8f)
                view.yaw += (targetYaw - view.yaw) * smooth
                view.pitch += (targetPitch - view.pitch) * smooth
            }

            view.invalidate()
            tickerHandler.postDelayed(this, 16)
        }
    }

    private lateinit var bubble: TextView
    private lateinit var prefs: SharedPreferences

    private val handler = Handler(Looper.getMainLooper())
    private var isWandering = true
    private var isSprinting = false
    private var isInteracting = false
    private var isDragging = false
    private var isClickAnimating = false
    private var wanderStepUntil = 0L
    private var isServiceDestroyed = false
    private var actionState = "IDLE"
    private var actionUntil = 0L

    private var wanderAnim: ValueAnimator? = null
    private var idleAnim: ValueAnimator? = null
    private var clickAnim: ObjectAnimator? = null

    private var longPressTriggered = false
    private var isLongPressMenuShown = false
    private var menuPopup: PopupWindow? = null

    private var keepTouchDisabled = false

    private val longPressRunnable = Runnable {
        longPressTriggered = true
        vibrate(50)
        showMenuWithAnimation()
    }

    private var freq = 2000L
    private var dist = 20
    private var opacity = 0.85f

    private var hideBubbleRunnable: Runnable? = null
    private val clickMessages = arrayOf(
        "嘿！", "好痒~", "别戳我！", "哈哈", "干嘛？", "今天天气真好",
        "再点我就害羞了", "你手累不累？", "喵~", "汪汪！", "别闹~",
        "嘻嘻", "好舒服", "再摸一下", "我饿了", "陪我玩"
    )

    private val wanderTask = object : Runnable {
        override fun run() {
            val now = SystemClock.uptimeMillis()
            if (isWandering && !isInteracting && !isClickAnimating && !isLongPressMenuShown &&
                now >= actionUntil && wanderAnim?.isRunning != true) {
                if (is3DMode) {
                    chooseRandom3DAction()
                } else {
                    startWander(sprint = false)
                }
            }
            handler.postDelayed(this, freq)
        }
    }

    private var mReceiver: BroadcastReceiver? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        isServiceDestroyed = false
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        prefs = getSharedPreferences("pet_settings", MODE_PRIVATE)
        loadPrefs()
        initViews()
        setupParams()
        try {
            wm.addView(container, params)
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "无法显示桌宠：${e.localizedMessage}", Toast.LENGTH_SHORT).show()
            stopSelf()
            return
        }
        setupTouch()
        registerReceivers()
        handler.postDelayed(wanderTask, 1000)
        startWanderShake()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.getStringExtra(EXTRA_MODE)?.let { updateMode(it) }
        intent?.getStringExtra(EXTRA_MOTION)?.let { triggerMotion(it) }
        return START_STICKY
    }

    private fun loadPrefs() {
        freq = prefs.getInt("frequency", 2000).coerceAtLeast(100).toLong()
        dist = prefs.getInt("move_distance", 20).coerceAtLeast(1)
        opacity = prefs.getInt("opacity", 85) / 100f
    }

    private fun initViews() {
        container = FrameLayout(this)
        // 固定窗口尺寸：气泡/文字再长也不会撑大窗口，桌宠不会因布局重排而位移或被裁剪
        container.minimumWidth = windowWidth
        container.minimumHeight = windowHeight()
        reloadPetComponent()

        container.setOnClickListener {
            if (!isInteracting && !isLongPressMenuShown) {
                performClickFeedback()
            }
        }

        bubble = TextView(this).apply {
            setTextColor("#4A148C".toColorInt())
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(12.px(), 6.px(), 12.px(), 6.px())
            background = GradientDrawable().apply {
                cornerRadius = 14.px().toFloat()
                setColor("#F2FFFFFF".toColorInt())
                setStroke(1.px(), "#40CE93D8".toColorInt())
            }
            maxWidth = windowWidth - 16.px()
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            visibility = View.INVISIBLE
        }

        // 气泡以 WRAP_CONTENT 居中显示，但由于容器有固定的最小尺寸，它的出现/消失不会改变窗口布局
        container.addView(
            bubble, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                topMargin = 2.px()
            })
    }

    private fun reloadPetComponent() {
        cancelAction()
        if (::pet.isInitialized) {
            releasePetView()
            container.removeView(pet)
        }

        is3DMode = prefs.getBoolean("is_3d_mode", false)
        val size = petSize

        if (is3DMode) {
            cancelIdleAnimation()
            pet = Minecraft3DView(this).apply {
                alpha = opacity
            }
            tickerHandler.removeCallbacks(animationTicker)
            lastTickNanos = 0L
            tickerHandler.post(animationTicker)
        } else {
            tickerHandler.removeCallbacks(animationTicker)
            pet = ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                alpha = opacity
            }
        }

        container.addView(pet, 0, FrameLayout.LayoutParams(size, size).apply {
            gravity = Gravity.CENTER
            topMargin = petMargin
            bottomMargin = petMargin
        })

        loadCustomLook()
        if (!is3DMode) startWanderShake()
    }

    private fun releasePetView() {
        tickerHandler.removeCallbacks(animationTicker)
        cancelIdleAnimation()
        cancelClickAnimation()
        pet.animate().cancel()
        val view = pet
        if (view is Minecraft3DView) {
            // 释放皮肤贴图、方块贴图与其 Shader，避免原生 Bitmap 内存随每次换装累积
            view.release()
        } else if (view is ImageView) {
            Glide.with(this).clear(view)
            view.setImageDrawable(null)
            lookBitmap?.takeUnless { it.isRecycled }?.recycle()
            lookBitmap = null
        }
    }

    private fun vibrate(ms: Long) {
        @Suppress("DEPRECATION")
        (getSystemService(VIBRATOR_SERVICE) as? Vibrator)?.vibrate(ms)
    }

    private fun performClickFeedback() {
        cancelAction()
        hideBubbleRunnable?.let { handler.removeCallbacks(it) }
        pet.animate().cancel()

        vibrate(30)

        val msg = clickMessages[Random.nextInt(clickMessages.size)]
        showBubble(msg)

        playClickBounce()

        hideBubbleRunnable = Runnable {
            if (!isInteracting) hideBubble()
        }
        handler.postDelayed(hideBubbleRunnable!!, 1800)
    }

    private fun playClickBounce() {
        cancelIdleAnimation()
        cancelClickAnimation()
        pet.animate().cancel()

        pet.rotation = 0f
        pet.scaleX = 1f
        pet.scaleY = 1f
        pet.translationY = 0f

        val scaleX = PropertyValuesHolder.ofKeyframe(
            View.SCALE_X,
            Keyframe.ofFloat(0f, 1f),
            Keyframe.ofFloat(0.22f, 1.24f),
            Keyframe.ofFloat(0.48f, 0.92f),
            Keyframe.ofFloat(0.72f, 1.06f),
            Keyframe.ofFloat(1f, 1f)
        )
        val scaleY = PropertyValuesHolder.ofKeyframe(
            View.SCALE_Y,
            Keyframe.ofFloat(0f, 1f),
            Keyframe.ofFloat(0.22f, 1.18f),
            Keyframe.ofFloat(0.48f, 0.94f),
            Keyframe.ofFloat(0.72f, 1.04f),
            Keyframe.ofFloat(1f, 1f)
        )
        val hop = PropertyValuesHolder.ofKeyframe(
            View.TRANSLATION_Y,
            Keyframe.ofFloat(0f, 0f),
            Keyframe.ofFloat(0.30f, -10.px().toFloat()),
            Keyframe.ofFloat(0.62f, 0f),
            Keyframe.ofFloat(0.78f, -2.px().toFloat()),
            Keyframe.ofFloat(1f, 0f)
        )
        val holders = mutableListOf(scaleX, scaleY, hop)
        if (!is3DMode) {
            holders.add(
                PropertyValuesHolder.ofKeyframe(
                    View.ROTATION,
                    Keyframe.ofFloat(0f, 0f),
                    Keyframe.ofFloat(0.20f, 7f),
                    Keyframe.ofFloat(0.42f, -5.5f),
                    Keyframe.ofFloat(0.62f, 3f),
                    Keyframe.ofFloat(0.80f, -1.5f),
                    Keyframe.ofFloat(1f, 0f)
                )
            )
        }

        val animator = ObjectAnimator.ofPropertyValuesHolder(pet, *holders.toTypedArray()).apply {
            duration = CLICK_ANIM_MS
            interpolator = LinearInterpolator()
        }
        animator.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                if (clickAnim !== animation) return
                clickAnim = null
                isClickAnimating = false
                if (!is3DMode) pet.rotation = 0f
                pet.scaleX = 1f
                pet.scaleY = 1f
                pet.translationY = 0f
                if (!isInteracting && isWandering && !isLongPressMenuShown) {
                    startWanderShake()
                }
            }
        })
        clickAnim = animator
        isClickAnimating = true
        clickFeedbackUntil = SystemClock.uptimeMillis() + CLICK_ANIM_MS
        animator.start()
    }

    private fun cancelClickAnimation() {
        val animator = clickAnim
        clickAnim = null
        isClickAnimating = false
        animator?.cancel()
    }

    private fun showBubble(message: CharSequence) {
        bubble.animate().cancel()
        bubble.text = message
        if (bubble.visibility != View.VISIBLE) {
            bubble.visibility = View.VISIBLE
            bubble.alpha = 0f
            bubble.scaleX = 0.86f
            bubble.scaleY = 0.86f
            bubble.translationY = 8.px().toFloat()
        }
        bubble.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .translationY(0f)
            .setDuration(240)
            .setInterpolator(OvershootInterpolator(1.2f))
            .start()
    }

    private fun hideBubble() {
        if (!::bubble.isInitialized || bubble.visibility != View.VISIBLE) return
        bubble.animate().cancel()
        bubble.animate()
            .alpha(0f)
            .scaleX(0.9f)
            .scaleY(0.9f)
            .translationY(6.px().toFloat())
            .setDuration(220)
            .withEndAction {
                if (!isInteracting) bubble.visibility = View.INVISIBLE
            }
            .start()
    }

    private fun setupParams() {
        val dm = resources.displayMetrics

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = ((dm.widthPixels - windowWidth) / 2).coerceAtLeast(0)
            y = ((dm.heightPixels - windowHeight()) / 2).coerceAtLeast(0)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupTouch() {
        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f

        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    if (isLongPressMenuShown) return@setOnTouchListener false

                    isInteracting = true
                    isDragging = false
                    longPressTriggered = false
                    cancelAction()
                    cancelWanderMotion()
                    cancelClickAnimation()
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY

                    enterHover()
                    handler.postDelayed(longPressRunnable, 600)
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    if (isLongPressMenuShown) return@setOnTouchListener false

                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()

                    if (!isDragging && (abs(dx) > 10 || abs(dy) > 10)) {
                        isDragging = true
                        handler.removeCallbacks(longPressRunnable)
                        pet.animate().cancel()
                        cancelIdleAnimation()
                        if (!is3DMode) {
                            pet.scaleX = 1f
                            pet.scaleY = 1f
                            pet.rotation = 0f
                            pet.translationY = 0f
                        }
                    }

                    if (isDragging) {
                        // 拖动时把窗口限制在屏幕内，避免把桌宠拖出屏幕后找不回来
                        val dm = resources.displayMetrics
                        val w = if (container.width > 0) container.width else windowWidth
                        val h = if (container.height > 0) container.height else windowHeight()
                        params.x = (startX + dx).coerceIn(0, max(0, dm.widthPixels - w))
                        params.y = (startY + dy).coerceIn(0, max(0, dm.heightPixels - h))
                        updateView()
                        applyDragDeformation(dx, dy)
                    }
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (isLongPressMenuShown) return@setOnTouchListener false

                    isInteracting = false
                    val wasDragging = isDragging
                    isDragging = false
                    handler.removeCallbacks(longPressRunnable)

                    val isClick = !wasDragging && !longPressTriggered && event.action == MotionEvent.ACTION_UP
                    if (isClick) {
                        container.performClick()
                    } else {
                        exitHover()
                        resetPetTransform()
                    }
                    true
                }

                else -> false
            }
        }
    }

    private fun applyDragDeformation(totalDx: Int, totalDy: Int) {
        if (is3DMode && pet is Minecraft3DView) {
            val p3d = pet as Minecraft3DView
            p3d.yaw = 0.6f + (totalDx * 0.003f)
            p3d.pitch = (-0.2f + (totalDy * 0.003f)).coerceIn(-1.0f, 1.0f)
        } else {
            val distance = sqrt((totalDx * totalDx + totalDy * totalDy).toDouble())
            val factor = min(1.3f, 1.0f + (distance.toFloat() / 1000f))
            pet.scaleX = factor
            pet.scaleY = 1.0f / factor
            pet.rotation = (totalDx / 14f).coerceIn(-9f, 9f)
        }
    }

    private fun resetPetTransform() {
        if (isServiceDestroyed) return

        cancelIdleAnimation()
        pet.animate().cancel()
        pet.animate()
            .scaleX(1f)
            .scaleY(1f)
            .rotation(0f)
            .translationY(0f)
            .setDuration(280)
            .setInterpolator(OvershootInterpolator(1.1f))
            .withEndAction {
                if (!is3DMode && !isInteracting && isWandering && !isLongPressMenuShown && clickAnim == null) {
                    startWanderShake()
                }
            }
            .start()
    }

    private fun showMenuWithAnimation() {
        isLongPressMenuShown = true
        isInteracting = false
        exitHover(animateBubble = true)

        params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        updateView()

        val menuContent = createMenuContent { index ->
            handleMenuItemClick(index)
            menuPopup?.dismiss()
        }

        menuContent.measure(
            View.MeasureSpec.makeMeasureSpec(220.px(), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val menuHeight = menuContent.measuredHeight

        val popup = PopupWindow(
            menuContent,
            220.px(),
            WindowManager.LayoutParams.WRAP_CONTENT,
            true
        ).apply {
            isOutsideTouchable = true
            isFocusable = true
            windowLayoutType = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            setBackgroundDrawable(null)
        }
        menuPopup = popup

        val location = IntArray(2)
        container.getLocationOnScreen(location)
        val centerX = location[0] + container.width / 2
        val centerY = location[1] + container.height / 2

        menuContent.apply {
            scaleX = 0.5f
            scaleY = 0.5f
            alpha = 0f
            pivotX = 220.px() / 2f
            pivotY = menuHeight / 2f
        }

        popup.showAtLocation(
            container, Gravity.NO_GRAVITY,
            centerX - 110.px(),
            centerY - menuHeight / 2
        )

        menuContent.animate()
            .scaleX(1f)
            .scaleY(1f)
            .alpha(1f)
            .setDuration(300)
            .setInterpolator(OvershootInterpolator(1.2f))
            .start()

        popup.setOnDismissListener {
            isLongPressMenuShown = false
            menuPopup = null

            if (!keepTouchDisabled) {
                params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
                updateView()
                resetPetTransform()
            } else {
                keepTouchDisabled = false
            }
        }
    }

    private fun createMenuContent(onItemClick: (Int) -> Unit): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = 16.px()
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor("#E6FFFFFF".toColorInt())
                cornerRadius = 24.px().toFloat()
                setStroke(1.px(), "#40FFFFFF".toColorInt())
            }

            val items = listOf("进入仅观看模式", "打开控制中心", "还原默认外观", "退出桌宠")
            items.forEachIndexed { i, text ->
                val tv = TextView(this@PetService).apply {
                    this.text = text
                    setTextColor("#4A148C".toColorInt())
                    textSize = 15f
                    gravity = Gravity.CENTER
                    setPadding(0, 12.px(), 0, 12.px())
                    isClickable = true
                    isFocusable = true
                    val outValue = android.util.TypedValue()
                    context.theme.resolveAttribute(
                        android.R.attr.selectableItemBackground,
                        outValue,
                        true
                    )
                    setBackgroundResource(outValue.resourceId)
                }
                addView(tv)
                if (i < items.lastIndex) {
                    addView(View(this@PetService).apply {
                        setBackgroundColor("#20000000".toColorInt())
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            1.px()
                        )
                    })
                }
                tv.setOnClickListener {
                    tv.isEnabled = false
                    onItemClick(i)
                }
            }
        }
    }

    private fun handleMenuItemClick(index: Int) {
        when (index) {
            0 -> {
                keepTouchDisabled = true
                params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                updateView()
                updateMode("GHOST")
            }

            1 -> {
                try {
                    startActivity(Intent(this, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    })
                } catch (e: Exception) {
                    Toast.makeText(
                        this,
                        "打开主界面失败: ${e.localizedMessage}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            2 -> {
                Toast.makeText(this, "还原默认外观", Toast.LENGTH_SHORT).show()
                PetLookStore.lookFile(this).delete()

                prefs.edit().putBoolean("is_3d_mode", false).apply()
                reloadPetComponent()
            }

            3 -> {
                Toast.makeText(this, "退出桌宠", Toast.LENGTH_SHORT).show()
                stopSelf()
            }
        }
    }

    private fun enterHover() {
        stopWanderShake()
        pet.animate().cancel()
        pet.animate()
            .scaleX(1.05f)
            .scaleY(1.05f)
            .rotation(0f)
            .setDuration(200)
            .setInterpolator(OvershootInterpolator())
            .start()
    }

    private fun exitHover(animateBubble: Boolean = true) {
        if (animateBubble) hideBubble()
    }

    private fun startWanderShake() {
        stopWanderShake()
        if (isServiceDestroyed || is3DMode || isInteracting || isClickAnimating || isLongPressMenuShown) return

        idleAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = IDLE_SWAY_MS
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                if (!isInteracting && !isClickAnimating && container.windowToken != null) {
                    val phase = (it.animatedValue as Float) * 2f * PI.toFloat()
                    pet.rotation = sin(phase) * 3f
                    val breathe = 1f + sin(phase * 2f) * 0.018f
                    pet.scaleX = breathe
                    pet.scaleY = breathe
                }
            }
            start()
        }
    }

    private fun cancelIdleAnimation() {
        idleAnim?.cancel()
        idleAnim = null
    }

    private fun stopWanderShake() {
        cancelIdleAnimation()
        if (::pet.isInitialized && !isInteracting && !is3DMode && clickAnim == null) {
            pet.rotation = 0f
            pet.scaleX = 1f
            pet.scaleY = 1f
            pet.translationY = 0f
        }
    }

    private fun cancelWanderMotion() {
        wanderAnim?.cancel()
        wanderAnim = null
        isSprinting = false
        if (::pet.isInitialized && !is3DMode) pet.translationY = 0f
    }

    private fun startWander(sprint: Boolean = false) {
        val dm = resources.displayMetrics
        val speedScale = when {
            !is3DMode -> 1f
            sprint -> 2.2f
            else -> 1.5f
        }
        val maxDist = (dist * dm.density * speedScale).toInt()
        val dx = ((Random.nextFloat() - 0.5f) * maxDist * 2).toInt()
        val dy = ((Random.nextFloat() - 0.5f) * maxDist * 2).toInt()
        val sx = params.x
        val sy = params.y
        val width = if (container.width > 0) container.width else windowWidth
        val height = if (container.height > 0) container.height else windowHeight()
        val tx = (sx + dx).coerceIn(0, max(0, dm.widthPixels - width))
        val ty = (sy + dy).coerceIn(0, max(0, dm.heightPixels - height))
        if (tx == sx && ty == sy) return

        val duration = when {
            is3DMode && sprint -> Minecraft3DView.SPRINT_DURATION_MS
            is3DMode -> 720L
            else -> 380L
        }

        if (is3DMode && sprint) {
            isSprinting = true
            actionState = "SPRINT"
            actionUntil = SystemClock.uptimeMillis() + duration
        } else {
            isSprinting = false
            if (actionState == "SPRINT") actionState = "IDLE"
        }

        wanderAnim?.cancel()
        wanderAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            this.duration = duration
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                if (container.windowToken == null) {
                    it.cancel()
                    return@addUpdateListener
                }
                val f = it.animatedValue as Float
                params.x = (sx + (tx - sx) * f).toInt()
                params.y = (sy + (ty - sy) * f).toInt()
                if (!is3DMode) {
                    pet.translationY = -abs(sin(PI.toFloat() * f)) * 5.px().toFloat()
                }
                updateView()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (wanderAnim === animation) {
                        wanderAnim = null
                        if (!sprint) isSprinting = false
                    }
                }
            })
        }.also { it.start() }
        wanderStepUntil = SystemClock.uptimeMillis() + duration + 80L
    }

    private fun chooseRandom3DAction() {
        val roll = Random.nextFloat()
        when {
            roll < 0.32f -> startWander(sprint = false)
            roll < 0.54f -> startWander(sprint = true)
            roll < 0.72f -> startJumpAction()
            roll < 0.88f -> startMineAction()
            else -> startJumpAttackAction()
        }
    }

    private fun startJumpAction() {
        if (!is3DMode) return
        cancelWanderMotion()
        actionState = "JUMP"
        actionUntil = SystemClock.uptimeMillis() + Minecraft3DView.JUMP_DURATION_MS
    }

    private fun startMineAction() {
        if (!is3DMode) return
        cancelWanderMotion()
        (pet as? Minecraft3DView)?.blockType = Random.nextInt(4)
        actionState = "MINE"
        actionUntil = SystemClock.uptimeMillis() + Minecraft3DView.MINE_DURATION_MS
    }

    private fun startJumpAttackAction() {
        if (!is3DMode) return
        cancelWanderMotion()
        actionState = "ATTACK"
        actionUntil = SystemClock.uptimeMillis() + Minecraft3DView.ATTACK_DURATION_MS
    }

    private fun triggerMotion(motion: String) {
        if (!is3DMode) return
        when (motion.uppercase()) {
            "WANDER" -> startWander(sprint = false)
            "SPRINT" -> startWander(sprint = true)
            "JUMP" -> startJumpAction()
            "MINE" -> startMineAction()
            "ATTACK" -> startJumpAttackAction()
        }
    }

    private fun cancelAction() {
        isSprinting = false
        actionState = "IDLE"
        actionUntil = 0L
    }

    private fun updateView() {
        if (container.windowToken != null) wm.updateViewLayout(container, params)
    }

    private fun updateMode(mode: String) {
        cancelAction()
        when (mode) {
            "WANDER" -> {
                isWandering = true
                isLongPressMenuShown = false
                params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
                updateView()
                startWanderShake()
            }

            "STAY" -> {
                isWandering = false
                isLongPressMenuShown = false
                cancelWanderMotion()
                stopWanderShake()
            }

            "INTERACTIVE" -> {
                isLongPressMenuShown = false
                params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
                updateView()
                isWandering = true
                startWanderShake()
                Toast.makeText(this, "已恢复互动模式", Toast.LENGTH_SHORT).show()
            }

            "GHOST" -> {
                isLongPressMenuShown = false
                params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                updateView()
                isWandering = true
                startWanderShake()
                Toast.makeText(this, "已进入仅观看模式（触摸穿透）", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun loadCustomLook() {
        val file = PetLookStore.lookFile(this)

        if (is3DMode && pet is Minecraft3DView) {
            val p3d = pet as Minecraft3DView
            val skin = PetLookStore.decodeSkin(file)
                ?: BitmapFactory.decodeResource(resources, R.drawable.steve_skin_default, BitmapFactory.Options().apply {
                    inScaled = false
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                })
            skin?.let { p3d.setSkin(it) }
        } else if (pet is ImageView) {
            val p2d = pet as ImageView
            // 2D 显示只需要约 128dp 的分辨率，按需采样解码，避免每次换装都加载原图
            val bitmap = PetLookStore.decodeForDisplay(file, petSize)
            if (bitmap != null) {
                lookBitmap = bitmap
                p2d.setImageBitmap(bitmap)
            } else {
                Glide.with(p2d).asGif().load(R.mipmap.default_pet).into(p2d)
            }
        }
    }

    private fun registerReceivers() {
        val filter = IntentFilter().apply {
            addAction("com.steve.myapplication.CHANGE_MODE")
            addAction("com.steve.myapplication.UPDATE_LOOK")
            addAction("com.steve.myapplication.UPDATE_SETTINGS")
            addAction(ACTION_TRIGGER_MOTION)
        }

        mReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    "com.steve.myapplication.UPDATE_LOOK" -> {
                        if (intent.getStringExtra("LOOK_MODE") == "FILE_NEW_LOOK") {
                            reloadPetComponent()
                        }
                    }
                    "com.steve.myapplication.CHANGE_MODE" -> {
                        intent.getStringExtra("MODE")?.let { updateMode(it) }
                    }
                    "com.steve.myapplication.UPDATE_SETTINGS" -> {
                        loadPrefs()
                        pet.alpha = opacity
                        handler.removeCallbacks(wanderTask)
                        handler.postDelayed(wanderTask, freq)
                    }
                    ACTION_TRIGGER_MOTION -> {
                        intent.getStringExtra(EXTRA_MOTION)?.let { triggerMotion(it) }
                    }
                }
            }
        }

        ContextCompat.registerReceiver(this, mReceiver!!, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onDestroy() {
        isServiceDestroyed = true
        isRunning = false

        mReceiver?.let {
            try {
                unregisterReceiver(it)
            } catch (_: Exception) {}
        }
        mReceiver = null

        tickerHandler.removeCallbacks(animationTicker)
        handler.removeCallbacksAndMessages(null)

        wanderAnim?.cancel()
        wanderAnim = null
        cancelClickAnimation()
        cancelIdleAnimation()
        if (::pet.isInitialized) releasePetView()

        menuPopup?.setOnDismissListener(null)
        menuPopup?.dismiss()
        menuPopup = null

        if (::container.isInitialized && container.windowToken != null) {
            try {
                wm.removeView(container)
            } catch (_: Exception) {}
        }
        super.onDestroy()
    }

    private fun Int.px() = (this * resources.displayMetrics.density).toInt()
}
