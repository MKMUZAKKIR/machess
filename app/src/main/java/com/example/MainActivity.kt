package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.chess.ui.AppScreen
import com.example.chess.ui.ChessViewModel
import com.example.chess.ui.screens.HistoryScreen
import com.example.chess.ui.screens.PlayScreen
import com.example.chess.ui.screens.ReviewScreen
import com.example.ui.theme.CrownChessTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            CrownChessTheme(darkTheme = true) {
                val viewModel: ChessViewModel = viewModel()
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                val snackbarHostState = remember { SnackbarHostState() }
                val lifecycleOwner = LocalLifecycleOwner.current

                LaunchedEffect(Unit) {
                    viewModel.snackbarEvents.collect { msg ->
                        snackbarHostState.showSnackbar(msg)
                    }
                }

                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                            viewModel.persistOnPause()
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }

                AnimatedContent(
                    targetState = state.activeScreen,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "screen_transition"
                ) { screen ->
                    when (screen) {
                        AppScreen.PLAY -> PlayScreen(
                            state = state,
                            viewModel = viewModel,
                            snackbarHostState = snackbarHostState
                        )
                        AppScreen.HISTORY -> HistoryScreen(
                            games = state.historyGames,
                            onBack = { viewModel.backToPlay() },
                            onOpenReview = { viewModel.openReview(it) },
                            onDeleteGame = { viewModel.deleteSavedGame(it) },
                            onClearHistory = { viewModel.clearHistory() }
                        )
                        AppScreen.REVIEW -> {
                            val game = state.reviewedGame
                            if (game != null) {
                                ReviewScreen(
                                    game = game,
                                    plyIndex = state.reviewedPlyIndex,
                                    flipped = state.reviewFlipped,
                                    settings = state.settings,
                                    onSetPly = { viewModel.setReviewPly(it) },
                                    onToggleFlip = { viewModel.toggleReviewFlip() },
                                    onCopyPgn = { viewModel.copyPgnToClipboard(it) },
                                    onBack = { viewModel.backToPlay() }
                                )
                            } else {
                                PlayScreen(
                                    state = state,
                                    viewModel = viewModel,
                                    snackbarHostState = snackbarHostState
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
