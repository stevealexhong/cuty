package com.steve.myapplication

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

/**
 * 桌宠外观图片的统一读写入口。
 *
 * 统一做尺寸限制与采样：相册原图可能非常大，直接整张解码进内存很容易 OOM，
 * 也会在解码/压缩时卡住主线程。这里按最大边长采样后再保存，并在用完后回收 Bitmap。
 */
object PetLookStore {
    const val LOOK_FILE_NAME = "pet_look.png"

    /** 导入图片允许保留的最大边长（px），足够 2D 展示与 3D 皮肤使用。 */
    private const val MAX_IMPORT_DIMENSION = 1024

    fun lookFile(context: Context): File = File(context.filesDir, LOOK_FILE_NAME)

    /**
     * 解码用户选择的图片，采样到合理尺寸后覆盖保存为外观文件。
     * 先写临时文件再重命名，失败时不会破坏已有的外观。
     */
    fun saveImportedLook(context: Context, uri: Uri): Boolean {
        val resolver = context.contentResolver
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false

            val options = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_IMPORT_DIMENSION)
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inScaled = false
            }
            val bitmap = resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, options)
            } ?: return false

            try {
                val temp = File(context.filesDir, "$LOOK_FILE_NAME.tmp")
                val written = FileOutputStream(temp).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                if (!written) {
                    temp.delete()
                    return false
                }
                val target = lookFile(context)
                if (target.exists() && !target.delete()) {
                    temp.delete()
                    return false
                }
                if (!temp.renameTo(target)) {
                    temp.copyTo(target, overwrite = true)
                    temp.delete()
                }
                true
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    /**
     * 解码 3D 皮肤。贴图需要保留原始像素尺寸（UV 坐标以像素为单位），不做采样。
     */
    fun decodeSkin(file: File): Bitmap? {
        if (!file.exists()) return null
        return try {
            BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply {
                inScaled = false
                inPreferredConfig = Bitmap.Config.ARGB_8888
            })
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * 解码 2D 外观，按目标显示尺寸采样。桌宠只显示 128dp，没必要保留导入图的原始分辨率。
     */
    fun decodeForDisplay(file: File, targetPx: Int): Bitmap? {
        if (!file.exists()) return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val options = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, targetPx)
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inScaled = false
            }
            BitmapFactory.decodeFile(file.absolutePath, options)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * 计算 2 的幂采样率：保证解码后的长边不超过目标尺寸的 2 倍，同时尽量保留细节。
     */
    private fun calculateInSampleSize(width: Int, height: Int, targetDimension: Int): Int {
        if (targetDimension <= 0) return 1
        var sample = 1
        while (max(width, height) / (sample * 2) >= targetDimension) {
            sample *= 2
        }
        return sample
    }
}
