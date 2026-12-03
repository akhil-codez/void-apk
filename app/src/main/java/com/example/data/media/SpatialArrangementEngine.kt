package com.example.data.media

import com.example.model.ArrangementMode
import com.example.model.SpatialCluster
import com.example.model.SpatialMediaItem
import com.example.model.VoidSettings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Deterministic, collision-aware 3D spatial placement engine.
 * Preserves aspect ratios, maintains intentional negative space, supports incremental
 * additions without disturbing existing items, and clusters large collections smoothly.
 */
object SpatialArrangementEngine {

    private const val BASE_PLANE_SPAN = 1.48f
    private const val MIN_WORLD_Z = -26.0f
    private const val MAX_WORLD_Z = -3.2f

    fun arrangeUniverse(
        items: List<SpatialMediaItem>,
        mode: ArrangementMode,
        settings: VoidSettings
    ): List<SpatialMediaItem> {
        if (items.isEmpty()) return emptyList()

        val ordered = when (mode) {
            ArrangementMode.CHRONOLOGICAL -> items.sortedByDescending { it.dateTakenMs }
            ArrangementMode.ALBUM_CLUSTERS -> items.sortedWith(compareBy<SpatialMediaItem> { it.albumName }.thenByDescending { it.dateTakenMs })
            ArrangementMode.COLOR_SPECTRUM -> items.sortedBy { colorHue(it.dominantColorArgb) }
            ArrangementMode.CURATED_RANDOM -> items.sortedBy { deterministicHash(it.id) }
            ArrangementMode.FAVORITES_FOCUSED -> items.sortedWith(
                compareByDescending<SpatialMediaItem> { it.isFavorite }.thenByDescending { it.dateTakenMs }
            )
        }

        val albumKeys = ordered.map { it.albumName }.distinct()
        val albumIndexMap = albumKeys.withIndex().associate { it.value to it.index }
        val total = ordered.size

        // Spatial grid for fast O(1) collision separation
        val cellSize = 1.9f * settings.photoSpacingScale
        val occupiedGrid = HashMap<Long, MutableList<PlacedRect>>()
        val result = ArrayList<SpatialMediaItem>(total)

        val goldenAngle = 2.39996323f // ~137.5 deg in radians
        val depthRange = (MAX_WORLD_Z - MIN_WORLD_Z) * settings.spatialDepthScale.coerceIn(0.4f, 1.6f)
        val densitySpread = (1.15f / settings.photoDensity.coerceIn(0.45f, 1.4f)) * settings.photoSpacingScale

        for ((index, item) in ordered.withIndex()) {
            val seed = deterministicHash(item.id)
            val rng = Random(seed)

            val aspect = item.aspectRatio.coerceIn(0.38f, 2.65f)
            val heroSizeBoost = if (mode == ArrangementMode.CHRONOLOGICAL && index == 0) 1.16f else 1.0f
            val (planeW, planeH) = computeWorldDimensions(aspect, settings.photoSizeScale * heroSizeBoost)

            // Normalized progression across collection
            val t = if (total <= 1) 0.1f else index.toFloat() / (total - 1).toFloat()

            var baseX: Float
            var baseY: Float
            var baseZ: Float

            when (mode) {
                ArrangementMode.CHRONOLOGICAL -> {
                    when (index) {
                        0 -> {
                            // Centered foreground hero plane
                            baseX = -0.02f
                            baseY = -0.03f
                            baseZ = -2.65f
                        }
                        1 -> {
                            // Upper-left mid-ground tilted showcase
                            baseX = -1.42f * settings.photoSpacingScale
                            baseY = 1.05f * settings.photoSpacingScale
                            baseZ = -4.55f
                        }
                        2 -> {
                            // Upper-right deeper mid-ground card
                            baseX = 1.12f * settings.photoSpacingScale
                            baseY = 1.48f * settings.photoSpacingScale
                            baseZ = -5.65f
                        }
                        3 -> {
                            // Mid-right framing card
                            baseX = 1.48f * settings.photoSpacingScale
                            baseY = 0.08f * settings.photoSpacingScale
                            baseZ = -4.85f
                        }
                        4 -> {
                            // Lower-left framing card
                            baseX = -1.36f * settings.photoSpacingScale
                            baseY = -1.18f * settings.photoSpacingScale
                            baseZ = -5.10f
                        }
                        5 -> {
                            // Lower-right foreground-edge wide anchor
                            baseX = 1.24f * settings.photoSpacingScale
                            baseY = -1.62f * settings.photoSpacingScale
                            baseZ = -4.35f
                        }
                        else -> {
                            // Deep void golden-angle constellation receding into Z
                            val adj = index - 5
                            val angle = adj * goldenAngle + (rng.nextFloat() - 0.5f) * 0.45f
                            val radius = (1.15f + sqrt(adj.toFloat()) * 1.02f) * densitySpread
                            baseX = cos(angle) * radius * 0.94f
                            baseY = sin(angle) * radius * 1.02f
                            val zCurve = Math.pow(t.toDouble(), 0.72).toFloat()
                            baseZ = -7.4f - zCurve * (depthRange * 0.88f) - rng.nextFloat() * 1.8f
                        }
                    }
                }

                ArrangementMode.ALBUM_CLUSTERS -> {
                    val clusterIdx = albumIndexMap[item.albumName] ?: 0
                    val clusterAngle = clusterIdx * goldenAngle
                    val clusterRadius = if (albumKeys.size <= 1) 0f else 3.2f + sqrt(clusterIdx.toFloat()) * 2.4f
                    val cx = cos(clusterAngle) * clusterRadius
                    val cy = sin(clusterAngle) * clusterRadius * 0.85f
                    val cz = MAX_WORLD_Z - 1.5f - (clusterIdx % 4) * 3.8f * settings.spatialDepthScale

                    val localAngle = index * goldenAngle
                    val localR = (0.9f + rng.nextFloat() * 2.2f) * densitySpread
                    baseX = cx + cos(localAngle) * localR
                    baseY = cy + sin(localAngle) * localR * 0.82f
                    baseZ = cz - rng.nextFloat() * 4.5f * settings.spatialDepthScale
                }

                ArrangementMode.COLOR_SPECTRUM -> {
                    val hueRad = (colorHue(item.dominantColorArgb) / 360f) * (2f * PI.toFloat())
                    val ringRadius = (1.8f + (index % 12) * 0.55f + rng.nextFloat() * 1.1f) * densitySpread
                    baseX = cos(hueRad) * ringRadius * 1.15f
                    baseY = sin(hueRad) * ringRadius * 0.9f
                    baseZ = MAX_WORLD_Z - t * depthRange - rng.nextFloat() * 1.6f
                }

                ArrangementMode.CURATED_RANDOM -> {
                    val angle = rng.nextFloat() * (2f * PI.toFloat())
                    val radius = (1.0f + sqrt(index.toFloat() + 1f) * 1.25f) * densitySpread
                    baseX = cos(angle) * radius * 1.1f
                    baseY = sin(angle) * radius * 0.85f
                    baseZ = MAX_WORLD_Z - rng.nextFloat() * depthRange
                }

                ArrangementMode.FAVORITES_FOCUSED -> {
                    val angle = index * goldenAngle
                    val radius = if (item.isFavorite) {
                        (0.75f + sqrt(index.toFloat() + 0.5f) * 0.9f) * densitySpread
                    } else {
                        (2.2f + sqrt(index.toFloat() + 1f) * 1.25f) * densitySpread
                    }
                    baseX = cos(angle) * radius
                    baseY = sin(angle) * radius * 0.85f
                    baseZ = if (item.isFavorite) {
                        MAX_WORLD_Z - rng.nextFloat() * (depthRange * 0.32f)
                    } else {
                        MAX_WORLD_Z - (depthRange * 0.28f) - rng.nextFloat() * (depthRange * 0.72f)
                    }
                }
            }

            // Keep curated foreground composition intact while avoiding overlaps everywhere else
            val (resolvedX, resolvedY, resolvedZ) = if (mode == ArrangementMode.CHRONOLOGICAL && index <= 5) {
                insertIntoGrid(PlacedRect(baseX, baseY, baseZ, planeW, planeH), cellSize, occupiedGrid)
                Triple(baseX, baseY, baseZ)
            } else {
                resolveCollision(
                    x = baseX,
                    y = baseY,
                    z = baseZ,
                    w = planeW,
                    h = planeH,
                    cellSize = cellSize,
                    grid = occupiedGrid,
                    rng = rng
                )
            }

            val rotScale = settings.photoRotationScale.coerceIn(0f, 1f)
            val rotX: Float
            val rotY: Float
            val rotZ: Float
            if (mode == ArrangementMode.CHRONOLOGICAL && index <= 5) {
                when (index) {
                    0 -> { rotX = 4.5f * rotScale; rotY = -17.5f * rotScale; rotZ = -2.2f * rotScale }
                    1 -> { rotX = -4.0f * rotScale; rotY = 21.0f * rotScale; rotZ = 3.5f * rotScale }
                    2 -> { rotX = -6.5f * rotScale; rotY = -14.0f * rotScale; rotZ = -3.0f * rotScale }
                    3 -> { rotX = 2.0f * rotScale; rotY = -23.0f * rotScale; rotZ = 1.8f * rotScale }
                    4 -> { rotX = 5.5f * rotScale; rotY = 19.0f * rotScale; rotZ = -2.8f * rotScale }
                    else -> { rotX = -9.0f * rotScale; rotY = -16.0f * rotScale; rotZ = 3.2f * rotScale }
                }
            } else {
                rotX = (rng.nextFloat() - 0.5f) * 11.0f * rotScale
                rotY = (rng.nextFloat() - 0.5f) * 18.0f * rotScale
                rotZ = (rng.nextFloat() - 0.5f) * 6.0f * rotScale
            }

            val depthLayer = ((MAX_WORLD_Z - resolvedZ) / max(1f, depthRange)).coerceIn(0f, 1f)
            val phaseOffset = rng.nextFloat() * (2f * PI.toFloat())

            result.add(
                item.copy(
                    worldX = resolvedX,
                    worldY = resolvedY,
                    worldZ = resolvedZ,
                    worldWidth = planeW,
                    worldHeight = planeH,
                    rotationDegX = rotX,
                    rotationDegY = rotY,
                    rotationDegZ = rotZ,
                    depthLayer = depthLayer,
                    phaseOffset = phaseOffset
                )
            )
        }
        return result
    }

