package de.jamdevlab.promemoria.ui

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.jamdevlab.promemoria.R
import de.jamdevlab.promemoria.core.*
import java.time.LocalTime

/** Ready-made examples; they are not in the chip row until the user adds them (names already in use are hidden). */
@Composable
private fun examples(): List<Template> {
    val s = @Composable { id: Int -> stringResource(id) }
    return listOf(
        Template(s(R.string.tpl_birthday), Kind.TASK, Repeat.YEARLY, Alert.NOTIFICATION, listOf(s(R.string.field_birth_year)), time = LocalTime.of(9, 0), icon = "cake-variant"),
        Template(s(R.string.ex_tuv), Kind.TASK, Repeat.YEARLY, Alert.NOTIFICATION, listOf(s(R.string.ex_plate), s(R.string.ex_vehicle), s(R.string.ex_station)), time = LocalTime.of(9, 0), icon = "car-wrench"),
        Template(s(R.string.ex_measure), Kind.TASK, Repeat.DAILY, Alert.NOTIFICATION, listOf(s(R.string.ex_field_value)), time = LocalTime.of(8, 0), icon = "heart-pulse"),
        Template(s(R.string.tpl_plant), Kind.TASK, Repeat.DAILY, Alert.NOTIFICATION, time = LocalTime.of(18, 0), icon = "flower"),
        Template(s(R.string.ex_appointment), Kind.TASK, Repeat.ONCE, Alert.ALARM, time = LocalTime.of(8, 0), icon = "calendar"),
        Template(s(R.string.ex_bill), Kind.TASK, Repeat.MONTHLY, Alert.NOTIFICATION, time = LocalTime.of(10, 0), icon = "cash"),
    )
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TemplateExamples(m: AppModel) {
    val open = examples().filter { e -> m.templates.none { it.name == e.name } }
    if (open.isEmpty()) return
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Label(stringResource(R.string.tpl_examples))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            open.forEach { e -> TimeChip("+ " + e.name, false) { m.saveTemplates(m.templates.upsert(e.copy(id = System.currentTimeMillis()))) } }
        }
    }
}
