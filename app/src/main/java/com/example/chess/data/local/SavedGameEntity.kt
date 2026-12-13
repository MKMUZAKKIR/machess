package com.example.chess.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "saved_games")
data class SavedGameEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val isOngoing: Boolean,
    val mode: String,
    val playerSide: String,
    val aiElo: Int,
    val timeControl: String,
    val whiteName: String,
    val blackName: String,
    val status: String,
    val initialFen: String,
    val currentFen: String,
    val whiteTimeMs: Long,
    val blackTimeMs: Long,
    val serializedMoves: String,
    val pgn: String,
    val createdAtMs: Long,
    val updatedAtMs: Long
)
