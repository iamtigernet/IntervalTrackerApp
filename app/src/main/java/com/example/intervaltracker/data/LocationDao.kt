package com.example.intervaltracker.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LocationDao {
    @Insert
    suspend fun insertPoint(point: LocationPointEntity): Long

    @Query(
        "SELECT * FROM location_points " +
            "WHERE timestamp >= :startOfDayMillis AND timestamp < :endOfDayMillis " +
            "ORDER BY timestamp ASC"
    )
    fun observePointsForRange(startOfDayMillis: Long, endOfDayMillis: Long): Flow<List<LocationPointEntity>>

    @Query(
        "DELETE FROM location_points " +
            "WHERE timestamp >= :startOfDayMillis AND timestamp < :endOfDayMillis"
    )
    suspend fun clearPointsForRange(startOfDayMillis: Long, endOfDayMillis: Long)
}
