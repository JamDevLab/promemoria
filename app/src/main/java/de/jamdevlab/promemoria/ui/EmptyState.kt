package de.jamdevlab.promemoria.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.scale
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Centered placeholder for a list or screen without content. */
@Composable
fun EmptyState(icon: String, title: Int, hint: Int? = null) {
    val c = LocalPm.current
    val grow = remember { Animatable(0.8f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.scale(grow.value).size(72.dp).clip(CircleShape).background(c.soft), contentAlignment = Alignment.Center) { MdiIcon(icon, c.pri, 34.dp) }
        Text(stringResource(title), Modifier.padding(top = 16.dp), color = c.tx, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        if (hint != null) Text(stringResource(hint), Modifier.padding(top = 6.dp), color = c.mu, fontSize = 14.sp, textAlign = TextAlign.Center)
    }
}
