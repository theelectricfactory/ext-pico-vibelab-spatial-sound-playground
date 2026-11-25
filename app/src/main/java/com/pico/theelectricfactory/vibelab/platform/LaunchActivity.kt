package com.pico.theelectricfactory.vibelab.platform

import android.content.pm.PackageManager
import android.os.Bundle
import com.pico.spatial.ui.platform.stub.SpatialLaunchActivity
import com.pico.theelectricfactory.vibelab.content.RoomPermission
import com.pico.theelectricfactory.vibelab.content.SPATIAL_DATA_PERMISSION

private const val SPATIAL_DATA_REQUEST = 1

/**
 * The whole activity. [SpatialLaunchActivity] hosts the default Stage described by the
 * `pico.spatial.stage.*` meta-data in the manifest, and routes PICO OS controller/hand ray hits into
 * the hosted view hierarchy as ordinary Android pointer events — which is what makes tapping panels
 * work without any extra input plumbing.
 */
class LaunchActivity : SpatialLaunchActivity() {

    /**
     * Asks the user for the room's data, if not granted yet: without it real objects don't hide the
     * shapes and the shapes' light doesn't reach the room. The answer goes to [RoomPermission].
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        updateRoomPermission()
        if (!RoomPermission.allowed) {
            requestPermissions(arrayOf(SPATIAL_DATA_PERMISSION), SPATIAL_DATA_REQUEST)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == SPATIAL_DATA_REQUEST) updateRoomPermission()
    }

    private fun updateRoomPermission() {
        RoomPermission.allowed =
            checkSelfPermission(SPATIAL_DATA_PERMISSION) == PackageManager.PERMISSION_GRANTED
    }
}
