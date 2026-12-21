package it.di.unipi.sam636694.semelion.utilities

import android.util.Log
import it.di.unipi.sam636694.semelion.ui.states.CardUIStates
//trova le righe potenti
fun List<CardUIStates>.findPowerRow(): Int{
    val order = this.getPredominantOrder()
    return when(order.size){
        1 ->  {
            val (_,second,third)= order.first()
            if (second == 7 || third == 7) 1 else 0
        }
        else -> 0
    }
}

//calcolo degli ordinamenti predominanti delle righe
fun houseRowOrder(house:String,cards:List<CardUIStates>):Triple<String,Int,Int>{
    //controllo solo le carte dello stesso seme
    val houseCards = cards.filter { it.house == house && it.isRevealed }
    //controllo quante sono in ordinamento crescente
    val crescentOrder = houseCards.foldRight(0){ houseCard,acc ->
        //TROVO L'INDICE DELLA CARTA
        val index = cards.indexOfFirst {  card ->
            card.name == houseCard.name
        }
        Log.d("HRO","index crescent:$index")
        when{
            index == -1 -> acc
            houseCard.value == index+1 -> acc+1
            else -> acc
        }
    }
    //controllo quante sono in ordinamento decrescente
    val decrescentOrder = houseCards.foldRight(0){ houseCard,acc ->
        val index = cards.indexOfFirst {  card -> card.name == houseCard.name }
        Log.d("DECRESCENTORDER","index:$index,houseCard:${houseCard.value} formulaCrescente:${houseCard.value==index+1},formulaDecrescente:${houseCard.value == 7 - index }")
        when{
            index == -1 -> acc
            houseCard.value == 7 - index -> acc+1
            else -> acc
        }
    }
    //ritorno una tripla con seme, #carte in ordine crescente, #carte in ordine decrescente
    return  Triple(house,crescentOrder,decrescentOrder)
}

//aggiustare caso limite in cui hai due triple con stesso numero di ordinamenti crescenti/decrescenti es ("P",2,0) e ("F",2,0)
// -> in realtà potrei accettare che solo 1 dei due ordinamenti vale
// -> lo ho accettato anche perchè altrimenti avrebbe portato a bullismo
fun findMax(triples:List<Triple<String,Int,Int>>,parameter:String):Triple<String,Int,Int>?{
    if (triples.isEmpty()) return null
    var bestTriple = triples.first()
    when (parameter){
        "second" -> triples.forEach { triple -> if (triple.second > bestTriple.second) bestTriple = triple }
        "third" -> triples.forEach { triple -> if (triple.third > bestTriple.third) bestTriple = triple }
    }
    return bestTriple
}

//controllo gli ordinamenti predominanti delle righe
fun List<CardUIStates>.getPredominantOrder():List<Triple<String,Int,Int>>{
    //considero solo le carte rivelate
    val revealed = filter { it.isRevealed }
    val houses = mutableSetOf<String>()

    revealed.forEach { card -> houses.add(card.house) }

    val triples: MutableList<Triple<String,Int,Int>> = mutableListOf()

    houses.forEach { house ->
        Log.d("HRO","seme:$house")
        triples.add(houseRowOrder(house,this))
    }

    if (triples.isEmpty()) return emptyList()

    val maxCrescent = findMax(triples,"second") ?: return emptyList()

    val maxDecrescent = findMax(triples,"third") ?: return emptyList()

    return when {
        maxCrescent.second > maxDecrescent.third ->  listOf(maxCrescent)
        maxCrescent.second < maxDecrescent.third ->  listOf(maxDecrescent)
        maxDecrescent.third == 0 -> listOf(Triple("None",0,0))
        else -> {
            val order = mutableListOf(maxCrescent)
            if (maxCrescent.first != maxDecrescent.first) order.add(maxDecrescent)
            order
        }
    }
}

//sono sicuro che questa funzione venga usata ma non capisco perchè l'ide non lo dica
fun List<CardUIStates>.getBonusActions():List<Triple<String,Int,Int>>{
    //considero solo le carte rivelate
    val revealed = filter { it.isRevealed }
    val houses = mutableSetOf<String>()

    revealed.forEach { card -> houses.add(card.house) }

    val triples: MutableList<Triple<String,Int,Int>> = mutableListOf()

    houses.forEach { house ->
        Log.d("HRO","seme:$house")
        triples.add(houseRowOrder(house,this))
    }
    return triples
}

