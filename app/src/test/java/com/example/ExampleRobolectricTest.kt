package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.media.ImageAttachmentManager
import com.example.data.media.ImageImportResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertTrue("Expected non-blank app_name", appName.isNotBlank())
    }

    @Test
    fun `importImageFromUri converts valid PNG file to JPEG attachment`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sourceFile = File(context.cacheDir, "sample_upload.png")
        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.CYAN)
        FileOutputStream(sourceFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()

        try {
            val result = ImageAttachmentManager.importImageFromUri(context, Uri.fromFile(sourceFile))
            assertTrue("Expected Success but got $result", result is ImageImportResult.Success)
            val success = result as ImageImportResult.Success
            val savedFile = File(success.attachment.filePath)
            assertTrue("Expected saved attachment file to exist", savedFile.exists())
            assertTrue("Expected saved attachment file to be non-empty", savedFile.length() > 0L)
            assertEquals("sample_upload.png", success.attachment.displayName)
            ImageAttachmentManager.deleteAttachmentFile(context, success.attachment.filePath)
        } finally {
            sourceFile.delete()
        }
    }
}