    /**
     * Places newly discovered media incrementally without disturbing existing spatial coordinates.
     */
    fun placeIncremental(
        existing: List<SpatialMediaItem>,
        incoming: List<SpatialMediaItem>,
        settings: VoidSettings
    ): List<SpatialMediaItem> {
        if (incoming.isEmpty()) return emptyList()
        val cellSize = 1.9f * settings.photoSpacingScale
        val occupiedGrid = HashMap<Long, MutableList<PlacedRect>>()
        existing.forEach { item ->
            insertIntoGrid(
                PlacedRect(item.worldX, item.worldY, item.worldZ, item.worldWidth, item.worldHeight),
                cellSize,
                occupiedGrid
            )
        }

        val goldenAngle = 2.39996323f
        val depthRange = (MAX_WORLD_Z - MIN_WORLD_Z) * settings.spatialDepthScale.coerceIn(0.4f, 1.6f)
        val densitySpread = (1.15f / settings.photoDensity.coerceIn(0.45f, 1.4f)) * settings.photoSpacingScale

        return incoming.mapIndexed { offset, item ->
            val index = existing.size + offset
            val seed = deterministicHash(item.id)
            val rng = Random(seed)
            val aspect = item.aspectRatio.coerceIn(0.38f, 2.65f)
            val (planeW, planeH) = computeWorldDimensions(aspect, settings.photoSizeScale)

            val angle = index * goldenAngle
            val radius = if (index == 0) {
                0.15f
            } else {
                (0.45f + sqrt(index.toFloat()) * 0.92f) * densitySpread
            }
            val baseX = cos(angle) * radius * 0.92f
            val baseY = sin(angle) * radius * 0.98f
            val baseZ = MAX_WORLD_Z - rng.nextFloat() * min(depthRange, 10f)

            val (rx, ry, rz) = resolveCollision(baseX, baseY, baseZ, planeW, planeH, cellSize, occupiedGrid, rng)
            val rotScale = settings.photoRotationScale.coerceIn(0f, 1f)
            item.copy(
                worldX = rx,
                worldY = ry,
                worldZ = rz,
                worldWidth = planeW,
                worldHeight = planeH,
                rotationDegX = (rng.nextFloat() - 0.5f) * 7.5f * rotScale,
                rotationDegY = (rng.nextFloat() - 0.5f) * 11.0f * rotScale,
                rotationDegZ = (rng.nextFloat() - 0.5f) * 4.5f * rotScale,
                depthLayer = ((MAX_WORLD_Z - rz) / max(1f, depthRange)).coerceIn(0f, 1f),
                phaseOffset = rng.nextFloat() * (2f * PI.toFloat())
            )
        }
    }

