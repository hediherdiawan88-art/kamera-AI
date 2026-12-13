package com.example

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.example.camera.BurstAndPanoramaEngine
import com.example.data.MediaStorageRepository
import com.example.model.BeautySettings
import com.example.model.FilterPreset
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun appNameIsLensa() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Lensa", appName)
    }

    @Test
    fun all22FiltersHaveValidMatrices() {
        assertEquals(22, FilterPreset.entries.size)
        FilterPreset.entries.forEach { preset ->
            assertEquals(9, preset.matrix.size)
        }
    }

    @Test
    fun beautyDefaultsOff() {
        val beauty = BeautySettings()
        assertFalse(beauty.enabled)
        assertEquals(0f, beauty.skinSmoothing)
        assertEquals(0f, beauty.lipstick)
    }

    @Test
    fun panoramaStitchingProducesWideBitmap() = runTest {
        val frame1 = Bitmap.createBitmap(100, 80, Bitmap.Config.ARGB_8888)
        val frame2 = Bitmap.createBitmap(100, 80, Bitmap.Config.ARGB_8888)
        val stitched = BurstAndPanoramaEngine.stitchPanorama(listOf(frame1, frame2))
        assertNotNull(stitched)
        assertTrue(stitched!!.width > 100)
        assertEquals(80, stitched.height)
    }

    @Test
    fun storageCheckWorks() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = MediaStorageRepository(context)
        assertTrue(repo.hasEnoughStorage(1L))
    }
}
