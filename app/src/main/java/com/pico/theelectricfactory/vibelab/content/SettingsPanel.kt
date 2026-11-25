package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.pico.theelectricfactory.vibelab.R

/**
 * Settings: a toolbar with the info button (shows the instructions again), Reset layout, the
 * language switch (English ⇄ Chinese, applied at once — see [AppLanguage]) and Exit. It lives in the
 * Stage and follows the user's gaze — see [SettingsFollow]. It hides while the instructions are up,
 * which carry their own language and Exit buttons, so Exit is always within reach.
 *
 * Content only — the look comes from `PanelStyle.kt`. Stateless; [FullSpaceStage] wires it.
 */
@Composable
fun SettingsPanel(
    onShowInstructions: () -> Unit,
    onReset: () -> Unit,
    onToggleLanguage: () -> Unit,
    onQuit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ToolbarSurface(modifier = modifier) {
        ToolbarIconButton(
            icon = painterResource(R.drawable.ic_info),
            contentDescription = localizedString(R.string.settings_how_to_play),
            onClick = onShowInstructions,
        )
        ToolbarButton(
            label = localizedString(R.string.settings_reset_layout),
            icon = painterResource(R.drawable.ic_reset),
            onClick = onReset,
        )
        ToolbarLanguageButton(
            label = localizedString(R.string.settings_language_switch),
            contentDescription = localizedString(R.string.settings_language_switch_description),
            onClick = onToggleLanguage,
        )
        ToolbarButton(
            label = localizedString(R.string.settings_quit),
            icon = painterResource(R.drawable.ic_exit),
            onClick = onQuit,
            contentDescription = localizedString(R.string.settings_quit_description),
        )
    }
}
