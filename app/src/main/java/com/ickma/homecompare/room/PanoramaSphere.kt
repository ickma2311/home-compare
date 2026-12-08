package com.ickma.homecompare.room

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import com.ickma.homecompare.data.HomeRepository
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Builds an inside-out sphere with a 360 photo on it. The user stands at its center. */
object PanoramaSphere {
    /** Sphere radius in meters. Large enough that the photo looks far away, like real walls. */
    const val RADIUS_M = 20f

    /** Eye height of a standing user, in meters, above the stage origin (the floor). */
    const val EYE_HEIGHT_M = 1.6f

    /**
     * Seen from inside, a sphere shows its texture mirrored. We flip the bitmap left to right so
     * the room is not mirrored. Checked on the PICO Emulator with 0.1.0.
     */
    const val FLIP_HORIZONTAL = true

    /**
     * The last decoded photo. The room scene is built again when pins change, so this keeps the
     * second build fast. One photo is about 32 MB in memory.
     */
    private var cachedRef: String? = null
    private var cachedBitmap: Bitmap? = null
    private val cacheLock = Mutex()

    /** Decodes the panorama (`asset:` or `file:`). Runs on the IO dispatcher. */
    suspend fun loadBitmap(context: Context, ref: String): Bitmap =
        cacheLock.withLock {
            val cached = cachedBitmap
            if (ref == cachedRef && cached != null && !cached.isRecycled) return@withLock cached
            val bitmap = withContext(Dispatchers.IO) { decode(context, ref) }
            cachedRef = ref
            cachedBitmap = bitmap
            bitmap
        }

    /** Widest photo that the app puts on the sphere. Larger photos are read at a lower size. */
    private const val MAX_WIDTH = 4096

    private fun decode(context: Context, ref: String): Bitmap {
        fun <T> open(block: (java.io.InputStream) -> T): T =
            when {
                ref.startsWith("asset:") -> context.assets.open(ref.removePrefix("asset:")).use(block)
                ref.startsWith("file:") -> {
                    val file = HomeRepository.panoramaFile(ref) ?: error("Bad photo path: $ref")
                    file.inputStream().buffered().use(block)
                }
                else -> error("Unknown photo source: $ref")
            }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / sample > MAX_WIDTH) sample *= 2
        val options =
            BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inSampleSize = sample
            }
        val decoded = open { BitmapFactory.decodeStream(it, null, options) } ?: error("Cannot decode $ref")
        if (!FLIP_HORIZONTAL) return decoded
        val flip = Matrix().apply { preScale(-1f, 1f) }
        val flipped = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, flip, true)
        if (flipped !== decoded) decoded.recycle()
        return flipped
    }

    /**
     * A sphere entity at the parent's origin. [material] is kept so that the room can fade the
     * photo in ([UnlitMaterial.setOpacity]) and then make it opaque.
     */
    class Built(val entity: Entity, val texture: TextureResource, val material: UnlitMaterial, val mesh: MeshResource) {
        /** Frees the entity and its GPU resources. Call on the main thread, after the entity left the scene. */
        fun close() {
            runCatching { entity.destroy(true) }
            runCatching { material.close() }
            runCatching { mesh.close() }
            runCatching { texture.close() }
        }
    }

    /**
     * Creates the sphere. [yawDeg] turns the photo. With [fadeIn] the material starts transparent
     * with opacity 0; the caller raises the opacity and then calls [makeOpaque]. Call on the main
     * thread (the coroutines of SpatialView and LaunchedEffect run there); the photo decodes on IO.
     */
    suspend fun create(context: Context, ref: String, yawDeg: Float, fadeIn: Boolean): Built {
        val texture = TextureResource.create(loadBitmap(context, ref))
        val material =
            try {
                UnlitMaterial.create(if (fadeIn) BlendingMode.TRANSPARENT else BlendingMode.OPAQUE).apply {
                    setBaseColorTexture(texture)
                    // Draw the inside faces of the sphere only.
                    setCullingMode(MaterialCullingMode.FRONT)
                    setApplyToneMapping(false)
                    if (fadeIn) setOpacity(0f)
                }
            } catch (e: Throwable) {
                runCatching { texture.close() }
                throw e
            }
        var mesh: MeshResource? = null
        try {
            val sphere =
                MeshResource.createSphere(
                    SphereOption(RADIUS_M).setTopology(PrimitiveSphereTopology.LATLON).setName("panorama")
                )
            mesh = sphere
            val entity =
                Entity().apply {
                    components.set(ModelComponent(sphere, material))
                    components[TransformComponent::class.java]?.apply {
                        setPosition(Vector3(0f, 0f, 0f))
                        setEulerAngles(EulerAngles(0f, yawDeg, 0f))
                    }
                }
            return Built(entity, texture, material, sphere)
        } catch (e: Throwable) {
            runCatching { material.close() }
            runCatching { mesh?.close() }
            runCatching { texture.close() }
            throw e
        }
    }

    /** Ends a fade: full opacity, opaque blending (so pins and panels always draw on top). */
    fun makeOpaque(built: Built) {
        built.material.setOpacity(1f)
        built.material.setBlendingMode(BlendingMode.OPAQUE)
    }
}
