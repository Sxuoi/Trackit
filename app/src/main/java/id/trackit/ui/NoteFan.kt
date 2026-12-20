package id.trackit.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import id.trackit.core.Direction

@Composable
internal fun NoteFan(modifier: Modifier = Modifier) {
    var opened by rememberSaveable { mutableStateOf(false) }
    val spread = remember { Animatable(if (opened) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!opened) {
            opened = true
            spread.animateTo(1f, tween(600))
        }
    }

    Box(
        modifier.widthIn(max = 288.dp).fillMaxWidth().aspectRatio(1.65f),
        contentAlignment = Alignment.Center,
    ) {
        // Paint back to front, ending on the red note. The ink rim separates overlapping edges.
        for (index in 4 downTo 0) {
            NoteMark(
                amountIdr = Note.entries[index].value,
                direction = Direction.OUT,
                onInk = true,
                corner = 7.dp,
                modifier = Modifier.fillMaxWidth(0.42f).aspectRatio(1.8f)
                    .graphicsLayer {
                        // Stand each note upright with the shared pivot just beyond its short edge.
                        transformOrigin = TransformOrigin(-0.2f, 0.5f)
                        translationX = size.width * 0.7f
                        translationY = size.width * 0.56f
                        rotationZ = -90f + (2 - index) * 25f * spread.value
                    }
                    .background(MaterialTheme.trackit.ink, RoundedCornerShape(9.dp))
                    .padding(2.dp),
            )
        }
    }
}
