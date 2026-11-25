package com.pico.theelectricfactory.vibelab

import com.pico.spatial.ui.foundation.dsl.DefaultStage
import com.pico.spatial.ui.foundation.dsl.SpatialAppScope
import com.pico.theelectricfactory.vibelab.content.FullSpaceStage
import com.pico.theelectricfactory.vibelab.theme.VibeLabTheme

/**
 * The app is one full-space Stage, opened at launch: the default container is the Stage itself
 * (configured in the manifest — Mixed style, so the real room stays visible). Every panel,
 * Settings included, lives in the Stage.
 */
fun mainApp(scope: SpatialAppScope) =
    with(scope) { DefaultStage { VibeLabTheme { FullSpaceStage() } } }
