package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.pico.theelectricfactory.vibelab.R

/**
 * How to play: shown in front of the user when the playground opens. The SoundShapes don't react
 * until [onStart].
 *
 * Content only — the look comes from `PanelStyle.kt`. Stateless; [FullSpaceStage] owns the state.
 */
@Composable
fun InstructionsPanel(
    onStart: () -> Unit,
    onToggleLanguage: () -> Unit,
    onQuit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PanelSurface(modifier = modifier, width = INSTRUCTIONS_PANEL_WIDTH) {
        PanelEyebrow(localizedString(R.string.instructions_eyebrow))
        PanelTitle(localizedString(R.string.instructions_title))
        PanelBody(localizedString(R.string.instructions_body))
        InfoCardRow {
            InfoCard(
                number = "01",
                icon = painterResource(R.drawable.ic_hand),
                title = localizedString(R.string.instructions_grab_title),
                body = localizedString(R.string.instructions_grab_body),
            )
            InfoCard(
                number = "02",
                icon = painterResource(R.drawable.ic_music),
                title = localizedString(R.string.instructions_sound_title),
                body = localizedString(R.string.instructions_sound_body, Timbre.entries.size),
            )
            InfoCard(
                number = "03",
                icon = painterResource(R.drawable.ic_volume),
                title = localizedString(R.string.instructions_volume_title),
                body = localizedString(R.string.instructions_volume_body),
            )
        }
        // Language and Exit are here because the Settings toolbar hides while this panel is up:
        // if both showed, the toolbar could end up behind this panel and take its taps.
        PanelActionRow(
            trailing = {
                PanelLanguageButton(
                    label = localizedString(R.string.settings_language_switch),
                    contentDescription =
                        localizedString(R.string.settings_language_switch_description),
                    onClick = onToggleLanguage,
                )
                PanelTextButton(
                    label = localizedString(R.string.settings_quit),
                    icon = painterResource(R.drawable.ic_exit),
                    onClick = onQuit,
                    contentDescription = localizedString(R.string.settings_quit_description),
                )
            }
        ) {
            PillButton(
                label = localizedString(R.string.instructions_start),
                onClick = onStart,
                icon = painterResource(R.drawable.ic_play),
            )
            PanelHint(localizedString(R.string.instructions_hint))
        }
    }
}
