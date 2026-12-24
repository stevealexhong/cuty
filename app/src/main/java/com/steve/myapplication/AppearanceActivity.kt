package com.steve.myapplication

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.AlphaAnimation
import android.view.animation.Animation
import android.view.animation.ScaleAnimation
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.ColorInt
import androidx.core.graphics.toColorInt
import kotlin.math.roundToInt

class AppearanceActivity : ComponentActivity() {

    private val COLOR_BG_LAVENDER = "#F3E5F5".toColorInt()
    private val COLOR_CARD_WHITE = "#FFFFFF".toColorInt()
    private val COLOR_ACCENT_PURPLE = "#CE93D8".toColorInt()
    private val COLOR_TEXT_DARK_PURPLE = "#4A148C".toColorInt()
    private val CORNER_RADIUS_DP = 24f

    // 加载遮罩层
    private lateinit var loadingOverlay: FrameLayout
    private lateinit var progressBar: ProgressBar
    private lateinit var loadingText: TextView
    private var contentBackground: GradientDrawable? = null
    private var backgroundFade: TranslucentBackgroundFade? = null

    private val pickImageLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            // 显示加载动画
            showLoading("正在载入图片...")

            // 在后台线程处理图片
            Thread {
                val success = saveUriToInternalStorage(it)
                Handler(Looper.getMainLooper()).post {
                    hideLoading {
                        if (success) {
                            sendBroadcast(Intent("com.steve.myapplication.UPDATE_LOOK").apply {
                                putExtra("LOOK_MODE", "FILE_NEW_LOOK")
                                setPackage(packageName)
                            })
                            Toast.makeText(this, "外观更新成功！", Toast.LENGTH_SHORT).show()
                            // 添加退出动画
                            exitWithAnimation()
                        } else {
                            Toast.makeText(this, "图片处理失败，请重试", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }.start()
        } ?: Toast.makeText(this, "未选择任何图片", Toast.LENGTH_SHORT).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 窗口模糊效果
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes.blurBehindRadius = 60
        }
        window.setBackgroundDrawable(GradientDrawable().apply { setColor(Color.TRANSPARENT) })

        // 创建主布局
        val mainLayout = createMainLayout()
        setContentView(mainLayout)

        // 添加进入动画
        enterWithAnimation()
    }

    override fun onResume() {
        super.onResume()
        // 每次打开外观页都把背景从不透明渐隐到半透明
        backgroundFade?.start()
    }

    override fun onPause() {
        backgroundFade?.cancel()
        super.onPause()
    }

    override fun onDestroy() {
        backgroundFade?.cancel()
        backgroundFade = null
        super.onDestroy()
    }

    /**
     * 创建主布局（包含内容布局和加载遮罩）
     */
    private fun createMainLayout(): FrameLayout {
        val rootLayout = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // 内容布局
        val contentLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24f.dp(), 40f.dp(), 24f.dp(), 40f.dp())
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(16f.dp(), 16f.dp(), 16f.dp(), 16f.dp())
            }
            background = GradientDrawable().apply {
                setColor(COLOR_BG_LAVENDER)
                cornerRadius = CORNER_RADIUS_DP.dp().toFloat()
                setStroke(1.5f.dp(), Color.WHITE)
            }.also { drawable ->
                contentBackground = drawable
                backgroundFade = TranslucentBackgroundFade({ alpha ->
                    contentBackground?.alpha = (alpha * 255f).roundToInt().coerceIn(0, 255)
                })
            }

            // 标题卡片
            addView(cardContainer().apply {
                addView(TextView(this@AppearanceActivity).apply {
                    text = "外观自定义中心"
                    textSize = 20f
                    setTextColor(COLOR_TEXT_DARK_PURPLE)
                    gravity = Gravity.CENTER
                    paint.isFakeBoldText = true
                })
            })

