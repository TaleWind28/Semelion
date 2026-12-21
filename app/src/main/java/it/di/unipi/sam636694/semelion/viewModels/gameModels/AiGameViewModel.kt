package it.di.unipi.sam636694.semelion.viewModels.gameModels

import it.di.unipi.sam636694.semelion.ai.AIMind
import android.app.Application
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.di.unipi.sam636694.semelion.R
import it.di.unipi.sam636694.semelion.database.GameModes
import it.di.unipi.sam636694.semelion.database.MatchStatisticsDao
import it.di.unipi.sam636694.semelion.database.MatchesDao
import it.di.unipi.sam636694.semelion.database.ParticipationsDao
import it.di.unipi.sam636694.semelion.database.PlayerStatisticsDao
import it.di.unipi.sam636694.semelion.database.UserDao
import it.di.unipi.sam636694.semelion.ui.snackbar.SnackBarController
import it.di.unipi.sam636694.semelion.ui.snackbar.SnackBarEvent
import it.di.unipi.sam636694.semelion.ui.states.CardUIStates
import it.di.unipi.sam636694.semelion.ui.states.GameIntent
import it.di.unipi.sam636694.semelion.ui.states.GamePhase
import it.di.unipi.sam636694.semelion.ui.states.GameUIState
import it.di.unipi.sam636694.semelion.utilities.AudioPlayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

class AiGameViewModel (
    private val mind: AIMind,
    matchesDao: MatchesDao,
    participationsDao: ParticipationsDao,
    matchStatisticsDao: MatchStatisticsDao,
    playersStatisticsDao: PlayerStatisticsDao,
    userDao: UserDao,
    player: AudioPlayer,
    userID:String,
    secondPlayerId:String,
    application: Application
    ) : BaseGameViewModel(matchesDao, participationsDao, matchStatisticsDao, playersStatisticsDao, userDao, player, userID, secondPlayerId, app = application){

    private var isResolvingFigure = false

    override fun setup(){
        //creo i mazzi
        val decks = createDecks()
        //aggiorno lo stato di gioco
        _uiState.value = GameUIState(
            grid = decks.first,
            uncoverDeck = decks.second,
            phase = GamePhase.Loading
        )
        //imposto il primo giocatore
        setFirstPlayer()
        viewModelScope.launch {
            //se sono in fase di caricamento oltre a impostare i giocatori controllo se esistono partite sospese
            if (_uiState.value.phase is GamePhase.Loading){
                super.playerName = userDao.getUserById(userID)?.nickName ?: "Player 1"
                firstPlayerAvatar = userDao.getUserById(userID)?.avatar
                secondPlayerAvatar = R.drawable.sora_avatar
//                val suspendedMatch = matchesDao.getSuspendedMatch()
//                if (suspendedMatch != null) {
//                    //altrimenti lo notifico all'utente e attendo
//                    resumedMatchId = suspendedMatch.matchId
//                    resumedMatchState = suspendedMatch.gameState
//                    suspendedFound = true
//                }
//                else{
                //se non esistono inizio una partita normale
                matchStart(GameModes.ScreenSharing)
                _uiState.update { it.copy(phase = if (it.p1Turn) GamePhase.PlayerTurn else GamePhase.WaitingForOpponent) }
                //}
            }
        }
    }

    override fun destroy() {
    }

    override fun actionCounter(state: GameUIState, rows: List<List<CardUIStates>>): GameUIState{
        val modifiedState = super.actionCounter(state, rows)
        return if (modifiedState.p1Turn || modifiedState.phase is GamePhase.GameOver) modifiedState
        else modifiedState.copy(phase = GamePhase.WaitingForOpponent)
    }

    override suspend fun handleFigureRevealed() {
        if (_uiState.value.p1Turn) return super.handleFigureRevealed()
        isResolvingFigure = true
        val figurePhase = _uiState.value.phase
        try {
            _uiState.update { actionCounter(it, it.grid.chunked(7)) }
            val snackMessage = when (figurePhase) {
                is GamePhase.JackMadness -> app.getString(R.string.opponentJackRevealed, _uiState.value.jackSwaps)
                is GamePhase.QueenPending -> app.getString(R.string.opponentQueenRevealed)
                is GamePhase.KingPending -> app.getString(R.string.opponentKingRevealed)
                else -> null
            }
            snackMessage?.let { SnackBarController.sendEvent(SnackBarEvent(message = it)) }

            delay(800.milliseconds)
            val current = _uiState.value
            val intent = when(figurePhase){
                is GamePhase.JackMadness -> GameIntent.JackMadness(current.jackSwaps)
                is GamePhase.QueenPending, is GamePhase.KingPending -> mind.findBestSwipe(current.grid,figurePhase)
                else -> null
            }
            isResolvingFigure = false
            intent?.let { super.processIntent(it) }
        } finally {
            isResolvingFigure = false
        }
    }

    override fun processIntent(intent: GameIntent): Boolean {
        return if (!_uiState.value.p1Turn) false else super.processIntent(intent)
    }

    init {
        setup()
        observeTurn()
    }
    private fun observeTurn(){
        viewModelScope.launch {
            uiState.collectLatest { state ->
                if (!state.p1Turn && state.phase is GamePhase.WaitingForOpponent && !isResolvingFigure){
                    delay(800.milliseconds)//aggiustare durata
                    val action = mind.findBestMove(state.grid)
                    super.processIntent(action)
                }
            }
        }
    }
    companion object {
        fun factory(
            mind: AIMind,
            matchesDao: MatchesDao,
            participationsDao: ParticipationsDao,
            matchStatisticsDao: MatchStatisticsDao,
            playerStatisticsDao: PlayerStatisticsDao,
            userDao: UserDao,
            player: AudioPlayer,
            userID:String,
            secondPlayerId:String,
            application: Application
        ): ViewModelProvider.Factory {
            return viewModelFactory {
                initializer {
                    AiGameViewModel(
                        mind = mind,
                        matchesDao,
                        participationsDao,
                        matchStatisticsDao,
                        playersStatisticsDao = playerStatisticsDao,
                        userDao = userDao,
                        player= player,
                        userID= userID,
                        secondPlayerId= secondPlayerId,
                        application = application
                    )
                }
            }
        }
    }
}