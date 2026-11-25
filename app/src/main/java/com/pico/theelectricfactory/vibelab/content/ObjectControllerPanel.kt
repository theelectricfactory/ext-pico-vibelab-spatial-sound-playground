package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import com.pico.theelectricfactory.vibelab.R

/**
 * The focused SoundShape's controls: pick one of its sounds, switch it on/off, step the volume
 * (which also sets its size). With the shape off, the sound
 * chips and the volume are disabled; only power works. While the shape is grabbed the panel
 * collapses to the Moving chip.
 *
 * Content only — the look comes from `PanelStyle.kt`. Stateless: it reads the shape's Compose state
 * and sends every action through [SoundPlayground], which also saves.
 */
@Composable
fun ObjectControllerPanel(shape: SoundShape, isGrabbing: Boolean) {
    if (isGrabbing) {
        MovingChip(
            label = localizedString(R.string.controller_moving),
            hint = localizedString(R.string.controller_release_to_place),
        )
        return
    }
    ObjectControllerSurface {
        // Two groups: the sustained tones, then the beats. The selected sound's number shows on
        // its own group's title.
        val groups =
            listOf(
                localizedString(R.string.controller_tones) to (0 until TONE_COUNT),
                localizedString(R.string.controller_beats) to (TONE_COUNT until Timbre.entries.size),
            )
        groups.forEach { (title, sounds) ->
            ControllerHeader(
                label = title,
                value = if (shape.timbre in sounds) "${shape.timbre + 1} / ${Timbre.entries.size}" else "",
                enabled = shape.isOn,
            )
            SoundChipGrid(count = sounds.count()) { i ->
                val sound = sounds.first + i
                SoundChip(
                    index = sound,
                    selected = sound == shape.timbre,
                    enabled = shape.isOn,
                    onClick = { SoundPlayground.selectTimbre(sound) },
                )
            }
        }
        ControllerDivider()
        ControllerControlsRow {
            PowerToggle(
                isOn = shape.isOn,
                contentDescription =
                    localizedString(
                        if (shape.isOn) R.string.controller_sound_off else R.string.controller_sound_on
                    ),
                onClick = SoundPlayground::togglePower,
            )
            ControllerVerticalDivider()
            RoundIconButton(
                icon = painterResource(R.drawable.ic_ssp_minus),
                contentDescription = localizedString(R.string.controller_volume_down),
                enabled = shape.isOn && shape.level > 1,
                onClick = { SoundPlayground.stepVolume(-1) },
            )
            VolumeMeter(level = shape.level, enabled = shape.isOn)
            RoundIconButton(
                icon = painterResource(R.drawable.ic_ssp_plus),
                contentDescription = localizedString(R.string.controller_volume_up),
                enabled = shape.isOn && shape.level < VOLUME_LEVELS,
                onClick = { SoundPlayground.stepVolume(+1) },
            )
        }
    }
}
