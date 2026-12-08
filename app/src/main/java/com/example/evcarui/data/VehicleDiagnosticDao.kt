package com.example.evcarui.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** Database operations for fault codes and battery health records. */
@Dao
interface VehicleDiagnosticDao {

    @Query("SELECT * FROM vehicle_diagnostics WHERE status = 'ACTIVE' ORDER BY detected_at DESC")
    fun observeActive(): Flow<List<VehicleDiagnosticEntity>>

    @Query("SELECT * FROM vehicle_diagnostics WHERE status = 'ACTIVE'")
    suspend fun getActive(): List<VehicleDiagnosticEntity>

    @Query("SELECT * FROM vehicle_diagnostics WHERE status = 'CLEARED' ORDER BY cleared_at DESC")
    fun observeCleared(): Flow<List<VehicleDiagnosticEntity>>

    @Query("SELECT * FROM vehicle_diagnostics WHERE id = :id")
    suspend fun get(id: Long): VehicleDiagnosticEntity?

    @Query("SELECT COUNT(*) FROM vehicle_diagnostics")
    suspend fun count(): Int

    @Insert
    suspend fun insert(fault: VehicleDiagnosticEntity): Long

    @Insert
    suspend fun insertAll(faults: List<VehicleDiagnosticEntity>)

    @Update
    suspend fun update(fault: VehicleDiagnosticEntity)

    @Query("SELECT * FROM battery_health_records ORDER BY recorded_at ASC")
    fun observeHealthRecords(): Flow<List<BatteryHealthRecordEntity>>

    @Query("SELECT COUNT(*) FROM battery_health_records")
    suspend fun healthRecordCount(): Int

    @Insert
    suspend fun insertHealthRecords(records: List<BatteryHealthRecordEntity>)

    @Insert
    suspend fun insertHealthRecord(record: BatteryHealthRecordEntity): Long
}
