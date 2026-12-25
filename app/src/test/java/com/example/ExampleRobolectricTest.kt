package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.model.DialectCatalog
import com.example.core.model.ProviderCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36]) // Keep pinned to 36; Robolectric 4.16.1 does not support API 37
class ExampleRobolectricTest {

    @Test
    fun `app name and catalogs load cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Fayrooz AI", appName)
        assertTrue("Expected at least 20 dialects + MSA", DialectCatalog.allDialects.size >= 23)
        assertTrue("Expected Gemini models and local DSP modules", ProviderCatalog.providers.size >= 7)
        assertTrue("Expected Gemini TTS voices", ProviderCatalog.geminiVoices.isNotEmpty())
    }
}