enum class SwapValidation {
    VALID,
    VIOLATES_POWER_ROW,
    VIOLATES_POSITION,
    VIOLATES_FAIRNESS,
    VIOLATES_ALL
}

// Applica le regole pure per validare lo scambio di due carte (usabile sia nel ViewModel che nell'AI)
fun validateSwap(
    card1: CardUIStates,
    card2: CardUIStates,
    grid: List<CardUIStates>,
    p1Turn: Boolean
): SwapValidation {
    val rows = grid.chunked(7)
    val idx1 = grid.indexOfFirst { it.name == card1.name }
    val idx2 = grid.indexOfFirst { it.name == card2.name }
    if (idx1 == -1 || idx2 == -1 || idx1 == idx2) return SwapValidation.VIOLATES_ALL

    val row1 = idx1 / 7
    val row2 = idx2 / 7

    // Controllo che le carte non appartengano a una riga potente
    if (rows[row1].findPowerRow() == 1 || rows[row2].findPowerRow() == 1) {
        return SwapValidation.VIOLATES_POWER_ROW
    }

    // Controllo che una carta sia in posizione corretta dopo lo scambio
    fun valueControl(rowId: Int, globalPosition: Int, value: Int): Boolean =
        value == POSITION_VALUES.first(rowId, globalPosition) ||
            value == POSITION_VALUES.second(rowId, globalPosition)

    val c2SwapValid = !card2.isRevealed || card2.name.contains("joker") ||
        valueControl(rowId = row1, globalPosition = idx1, value = card2.value)

    val c1SwapValid = !card1.isRevealed || card1.name.contains("joker") ||
        valueControl(rowId = row2, globalPosition = idx2, value = card1.value)

    val positionValid = when {
        !card1.isRevealed && !card2.isRevealed -> true
        !card1.isRevealed -> c2SwapValid
        !card2.isRevealed -> c1SwapValid
        else -> c1SwapValid || c2SwapValid
    }

    // Controllo che almeno una delle due carte sia nella metà campo del giocatore di turno
    val fairnessValid = if (p1Turn) (row1 >= 2 || row2 >= 2) else (row1 < 2 || row2 < 2)

    return when {
        !positionValid && !fairnessValid -> SwapValidation.VIOLATES_ALL
        !positionValid -> SwapValidation.VIOLATES_POSITION
        !fairnessValid -> SwapValidation.VIOLATES_FAIRNESS
        else -> SwapValidation.VALID
    }
}

fun isValidSwap(
    card1: CardUIStates,
    card2: CardUIStates,
    grid: List<CardUIStates>,
    p1Turn: Boolean
): Boolean = validateSwap(card1, card2, grid, p1Turn) == SwapValidation.VALID

// Scambia due carte sulla griglia senza side-effect (usato sia dal ViewModel che dall'AI)
fun List<CardUIStates>.swapCards(id1: String, id2: String): List<CardUIStates> {
    val idx1 = indexOfFirst { it.name == id1 }
    val idx2 = indexOfFirst { it.name == id2 }
    if (idx1 == -1 || idx2 == -1 || idx1 == idx2) return this
    return toMutableList().apply {
        val temp = this[idx1]
        this[idx1] = this[idx2]
        this[idx2] = temp
    }
}

// Shift verticale di una colonna (effetto Donna)
fun List<CardUIStates>.shiftColumn(direction: (Int, Int) -> Int): List<CardUIStates> {
    if (size < 28) return this
    return (0 until 3).fold(this) { acc, i ->
        acc.swapCards(acc[direction(i, 0)].name, acc[direction(i, 7)].name)
    }
}

fun List<CardUIStates>.shiftColumn(col: Int, direction: Direction): List<CardUIStates> =
    shiftColumn(direction.toFunction(col))

// Shift orizzontale di una riga (effetto Re)
fun List<CardUIStates>.shiftRow(direction: (Int, Int) -> Int): List<CardUIStates> {
    if (size < 28) return this
    return (0 until 6).fold(this) { acc, i ->
        acc.swapCards(acc[direction(i, 0)].name, acc[direction(i, 1)].name)
    }
}

fun List<CardUIStates>.shiftRow(row: Int, direction: Direction): List<CardUIStates> =
    shiftRow(direction.toFunction(row))
