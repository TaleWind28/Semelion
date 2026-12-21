package it.di.unipi.sam636694.semelion.ai

import it.di.unipi.sam636694.semelion.ui.states.CardUIStates
import it.di.unipi.sam636694.semelion.ui.states.GameIntent
import it.di.unipi.sam636694.semelion.ui.states.GamePhase
import it.di.unipi.sam636694.semelion.utilities.Direction
import it.di.unipi.sam636694.semelion.utilities.findPowerRow
import it.di.unipi.sam636694.semelion.utilities.isValidSwap

abstract class AIMind {

    protected fun validReveals(grid: List<CardUIStates>) : List<GameIntent.CardClicked> {
        return grid.filter { !it.isRevealed }.map { GameIntent.CardClicked(it.name) }
    }
    protected fun validSwaps(grid: List<CardUIStates>, includeBlindSwaps: Boolean = false): List<GameIntent.SwapCards> = buildList {
        for (i in grid.indices) {
            for (j in (i + 1) until grid.size) {
                if (!includeBlindSwaps && !grid[i].isRevealed && !grid[j].isRevealed) continue
                if (isValidSwap(grid[i], grid[j], grid, p1Turn = false)) {
                    add(GameIntent.SwapCards(grid[i].name, grid[j].name))
                }
            }
        }
    }

    protected fun validQueenSwipes(grid:List<CardUIStates>): List<GameIntent.QueenDirectionChosen>{
        return (0..6).flatMap { col -> listOf(Direction.UP,Direction.DOWN).map { dir -> GameIntent.QueenDirectionChosen(col,dir) } }
    }

    protected fun validKingSwipes(grid:List<CardUIStates>): List<GameIntent.KingDirectionChosen>{
        val rows = grid.chunked(7)
        return rows.indices
            .filter{ row -> rows[row].findPowerRow() == 0}
            .flatMap { row ->
                listOf(Direction.LEFT,Direction.RIGHT)
                    .map { dir ->
                        GameIntent.KingDirectionChosen(row,dir) }
            }
    }

    abstract fun findBestMove(grid: List<CardUIStates>) : GameIntent
    abstract fun findBestSwipe(grid: List<CardUIStates>, phase: GamePhase) : GameIntent
}

class EasyMind : AIMind(){
    override fun findBestMove(grid: List<CardUIStates>): GameIntent {
        val moves = validReveals(grid) + validSwaps(grid,includeBlindSwaps = true)
        return moves.ifEmpty { validSwaps(grid,includeBlindSwaps = true) }.random()
    }

    override fun findBestSwipe(
        grid: List<CardUIStates>,
        phase: GamePhase
    ): GameIntent {
        return when (phase) {
            is GamePhase.KingPending -> validKingSwipes(grid).random()
            is GamePhase.QueenPending -> validQueenSwipes(grid).random()
            else -> GameIntent.Errore("Fase swipe non valida")
        }
    }

}
