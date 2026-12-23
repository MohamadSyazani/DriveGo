package com.utem.drivego.ui.car

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import android.widget.ImageView
import androidx.annotation.DrawableRes
import com.utem.drivego.R
import com.utem.drivego.data.local.entity.CarEntity
import java.io.File
import java.io.FileOutputStream

/**
 * Handles loading and persisting car images:
 * 1. Custom photos uploaded by Admin via Gallery (saved permanently in app internal storage)
 * 2. Built-in high-resolution photos for the 8 pre-populated vehicles
 * 3. Clean fallback vector icon if no photo is set
 */
object CarImageHelper {

    private val bitmapCache = object : LruCache<String, Bitmap>(16) {}

    @DrawableRes
    fun getCarDrawableRes(car: CarEntity): Int {
        val key = "${car.brand} ${car.model}".lowercase()
        return when {
            key.contains("bezza") -> R.drawable.car_bezza
            key.contains("myvi") -> R.drawable.car_myvi
            key.contains("vios") -> R.drawable.car_vios
            key.contains("city") -> R.drawable.car_city
            key.contains("alza") -> R.drawable.car_alza
            key.contains("x50") -> R.drawable.car_x50
            key.contains("atto") || key.contains("byd") -> R.drawable.car_atto3
            key.contains("cr-v") || key.contains("crv") -> R.drawable.car_crv
            else -> R.drawable.ic_car_sedan
        }
    }

    fun bindCarImage(imageView: ImageView, car: CarEntity) {
        if (car.imagePath.isNotEmpty() && bindLocalPath(imageView, car.imagePath)) {
            return
        }
        val resId = getCarDrawableRes(car)
        bindDrawableRes(imageView, resId)
    }

    fun bindPreviewImage(imageView: ImageView, customPath: String, existingCar: CarEntity?) {
        if (customPath.isNotEmpty() && bindLocalPath(imageView, customPath)) {
            return
        }
        val resId = if (existingCar != null) getCarDrawableRes(existingCar) else R.drawable.ic_car_sedan
        bindDrawableRes(imageView, resId)
    }

    private fun bindLocalPath(imageView: ImageView, path: String): Boolean {
        val file = File(path)
        if (!file.exists()) return false

        val cached = bitmapCache.get(path)
        val bitmap = cached ?: BitmapFactory.decodeFile(path)?.also {
            bitmapCache.put(path, it)
        } ?: return false

        imageView.setImageBitmap(bitmap)
        imageView.scaleType = ImageView.ScaleType.CENTER_CROP
        imageView.setPadding(0, 0, 0, 0)
        return true
    }

    private fun bindDrawableRes(imageView: ImageView, @DrawableRes resId: Int) {
        imageView.setImageResource(resId)
        if (resId == R.drawable.ic_car_sedan) {
            imageView.scaleType = ImageView.ScaleType.CENTER_INSIDE
            val pad = (18 * imageView.resources.displayMetrics.density).toInt()
            imageView.setPadding(pad, pad, pad, pad)
        } else {
            imageView.scaleType = ImageView.ScaleType.CENTER_CROP
            imageView.setPadding(0, 0, 0, 0)
        }
    }

    /**
     * Copies & downsamples a picked Gallery URI into permanent app-private storage
     * so the car image survives app restarts without losing URI permissions.
     */
    fun savePickedImageToInternalStorage(context: Context, sourceUri: Uri): String? {
        return try {
            val resolver = context.contentResolver

            // Step 1: Read original dimensions
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(sourceUri)?.use { input ->
                BitmapFactory.decodeStream(input, null, boundsOpts)
            }
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

            // Step 2: Calculate power-of-two sample size (max ~1024px)
            var sampleSize = 1
            val maxDim = 1024
            while (boundsOpts.outWidth / sampleSize > maxDim || boundsOpts.outHeight / sampleSize > maxDim) {
                sampleSize *= 2
            }

            // Step 3: Decode downsampled bitmap
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = resolver.openInputStream(sourceUri)?.use { input ->
                BitmapFactory.decodeStream(input, null, decodeOpts)
            } ?: return null

            // Step 4: Save compressed JPEG to internal filesDir/car_images/
            val dir = File(context.filesDir, "car_images").apply { mkdirs() }
            val outFile = File(dir, "car_${System.currentTimeMillis()}.jpg")
            FileOutputStream(outFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
            }

            bitmapCache.put(outFile.absolutePath, bitmap)
            outFile.absolutePath
        } catch (e: Exception) {
            null
        }
    }
}
