package dev.k3be.restv.ui.vod

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import dev.k3be.restv.ui.components.Txt
import dev.k3be.restv.ui.theme.C
import dev.k3be.restv.ui.theme.S
import dev.k3be.restv.ui.theme.T
import kotlinx.coroutines.delay

/**
 * What a paused film or episode turns into after a while, as on Netflix and Shahid: the title's
 * artwork drifting slowly from picture to picture behind its name, so no still frame sits on the
 * TV for long. Any button brings the player back.
 */
@Composable
fun PauseScreen(
    kind: String,
    seriesId: Long,
    itemId: Long,
    title: String,
    subtitle: String?,
    fallbackImage: String?,
    positionText: String,
) {
    val card = remember(title) { VodCard(if (kind == "movie") "movie" else "series", if (kind == "movie") itemId else seriesId, title, null, null) }
    val art = rememberArt(card)
    val details = rememberTitleDetails(card.kind, title, null, null)
    val pictures = remember(details, art, fallbackImage) {
        (details?.backdrops.orEmpty() + listOfNotNull(art?.backdrop, fallbackImage)).distinct()
    }
    var slide by remember { mutableIntStateOf(0) }
    LaunchedEffect(pictures.size) {
        while (pictures.size > 1) { delay(9_000); slide = (slide + 1) % pictures.size }
    }
    // The text block wanders a little each slide so nothing stays in one place on the panel.
    val drift = listOf(0 to 0, 14 to -10, -6 to -18, 10 to 6)[slide % 4]

    Box(Modifier.fillMaxSize().background(C.bg000)) {
        Crossfade(targetState = pictures.getOrNull(slide), animationSpec = tween(1_500), label = "pause-art") { url ->
            if (url != null) {
                val zoom = remember { Animatable(1f) }
                LaunchedEffect(Unit) { zoom.animateTo(1.12f, tween(10_500, easing = LinearEasing)) }
                val toLeft = (slide % 2 == 0)
                AsyncImage(
                    url, null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        scaleX = zoom.value; scaleY = zoom.value
                        translationX = (zoom.value - 1f) * size.width * (if (toLeft) -0.35f else 0.35f)
                    },
                )
            }
        }
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(
            0f to C.bg000.copy(alpha = 0.9f), 0.45f to C.bg000.copy(alpha = 0.45f), 1f to C.bg000.copy(alpha = 0.15f))))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to C.bg000.copy(alpha = 0.85f))))

        Column(
            Modifier.align(Alignment.BottomStart)
                .padding(start = S.safeX + 8.dp, bottom = S.safeY + 24.dp)
                .offset(drift.first.dp, drift.second.dp)
                .widthIn(max = 520.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Txt("YOU'RE WATCHING", T.section, color = C.inkMuted)
            if (art?.logo != null) {
                AsyncImage(art.logo, title, contentScale = ContentScale.Fit, alignment = Alignment.CenterStart,
                    modifier = Modifier.heightIn(max = 72.dp).widthIn(max = 360.dp))
            } else Txt(title, T.displayXl, maxLines = 2)
            subtitle?.let { Txt(it, T.title, maxLines = 1) }
            details?.overview?.let { Txt(it, T.body, color = C.ink.copy(alpha = 0.85f), maxLines = 3) }
            Txt("Paused at $positionText  ·  press any button to continue", T.caption, color = C.inkFaint)
        }
    }
}