    fun computeOverviewClusters(items: List<SpatialMediaItem>): List<SpatialCluster> {
        if (items.isEmpty()) return emptyList()
        val formatter = SimpleDateFormat("MMM yyyy", Locale.getDefault())
        return items
            .groupBy { formatter.format(Date(it.dateTakenMs)) }
            .entries
            .take(16)
            .map { (label, group) ->
                val count = group.size
                val avgX = group.sumOf { it.worldX.toDouble() }.toFloat() / count
                val avgY = group.sumOf { it.worldY.toDouble() }.toFloat() / count
                val avgZ = group.sumOf { it.worldZ.toDouble() }.toFloat() / count
                SpatialCluster(
                    id = label,
                    label = label,
                    centerX = avgX,
                    centerY = avgY,
                    centerZ = avgZ,
                    itemCount = count
                )
            }
    }

    private fun computeWorldDimensions(aspect: Float, sizeScale: Float): Pair<Float, Float> {
        val areaTarget = BASE_PLANE_SPAN * BASE_PLANE_SPAN * sizeScale.coerceIn(0.6f, 1.5f)
        val w = sqrt(areaTarget * aspect).coerceIn(0.7f, 2.9f)
        val h = (w / aspect).coerceIn(0.6f, 2.8f)
        return w to h
    }

