package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The runtime permission that gives the app the room's spatial mesh. */
internal const val SPATIAL_DATA_PERMISSION = "com.picovr.permission.SPATIAL_DATA"

/**
 * Whether the user has allowed the app the room's data ([SPATIAL_DATA_PERMISSION]). `LaunchActivity`
 * asks for it when the app opens and keeps this up to date. It is Compose state, so the Stage starts
 * the room's mesh ([RoomOcclusion]) the moment the user allows it: mesh tracking started before
 * that never delivers anything.
 */
internal object RoomPermission {
    var allowed by mutableStateOf(false)
}
