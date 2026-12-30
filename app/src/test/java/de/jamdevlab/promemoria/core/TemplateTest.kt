package de.jamdevlab.promemoria.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class TemplateTest {
    private val a = Template("A", Kind.TASK, Repeat.DAILY, Alert.NOTIFICATION, id = 5)

    @Test fun missingAndDuplicateIdsGetFreshOnes() {
        val t = listOf(a.copy(id = 0), a, a.copy(id = 0), a).withIds()
        assertEquals(4, t.map { it.id }.toSet().size)
        assertEquals(5L, t[1].id) // existing ids are kept
        assertEquals(t, t.withIds()) // stable
    }

    @Test fun newTemplateWithEqualValuesStaysIndependent() {
        val twin = blankTemplate(9).copy(name = "A")
        var list = listOf(a).upsert(twin)
        assertEquals(2, list.size)
        list = list.upsert(twin.copy(name = "B", kind = Kind.MEDICATION, fields = listOf("Pulse")))
        assertEquals(a, list[0])
        list = list.filter { it.id != twin.id }
        assertEquals(listOf(a), list)
    }

    @Test fun twoBlankTemplatesDoNotShareIdentity() {
        val x = blankTemplate(1)
        val y = blankTemplate(2)
        assertNotEquals(x, y)
        assertEquals(listOf(x, y.copy(name = "Y")), listOf(x, y).upsert(y.copy(name = "Y")))
    }

    @Test fun builtinsComeFirstAndReplaceTheOldSeededOnes() {
        val seeded = listOf(a, Template("Medication", Kind.MEDICATION, Repeat.DAILY, Alert.NOTIFICATION, icon = "eyedropper", id = 7))
        val t = seeded.withBuiltins("Task", "Medication")
        assertEquals(listOf(TASK_TEMPLATE, MED_TEMPLATE, 5L), t.map { it.id })
        assertEquals("eyedropper", t[1].icon) // the user's changes to the seeded template survive
        assertEquals(listOf("Aufgabe", "Medikament"), t.withBuiltins("Aufgabe", "Medikament").take(2).map { it.name })
        assertEquals(t, t.withBuiltins("Task", "Medication"))
        assertEquals(true, t[0].builtin && !t[2].builtin)
    }

    @Test fun birthYearFieldGivesAge() {
        val r = Reminder(title = "Anna", fields = listOf(CustomField("Geburtsjahr", "1986")))
        assertEquals(40, r.ageIn(2026))
        assertEquals(null, r.copy(fields = listOf(CustomField("Note", "1986"))).ageIn(2026))
        assertEquals(null, r.copy(fields = listOf(CustomField("Birth year", "abc"))).ageIn(2026))
        assertEquals(null, r.copy(fields = listOf(CustomField("Birth year", "2030"))).ageIn(2026))
    }
}
