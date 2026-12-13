package com.example.chess.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.chess.model.BoardTheme
import com.example.chess.model.PieceSet
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "crownchess_prefs")

data class UserSettings(
    val boardTheme: BoardTheme = BoardTheme.MIDNIGHT_SLATE,
    val pieceSet: PieceSet = PieceSet.STAUNTON,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val autoFlipPassAndPlay: Boolean = false,
    val showLegalMoves: Boolean = true,
    val showCoordinates: Boolean = true,
    val showEvalBar: Boolean = true,
    val allowTakebackVsAi: Boolean = true,
    val defaultAiElo: Int = 1600
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val BOARD_THEME = stringPreferencesKey("board_theme")
        val PIECE_SET = stringPreferencesKey("piece_set")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val AUTO_FLIP = booleanPreferencesKey("auto_flip")
        val SHOW_LEGAL_MOVES = booleanPreferencesKey("show_legal_moves")
        val SHOW_COORDINATES = booleanPreferencesKey("show_coordinates")
        val SHOW_EVAL_BAR = booleanPreferencesKey("show_eval_bar")
        val ALLOW_TAKEBACK_AI = booleanPreferencesKey("allow_takeback_ai")
        val DEFAULT_AI_ELO = intPreferencesKey("default_ai_elo")
    }

    val settings: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            boardTheme = prefs[Keys.BOARD_THEME]?.let { runCatching { BoardTheme.valueOf(it) }.getOrNull() }
                ?: BoardTheme.MIDNIGHT_SLATE,
            pieceSet = prefs[Keys.PIECE_SET]?.let { runCatching { PieceSet.valueOf(it) }.getOrNull() }
                ?: PieceSet.STAUNTON,
            soundEnabled = prefs[Keys.SOUND_ENABLED] ?: true,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            autoFlipPassAndPlay = prefs[Keys.AUTO_FLIP] ?: false,
            showLegalMoves = prefs[Keys.SHOW_LEGAL_MOVES] ?: true,
            showCoordinates = prefs[Keys.SHOW_COORDINATES] ?: true,
            showEvalBar = prefs[Keys.SHOW_EVAL_BAR] ?: true,
            allowTakebackVsAi = prefs[Keys.ALLOW_TAKEBACK_AI] ?: true,
            defaultAiElo = prefs[Keys.DEFAULT_AI_ELO] ?: 1600
        )
    }

    suspend fun updateBoardTheme(theme: BoardTheme) {
        context.dataStore.edit { it[Keys.BOARD_THEME] = theme.name }
    }

    suspend fun updatePieceSet(pieceSet: PieceSet) {
        context.dataStore.edit { it[Keys.PIECE_SET] = pieceSet.name }
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SOUND_ENABLED] = enabled }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    suspend fun setAutoFlipPassAndPlay(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_FLIP] = enabled }
    }

    suspend fun setShowLegalMoves(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_LEGAL_MOVES] = enabled }
    }

    suspend fun setShowCoordinates(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_COORDINATES] = enabled }
    }

    suspend fun setShowEvalBar(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_EVAL_BAR] = enabled }
    }

    suspend fun setAllowTakebackVsAi(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ALLOW_TAKEBACK_AI] = enabled }
    }

    suspend fun setDefaultAiElo(elo: Int) {
        context.dataStore.edit { it[Keys.DEFAULT_AI_ELO] = elo }
    }
}
