package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.pico.theelectricfactory.vibelab.R

/**
 * Asks before the app closes: shown by every Exit button — see [ExitPrompt].
 *
 * Content only — the look comes from `PanelStyle.kt`. Stateless; [FullSpaceStage] wires it.
 */
@Composable
fun ExitConfirmPanel(onCancel: () -> Unit, onExit: () -> Unit, modifier: Modifier = Modifier) {
    PanelSurface(modifier = modifier, width = CONFIRM_PANEL_WIDTH) {
        PanelTitle(localizedString(R.string.exit_confirm_title))
        PanelBody(localizedString(R.string.exit_confirm_body))
        PanelChoiceRow(
            secondaryLabel = localizedString(R.string.exit_confirm_cancel),
            secondaryIcon = painterResource(R.drawable.ic_close),
            onSecondary = onCancel,
            primaryLabel = localizedString(R.string.settings_quit),
            primaryIcon = painterResource(R.drawable.ic_exit),
            onPrimary = onExit,
        )
    }
}
