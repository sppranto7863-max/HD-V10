package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AnalysisDao {
    @Query("SELECT * FROM analysis_history ORDER BY timestampMs DESC")
    fun getAllAnalyses(): Flow<List<AnalysisEntity>>

    @Query("SELECT * FROM analysis_history WHERE isOtcMarket = :isOtc ORDER BY timestampMs DESC")
    fun getAnalysesByMarket(isOtc: Boolean): Flow<List<AnalysisEntity>>

    @Query("SELECT * FROM analysis_history WHERE candleId = :candleId AND predictionType = :predictionType LIMIT 1")
    suspend fun findByCandleIdAndType(candleId: String, predictionType: String): AnalysisEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAnalysis(entity: AnalysisEntity)

    @Query("UPDATE analysis_history SET outcome = :outcome, failedLayers = :failedLayers WHERE id = :id")
    suspend fun updateOutcomeWithLessons(id: String, outcome: String, failedLayers: String)

    @Query("UPDATE analysis_history SET outcome = :outcome WHERE id = :id")
    suspend fun updateOutcome(id: String, outcome: String)

    @Query("DELETE FROM analysis_history WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM analysis_history")
    suspend fun clearAll()
}