    private fun resolveCollision(
        x: Float,
        y: Float,
        z: Float,
        w: Float,
        h: Float,
        cellSize: Float,
        grid: HashMap<Long, MutableList<PlacedRect>>,
        rng: Random
    ): Triple<Float, Float, Float> {
        var cx = x
        var cy = y
        var cz = z
        val pad = 0.28f

        for (attempt in 0 until 8) {
            var collided = false
            val gx = kotlin.math.floor(cx / cellSize).toInt()
            val gy = kotlin.math.floor(cy / cellSize).toInt()
            val gz = kotlin.math.floor(cz / 2.2f).toInt()

            outer@ for (dx in -1..1) {
                for (dy in -1..1) {
                    for (dz in -1..1) {
                        val key = packCell(gx + dx, gy + dy, gz + dz)
                        val neighbors = grid[key] ?: continue
                        for (n in neighbors) {
                            val sameZBand = abs(cz - n.z) < 1.35f
                            if (!sameZBand) continue
                            val minDistX = (w + n.w) * 0.5f + pad
                            val minDistY = (h + n.h) * 0.5f + pad
                            if (abs(cx - n.x) < minDistX && abs(cy - n.y) < minDistY) {
                                collided = true
                                val angle = attempt * 1.1f + rng.nextFloat() * 0.6f
                                cx += cos(angle) * (minDistX * 0.68f)
                                cy += sin(angle) * (minDistY * 0.68f)
                                cz -= 0.45f
                                break@outer
                            }
                        }
                    }
                }
            }
            if (!collided) break
        }

        insertIntoGrid(PlacedRect(cx, cy, cz, w, h), cellSize, grid)
        return Triple(cx, cy, cz)
    }

    private fun insertIntoGrid(
        rect: PlacedRect,
        cellSize: Float,
        grid: HashMap<Long, MutableList<PlacedRect>>
    ) {
        val gx = kotlin.math.floor(rect.x / cellSize).toInt()
        val gy = kotlin.math.floor(rect.y / cellSize).toInt()
        val gz = kotlin.math.floor(rect.z / 2.2f).toInt()
        val key = packCell(gx, gy, gz)
        grid.getOrPut(key) { mutableListOf() }.add(rect)
    }

    private fun packCell(x: Int, y: Int, z: Int): Long {
        val lx = (x + 2048).toLong() and 0xFFFFL
        val ly = (y + 2048).toLong() and 0xFFFFL
        val lz = (z + 2048).toLong() and 0xFFFFL
        return (lx shl 32) or (ly shl 16) or lz
    }

    private fun deterministicHash(value: String): Long {
        var h = -3750763034362895579L
        for (ch in value) {
            h = h xor ch.code.toLong()
            h *= 1099511628211L
        }
        return h
    }

    private fun colorHue(argb: Int): Float {
        val r = ((argb ushr 16) and 0xFF) / 255f
        val g = ((argb ushr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC
        if (delta < 1e-5f) return 0f
        val rawHue = when (maxC) {
            r -> ((g - b) / delta) % 6f
            g -> (b - r) / delta + 2f
            else -> (r - g) / delta + 4f
        }
        val deg = rawHue * 60f
        return if (deg < 0f) deg + 360f else deg
    }

    private data class PlacedRect(
        val x: Float,
        val y: Float,
        val z: Float,
        val w: Float,
        val h: Float
    )
}
