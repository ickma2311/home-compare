package com.ickma.homecompare.room

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PrimitiveSphereTopology
import com.pico.spatial.core.ecs.resource.SphereOption
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Builds an inside-out sphere with a 360 photo on it. The user stands at its center. */
object PanoramaSphere {
    /** Sphere radius in meters. Large enough that the photo looks far away, like real walls. */
    const val RADIUS_M = 20f

    /** Eye height of a standing user, in meters, above the stage origin (the floor). */
    const val EYE_HEIGHT_M = 1.6f

    /**
     * Seen from inside, a sphere shows its texture mirrored. We flip the bitmap left to right so
     * the room is not mirrored. If the emulator shows a mirrored room, set this to false.
     */
    const val FLIP_HORIZONTAL = true

    /** Decodes the panorama from assets. Runs on the IO dispatcher. */
    suspend fun loadBitmap(context: Context, assetPath: String): Bitmap =
        withContext(Dispatchers.IO) {
            val decoded =
                context.assets.open(assetPath).use { input ->
                    BitmapFactory.decodeStream(
                        input,
                        null,
                        BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 },
                    )
                } ?: error("Cannot decode $assetPath")
            if (!FLIP_HORIZONTAL) return@withContext decoded
            val flip = Matrix().apply { preScale(-1f, 1f) }
            val flipped = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, flip, true)
            if (flipped !== decoded) decoded.recycle()
            flipped
        }

    /** Creates the sphere entity. Call from the coroutine that SpatialView gives to `initial`. */
    suspend fun create(context: Context, assetPath: String, yawOffsetDeg: Float): Entity {
        val bitmap = loadBitmap(context, assetPath)
        val texture = TextureResource.create(bitmap)
        bitmap.recycle()

        val material =
            UnlitMaterial.create(BlendingMode.OPAQUE).apply {
                setBaseColorTexture(texture)
                // Draw the inside faces of the sphere only.
                setCullingMode(MaterialCullingMode.FRONT)
                setApplyToneMapping(false)
            }
        val mesh =
            MeshResource.createSphere(
                SphereOption(RADIUS_M).setTopology(PrimitiveSphereTopology.LATLON).setName("panorama")
            )

        return Entity().apply {
            components.set(ModelComponent(mesh, material))
            components[TransformComponent::class.java]?.apply {
                setPosition(Vector3(0f, EYE_HEIGHT_M, 0f))
                setEulerAngles(EulerAngles(0f, yawOffsetDeg, 0f))
            }
        }
    }
}
