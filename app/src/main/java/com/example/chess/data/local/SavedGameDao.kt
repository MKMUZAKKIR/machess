package com.example.chess.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedGameDao {
    @Query("SELECT * FROM saved_games WHERE isOngoing = 1 ORDER BY updatedAtMs DESC LIMIT 1")
    suspend fun getLatestOngoingGame(): SavedGameEntity?

    @Query("SELECT * FROM saved_games WHERE isOngoing = 0 ORDER BY updatedAtMs DESC")
    fun observeCompletedGames(): Flow<List<SavedGameEntity>>

    @Query("SELECT * FROM saved_games WHERE id = :id LIMIT 1")
    suspend fun getGameById(id: Long): SavedGameEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGame(entity: SavedGameEntity): Long

    @Query("UPDATE saved_games SET isOngoing = 0 WHERE isOngoing = 1 AND id != :keepId")
    suspend fun archiveOtherOngoingGames(keepId: Long)

    @Query("DELETE FROM saved_games WHERE id = :id")
    suspend fun deleteGameById(id: Long)

    @Query("DELETE FROM saved_games WHERE isOngoing = 0")
    suspend fun clearHistory()
}
