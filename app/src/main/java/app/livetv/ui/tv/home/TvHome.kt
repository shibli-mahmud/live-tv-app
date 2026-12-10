package app.livetv.ui.tv.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.focusable
import app.livetv.ui.AppViewModel
import app.livetv.ui.common.ts
import app.livetv.ui.theme.LtvColors

/** P3.2 placeholder; the real TV Home comes in P3.3. */
@Composable
fun TvHome(vm: AppViewModel, onExit: () -> Unit) {
    val lineup by vm.lineup.collectAsState()
    val prefs by vm.prefs.collectAsState()
    val fr = androidx.compose.runtime.remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
    Column(
        Modifier.fillMaxSize().background(LtvColors.bgBase).padding(24.dp)
            .onPreviewKeyEvent { e ->
                if (e.nativeKeyEvent.action != android.view.KeyEvent.ACTION_UP) return@onPreviewKeyEvent false
                val l = lineup ?: return@onPreviewKeyEvent false
                when (e.nativeKeyEvent.keyCode) {
                    android.view.KeyEvent.KEYCODE_DPAD_CENTER, android.view.KeyEvent.KEYCODE_ENTER -> {
                        (prefs.lastChannel?.let { l[it] } ?: l.entries.firstOrNull())?.let(vm::play); true
                    }
                    else -> false
                }
            }
            .then(androidx.compose.ui.Modifier.focusRequester(fr)).focusable(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Live TV", color = LtvColors.textPrimary, style = ts(28.sp, 800))
        Text("Press OK to watch", color = LtvColors.textSecondary, style = ts(14.sp, 500))
    }
}
