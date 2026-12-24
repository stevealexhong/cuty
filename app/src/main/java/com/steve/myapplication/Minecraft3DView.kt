package com.steve.myapplication

import android.content.Context
import android.graphics.*
import android.opengl.Matrix as GLMatrix
import android.util.AttributeSet
import android.view.View
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin

/**
 * 360度全视角、轻量级 Minecraft 3D 皮肤渲染组件
 */
class Minecraft3DView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    companion object {
        const val MINE_DURATION_MS = 2300L
        const val ATTACK_DURATION_MS = 1150L
        const val JUMP_DURATION_MS = 720L
        const val SPRINT_DURATION_MS = 1000L

        private const val MINE_HIT_PERIOD = 0.5f
        private const val MINE_HITS = 4
        private const val ATTACK_SECONDS = 1.15f
        private const val JUMP_SECONDS = 0.72f
        private const val MINE_SECONDS = MINE_DURATION_MS / 1000f

        private const val BLOCK_X = -8.4f
        private const val BLOCK_Y = 14.4f
        private const val BLOCK_Z = 5.6f
        private const val RAD_TO_DEG = (180.0 / PI).toFloat()
        private val TWO_PI = (2.0 * PI).toFloat()

        // 关键帧表预先分配为常量数组，避免每一帧调用 vararg sample() 时反复分配 FloatArray 触发 GC
        private val JUMP_BOB = floatArrayOf(0f, 0f, 0.10f, 0.4f, 0.78f, 0f, 0.88f, 0.8f, 1f, 0f)
        private val JUMP_LEAN = floatArrayOf(0f, 0f, 0.15f, -8f, 0.45f, 4f, 0.85f, -10f, 1f, 0f)
        private val JUMP_R_SHOULDER = floatArrayOf(0f, 0f, 0.22f, 0.80f, 0.65f, 0.32f, 1f, 0f)
        private val JUMP_L_SHOULDER = floatArrayOf(0f, 0f, 0.22f, -0.80f, 0.65f, -0.32f, 1f, 0f)
        private val JUMP_R_HIP = floatArrayOf(0f, 0f, 0.22f, 0.50f, 0.65f, 0.18f, 0.88f, -0.22f, 1f, 0f)
        private val JUMP_L_HIP = floatArrayOf(0f, 0f, 0.22f, -0.42f, 0.65f, -0.14f, 0.88f, 0.18f, 1f, 0f)
        private val JUMP_R_KNEE = floatArrayOf(0f, 0f, 0.22f, -0.88f, 0.65f, -0.40f, 0.88f, -0.72f, 1f, 0f)
        private val JUMP_L_KNEE = floatArrayOf(0f, 0f, 0.22f, -0.82f, 0.65f, -0.32f, 0.88f, -0.65f, 1f, 0f)

