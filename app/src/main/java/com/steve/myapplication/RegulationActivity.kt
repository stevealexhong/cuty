package com.steve.myapplication

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.annotation.ColorInt
import androidx.core.graphics.toColorInt
import kotlin.math.roundToInt

class RegulationActivity : ComponentActivity() {

    private lateinit var sharedPref: SharedPreferences
    private var mainBackground: GradientDrawable? = null
    private var backgroundFade: TranslucentBackgroundFade? = null

    // 对齐 AppearanceActivity 的主题颜色（改用驼峰命名）
    private val colorBgLavender = "#F3E5F5".toColorInt()
    private val colorCardWhite = "#FFFFFF".toColorInt()
    private val colorAccentPurple = "#CE93D8".toColorInt()
    private val colorTextDarkPurple = "#4A148C".toColorInt()
    private val colorTextWhite = Color.WHITE
    private val cornerRadiusDp = 24f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes.blurBehindRadius = 60
        }

        window.setBackgroundDrawable(GradientDrawable().apply {
            setColor(Color.TRANSPARENT)
        })

        sharedPref = getSharedPreferences("pet_settings", Context.MODE_PRIVATE)

        val scrollView = ScrollView(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.TRANSPARENT)
            isVerticalScrollBarEnabled = false
        }

        // 主容器：淡紫色背景圆角
        val mainLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp2px(24f), dp2px(40f), dp2px(24f), dp2px(40f))

            val margin = dp2px(16f)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(margin, margin, margin, margin)
            }

            background = GradientDrawable().apply {
                setColor(colorBgLavender)
                cornerRadius = dp2px(cornerRadiusDp).toFloat()
                setStroke(dp2px(1.5f), Color.WHITE)
            }.also { mainBackground = it }
            backgroundFade = TranslucentBackgroundFade({ alpha ->
                mainBackground?.alpha = (alpha * 255f).roundToInt().coerceIn(0, 255)
            })
        }
        scrollView.addView(mainLayout)

        // 标题卡片
        val titleContainer = createCardContainer(this)
        val titleView = TextView(this).apply {
            text = "⚙️ 桌宠调节"
            textSize = 20f
            setTextColor(colorTextDarkPurple)
            gravity = Gravity.CENTER
            paint.isFakeBoldText = true
        }
        titleContainer.addView(titleView)
        mainLayout.addView(titleContainer)

        // 移动频率调节卡片
        mainLayout.addView(createSeekBarCard(
            "移动频率 (ms)",
            "frequency",
            500,
            5000,
            2000,
            "${sharedPref.getInt("frequency", 2000)}"
        ))

        // 单次移动距离调节卡片
        mainLayout.addView(createSeekBarCard(
            "单次移动距离 (dp)",
            "move_distance",
            5,
            50,
            20,
            "${sharedPref.getInt("move_distance", 20)}"
        ))

        // 透明度调节卡片
        mainLayout.addView(createSeekBarCard(
            "桌宠透明度",
            "opacity",
            30,
            100,
            85,
            "${sharedPref.getInt("opacity", 85)}"
        ))

        // 返回按钮（直接使用紫色按钮，不需要卡片包裹）
        val btnBack = createStyledButton(this, "← 返回", colorAccentPurple)
        btnBack.setOnClickListener {
            showUpdatedToast()
            finish()
        }
        val btnParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            setMargins(0, dp2px(8f), 0, 0)
        }
        btnBack.layoutParams = btnParams
        mainLayout.addView(btnBack)

        setContentView(scrollView)

        // 入场动画
        mainLayout.alpha = 0f
        mainLayout.translationY = dp2px(16f).toFloat()
        mainLayout.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(420)
            .setInterpolator(DecelerateInterpolator())
            .start()

        // 使用 OnBackPressedDispatcher 处理返回事件（兼容新版 Android）
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                showUpdatedToast()
                finish()
            }
        })
    }

    override fun onResume() {
        super.onResume()
        // 每次进入调节页都从完全不透明重新渐隐为半透明（只影响背景，不影响文字和控件）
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

    // 移除原有的 onBackPressed() 重写，由上面的回调替代

    private fun showUpdatedToast() {
        Toast.makeText(this, "设置已更新", Toast.LENGTH_SHORT).show()  // 补上 .show()
    }

    /**
     * 创建白色圆角卡片容器（与 AppearanceActivity 一致）
     */
    private fun createCardContainer(context: Context): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp2px(16f), dp2px(16f), dp2px(16f), dp2px(16f))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 0, 0, dp2px(16f))
            }
            background = GradientDrawable().apply {
                setColor(colorCardWhite)
                alpha = 200
                cornerRadius = dp2px(cornerRadiusDp - 8f).toFloat()
                setStroke(dp2px(1f), Color.WHITE)
            }
        }
    }

    /**
     * 创建一个 SeekBar 调节项，并包裹在卡片内
     */
    private fun createSeekBarCard(
        title: String,
        key: String,
        min: Int,
        max: Int,
        default: Int,
        initialValue: String
    ): LinearLayout {
        val card = createCardContainer(this)

        // 获取实际存储的值
        val currentValue = sharedPref.getInt(key, default)

        // 标题和数值行
        val labelLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp2px(8f))
        }

        val titleView = TextView(this).apply {
            text = title
            textSize = 16f
            setTextColor(colorTextDarkPurple)

            val params = LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
            )
            layoutParams = params
        }
        labelLayout.addView(titleView)

        val valueView = TextView(this).apply {
            text = initialValue  // 使用传入的initialValue显示当前值
            textSize = 16f
            setTextColor(colorTextDarkPurple)
            gravity = Gravity.END
        }
        labelLayout.addView(valueView)
        card.addView(labelLayout)

        // SeekBar - 使用实际存储的值计算进度
        val seekBar = SeekBar(this).apply {
            // 使用从SharedPreferences读取的实际值来计算进度
            val progressValue = (currentValue - min) * 100 / (max - min)
            progress = progressValue
            setPadding(0, dp2px(4f), 0, 0)

            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val value = min + (max - min) * progress / 100
                    valueView.text = value.toString()

                    if (fromUser) {
                        sharedPref.edit().putInt(key, value).apply()
                        sendUpdateBroadcast()
                    }
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        card.addView(seekBar)

        return card
    }

    /**
     * 创建紫色实心圆角按钮（与 AppearanceActivity 完全一致）
     */
    private fun createStyledButton(context: Context, textContent: String, @ColorInt baseColor: Int): Button {
        val pressedColor = darkenColor(baseColor, 0.9f)

        return Button(context).apply {
            text = textContent
            textSize = 15f
            setTextColor(colorTextWhite)
            setPadding(dp2px(16f), dp2px(12f), dp2px(16f), dp2px(12f))
            setAllCaps(false)

            val radius = dp2px(14f).toFloat()

            val normalDrawable = GradientDrawable().apply {
                setColor(baseColor)
                cornerRadius = radius
                setStroke(dp2px(1f), "#20FFFFFF".toColorInt())
            }

            val pressedDrawable = GradientDrawable().apply {
                setColor(pressedColor)
                cornerRadius = radius
            }

            background = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_pressed), pressedDrawable)
                addState(intArrayOf(), normalDrawable)
            }

            stateListAnimator = null
        }
    }

    private fun sendUpdateBroadcast() {
        val intent = Intent("com.steve.myapplication.UPDATE_SETTINGS")
        intent.setPackage(packageName)
        sendBroadcast(intent)
    }

    private fun dp2px(dp: Float): Int {
        return (dp * resources.displayMetrics.density + 0.5f).toInt()
    }

    @ColorInt
    private fun darkenColor(@ColorInt color: Int, factor: Float): Int {
        val a = Color.alpha(color)
        val r = (Color.red(color) * factor).toInt()
        val g = (Color.green(color) * factor).toInt()
        val b = (Color.blue(color) * factor).toInt()
        return Color.argb(a, r, g, b)
    }
}
