package de.jamdevlab.promemoria

import de.jamdevlab.promemoria.data.parsePackSizes
import org.junit.Assert.assertEquals
import org.junit.Test

class PackSizesTest {
    @Test fun parsesLooseTextIntoSortedUniqueSizes() {
        assertEquals(listOf(20, 50, 100), parsePackSizes(" 100, 20 50;20 x 0"))
        assertEquals(emptyList<Int>(), parsePackSizes(""))
    }
}