        private val ATK_BOB = floatArrayOf(0f, 0f, 0.10f, 0.55f, 0.16f, 0f)
        private val ATK_LEAN = floatArrayOf(
            0f, 0f, 0.12f, -12f, 0.26f, 10f, 0.42f, -20f, 0.62f, -8f, 0.80f, -6f, 1f, 0f
        )
        private val ATK_TWIST = floatArrayOf(
            0f, 0f, 0.18f, 24f, 0.42f, -26f, 0.62f, -8f, 0.85f, 0f, 1f, 0f
        )
        private val ATK_R_SHOULDER = floatArrayOf(
            0f, 0f, 0.14f, -0.6f, 0.26f, 2.75f, 0.33f, 2.65f,
            0.47f, 0.2f, 0.58f, -0.45f, 0.78f, 0f, 1f, 0f
        )
        private val ATK_R_SHOULDER_Z = floatArrayOf(
            0f, 0f, 0.2f, 0.1f, 0.33f, 0.28f, 0.5f, 0.18f, 0.8f, 0.06f, 1f, 0f
        )
        private val ATK_R_ELBOW = floatArrayOf(
            0f, 0.1f, 0.2f, 0.32f, 0.28f, 0.14f, 0.42f, 0.24f, 0.6f, 0.48f, 0.85f, 0.1f, 1f, 0.1f
        )
        private val ATK_L_SHOULDER = floatArrayOf(
            0f, 0f, 0.14f, -1.0f, 0.3f, 0.45f, 0.46f, 0.82f, 0.62f, -0.28f, 0.85f, 0f, 1f, 0f
        )
        private val ATK_L_ELBOW = floatArrayOf(0f, 0.1f, 0.3f, 0.45f, 0.6f, 0.22f, 1f, 0.1f)
        private val ATK_L_HIP = floatArrayOf(
            0f, 0f, 0.12f, -0.32f, 0.3f, -0.14f, 0.48f, 0.32f, 0.68f, 0.05f, 0.8f, 0.40f, 1f, 0f
        )
        private val ATK_R_HIP = floatArrayOf(
            0f, 0f, 0.12f, 0.48f, 0.3f, 0.32f, 0.5f, 0.48f, 0.68f, 0.1f, 0.8f, 0.48f, 1f, 0f
        )
        private val ATK_R_KNEE = floatArrayOf(
            0f, 0f, 0.12f, -0.86f, 0.3f, -0.32f, 0.5f, -0.82f, 0.68f, -0.15f, 0.8f, -0.82f, 1f, 0f
        )
        private val ATK_L_KNEE = floatArrayOf(
            0f, 0f, 0.12f, -0.78f, 0.3f, -0.28f, 0.5f, -0.78f, 0.68f, -0.1f, 0.8f, -0.78f, 1f, 0f
        )
        private val ATK_HEAD_PITCH = floatArrayOf(
            0f, 0f, 0.12f, -0.12f, 0.3f, 0.1f, 0.45f, -0.18f, 0.75f, 0f, 1f, 0f
        )
    }

    private var skinBitmap: Bitmap? = null
    private var skinHasTranslucency = false
    private val shaderMatrix = Matrix()
    private val pathReuse = Path()
    private val mapSrc = FloatArray(8)
    private val mapDst = FloatArray(8)

    var yaw = 0.6f
    var pitch = -0.2f
    var animTime = 0f
    var motionState = "IDLE" // IDLE, WANDER, SPRINT, JUMP, CLICKED, MINE, ATTACK
    var blockType = 0

    private val headSize = floatArrayOf(8f, 8f, 8f)
    private val bodySize = floatArrayOf(8f, 12f, 4f)
    private val armSize = floatArrayOf(3f, 6f, 4f)
    private val legSize = floatArrayOf(4f, 6f, 4f)

    private val headCenter = floatArrayOf(0f, -4f, 0f)
    private val segCenter = floatArrayOf(0f, 3f, 0f)
    private val zeroCenter = floatArrayOf(0f, 0f, 0f)

    // 略放大外层，使其在深度排序中自然地略微靠前，不再依赖容易失真的“平均深度 / 膨胀系数”
    private val outerLayerInflation = 1.06f

    private class RenderFace {
        var u = 0f; var v = 0f; var uw = 0f; var vh = 0f
        var light = 1f
        var depth = 0f
        var isOuter = false
        var texId = 0 // 0 = 角色皮肤, 1 = 方块贴图
        var x0 = 0f; var y0 = 0f; var x1 = 0f; var y1 = 0f
        var x2 = 0f; var y2 = 0f; var x3 = 0f; var y3 = 0f
    }

    private val faces = Array(160) { RenderFace() }
    private var faceCount = 0
    private val outerTransparentCache = HashMap<Int, Boolean>()

    /** 一个可复用的骨骼姿势，用于基础姿势与一次性动作之间的平滑混合。 */
    private class Pose {
        var bobY = 0f
        var bodyLean = 0f
        var bodyTwist = 0f
        var headPitch = 0f
        var headYaw = 0f
        var headRoll = 0f
        var rightShoulderX = 0f
        var rightShoulderZ = 0f
        var rightElbow = 0f
        var leftShoulderX = 0f
        var leftShoulderZ = 0f
        var leftElbow = 0f
        var rightHip = 0f
        var rightKnee = 0f
        var leftHip = 0f
        var leftKnee = 0f

        fun copyFrom(other: Pose) {
            bobY = other.bobY
            bodyLean = other.bodyLean
            bodyTwist = other.bodyTwist
            headPitch = other.headPitch
            headYaw = other.headYaw
            headRoll = other.headRoll
            rightShoulderX = other.rightShoulderX
            rightShoulderZ = other.rightShoulderZ
            rightElbow = other.rightElbow
            leftShoulderX = other.leftShoulderX
            leftShoulderZ = other.leftShoulderZ
            leftElbow = other.leftElbow
            rightHip = other.rightHip
            rightKnee = other.rightKnee
            leftHip = other.leftHip
            leftKnee = other.leftKnee
        }

        /** 把当前姿势改为 from 与 to 之间按 weight 混合的结果（weight=0 → from，weight=1 → to）。 */
        fun blend(from: Pose, to: Pose, weight: Float) {
            bobY = from.bobY + (to.bobY - from.bobY) * weight
            bodyLean = from.bodyLean + (to.bodyLean - from.bodyLean) * weight
            bodyTwist = from.bodyTwist + (to.bodyTwist - from.bodyTwist) * weight
            headPitch = from.headPitch + (to.headPitch - from.headPitch) * weight
            headYaw = from.headYaw + (to.headYaw - from.headYaw) * weight
            headRoll = from.headRoll + (to.headRoll - from.headRoll) * weight
            rightShoulderX = from.rightShoulderX + (to.rightShoulderX - from.rightShoulderX) * weight
            rightShoulderZ = from.rightShoulderZ + (to.rightShoulderZ - from.rightShoulderZ) * weight
            rightElbow = from.rightElbow + (to.rightElbow - from.rightElbow) * weight
            leftShoulderX = from.leftShoulderX + (to.leftShoulderX - from.leftShoulderX) * weight
            leftShoulderZ = from.leftShoulderZ + (to.leftShoulderZ - from.leftShoulderZ) * weight
            leftElbow = from.leftElbow + (to.leftElbow - from.leftElbow) * weight
            rightHip = from.rightHip + (to.rightHip - from.rightHip) * weight
            rightKnee = from.rightKnee + (to.rightKnee - from.rightKnee) * weight
            leftHip = from.leftHip + (to.leftHip - from.leftHip) * weight
            leftKnee = from.leftKnee + (to.leftKnee - from.leftKnee) * weight
        }
    }

    private val basePose = Pose()
    private val actionPose = Pose()
    private val finalPose = Pose()
    /** 上一次动作的姿势快照：动作被点击/拖动打断时用它做短暂的淡出，避免瞬间跳回基础姿势。 */
    private val lastActionPose = Pose()
    private val interruptPose = Pose()
    private var lastActionBlend = 0f
    private var interruptBlend = 0f

    private var lastAnimTime = Float.NaN
    private var walkPhase = 0f
    private var walkBlend = 0f
    private var sprintBlend = 0f
    private var waveBlend = 0f
    private var lastMotionState = "IDLE"
    private var stateTime = 0f

    private val vx = FloatArray(8)
    private val vy = FloatArray(8)
    private val vd = FloatArray(8)
    private val cornerX = FloatArray(8)
    private val cornerY = FloatArray(8)
    private val cornerZ = FloatArray(8)
    private val localVec = FloatArray(4)
    private val worldVec = FloatArray(4)
    private val tmpMat = FloatArray(16)

    private val bodyM = FloatArray(16)
    private val headM = FloatArray(16)
    private val rArmM = FloatArray(16)
    private val rForeM = FloatArray(16)
    private val lArmM = FloatArray(16)
    private val lForeM = FloatArray(16)
    private val rLegM = FloatArray(16)
    private val rShinM = FloatArray(16)
    private val lLegM = FloatArray(16)
    private val lShinM = FloatArray(16)

    private class TexRect(val u: Float, val v: Float, val uw: Float, val vh: Float)

    private class BoxUv(
        val top: TexRect, val bottom: TexRect, val right: TexRect,
        val front: TexRect, val left: TexRect, val back: TexRect
    )

    private fun makeUv(tx: Int, ty: Int, w: Int, h: Int, d: Int, sliceStart: Int, sliceHeight: Int): BoxUv {
        val txF = tx.toFloat(); val tyF = ty.toFloat()
        val wF = w.toFloat(); val hF = h.toFloat(); val dF = d.toFloat()
        val sideV = tyF + dF + sliceStart
        val sliceHF = sliceHeight.toFloat()
        return BoxUv(
            top = TexRect(txF + dF, tyF, wF, dF),
            bottom = TexRect(txF + dF + wF, tyF, wF, dF),
            right = TexRect(txF, sideV, dF, sliceHF),
            front = TexRect(txF + dF, sideV, wF, sliceHF),
            left = TexRect(txF + dF + wF, sideV, dF, sliceHF),
            back = TexRect(txF + dF * 2f + wF, sideV, wF, sliceHF)
        )
    }

    private val torsoUv = makeUv(16, 16, 8, 12, 4, 0, 12)
    private val torsoOuterUv = makeUv(16, 32, 8, 12, 4, 0, 12)
    private val headUv = makeUv(0, 0, 8, 8, 8, 0, 8)
    private val headOuterUv = makeUv(32, 0, 8, 8, 8, 0, 8)

    private val rArmUpperUv = makeUv(40, 16, 3, 12, 4, 0, 6)
    private val rArmLowerUv = makeUv(40, 16, 3, 12, 4, 6, 6)
    private val rArmUpperOuterUv = makeUv(40, 32, 3, 12, 4, 0, 6)
    private val rArmLowerOuterUv = makeUv(40, 32, 3, 12, 4, 6, 6)

    private val lArmUpperUv = makeUv(32, 48, 3, 12, 4, 0, 6)
    private val lArmLowerUv = makeUv(32, 48, 3, 12, 4, 6, 6)
    private val lArmUpperOuterUv = makeUv(48, 48, 3, 12, 4, 0, 6)
    private val lArmLowerOuterUv = makeUv(48, 48, 3, 12, 4, 6, 6)

    private val rLegUpperUv = makeUv(0, 16, 4, 12, 4, 0, 6)
    private val rLegLowerUv = makeUv(0, 16, 4, 12, 4, 6, 6)
    private val rLegUpperOuterUv = makeUv(0, 32, 4, 12, 4, 0, 6)
    private val rLegLowerOuterUv = makeUv(0, 32, 4, 12, 4, 6, 6)

    private val lLegUpperUv = makeUv(16, 48, 4, 12, 4, 0, 6)
    private val lLegLowerUv = makeUv(16, 48, 4, 12, 4, 6, 6)
    private val lLegUpperOuterUv = makeUv(0, 48, 4, 12, 4, 0, 6)
    private val lLegLowerOuterUv = makeUv(0, 48, 4, 12, 4, 6, 6)

    private val texturePaint = Paint().apply {
        isAntiAlias = false
        isFilterBitmap = false
        isDither = false
    }

    // 四种方块贴图按需生成一次并缓存，重复挖矿不再反复创建 Bitmap / Paint
    private val blockTextures = arrayOfNulls<Bitmap>(4)
    private val blockPaints = arrayOfNulls<Paint>(4)
    private var blockTextureType = -1

    private val slashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.rgb(255, 250, 210)
    }
    private val particlePaint = Paint().apply { style = Paint.Style.FILL }
    private val slashRect = RectF()
    private val blockPalette = intArrayOf(
        Color.rgb(150, 150, 150), Color.rgb(120, 210, 220),
        Color.rgb(165, 130, 80), Color.rgb(125, 95, 65)
    )

    /**
     * 设置皮肤贴图。调用方把 [bitmap] 的所有权交给本 View：
     * 被替换的旧皮肤与 View 释放时的皮肤都会被 recycle，避免原生内存泄漏。
     */
    fun setSkin(bitmap: Bitmap) {
        val safeBitmap = if (bitmap.config == Bitmap.Config.ARGB_8888) {
            bitmap
        } else {
            val copy = bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return
            bitmap.recycle()
            copy
        }
        if (skinBitmap === safeBitmap) return
        val previous = skinBitmap
        // 先解除着色器对旧 Bitmap 的引用，再回收
        texturePaint.shader = null
        if (previous != null && !previous.isRecycled) previous.recycle()
        skinBitmap = safeBitmap
        texturePaint.shader = BitmapShader(safeBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        skinHasTranslucency = detectTranslucency(safeBitmap)
        outerTransparentCache.clear()
        invalidate()
    }

    /** 释放皮肤/方块贴图与其着色器。可重复调用。 */
    fun release() {
        texturePaint.shader = null
        skinBitmap?.takeUnless { it.isRecycled }?.recycle()
        skinBitmap = null
        skinHasTranslucency = false
        for (i in blockTextures.indices) {
            blockPaints[i]?.shader = null
            blockPaints[i] = null
            blockTextures[i]?.takeUnless { it.isRecycled }?.recycle()
            blockTextures[i] = null
        }
        blockTextureType = -1
        outerTransparentCache.clear()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        release()
    }

    /** 皮肤是否存在半透明像素（真正的 PNG 皮肤）。只扫描一次。 */
    private fun detectTranslucency(bmp: Bitmap): Boolean {
        val w = bmp.width
        val h = bmp.height
        if (w <= 0 || h <= 0) return false
        val row = IntArray(w)
        for (y in 0 until h) {
            bmp.getPixels(row, 0, w, 0, y, w, 1)
            for (x in 0 until w) {
                if (Color.alpha(row[x]) < 250) return true
            }
        }
        return false
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (skinBitmap == null) return

        val t = animTime
        val rawDt = if (lastAnimTime.isNaN()) 0f else (t - lastAnimTime).coerceAtLeast(0f)
        lastAnimTime = t
        val dt = rawDt.coerceIn(0f, 0.05f)
        val previousState = lastMotionState
        val stateChanged = motionState != previousState
        if (stateChanged) {
            if (isActionState(previousState)) {
                // 动作还没播完就被打断（例如用户点击/拖拽）：保存上一帧的动作姿势并让它平滑淡出
                interruptPose.copyFrom(lastActionPose)
                interruptBlend = lastActionBlend
            }
            lastMotionState = motionState
            stateTime = 0f
        }
        val st = stateTime

        val walkTarget = if (motionState == "WANDER") 1f else 0f
        val sprintTarget = if (motionState == "SPRINT") 1f else 0f
        val waveTarget = if (motionState == "CLICKED") 1f else 0f
        val blend = if (dt <= 0f) 1f else 1f - exp(-dt * 16f)

        walkBlend += (walkTarget - walkBlend) * blend
        sprintBlend += (sprintTarget - sprintBlend) * blend
        waveBlend += (waveTarget - waveBlend) * blend

        if (walkBlend < 0.001f) walkBlend = 0f
        if (sprintBlend < 0.001f) sprintBlend = 0f
        if (waveBlend < 0.001f) waveBlend = 0f

        val locomotionBlend = max(walkBlend, sprintBlend)

        // 固定相位累加：原来的 theta = t * (8.5 + 4 * sprintBlend) 在 blend 变化时会把相位整段甩出去，
        // 运行越久越明显（腿部/手臂突然跳一大截）。累加相位后步频切换始终是连续的。
        walkPhase += dt * (8.5f + 4f * sprintBlend)
        if (walkPhase >= TWO_PI) walkPhase -= TWO_PI

        computeBasePose(basePose, t, locomotionBlend)

        var showBlock = false
        var blockShrink = 1f
        var blockLight = 1f
        var blockShake = 0f
        var breakProgress = -1f
        var actionBlend = 0f
        actionPose.copyFrom(basePose)

        when (motionState) {
            "JUMP" -> {
                val p = (st / JUMP_SECONDS).coerceIn(0f, 1f)
                actionBlend = actionEnvelope(p, 0.12f, 0.20f)
                val pose = actionPose
                if (p in 0.12f..0.78f) {
                    val airP = (p - 0.12f) / 0.66f
                    pose.bobY -= 5.8f * sin(PI.toFloat() * airP)
                }
                pose.bobY += sample(p, JUMP_BOB)
                pose.bodyLean += sample(p, JUMP_LEAN)
                pose.rightShoulderX = sample(p, JUMP_R_SHOULDER)
                pose.leftShoulderX = sample(p, JUMP_L_SHOULDER)
                pose.rightHip = sample(p, JUMP_R_HIP)
                pose.leftHip = sample(p, JUMP_L_HIP)
                pose.rightKnee = sample(p, JUMP_R_KNEE)
                pose.leftKnee = sample(p, JUMP_L_KNEE)
            }

            "MINE" -> {
                val actionP = (st / MINE_SECONDS).coerceIn(0f, 1f)
                actionBlend = actionEnvelope(actionP, 0.07f, 0.10f)
                val pose = actionPose
                val cycle = (st / MINE_HIT_PERIOD).toInt()
                val p = (st - cycle * MINE_HIT_PERIOD) / MINE_HIT_PERIOD
                pose.rightShoulderX = when {
                    p < 0.38f -> 2.45f * (p / 0.38f)
                    p < 0.60f -> 2.45f + (0.30f - 2.45f) * ((p - 0.38f) / 0.22f)
                    else -> 0.30f * (1f - (p - 0.60f) / 0.40f)
                }
                pose.rightShoulderZ = 0.20f
                pose.rightElbow = when {
                    p < 0.38f -> 0.14f + 0.42f * (p / 0.38f)
                    p < 0.60f -> 0.56f - 0.42f * ((p - 0.38f) / 0.22f)
                    else -> 0.14f * (1f - (p - 0.60f) / 0.40f) + 0.04f
                }
                pose.leftShoulderX = -0.38f + sin(st * 6.3f) * 0.08f
                pose.leftShoulderZ = -0.12f
                pose.leftElbow = 0.28f
                pose.rightHip = 0.22f
                pose.leftHip = -0.16f
                pose.rightKnee = -0.22f
                pose.leftKnee = -0.12f
                pose.bodyLean = -8f + sin(st * 6.3f) * 2.4f
                pose.headPitch = -0.10f + sin(st * 6.3f) * 0.035f

                val landed = cycle + if (p > 0.62f) 1 else 0
                if (landed >= MINE_HITS) {
                    val breakStart = MINE_HIT_PERIOD * (MINE_HITS - 1) + MINE_HIT_PERIOD * 0.62f
                    breakProgress = ((st - breakStart) / 0.4f).coerceIn(0f, 1f)
                } else {
                    showBlock = true
                    blockShrink = 1f - 0.055f * landed
                    blockLight = 1f - 0.085f * landed
                    blockShake = if (p > 0.62f && p < 0.86f) {
                        sin((p - 0.62f) / 0.24f * PI.toFloat()) * 0.55f
                    } else 0f
                }
            }

            "ATTACK" -> {
                val p = (st / ATTACK_SECONDS).coerceIn(0f, 1f)
                actionBlend = actionEnvelope(p, 0.10f, 0.16f)
                val pose = actionPose
                pose.bobY += sample(p, ATK_BOB)
                if (p in 0.16f..0.70f) {
                    pose.bobY -= 6.4f * sin(PI.toFloat() * ((p - 0.16f) / 0.54f))
                }
                pose.bodyLean = sample(p, ATK_LEAN)
                pose.bodyTwist = sample(p, ATK_TWIST)
                pose.rightShoulderX = sample(p, ATK_R_SHOULDER)
                pose.rightShoulderZ = sample(p, ATK_R_SHOULDER_Z)
                pose.rightElbow = sample(p, ATK_R_ELBOW)
                pose.leftShoulderX = sample(p, ATK_L_SHOULDER)
                pose.leftShoulderZ = -0.22f * sin(PI.toFloat() * p)
                pose.leftElbow = sample(p, ATK_L_ELBOW)
                pose.leftHip = sample(p, ATK_L_HIP)
                pose.rightHip = sample(p, ATK_R_HIP)
                pose.rightKnee = sample(p, ATK_R_KNEE)
                pose.leftKnee = sample(p, ATK_L_KNEE)
                pose.headPitch = sample(p, ATK_HEAD_PITCH)
            }
        }

        if (interruptBlend > 0f) {
            finalPose.blend(basePose, interruptPose, interruptBlend)
            if (actionBlend > 0f) finalPose.blend(finalPose, actionPose, actionBlend)
            interruptBlend *= exp(-dt * 20f)
            if (interruptBlend < 0.001f) interruptBlend = 0f
        } else {
            finalPose.blend(basePose, actionPose, actionBlend)
        }
        if (isActionState(motionState)) {
            lastActionPose.copyFrom(actionPose)
            lastActionBlend = actionBlend
        }
        val pose = finalPose

        GLMatrix.setIdentityM(bodyM, 0)
        GLMatrix.translateM(bodyM, 0, 0f, pose.bobY, 0f)
        GLMatrix.translateM(bodyM, 0, 0f, 6f, 0f)
        if (pose.bodyTwist != 0f) GLMatrix.rotateM(bodyM, 0, pose.bodyTwist, 0f, 1f, 0f)
        if (pose.bodyLean != 0f) GLMatrix.rotateM(bodyM, 0, pose.bodyLean, 1f, 0f, 0f)
        GLMatrix.translateM(bodyM, 0, 0f, -6f, 0f)

        makeBone(
            bodyM, 0f, -6f, 0f,
            pose.headPitch * RAD_TO_DEG, pose.headYaw * RAD_TO_DEG, pose.headRoll * RAD_TO_DEG, headM
        )

        makeBone(bodyM, -5.5f, -6f, 0f, pose.rightShoulderX * RAD_TO_DEG, 0f, pose.rightShoulderZ * RAD_TO_DEG, rArmM)
        makeBone(rArmM, 0f, 6f, 0f, pose.rightElbow * RAD_TO_DEG, 0f, 0f, rForeM)

        makeBone(bodyM, 5.5f, -6f, 0f, pose.leftShoulderX * RAD_TO_DEG, 0f, pose.leftShoulderZ * RAD_TO_DEG, lArmM)
        makeBone(lArmM, 0f, 6f, 0f, pose.leftElbow * RAD_TO_DEG, 0f, 0f, lForeM)

        makeBone(bodyM, -2f, 6f, 0f, pose.rightHip * RAD_TO_DEG, 0f, 0f, rLegM)
        makeBone(rLegM, 0f, 6f, 0f, pose.rightKnee * RAD_TO_DEG, 0f, 0f, rShinM)
        makeBone(bodyM, 2f, 6f, 0f, pose.leftHip * RAD_TO_DEG, 0f, 0f, lLegM)
        makeBone(lLegM, 0f, 6f, 0f, pose.leftKnee * RAD_TO_DEG, 0f, 0f, lShinM)

        val cosYaw = cos(yaw); val sinYaw = sin(yaw)
        val cosPitch = cos(pitch); val sinPitch = sin(pitch)

        canvas.save()
        canvas.translate(width / 2f, height / 2f)
        canvas.scale(8f, 8f)

        faceCount = 0
        addRigPart(bodyM, bodySize, zeroCenter, torsoUv, torsoOuterUv, cosYaw, sinYaw, cosPitch, sinPitch)
        addRigPart(headM, headSize, headCenter, headUv, headOuterUv, cosYaw, sinYaw, cosPitch, sinPitch)

        addRigPart(rArmM, armSize, segCenter, rArmUpperUv, rArmUpperOuterUv, cosYaw, sinYaw, cosPitch, sinPitch)
        addRigPart(rForeM, armSize, segCenter, rArmLowerUv, rArmLowerOuterUv, cosYaw, sinYaw, cosPitch, sinPitch)

        addRigPart(lArmM, armSize, segCenter, lArmUpperUv, lArmUpperOuterUv, cosYaw, sinYaw, cosPitch, sinPitch)
        addRigPart(lForeM, armSize, segCenter, lArmLowerUv, lArmLowerOuterUv, cosYaw, sinYaw, cosPitch, sinPitch)

        addRigPart(rLegM, legSize, segCenter, rLegUpperUv, rLegUpperOuterUv, cosYaw, sinYaw, cosPitch, sinPitch)
        addRigPart(rShinM, legSize, segCenter, rLegLowerUv, rLegLowerOuterUv, cosYaw, sinYaw, cosPitch, sinPitch)

        addRigPart(lLegM, legSize, segCenter, lLegUpperUv, lLegUpperOuterUv, cosYaw, sinYaw, cosPitch, sinPitch)
        addRigPart(lShinM, legSize, segCenter, lLegLowerUv, lLegLowerOuterUv, cosYaw, sinYaw, cosPitch, sinPitch)

        if (showBlock) {
            ensureBlockTexture(blockType)
            addBlockFaces(blockShake, blockShrink, blockLight, cosYaw, sinYaw, cosPitch, sinPitch)
        }

        sortFacesByDepth()

        for (i in 0 until faceCount) {
            renderSingleFace(canvas, faces[i])
        }

        if (motionState == "ATTACK") drawSlashEffect(canvas, st)
        if (motionState == "MINE" && breakProgress >= 0f) drawBreakParticles(canvas, breakProgress)

        canvas.restore()
        // 动画进度按真实流逝时间推进，掉帧时不会比动作持续时间“慢半拍”而在结束时突然跳回
        stateTime = st + if (stateChanged) dt else rawDt.coerceAtMost(0.25f)
    }

    /** 基础姿势：待机呼吸 + 走路/奔跑循环 + 点击挥手，全部通过权重连续混合。 */
    private fun computeBasePose(out: Pose, t: Float, locomotionBlend: Float) {
        val idleFactor = (1f - locomotionBlend) * (1f - waveBlend)

        out.bobY = 0f
        out.bodyLean = sin(t * 0.8f) * 1.2f * idleFactor
        out.bodyTwist = 0f
        out.headPitch = sin(t * 0.9f) * 0.05f * idleFactor
        out.headYaw = sin(t * 0.55f) * 0.14f * idleFactor
        out.headRoll = 0f

        val theta = walkPhase
        val swingAmp = 0.65f + (0.90f - 0.65f) * sprintBlend
        val swing = sin(theta) * swingAmp * locomotionBlend

        out.rightHip = swing
        out.leftHip = -swing
        val kneeAmp = -0.75f + (-0.92f - (-0.75f)) * sprintBlend
        out.rightKnee = kneeAmp * max(0f, cos(theta)) * locomotionBlend
        out.leftKnee = kneeAmp * max(0f, -cos(theta)) * locomotionBlend

        out.rightShoulderX = -swing * 0.90f
        out.leftShoulderX = swing * 0.90f
        out.rightShoulderZ = 0f
        out.leftShoulderZ = 0f
        out.rightElbow = 0.08f + 0.28f * walkBlend + 0.44f * sprintBlend
        out.leftElbow = out.rightElbow

        val idleSway = sin(t * 1.6f) * 0.06f * idleFactor
        out.rightShoulderX += idleSway
        out.leftShoulderX -= idleSway

        if (locomotionBlend > 0f) {
            out.bodyLean += (-4.5f * walkBlend) + (-9.5f * sprintBlend)
            out.bobY -= abs(sin(theta)) * (0.65f * walkBlend + 1.3f * sprintBlend)
            out.headPitch += sin(theta * 2f) * 0.03f * locomotionBlend
        }

        if (waveBlend > 0f) {
            val waveSwing = sin(t * 7.5f)
            out.rightShoulderZ = (2.35f + waveSwing * 0.25f) * waveBlend
            out.leftShoulderZ = -0.20f * waveBlend
            out.rightShoulderX = out.rightShoulderX * (1f - waveBlend) + 0.06f * waveBlend
            out.leftShoulderX = out.leftShoulderX * (1f - waveBlend) + (-0.12f) * waveBlend
            out.rightElbow = out.rightElbow * (1f - waveBlend) + (0.20f + 0.16f * sin(t * 7.5f + 1.0f)) * waveBlend
            out.leftElbow = out.leftElbow * (1f - waveBlend) + 0.16f * waveBlend
            out.rightHip *= (1f - 0.45f * waveBlend)
            out.leftHip *= (1f - 0.45f * waveBlend)
            out.rightKnee *= (1f - 0.45f * waveBlend)
            out.leftKnee *= (1f - 0.45f * waveBlend)
            out.bobY -= abs(sin(t * 7.5f)) * 1.9f * waveBlend
            out.headRoll += 0.06f * waveSwing * waveBlend
        }
    }

    private fun smooth01(x: Float): Float {
        val c = x.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    private fun isActionState(state: String): Boolean =
        state == "JUMP" || state == "MINE" || state == "ATTACK"

    /**
     * 一次性动作（跳跃/挖掘/攻击）的进出权重：
     * 开头淡入、结尾淡出，动作开始与结束时都不会硬切姿势（不再“跳变”）。
     */
    private fun actionEnvelope(p: Float, fadeIn: Float, fadeOut: Float): Float {
        val a = smooth01(p / fadeIn)
        val b = smooth01((1f - p) / fadeOut)
        return if (a < b) a else b
    }

    private fun makeBone(
        parent: FloatArray,
        tx: Float, ty: Float, tz: Float,
        rxDeg: Float, ryDeg: Float, rzDeg: Float,
        out: FloatArray
    ) {
        GLMatrix.setIdentityM(out, 0)
        GLMatrix.translateM(out, 0, tx, ty, tz)
        if (rzDeg != 0f) GLMatrix.rotateM(out, 0, rzDeg, 0f, 0f, 1f)
        if (ryDeg != 0f) GLMatrix.rotateM(out, 0, ryDeg, 0f, 1f, 0f)
        if (rxDeg != 0f) GLMatrix.rotateM(out, 0, rxDeg, 1f, 0f, 0f)
        GLMatrix.multiplyMM(tmpMat, 0, parent, 0, out, 0)
        System.arraycopy(tmpMat, 0, out, 0, 16)
    }

    private fun addRigPart(
        m: FloatArray, size: FloatArray, center: FloatArray,
        uvBase: BoxUv, uvOuter: BoxUv,
        cosYaw: Float, sinYaw: Float, cosPitch: Float, sinPitch: Float
    ) {
        addBox(m, size, center, uvBase, 1f, false, cosYaw, sinYaw, cosPitch, sinPitch)
        addBox(m, size, center, uvOuter, outerLayerInflation, true, cosYaw, sinYaw, cosPitch, sinPitch)
    }

    private fun addBox(
        m: FloatArray, size: FloatArray, center: FloatArray, uv: BoxUv,
        inflation: Float, isOuter: Boolean,
        cosYaw: Float, sinYaw: Float, cosPitch: Float, sinPitch: Float
    ) {
        val hw = size[0] * inflation * 0.5f
        val hh = size[1] * inflation * 0.5f
        val hd = size[2] * inflation * 0.5f
        val cx = center[0] * inflation
        val cy = center[1] * inflation
        val cz = center[2] * inflation

        cornerX[0] = cx - hw; cornerY[0] = cy - hh; cornerZ[0] = cz + hd
        cornerX[1] = cx + hw; cornerY[1] = cy - hh; cornerZ[1] = cz + hd
        cornerX[2] = cx + hw; cornerY[2] = cy + hh; cornerZ[2] = cz + hd
        cornerX[3] = cx - hw; cornerY[3] = cy + hh; cornerZ[3] = cz + hd
        cornerX[4] = cx - hw; cornerY[4] = cy - hh; cornerZ[4] = cz - hd
        cornerX[5] = cx + hw; cornerY[5] = cy - hh; cornerZ[5] = cz - hd
        cornerX[6] = cx + hw; cornerY[6] = cy + hh; cornerZ[6] = cz - hd
        cornerX[7] = cx - hw; cornerY[7] = cy + hh; cornerZ[7] = cz - hd

        for (i in 0 until 8) {
            localVec[0] = cornerX[i]; localVec[1] = cornerY[i]; localVec[2] = cornerZ[i]; localVec[3] = 1f
            GLMatrix.multiplyMV(worldVec, 0, m, 0, localVec, 0)
            val gx = worldVec[0]; val gy = worldVec[1]; val gz = worldVec[2]
            val x2 = gx * cosYaw - gz * sinYaw
            val z2 = gx * sinYaw + gz * cosYaw
            vx[i] = x2
            vy[i] = gy * cosPitch - z2 * sinPitch
            vd[i] = gy * sinPitch + z2 * cosPitch
        }

        addUvFace(uv.top, 4, 5, 1, 0, 1.05f, isOuter)
        addUvFace(uv.bottom, 3, 2, 6, 7, 0.65f, isOuter)
        addUvFace(uv.right, 4, 0, 3, 7, 0.85f, isOuter)
        addUvFace(uv.front, 0, 1, 2, 3, 1.0f, isOuter)
        addUvFace(uv.left, 1, 5, 6, 2, 0.8f, isOuter)
        addUvFace(uv.back, 5, 4, 7, 6, 0.9f, isOuter)
    }

    private fun addUvFace(
        rect: TexRect, i0: Int, i1: Int, i2: Int, i3: Int,
        light: Float, isOuter: Boolean
    ) {
        if (faceCount >= faces.size) return
        val x0 = vx[i0]; val y0 = vy[i0]
        val x1 = vx[i1]; val y1 = vy[i1]
        val x2 = vx[i2]; val y2 = vy[i2]
        val x3 = vx[i3]; val y3 = vy[i3]

        // 背面剔除：正交投影下，屏幕空间有向面积 <= 0 的是背向观察者的面。
        // 之前 6 个面全部绘制再按“平均深度”排序，背面的面会在相邻部件之间穿插，表现为闪烁。
        val area = (x1 - x0) * (y2 - y0) - (y1 - y0) * (x2 - x0)
        if (!(area > 0f)) return

        val f = faces[faceCount++]
        f.u = rect.u; f.v = rect.v; f.uw = rect.uw; f.vh = rect.vh
        f.light = light
        // 直接使用真实平均深度；外层膨胀后的几何本身就比内层更靠近相机，无需再人为缩放深度
        f.depth = (vd[i0] + vd[i1] + vd[i2] + vd[i3]) * 0.25f
        f.isOuter = isOuter
        f.texId = 0
        f.x0 = x0; f.y0 = y0
        f.x1 = x1; f.y1 = y1
        f.x2 = x2; f.y2 = y2
        f.x3 = x3; f.y3 = y3
    }

    /** 原地插入排序：稳定、无临时数组分配（Arrays.sort 对对象数组每帧都会分配临时空间）。 */
    private fun sortFacesByDepth() {
        for (i in 1 until faceCount) {
            val key = faces[i]
            val keyDepth = key.depth
            var j = i - 1
            while (j >= 0 && faces[j].depth > keyDepth) {
                faces[j + 1] = faces[j]
                j--
            }
            faces[j + 1] = key
        }
    }

    private fun sample(p: Float, keys: FloatArray): Float {
        if (p <= keys[0]) return keys[1]
        var i = 0
        while (i + 3 < keys.size) {
            val t0 = keys[i]; val v0 = keys[i + 1]; val t1 = keys[i + 2]; val v1 = keys[i + 3]
            if (p <= t1) {
                val q = if (t1 == t0) 1f else ((p - t0) / (t1 - t0)).coerceIn(0f, 1f)
                val e = q * q * (3f - 2f * q)
                return v0 + (v1 - v0) * e
            }
            i += 2
        }
        return keys[keys.size - 1]
    }

    private fun renderSingleFace(canvas: Canvas, face: RenderFace) {
        val isBlock = face.texId == 1
        val blockIndex = blockTextureType.coerceIn(0, blockTextures.size - 1)
        val bmp = if (isBlock) (blockTextures[blockIndex] ?: return) else (skinBitmap ?: return)
        val paint = if (isBlock) (blockPaints[blockIndex] ?: return) else texturePaint

        val srcU = face.u.coerceIn(0f, bmp.width.toFloat())
        val srcV = face.v.coerceIn(0f, bmp.height.toFloat())
        val srcW = face.uw.coerceAtMost(bmp.width - srcU)
        val srcH = face.vh.coerceAtMost(bmp.height - srcV)
        if (srcW <= 0f || srcH <= 0f) return

        // 外层区域若全透明，或贴图无有效 Alpha 通道且为纯白/极浅灰背景，则跳过绘制，避免 JPG 压缩白块闪烁
        if (!isBlock && face.isOuter && isOuterAreaEmptyOrBackground(bmp, srcU.toInt(), srcV.toInt(), srcW.toInt(), srcH.toInt())) {
            return
        }

        mapSrc[0] = srcU; mapSrc[1] = srcV
        mapSrc[2] = srcU + srcW; mapSrc[3] = srcV
        mapSrc[4] = srcU + srcW; mapSrc[5] = srcV + srcH
        mapSrc[6] = srcU; mapSrc[7] = srcV + srcH

        mapDst[0] = face.x0; mapDst[1] = face.y0
        mapDst[2] = face.x1; mapDst[3] = face.y1
        mapDst[4] = face.x2; mapDst[5] = face.y2
        mapDst[6] = face.x3; mapDst[7] = face.y3

        shaderMatrix.setPolyToPoly(mapSrc, 0, mapDst, 0, 4)
        paint.shader?.setLocalMatrix(shaderMatrix)

        if (face.light != 1.0f) {
            val c = (255 * face.light).toInt().coerceIn(0, 255)
            paint.colorFilter = LightingColorFilter(Color.rgb(c, c, c), 0)
        } else {
            paint.colorFilter = null
        }

        pathReuse.reset()
        pathReuse.moveTo(face.x0, face.y0)
        pathReuse.lineTo(face.x1, face.y1)
        pathReuse.lineTo(face.x2, face.y2)
        pathReuse.lineTo(face.x3, face.y3)
        pathReuse.close()

        canvas.drawPath(pathReuse, paint)
    }

    /**
     * 判断外层贴图区块是否为空/背景：
     * - 正常 PNG 皮肤：检查是否有 Alpha > 24 的像素
     * - 无 Alpha 或 JPG 压缩图：过滤掉接近纯白/浅灰的背景噪声，防止外层白块闪烁
     */
    private fun isOuterAreaEmptyOrBackground(bmp: Bitmap, startX: Int, startY: Int, w: Int, h: Int): Boolean {
        val key = (startX shl 24) or (startY shl 12) or (w shl 6) or h
        return outerTransparentCache.getOrPut(key) {
            val endX = (startX + w).coerceAtMost(bmp.width)
            val endY = (startY + h).coerceAtMost(bmp.height)
            var hasContent = false
            loop@ for (y in startY until endY) {
                for (x in startX until endX) {
                    val px = bmp.getPixel(x, y)
                    val content = if (skinHasTranslucency) {
                        Color.alpha(px) > 24
                    } else {
                        // 对无透明通道（如 JPG）的外层区域，仅保留明显非白色/非浅灰的图案像素
                        val r = Color.red(px)
                        val g = Color.green(px)
                        val b = Color.blue(px)
                        !(r > 235 && g > 235 && b > 235)
                    }
                    if (content) {
                        hasContent = true
                        break@loop
                    }
                }
            }
            !hasContent
        }
    }

    private val diamondPattern = arrayOf(
        "................",
        "..####..........",
        "..####....##....",
        "...##.....##....",
        "..........##....",
        "....###.........",
        "....###.....##..",
        "...........#....",
        "..#........#....",
        "..#....###......",
        ".......###....#.",
        ".......###...##.",
        "............##..",
        ".....###........",
        ".....###........",
        "................"
    )

    private fun ensureBlockTexture(type: Int) {
        val safeType = ((type % 4) + 4) % 4
        blockTextureType = safeType
        if (blockTextures[safeType] != null) return
        val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        val rnd = java.util.Random(4242L + safeType)
        for (y in 0 until 16) {
            for (x in 0 until 16) {
                val color = when (safeType) {
                    0 -> {
                        val v = 116 + rnd.nextInt(30)
                        Color.rgb(v, v, v)
                    }
                    1 -> {
                        if (diamondPattern[y][x] == '#') {
                            Color.rgb(85 + rnd.nextInt(40), 210 + rnd.nextInt(30), 225 + rnd.nextInt(25))
                        } else {
                            val v = 110 + rnd.nextInt(26)
                            Color.rgb(v, v, v)
                        }
                    }
                    2 -> {
                        if (y % 4 == 3 || ((x == 3 || x == 11) && y % 4 == 2)) {
                            Color.rgb(112, 84, 52)
                        } else {
                            val d = rnd.nextInt(24) - 12
                            Color.rgb(162 + d, 128 + d, 78 + d)
                        }
                    }
                    else -> {
                        if (y < 4) {
                            Color.rgb(100 + rnd.nextInt(20), 150 + rnd.nextInt(30), 70 + rnd.nextInt(20))
                        } else {
                            val d = rnd.nextInt(24) - 12
                            Color.rgb(132 + d, 96 + d, 64 + d)
                        }
                    }
                }
                bmp.setPixel(x, y, color)
            }
        }
        blockTextures[safeType] = bmp
        blockPaints[safeType] = Paint().apply {
            isAntiAlias = false
            isFilterBitmap = false
            isDither = false
            shader = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
    }

    private fun addBlockFaces(
        shakeX: Float, shrink: Float, lightScale: Float,
        cosYaw: Float, sinYaw: Float, cosPitch: Float, sinPitch: Float
    ) {
        val half = 3.6f * shrink
        val cx = BLOCK_X + shakeX
        val cy = BLOCK_Y
        val cz = BLOCK_Z
        fun project(index: Int, px: Float, py: Float, pz: Float) {
            val gx = cx + px
            val gy = cy + py
            val gz = cz + pz
            val x2 = gx * cosYaw - gz * sinYaw
            val z2 = gx * sinYaw + gz * cosYaw
            vx[index] = x2
            vy[index] = gy * cosPitch - z2 * sinPitch
            vd[index] = gy * sinPitch + z2 * cosPitch
        }
        project(0, -half, -half, half)
        project(1, half, -half, half)
        project(2, half, half, half)
        project(3, -half, half, half)
        project(4, -half, -half, -half)
        project(5, half, -half, -half)
        project(6, half, half, -half)
        project(7, -half, half, -half)

        fun blockFace(i0: Int, i1: Int, i2: Int, i3: Int, light: Float) {
            if (faceCount >= faces.size) return
            val x0 = vx[i0]; val y0 = vy[i0]
            val x1 = vx[i1]; val y1 = vy[i1]
            val x2 = vx[i2]; val y2 = vy[i2]
            val x3 = vx[i3]; val y3 = vy[i3]
            val area = (x1 - x0) * (y2 - y0) - (y1 - y0) * (x2 - x0)
            if (!(area > 0f)) return
            val f = faces[faceCount++]
            f.u = 0f; f.v = 0f; f.uw = 16f; f.vh = 16f
            f.light = light * lightScale
            f.depth = (vd[i0] + vd[i1] + vd[i2] + vd[i3]) * 0.25f
            f.isOuter = false
            f.texId = 1
            f.x0 = x0; f.y0 = y0
            f.x1 = x1; f.y1 = y1
            f.x2 = x2; f.y2 = y2
            f.x3 = x3; f.y3 = y3
        }
        blockFace(4, 5, 1, 0, 1.05f)
        blockFace(3, 2, 6, 7, 0.65f)
        blockFace(4, 0, 3, 7, 0.85f)
        blockFace(0, 1, 2, 3, 1.0f)
        blockFace(1, 5, 6, 2, 0.8f)
        blockFace(5, 4, 7, 6, 0.9f)
    }

    private fun drawSlashEffect(canvas: Canvas, st: Float) {
        val p = (st / ATTACK_SECONDS).coerceIn(0f, 1f)
        val sp = ((p - 0.28f) / 0.34f).coerceIn(0f, 1f)
        if (sp <= 0f || sp >= 1f) return
        val alpha = ((1f - sp) * 235).toInt().coerceIn(0, 255)

        slashPaint.alpha = alpha
        slashPaint.strokeWidth = 0.95f
        slashRect.set(-10.5f, -11.5f, 8.5f, 7.5f)
        canvas.drawArc(slashRect, 205f - sp * 20f, -88f, false, slashPaint)

        slashPaint.alpha = alpha / 2
        slashPaint.strokeWidth = 0.45f
        slashRect.set(-11.5f, -10.5f, 7.5f, 6.5f)
        canvas.drawArc(slashRect, 200f - sp * 20f, -80f, false, slashPaint)

        for (i in 0 until 5) {
            val ang = (i * 72f + 15f + sp * 40f) * PI.toFloat() / 180f
            val rr = 7.5f + 2.5f * (i % 2)
            val sx = 0.5f + cos(ang) * rr
            val sy = -2.5f + sin(ang) * rr * 0.8f
            val sz = 0.85f * (1f - sp * 0.5f)
            particlePaint.color = Color.rgb(255, 244, 180)
            particlePaint.alpha = alpha
            canvas.save()
            canvas.translate(sx, sy)
            canvas.rotate((i * 37f + sp * 90f))
            canvas.drawRect(-sz, -sz, sz, sz, particlePaint)
            canvas.restore()
        }
    }

    private fun drawBreakParticles(canvas: Canvas, progress: Float) {
        val alpha = (255 * (1f - progress)).toInt().coerceIn(0, 255)
        if (alpha <= 0) return
        val baseColor = blockPalette[blockTextureType.coerceIn(0, blockPalette.size - 1)]
        for (i in 0 until 14) {
            val angle = (i * 137.5f + 20f) * PI.toFloat() / 180f
            val speed = 2.6f + (i % 5) * 0.7f
            val vx = cos(angle) * speed
            val vy = -abs(sin(angle)) * speed * 0.9f - 1.4f
            val px = BLOCK_X + vx * progress
            val py = BLOCK_Y - 1f + vy * progress + 7f * progress * progress
            particlePaint.color = baseColor
            particlePaint.alpha = alpha
            val sz = 0.8f + (i % 3) * 0.3f
            canvas.drawRect(px, py, px + sz, py + sz, particlePaint)
        }
    }
}
