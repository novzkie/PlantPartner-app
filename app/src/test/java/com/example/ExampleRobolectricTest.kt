package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PlantDocDatabase
import com.example.data.model.PlantScan
import com.example.data.model.PlantStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("PlantPartner", appName)
    }

    @Test
    fun `low confidence threshold triggers below 70`() {
        val below70 = PlantScan(
            imagePath = "/tmp/a.jpg",
            status = "pest",
            pestName = "Aphids",
            confidence = 69,
            organicTreatment = "Neem oil",
            chemicalTreatment = "Check FPA label",
            safetyNotes = "Wear gloves",
            followUpQuestion = "Are undersides sticky?"
        )
        val at70 = below70.copy(confidence = 70)

        assertTrue(below70.isLowConfidence)
        assertFalse(at70.isLowConfidence)
        assertEquals(PlantStatus.PEST, below70.plantStatus)
    }

    @Test
    fun `room database persists and deletes plant scans`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, PlantDocDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val dao = db.plantScanDao()

        val id = dao.insertScan(
            PlantScan(
                imagePath = "/tmp/calamansi.jpg",
                status = "nutrient_deficiency",
                pestName = "Zinc Deficiency (Calamansi)",
                confidence = 84,
                organicTreatment = "Apply vermicast and foliar seaweed extract.",
                chemicalTreatment = "FPA-registered chelated zinc foliar spray.",
                safetyNotes = "Spray early morning; avoid midday heat.",
                followUpQuestion = "Are new shoots showing interveinal yellowing?"
            )
        )

        val scans = dao.getAllScans().first()
        assertEquals(1, scans.size)
        assertEquals("Zinc Deficiency (Calamansi)", scans.first().pestName)

        dao.deleteScanById(id)
        val afterDelete = dao.getAllScans().first()
        assertTrue(afterDelete.isEmpty())
        db.close()
    }
}
