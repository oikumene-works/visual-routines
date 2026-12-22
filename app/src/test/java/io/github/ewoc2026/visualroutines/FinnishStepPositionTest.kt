package io.github.ewoc2026.visualroutines

import org.junit.Assert.assertEquals
import org.junit.Test

class FinnishStepPositionTest {
    @Test fun spokenRoutineCountsUseCardinals() {
        assertEquals("nolla", finnishCardinal(0))
        assertEquals("yksi", finnishCardinal(1))
        assertEquals("neljä", finnishCardinal(4))
        assertEquals("kymmenen", finnishCardinal(10))
        assertEquals("yksitoista", finnishCardinal(11))
        assertEquals("kaksikymmentäyksi", finnishCardinal(21))
        assertEquals("yhdeksänkymmentäyhdeksän", finnishCardinal(99))
        assertEquals("sata", finnishCardinal(100))
        assertEquals("kaksituhattakaksisataa", finnishCardinal(2_200))
        assertEquals("yksi miljoona kaksi", finnishCardinal(1_000_002))
        assertEquals("kaksi miljardia", finnishCardinal(2_000_000_000))
    }

    @Test fun movedStepsGiveTheNewOrdinalAndTheTotal() {
        assertEquals("ensimmäinen" to "kahdesta", movedStepNumbers("fi", 1, 2))
        assertEquals("kolmas" to "kahdestatoista", movedStepNumbers("fi", 3, 12))
        assertEquals("first" to "two", movedStepNumbers("en", 1, 2))
        assertEquals("second" to "two", movedStepNumbers("en", 2, 2))
        assertEquals("twelfth" to "nineteen", movedStepNumbers("en", 12, 19))
        assertEquals("twentieth" to "forty", movedStepNumbers("en", 20, 40))
        assertEquals("twenty-first" to "ninety-nine", movedStepNumbers("en", 21, 99))
        assertEquals("one hundredth" to "one hundred two", movedStepNumbers("en", 100, 102))
        assertEquals("one thousand third" to "two thousand", movedStepNumbers("en", 1_003, 2_000))
    }

    @Test fun aNewTranslationCanUseBothNumbersInItsOwnOrder() {
        val (position, total) = movedStepNumbers("sv", 2, 3)
        assertEquals("Av 3 steg är detta steg 2.", "Av %2\$s steg är detta steg %1\$s.".format(position, total))
    }

    @Test fun ordinaryPositionsUseAnOrdinalAndAnElativeTotal() {
        assertEquals("Ensimmäinen askel yhdestä", finnishStepPosition(1, 1))
        assertEquals("Toinen askel yhdeksästä", finnishStepPosition(2, 9))
        assertEquals("Kolmas askel kahdestatoista", finnishStepPosition(3, 12))
        assertEquals("Kymmenes askel kymmenestä", finnishStepPosition(10, 10))
    }

    @Test fun compoundsDistinguishPrefixesFromFinalDigits() {
        assertEquals("Yhdestoista askel yhdestätoista", finnishStepPosition(11, 11))
        assertEquals("Kahdestoista askel kahdestakymmenestäneljästä", finnishStepPosition(12, 24))
        assertEquals("Kahdeskymmenesensimmäinen askel kolmestakymmenestä", finnishStepPosition(21, 30))
        assertEquals("Sadastoinen askel kahdestasadasta", finnishStepPosition(102, 200))
        assertEquals("Kahdestuhannes askel kymmenestätuhannesta", finnishStepPosition(2_000, 10_000))
    }
}