            // 内容卡片
            addView(cardContainer().apply {
                addView(TextView(this@AppearanceActivity).apply {
                    text = "您可以从相册中选择一张图片来替换桌宠的外观。"
                    textSize = 14f
                    setTextColor(COLOR_TEXT_DARK_PURPLE)
                    setPadding(0, 0, 0, 16f.dp())
                })
                addView(styledButton("选择新图片", COLOR_ACCENT_PURPLE).apply {
                    setOnClickListener { pickImageLauncher.launch("image/*") }
                })
            })
        }

        // 加载遮罩层（初始隐藏）
        loadingOverlay = FrameLayout(this).apply {
            visibility = View.GONE
            setBackgroundColor("#80000000".toColorInt())
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )

            // 加载容器
            val loadingContainer = LinearLayout(this@AppearanceActivity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    gravity = Gravity.CENTER
                }
            }

            // 原生风格圆形进度条
            progressBar = ProgressBar(this@AppearanceActivity).apply {
                // 使用原生环形进度条样式
                indeterminateTintList = android.content.res.ColorStateList.valueOf(COLOR_ACCENT_PURPLE)
                layoutParams = LinearLayout.LayoutParams(
                    80f.dp(),
                    80f.dp()
                ).apply {
                    bottomMargin = 16f.dp()
                }
            }
            loadingContainer.addView(progressBar)

            // 加载文字
            loadingText = TextView(this@AppearanceActivity).apply {
                text = "正在载入..."
                textSize = 16f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
            }
            loadingContainer.addView(loadingText)

            addView(loadingContainer)
        }

        rootLayout.addView(contentLayout)
        rootLayout.addView(loadingOverlay)

        return rootLayout
    }

    /**
     * 显示加载动画
     */
    private fun showLoading(message: String) {
        loadingText.text = message
        loadingOverlay.visibility = View.VISIBLE

        // 淡入动画
        val fadeIn = AlphaAnimation(0f, 1f).apply {
            duration = 300
            interpolator = AccelerateDecelerateInterpolator()
        }
        loadingOverlay.startAnimation(fadeIn)

        // 进度条旋转动画（原生ProgressBar自带动画，不需要额外处理）
    }

    /**
     * 隐藏加载动画
     */
    private fun hideLoading(onComplete: (() -> Unit)? = null) {
        val fadeOut = AlphaAnimation(1f, 0f).apply {
            duration = 300
            interpolator = AccelerateDecelerateInterpolator()
            setAnimationListener(object : Animation.AnimationListener {
                override fun onAnimationStart(animation: Animation?) {}
                override fun onAnimationEnd(animation: Animation?) {
                    loadingOverlay.visibility = View.GONE
                    onComplete?.invoke()
                }
                override fun onAnimationRepeat(animation: Animation?) {}
            })
        }
        loadingOverlay.startAnimation(fadeOut)
    }

    /**
     * 进入动画（缩放效果）
     */
    private fun enterWithAnimation() {
        val contentView = (findViewById<FrameLayout>(android.R.id.content)).getChildAt(0)
        contentView.apply {
            scaleX = 0.8f
            scaleY = 0.8f
            alpha = 0f
            animate()
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .setDuration(400)
                .setInterpolator(AccelerateDecelerateInterpolator())
                .start()
        }
    }

    /**
     * 退出动画（缩放效果）
     */
    private fun exitWithAnimation() {
        val contentView = (findViewById<FrameLayout>(android.R.id.content)).getChildAt(0)
        contentView.animate()
            .scaleX(0.8f)
            .scaleY(0.8f)
            .alpha(0f)
            .setDuration(300)
            .setInterpolator(AccelerateDecelerateInterpolator())
            .withEndAction {
                finish()
            }
            .start()
    }

    // 原有的辅助方法保持不变
    private fun cardContainer() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(16f.dp(), 16f.dp(), 16f.dp(), 16f.dp())
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(0, 0, 0, 16f.dp()) }
        background = GradientDrawable().apply {
            setColor(COLOR_CARD_WHITE)
            alpha = 200
            cornerRadius = (CORNER_RADIUS_DP - 8f).dp().toFloat()
            setStroke(1f.dp(), Color.WHITE)
        }
    }

    private fun styledButton(text: String, @ColorInt baseColor: Int) = Button(this).apply {
        this.text = text
        textSize = 15f
        setTextColor(Color.WHITE)
        setPadding(16f.dp(), 12f.dp(), 16f.dp(), 12f.dp())
        setAllCaps(false)
        val radius = 14f.dp().toFloat()
        background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed),
                GradientDrawable().apply {
                    setColor(darkenColor(baseColor, 0.9f))
                    cornerRadius = radius
                })
            addState(intArrayOf(),
                GradientDrawable().apply {
                    setColor(baseColor)
                    cornerRadius = radius
                    setStroke(1f.dp(), "#20FFFFFF".toColorInt())
                })
        }
        stateListAnimator = null
    }

    private fun saveUriToInternalStorage(uri: Uri): Boolean {
        return PetLookStore.saveImportedLook(this, uri)
    }

    private fun darkenColor(@ColorInt color: Int, factor: Float): Int {
        return Color.argb(
            Color.alpha(color),
            (Color.red(color) * factor).toInt(),
            (Color.green(color) * factor).toInt(),
            (Color.blue(color) * factor).toInt()
        )
    }

    private fun Float.dp() = (this * resources.displayMetrics.density + 0.5f).toInt()
}
