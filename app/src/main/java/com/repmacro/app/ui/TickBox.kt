package com.repmacro.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

/**
 * The green check, the same everywhere in the app. What is around it does the switching. Off is an empty box, or with
 * [faint] a grey check: something still to be done.
 */
@Composable
fun TickBox(on: Boolean, modifier: Modifier = Modifier, faint: Boolean = false) {
    // Ticking something off should feel like something: a small jump, only when it is done just now.
    val jump = remember { Animatable(1f) }
    val before = remember { booleanArrayOf(on) }
    LaunchedEffect(on) { if (on && !before[0]) { jump.snapTo(.7f); jump.animateTo(1f, spring(.35f, Spring.StiffnessMedium)) }; before[0] = on }
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    val shape = RoundedCornerShape(9.dp)
    val back by animateColorAsState(if (on) Hue.done else Hue.inset, label = "tick")
    val line by animateColorAsState(Hue.outline ?: grey.copy(alpha = if (on || faint) 0f else .6f), label = "edge")
    val mark by animateFloatAsState(if (on || faint) 1f else 0f, label = "mark")
    Box(
        modifier.size(30.dp).graphicsLayer { scaleX = jump.value; scaleY = jump.value }.background(back, shape).border(if (Hue.outline != null) 2.dp else 1.5.dp, line, shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Filled.Check, null, Modifier.size(20.dp).graphicsLayer { alpha = mark; scaleX = mark; scaleY = mark },
            tint = if (faint && !on) grey else if (Hue.done.luminance() > .35f) Color.Black else Color.White,
        )
    }
}
