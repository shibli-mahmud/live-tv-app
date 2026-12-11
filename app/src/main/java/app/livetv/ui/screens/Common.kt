package app.livetv.ui.screens

import app.livetv.R
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.unit.em
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.livetv.data.Lineup
import app.livetv.data.isHd
import app.livetv.data.notSmooth
import app.livetv.ui.common.ChannelTile
import app.livetv.ui.common.DotsLoader
import app.livetv.ui.common.LText
import app.livetv.ui.common.ts
import app.livetv.ui.theme.LtvColors
import app.livetv.ui.theme.buttonFocus
import app.livetv.ui.theme.cardFocus

/**
 * A D-pad focusable, clickable box (Compose focus; used by the TV spec-only screens).
 * [content] gets the focused state so it can draw the §3.4 focus style.
 */
@Composable
fun FocusItem(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fr: FocusRequester? = null,
    onFocus: () -> Unit = {},
    content: @Composable (Boolean) -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val f by src.collectIsFocusedAsState()
    Box(
        modifier.then(if (fr != null) Modifier.focusRequester(fr) else Modifier)
            .onFocusChanged { if (it.isFocused) onFocus() }
            .clickable(interactionSource = src, indication = null, onClick = onClick),
    ) { content(f) }
}

/** Request focus once the target is laid out (lazy items need a frame). */
@Composable
fun InitialFocus(fr: FocusRequester, key: Any? = Unit) {
    LaunchedEffect(key) {
        repeat(5) {
            withFrameNanos { }
            if (runCatching { fr.requestFocus() }.isSuccess) return@LaunchedEffect
        }
    }
}

/** TV channel card for grids: 120×75 tile with the card focus ring, number and name under it. */
@Composable
fun TvChannelCard(
    e: Lineup.Entry,
    fav: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fr: FocusRequester? = null,
    lifted: Boolean = false,
    caption: String? = null,
) {
    FocusItem(onClick, modifier.width(120.dp), fr) { f ->
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.cardFocus(f || lifted, 8.dp, if (lifted) 1.14f else 1.08f)) {
                ChannelTile(e.channel, 120.dp, 75.dp, 8.dp)
                if (e.channel.isHd) Box(
                    Modifier.align(Alignment.TopEnd).padding(4.dp).background(LtvColors.bgBase.copy(alpha = .75f), RoundedCornerShape(3.dp)).padding(horizontal = 4.dp),
                ) { Text("HD", color = LtvColors.textPrimary, style = ts(8.sp, 800)) }
                if (fav) Text("♥", Modifier.align(Alignment.BottomEnd).padding(4.dp), color = LtvColors.accent, style = ts(10.sp, 800))
                if (e.channel.notSmooth) Box(Modifier.align(Alignment.BottomStart).padding(5.dp).size(6.dp).background(LtvColors.signalWeak, CircleShape))
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("${e.number}", color = if (f) LtvColors.accent else LtvColors.textTertiary, style = ts(10.sp, 700, tnum = true))
                LText(caption ?: e.channel.name, ts(11.sp, 600), if (f) LtvColors.textPrimary else LtvColors.textRow)
            }
        }
    }
}

/** TV accent/ghost button (focus = accent fill). */
@Composable
fun TvButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, fr: FocusRequester? = null, height: Dp = 38.dp) {
    FocusItem(onClick, modifier, fr) { f ->
        Box(
            Modifier.height(height).buttonFocus(f).then(if (f) Modifier else Modifier.background(LtvColors.surface2, RoundedCornerShape(50))).padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) { Text(label, color = if (f) LtvColors.onAccent else LtvColors.textPrimary, style = ts(14.sp, 800)) }
    }
}

