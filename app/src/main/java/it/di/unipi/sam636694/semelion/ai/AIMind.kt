package it.di.unipi.sam636694.semelion.ai

import it.di.unipi.sam636694.semelion.ui.states.CardUIStates
import it.di.unipi.sam636694.semelion.ui.states.GameIntent
import it.di.unipi.sam636694.semelion.ui.states.GamePhase
import it.di.unipi.sam636694.semelion.utilities.Direction
import it.di.unipi.sam636694.semelion.utilities.findPowerRow
import it.di.unipi.sam636694.semelion.utilities.getPredominantOrder
import it.di.unipi.sam636694.semelion.utilities.isValidSwap
import it.di.unipi.sam636694.semelion.utilities.shiftColumn
import it.di.unipi.sam636694.semelion.utilities.shiftRow
import it.di.unipi.sam636694.semelion.utilities.swapCards

abstract class AIMind {
    protected data class ScoredMove(val move: GameIntent, val score: Int)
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

    protected fun evaluate(grid: List<CardUIStates>): Int{
        if (grid.size < 28) return 0
        val rows = grid.chunked(7)
        val aiRows = listOf(rows[0],rows[1])
        val playerRows = listOf(rows[2],rows[3])

        //controllo vittoria
        val aiPowerRows = aiRows.sumOf { it.findPowerRow() }
        val playerPowerRows = playerRows.sumOf { it.findPowerRow() }
        if (aiPowerRows == 2 && playerPowerRows < 2) return 100_000
        if (playerPowerRows == 2 && aiPowerRows < 2) return -100_000

        var score = 0

        score += aiPowerRows * 2_000
        score -= playerPowerRows * 2_500

        val aiSuits = mutableListOf<String>()
        for (row in aiRows){
            if (row.findPowerRow() == 1) continue
            //ottengo l'ordinamento predominante
            val order = row.getPredominantOrder()
            //cerco il seme migliore
            val best = order.maxByOrNull { maxOf(it.second,it.third) }
            //cerco l'ordinamento migliore del seme scelto
            val progress = best?.let {maxOf(it.second, it.third)} ?: 0

            score += progress * progress * 25
            score += (progress/2) * 35

            if (best != null && best.first != "None" && progress >= 2) {
                aiSuits.add(best.first)
            }
            // Bonus se la riga contiene un Jolly rivelato
            if (row.any { it.isRevealed && it.name.contains("joker") }) {
                score += 40
            }
        }
        // 4. Penalità se riga 0 e riga 1 stanno costruendo lo stesso seme
        if (aiSuits.size == 2 && aiSuits[0] == aiSuits[1]) {
            score -= 80
        }

        // 5. Difesa / sabotaggio sulle righe dell'utente
        for (row in playerRows) {
            if (row.findPowerRow() == 1) continue
            val order = row.getPredominantOrder()
            val progress = order.maxOfOrNull { maxOf(it.second, it.third) } ?: 0

            // Ignora l'utente finché non ha almeno 4 carte in ordine (o usa un peso molto basso)
            val dangerWeight = when {
                progress >= 5 -> 30
                progress == 4 -> 12
                else -> 0 // oppure 3..5 se vuoi un minimo di pressione
            }
            score -= progress * progress * dangerWeight
        }

        // 6. Penalità per un 7 rivelato in colonna interna (col 1..5 -> trappola)
        for (i in 0 until 14) {
            val card = grid[i]
            val col = i % 7
            if (card.isRevealed && card.value == 7 && col in 1..5) {
                score -= 120
            }
        }
        return score
    }
    abstract fun findBestMove(grid: List<CardUIStates>) : GameIntent
    abstract fun findBestSwipe(grid: List<CardUIStates>, phase: GamePhase) : GameIntent
}

class RandomMind : AIMind(){
    override fun findBestMove(grid: List<CardUIStates>): GameIntent {
        val moves = validReveals(grid) + validSwaps(grid,includeBlindSwaps = false)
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

class EasyMind : AIMind(){
    override fun findBestMove(grid: List<CardUIStates>): GameIntent {
        val aiHiddenCount = grid.take(14).count {!it.isRevealed}
        val revealTreshold = if (aiHiddenCount > 5) 80 else 35

        val swaps = validSwaps(grid,includeBlindSwaps = false)
        val reveals = validReveals(grid)
        val rankedReveals = reveals.map { rev ->
            val index = grid.indexOfFirst { it.name == rev.cardId }
            val score = when {
                index in 0 .. 13 -> 30
                else -> 5
            }
            ScoredMove(rev,score)
        }.shuffled().sortedByDescending { it.score }
        val rankedSwaps = swaps.map { swap ->
            ScoredMove(swap, evaluate(grid.swapCards(swap.id1,swap.id2))) }
            .shuffled().sortedByDescending { it.score }

        val bestSwap = rankedSwaps.firstOrNull()?.score
        val currentScore = evaluate(grid)
        if ((bestSwap == null || revealTreshold + currentScore >= bestSwap) && rankedReveals.isNotEmpty()){
            return rankedReveals.first().move
        }
        return rankedSwaps.first().move
    }

    override fun findBestSwipe(
        grid: List<CardUIStates>,
        phase: GamePhase
    ): GameIntent {
        return when (phase) {
            is GamePhase.KingPending -> {
                validKingSwipes(grid)
                    .map { swipe ->
                        ScoredMove(swipe, evaluate(grid.shiftRow(swipe.rowIndex, swipe.direction)))
                    }
                    .shuffled()
                    .maxByOrNull { it.score }
                    ?.move ?: GameIntent.Errore("Nessuno swipe Re valido")
            }
            is GamePhase.QueenPending -> {
                validQueenSwipes(grid)
                    .map { swipe ->
                        ScoredMove(swipe, evaluate(grid.shiftColumn(swipe.colIndex, swipe.direction)))
                    }
                    .shuffled()
                    .maxByOrNull { it.score }
                    ?.move ?: GameIntent.Errore("Nessuno swipe Donna valido")
            }
            else -> GameIntent.Errore("Fase swipe non valida")
        }
    }
}
