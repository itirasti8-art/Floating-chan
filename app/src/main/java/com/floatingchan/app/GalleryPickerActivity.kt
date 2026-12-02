package com.floatingchan.app

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.widget.Toast
import java.io.File
import java.io.FileOutputStream
import kotlin.concurrent.thread

/** Activity transparan: membuka pemilih gambar lokal lalu mengirim hasilnya ke OverlayService. */
class GalleryPickerActivity : Activity() {

    private val reqPick = 4711

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val i = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "image/*"
            addCategory(Intent.CATEGORY_OPENABLE)
        }
        try {
            startActivityForResult(Intent.createChooser(i, "Pilih gambar"), reqPick)
        } catch (e: Exception) {
            Toast.makeText(this, "Tidak ada aplikasi galeri", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode != reqPick || resultCode != RESULT_OK || uri == null) {
            finish()
            return
        }
        thread {
            var path: String? = null
            try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (bounds.outWidth / sample > 1800 || bounds.outHeight / sample > 1800) sample *= 2
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                val bmp = contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
                if (bmp != null) {
                    val f = File(cacheDir, "pick.jpg")
                    FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                    path = f.absolutePath
                }
            } catch (e: Exception) {
                path = null
            }
            runOnUiThread {
                if (path != null) {
                    OverlayService.start(this, OverlayService.ACTION_IMAGE, path)
                } else {
                    Toast.makeText(this, "Gagal membaca gambar", Toast.LENGTH_SHORT).show()
                }
                finish()
            }
        }
    }
}