// SPEC-ONLY
/** Splash / first sync (HANDOVER §4.4-1): app mark, "Getting channels…" and the three-dot loader. */
@Composable
fun SplashScreen(tv: Boolean) {
    Box(Modifier.fillMaxSize().background(LtvColors.bgBase)) {
        // Centre block at 40% of the height (BRANDING.md B2).
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.weight(4f))
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
                AppIconArt(if (tv) 96.dp else 88.dp, if (tv) 22.dp else 20.dp)
                Text("Getting channels…", color = LtvColors.textSecondary, style = ts(if (tv) 14.sp else 15.sp, 500))
                DotsLoader()
            }
            Spacer(Modifier.weight(6f))
        }
        Column(
            Modifier.align(Alignment.BottomCenter).then(if (tv) Modifier.padding(bottom = 24.dp) else Modifier.navigationBarsPadding().padding(bottom = 32.dp)),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("MADE BY", color = LtvColors.textTertiary, style = ts(12.sp, 700).copy(letterSpacing = 0.14.em))
            Image(
                painterResource(R.drawable.brand_studio_shibli_wordmark), "Studio Shibli",
                Modifier.height(if (tv) 28.dp else 24.dp).alpha(0.9f), contentScale = ContentScale.Fit,
            )
        }
    }
}

/** The designer's 512 px app icon art (adaptive launcher icons can't be drawn by Compose). */
@Composable
fun AppIconArt(size: Dp, radius: Dp, modifier: Modifier = Modifier) {
    Image(painterResource(R.drawable.app_icon_art), null, modifier.size(size).clip(RoundedCornerShape(radius)), contentScale = ContentScale.Crop)
}

// SPEC-ONLY
/** No list at all (first launch, offline): a card with Try again. */
@Composable
fun NoListScreen(tv: Boolean, onRetry: () -> Unit) {
    val fr = remember { FocusRequester() }
    Box(Modifier.fillMaxSize().background(LtvColors.bgBase), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(if (tv) 380.dp else 320.dp).background(LtvColors.surface1, RoundedCornerShape(16.dp)).padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppIconArt(56.dp, 14.dp)
            Text("Can't get the channel list", color = LtvColors.textPrimary, style = ts(18.sp, 800))
            Text(
                "Check that this device is online, then try again.",
                color = LtvColors.textSecondary, style = ts(14.sp, 500), textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            if (tv) TvButton("Try again", onRetry, fr = fr) else Box(
                Modifier.height(44.dp).background(LtvColors.accent, RoundedCornerShape(50)).clickable(onClick = onRetry).padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Try again", color = LtvColors.onAccent, style = ts(15.sp, 800)) }
        }
    }
    if (tv) InitialFocus(fr)
}

/** The app mark (P5 icon): accent play wedge plus three signal bars on bg.base. */
@Composable
fun AppMark(size: Dp) {
    androidx.compose.foundation.Canvas(Modifier.size(size)) {
        val u = this.size.width / 48f
        drawRoundRect(LtvColors.surface2, cornerRadius = androidx.compose.ui.geometry.CornerRadius(12 * u))
        val p = androidx.compose.ui.graphics.Path().apply { moveTo(13 * u, 12 * u); lineTo(31 * u, 24 * u); lineTo(13 * u, 36 * u); close() }
        drawPath(p, LtvColors.accent)
        val bars = listOf(6f, 10f, 14f)
        bars.forEachIndexed { i, h ->
            drawRoundRect(
                LtvColors.signalSmooth, androidx.compose.ui.geometry.Offset((32 + i * 4.5f) * u, (36 - h) * u),
                androidx.compose.ui.geometry.Size(3 * u, h * u), androidx.compose.ui.geometry.CornerRadius(1.5f * u),
            )
        }
    }
}

/** On/off switch used by Settings on both form factors. */
@Composable
fun Toggle(on: Boolean, modifier: Modifier = Modifier) {
    val x by animateFloatAsState(if (on) 1f else 0f, label = "toggle")
    Box(
        modifier.width(40.dp).height(22.dp).background(if (on) LtvColors.accent else LtvColors.keyCap, RoundedCornerShape(50)),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.offset(x = 3.dp + 18.dp * x).size(16.dp).background(if (on) LtvColors.onAccent else Color(0xFFD5D8DF), CircleShape))
    }
}
