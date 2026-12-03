package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.PlantScan
import kotlinx.coroutines.flow.Flow

@Dao
interface PlantScanDao {
    @Query("SELECT * FROM plant_scans ORDER BY createdAtMillis DESC")
    fun getAllScans(): Flow<List<PlantScan>>

    @Query("SELECT * FROM plant_scans ORDER BY createdAtMillis DESC LIMIT :limit")
    fun getRecentScans(limit: Int = 5): Flow<List<PlantScan>>

    @Query("SELECT * FROM plant_scans WHERE id = :scanId")
    fun getScanById(scanId: Long): Flow<PlantScan?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScan(scan: PlantScan): Long

    @Update
    suspend fun updateScan(scan: PlantScan)

    @Query("UPDATE plant_scans SET sevenDayPlanJson = :planJson WHERE id = :scanId")
    suspend fun updateSevenDayPlan(scanId: Long, planJson: String)

    @Query("DELETE FROM plant_scans WHERE id = :scanId")
    suspend fun deleteScanById(scanId: Long)
}
