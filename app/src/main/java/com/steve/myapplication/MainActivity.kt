package com.steve.myapplication

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.ColorInt
import androidx.core.net.toUri
import androidx.core.graphics.toColorInt

class MainActivity : ComponentActivity() {

    private val COLOR_FROSTED_DARK = "#40FFFFFF".toColorInt()
    private val COLOR_ACCENT_PURPLE = "#B3E1BEE7".toColorInt()
    private val COLOR_TEXT_DARK_PURPLE = "#4A148C".toColorInt()

    private val uiHandler = Handler(Looper.getMainLooper())
    private var backgroundFade: TranslucentBackgroundFade? = null
    private var pendingOverlayPermissionAction: (() -> Unit)? = null

    // 使用官方推荐的 Activity Result API 替代旧的选择器
    private val pickImageLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { processAndSaveLook(it) }
    }

    private val overlayPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (Settings.canDrawOverlays(this)) {
                pendingOverlayPermissionAction?.invoke()
            } else {
                Toast.makeText(this, "未授予悬浮窗权限，桌宠无法启动", Toast.LENGTH_SHORT).show()
            }
            pendingOverlayPermissionAction = null
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 开启系统级全局毛玻璃
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes.blurBehindRadius = 200
        }

        window.setBackgroundDrawable(GradientDrawable().apply {
            setColor(Color.TRANSPARENT)
        })

        // 应用背景：每次回到前台都从完全不透明逐渐过渡为半透明，露出桌宠与桌面
        val rootLayout = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        val backgroundView = View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    "#F3E5F5".toColorInt(),
                    "#E8EAF6".toColorInt(),
                    "#E0F2F1".toColorInt()
                )
            )
        }
        backgroundFade = TranslucentBackgroundFade({ alpha -> backgroundView.alpha = alpha })
        rootLayout.addView(
            backgroundView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        val scrollView = ScrollView(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.TRANSPARENT)
            isVerticalScrollBarEnabled = false
        }

        val mainLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp2px(24f), dp2px(40f), dp2px(24f), dp2px(40f))

            val margin = dp2px(20f)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(margin, margin, margin, margin)
            }
            background = null
        }
        scrollView.addView(mainLayout)

        // ---- 首页按钮构建 ----
        val btnStart = createFrostedButton(this, "启动 / 恢复正常互动", COLOR_ACCENT_PURPLE)
        mainLayout.addView(btnStart)

        val btnGhost = createFrostedButton(this, "进入仅观看模式", COLOR_ACCENT_PURPLE)
        mainLayout.addView(btnGhost)

        val btnAppearance = createFrostedButton(this, "导入桌宠外观 (自动识别2D/3D)", COLOR_ACCENT_PURPLE)
        mainLayout.addView(btnAppearance)

        val btnRegulation = createFrostedButton(this, "调节", COLOR_ACCENT_PURPLE)
        mainLayout.addView(btnRegulation)

        val btnClose = createFrostedButton(this, "关闭桌宠服务", "#EF9A9A".toColorInt())
        mainLayout.addView(btnClose)

        rootLayout.addView(scrollView)
        setContentView(rootLayout)

        // ---- 点击事件绑定 ----
        btnStart.setOnClickListener {
            checkAndStartPet { startPetService("INTERACTIVE") }
        }

        btnGhost.setOnClickListener {
            checkAndStartPet { startPetService("GHOST") }
        }

        btnAppearance.setOnClickListener {
            pickImageLauncher.launch("image/*")
        }

        btnRegulation.setOnClickListener {
            startActivity(Intent(this, RegulationActivity::class.java))
        }

        btnClose.setOnClickListener {
            stopService(Intent(this, PetService::class.java))
            Toast.makeText(this, "已关闭桌宠服务", Toast.LENGTH_SHORT).show()
        }

        // 入场动画
        playContentEntranceAnimation(mainLayout)
    }

    override fun onResume() {
        super.onResume()
        // 每次打开/回到应用都重新开始渐隐，而不是只在第一次创建时执行
        backgroundFade?.start()
    }

    override fun onPause() {
        backgroundFade?.cancel()
        super.onPause()
    }

    override fun onDestroy() {
        backgroundFade?.cancel()
        backgroundFade = null
        uiHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    /**
     * 控件依次淡入并上移，形成轻盈的入场动画
     */
    private fun playContentEntranceAnimation(content: ViewGroup) {
        content.translationY = dp2px(14f).toFloat()
        content.animate()
            .translationY(0f)
            .setDuration(460)
            .setInterpolator(DecelerateInterpolator())
            .start()
        for (i in 0 until content.childCount) {
            val child = content.getChildAt(i)
            child.alpha = 0f
            child.translationY = dp2px(18f).toFloat()
            child.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(70L + i * 55L)
                .setDuration(380)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }
    }

    /**
     * 核心逻辑：解析导入的图片并自动判断是 2D 还是 3D Minecraft 皮肤
     */
    private fun processAndSaveLook(uri: android.net.Uri) {
        // 普通相册图片可能是几千像素的大图，解码与压缩放到后台线程，避免卡住界面或 OOM
        Thread {
            val saved = PetLookStore.saveImportedLook(applicationContext, uri)
            uiHandler.post {
                if (isFinishing || isDestroyed) return@post
                if (saved) {
                    showLookTypeDialog()
                } else {
                    Toast.makeText(this, "导入失败，请换一张图片重试", Toast.LENGTH_SHORT).show()
                }
            }
        }.start()
    }

    /**
     * 统一 UI 风格：定制导入外观的二级询问弹窗
     */
    private fun showLookTypeDialog() {
        val choiceLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp2px(24f), dp2px(24f), dp2px(24f), dp2px(24f))
        }

        val tvTitle = TextView(this).apply {
            text = "识别外观类型"
            textSize = 20f
            paint.isFakeBoldText = true
            setTextColor(COLOR_TEXT_DARK_PURPLE)
            setPadding(0, 0, 0, dp2px(8f))
            gravity = Gravity.CENTER
        }
        choiceLayout.addView(tvTitle)

        val tvTips = TextView(this).apply {
            text = "请问您导入的是 3D Minecraft 皮肤，还是普通的 2D 图片？"
            textSize = 15f
            setTextColor(COLOR_TEXT_DARK_PURPLE)
            setPadding(0, 0, 0, dp2px(20f))
            gravity = Gravity.CENTER
        }
        choiceLayout.addView(tvTips)

        val btn3D = createFrostedButton(this, "3D 皮肤 (Minecraft)", COLOR_ACCENT_PURPLE)
        val btn2D = createFrostedButton(this, "2D 普通图片", COLOR_ACCENT_PURPLE)
        choiceLayout.addView(btn3D)
        choiceLayout.addView(btn2D)

        val dialog = AlertDialog.Builder(this)
            .setView(choiceLayout)
            .setCancelable(false)
            .create()

        dialog.show()

        // 深度定制弹窗艺术卡片背景
        dialog.window?.apply {
            setBackgroundDrawable(GradientDrawable().apply {
                setColor("#E6FFFFFF".toColorInt())
                cornerRadius = dp2px(24f).toFloat()
                setStroke(dp2px(1.5f), "#60FFFFFF".toColorInt())
            })
            val displayMetrics = resources.displayMetrics
            val width = (displayMetrics.widthPixels * 0.85).toInt()
            setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT)
        }

        btn3D.setOnClickListener {
            saveSettingsAndNotify(true, "3D Minecraft 皮肤")
            dialog.dismiss()
        }

        btn2D.setOnClickListener {
            saveSettingsAndNotify(false, "2D 普通图片")
            dialog.dismiss()
        }
    }

    /**
     * 通用保存和通知方法
     */
    private fun saveSettingsAndNotify(is3DMode: Boolean, modeText: String) {
        val prefs = getSharedPreferences("pet_settings", MODE_PRIVATE)
        prefs.edit().putBoolean("is_3d_mode", is3DMode).apply()

        Toast.makeText(this, "成功导入$modeText！", Toast.LENGTH_SHORT).show()

        val updateIntent = Intent("com.steve.myapplication.UPDATE_LOOK").apply {
            putExtra("LOOK_MODE", "FILE_NEW_LOOK")
            setPackage(packageName)
        }
        sendBroadcast(updateIntent)
    }

    private fun createFrostedButton(context: Context, textContent: String, @ColorInt accentColor: Int): Button {
        return Button(context).apply {
            text = textContent
            textSize = 16f
            setTextColor(COLOR_TEXT_DARK_PURPLE)
            setPadding(dp2px(20f), dp2px(14f), dp2px(20f), dp2px(14f))
            setAllCaps(false)
            gravity = Gravity.CENTER

            val radius = dp2px(16f).toFloat()
            val normalDrawable = GradientDrawable().apply {
                setColor(COLOR_FROSTED_DARK)
                cornerRadius = radius
                setStroke(dp2px(1.5f), "#60FFFFFF".toColorInt())
            }
            val pressedDrawable = GradientDrawable().apply {
                setColor(accentColor)
                cornerRadius = radius
                alpha = 180
            }

            background = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_pressed), pressedDrawable)
                addState(intArrayOf(), normalDrawable)
            }
            stateListAnimator = null
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 0, 0, dp2px(12f))
            }
        }
    }

    private fun dp2px(dp: Float): Int = (dp * resources.displayMetrics.density + 0.5f).toInt()

    private fun checkAndStartPet(onSuccess: () -> Unit) {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "请开启悬浮窗权限以启动桌宠", Toast.LENGTH_SHORT).show()
            pendingOverlayPermissionAction = onSuccess
            overlayPermissionLauncher.launch(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "package:$packageName".toUri())
            )
        } else {
            onSuccess()
        }
    }

    /**
     * 通过启动 Intent 携带模式，避免服务尚未创建时广播丢失
     */
    private fun startPetService(mode: String) {
        val intent = Intent(this, PetService::class.java).apply {
            putExtra(PetService.EXTRA_MODE, mode)
        }
        startService(intent)
    }
}
