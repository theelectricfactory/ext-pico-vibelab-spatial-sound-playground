package com.pico.theelectricfactory.vibelab.content

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.resource.AssetBundle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The bundle packed from the Spatial Editor project, included in `app/src/main/assets/`. */
private const val SCENE_BUNDLE = "editor-asset.bundle"

/**
 * The scene's name inside that bundle: its path under the Spatial Editor project's `Sources/`,
 * without the extension — `runtimeSceneKey` in `editor-asset.scenes.json`.
 */
private const val SCENE_NAME = "Scenes/MyScene"

/**
 * Loads the scene authored in the Spatial Editor project, `editor-asset/`.
 *
 * The bundle is packed by hand, not by the build: after editing the scene, pack it again into
 * `app/src/main/assets/`. Load off the main thread, and close the bundle straight after — the
 * [Entity] outlives the handle.
 */
internal suspend fun loadEditorScene(): Entity {
    val bundle = withContext(Dispatchers.IO) { AssetBundle.load("asset://$SCENE_BUNDLE") }
    val scene = Entity.loadSuspend(modelName = SCENE_NAME, bundle = bundle)
    bundle.close()
    return scene
}
