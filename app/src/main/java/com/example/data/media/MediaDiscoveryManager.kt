package com.example.data.media

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.example.data.local.FolderSourceEntity
import com.example.data.local.MediaDao
import com.example.data.local.MediaEntity
import com.example.model.ExifMetadata
import com.example.model.MediaType
import com.example.model.SpatialMediaItem
import com.example.model.VoidSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.max

class MediaDiscoveryManager(
    private val context: Context,
    private val mediaDao: MediaDao
) {
    private val resolver: ContentResolver = context.contentResolver

    suspend fun ingestFolderTree(
        treeUri: Uri,
        settings: VoidSettings
    ): Int = withContext(Dispatchers.IO) {
        runCatching {
            resolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }.onFailure {
            runCatching {
                resolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
        val folderName = queryDisplayName(rootDocUri) ?: treeUri.lastPathSegment?.substringAfterLast(':') ?: "Folder"

        val existingMap = mediaDao.getAllMediaSnapshot().associateBy { it.id }
        val discovered = mutableListOf<SpatialMediaItem>()
        val visited = HashSet<String>()

        traverseTreeRecursive(
            treeUri = treeUri,
            parentDocId = rootDocId,
            albumName = folderName,
            depth = 0,
            visited = visited,
            existingMap = existingMap,
            out = discovered
        )

        val newOnly = discovered.filter { !existingMap.containsKey(it.id) }
        val existingDomain = existingMap.values.map { it.toDomain() }
        val placedNew = if (existingDomain.isEmpty()) {
            SpatialArrangementEngine.arrangeUniverse(newOnly, settings.arrangementMode, settings)
        } else {
            SpatialArrangementEngine.placeIncremental(existingDomain, newOnly, settings)
        }

        val mergedUpdates = discovered.mapNotNull { item ->
            val prev = existingMap[item.id]
            if (prev != null) {
                // Keep spatial coordinates & favorite status, refresh metadata
                prev.copy(
                    displayName = item.displayName,
                    sizeBytes = item.sizeBytes,
                    dateTakenMs = item.dateTakenMs,
                    albumName = item.albumName
                )
            } else {
                placedNew.find { it.id == item.id }?.let { MediaEntity.fromDomain(it) }
            }
        }

        if (mergedUpdates.isNotEmpty()) {
            mergedUpdates.chunked(250).forEach { batch ->
                mediaDao.upsertAll(batch)
            }
        }

        mediaDao.upsertFolderSource(
            FolderSourceEntity(
                treeUri = treeUri.toString(),
                displayName = folderName,
                isEnabled = true,
                itemCount = discovered.size
            )
        )
        discovered.size
    }

    suspend fun ingestPickedUris(
        uris: List<Uri>,
        settings: VoidSettings
    ): Int = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext 0
        val existingMap = mediaDao.getAllMediaSnapshot().associateBy { it.id }
        val existingDomain = existingMap.values.map { it.toDomain() }
        val newlyBuilt = mutableListOf<SpatialMediaItem>()

        val pickedDir = File(context.filesDir, "picked_memories").apply { mkdirs() }

        for (uri in uris) {
            val persisted = runCatching {
                resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                true
            }.getOrDefault(false)

            val mime = resolver.getType(uri) ?: "image/jpeg"
            if (!isSupportedMime(mime)) continue

            val displayName = queryDisplayName(uri) ?: "Memory_${System.currentTimeMillis()}"
            val effectiveUri = if (persisted) {
                uri
            } else {
                val hashName = sha1("${uri}_$displayName") + "." + extensionForMime(mime)
                val dest = File(pickedDir, hashName)
                if (!dest.exists()) {
                    runCatching {
                        resolver.openInputStream(uri)?.use { input ->
                            dest.outputStream().use { output -> input.copyTo(output) }
                        }
                    }
                }
                if (dest.exists()) Uri.fromFile(dest) else uri
            }

            val id = sha1(effectiveUri.toString())
            if (existingMap.containsKey(id)) continue

            val item = inspectMediaUri(
                id = id,
                uri = effectiveUri,
                displayName = displayName,
                mimeType = mime,
                sizeBytes = querySizeBytes(effectiveUri),
                lastModifiedMs = System.currentTimeMillis(),
                albumId = "picked_memories",
                albumName = "Selected Memories",
                folderUri = null
            )
            if (item != null) {
                newlyBuilt.add(item)
            }
        }

        if (newlyBuilt.isNotEmpty()) {
            val placed = SpatialArrangementEngine.placeIncremental(existingDomain, newlyBuilt, settings)
            mediaDao.upsertAll(placed.map { MediaEntity.fromDomain(it) })
        }
        newlyBuilt.size
    }

    suspend fun refreshFolderSources(settings: VoidSettings) = withContext(Dispatchers.IO) {
        val sources = mediaDao.getFolderSourcesSnapshot().filter { it.isEnabled }
        for (source in sources) {
            runCatching {
                ingestFolderTree(Uri.parse(source.treeUri), settings)
            }
        }
    }

    suspend fun removeFolderSource(treeUri: String) = withContext(Dispatchers.IO) {
        mediaDao.deleteByFolder(treeUri)
        mediaDao.deleteFolderSource(treeUri)
    }

    suspend fun rearrangeAll(settings: VoidSettings) = withContext(Dispatchers.IO) {
        val all = mediaDao.getAllMediaSnapshot().map { it.toDomain() }
        if (all.isEmpty()) return@withContext
        val arranged = SpatialArrangementEngine.arrangeUniverse(all, settings.arrangementMode, settings)
        arranged.chunked(250).forEach { batch ->
            mediaDao.upsertAll(batch.map { MediaEntity.fromDomain(it) })
        }
    }

    suspend fun deleteMediaItems(items: List<SpatialMediaItem>): Int = withContext(Dispatchers.IO) {
        val deletedIds = mutableListOf<String>()
        for (item in items) {
            val uri = Uri.parse(item.uriString)
            val removedFromStorage = when (uri.scheme) {
                "file" -> {
                    val f = uri.path?.let { File(it) }
                    f == null || !f.exists() || f.delete()
                }
                "content" -> {
                    if (DocumentsContract.isDocumentUri(context, uri)) {
                        runCatching { DocumentsContract.deleteDocument(resolver, uri) }.getOrDefault(false)
                    } else {
                        // Photo-picker or read-only URI: remove from VOID index
                        true
                    }
                }
                else -> true
            }
            if (removedFromStorage || !uriExists(uri)) {
                deletedIds.add(item.id)
            }
        }
        if (deletedIds.isNotEmpty()) {
            mediaDao.deleteByIds(deletedIds)
        }
        deletedIds.size
    }

    suspend fun loadExifMetadata(item: SpatialMediaItem): ExifMetadata = withContext(Dispatchers.IO) {
        if (item.mediaType != MediaType.IMAGE) return@withContext ExifMetadata()
        val uri = Uri.parse(item.uriString)
        runCatching {
            openStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                val make = exif.getAttribute(ExifInterface.TAG_MAKE)?.trim()?.takeIf { it.isNotEmpty() }
                val model = exif.getAttribute(ExifInterface.TAG_MODEL)?.trim()?.takeIf { it.isNotEmpty() }
                val aperture = exif.getAttribute(ExifInterface.TAG_F_NUMBER)?.let { "f/$it" }
                val shutter = exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME)?.toDoubleOrNull()?.let { sec ->
                    if (sec >= 1.0) String.format(Locale.US, "%.1fs", sec)
                    else "1/${max(1, Math.round(1.0 / sec))}s"
                }
                val iso = exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)?.let { "ISO $it" }
                val focal = exif.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, -1.0)
                    .takeIf { it > 0.0 }
                    ?.let { String.format(Locale.US, "%.0f mm", it) }

                ExifMetadata(
                    cameraMake = make,
                    cameraModel = model,
                    aperture = aperture,
                    shutterSpeed = shutter,
                    iso = iso,
                    focalLength = focal
                )
            }
        }.getOrNull() ?: ExifMetadata()
    }

    fun getShareableUri(item: SpatialMediaItem): Uri {
        val uri = Uri.parse(item.uriString)
        return if (uri.scheme == "file" && uri.path != null) {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                File(uri.path!!)
            )
        } else {
            uri
        }
    }

    private fun traverseTreeRecursive(
        treeUri: Uri,
        parentDocId: String,
        albumName: String,
        depth: Int,
        visited: MutableSet<String>,
        existingMap: Map<String, MediaEntity>,
        out: MutableList<SpatialMediaItem>
    ) {
        if (depth > 6 || out.size >= 12000 || !visited.add(parentDocId)) return
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )

        runCatching {
            resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val modCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                while (cursor.moveToNext() && out.size < 12000) {
                    val docId = if (idCol >= 0) cursor.getString(idCol) else continue
                    val name = if (nameCol >= 0) cursor.getString(nameCol) ?: "Memory" else "Memory"
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol) ?: "" else ""
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                    val modified = if (modCol >= 0) cursor.getLong(modCol) else System.currentTimeMillis()

                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        if (!name.startsWith(".")) {
                            traverseTreeRecursive(
                                treeUri = treeUri,
                                parentDocId = docId,
                                albumName = name,
                                depth = depth + 1,
                                visited = visited,
                                existingMap = existingMap,
                                out = out
                            )
                        }
                    } else {
                        val effectiveMime = resolveEffectiveMime(mime, name)
                        if (effectiveMime != null) {
                            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                            val itemId = sha1(docUri.toString())
                            val cached = existingMap[itemId]
                            if (cached != null) {
                                out.add(cached.toDomain())
                            } else {
                                inspectMediaUri(
                                    id = itemId,
                                    uri = docUri,
                                    displayName = name,
                                    mimeType = effectiveMime,
                                    sizeBytes = size,
                                    lastModifiedMs = modified,
                                    albumId = "album_${sha1(albumName).take(8)}",
                                    albumName = albumName,
                                    folderUri = treeUri.toString()
                                )?.let { out.add(it) }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun inspectMediaUri(
        id: String,
        uri: Uri,
        displayName: String,
        mimeType: String,
        sizeBytes: Long,
        lastModifiedMs: Long,
        albumId: String,
        albumName: String,
        folderUri: String?
    ): SpatialMediaItem? {
        val isVideo = mimeType.startsWith("video/")
        var width = 1080
        var height = 1080
        var orientationDeg = 0
        var dateTakenMs = lastModifiedMs
        var durationMs = 0L
        var dominantColor = 0xFF1F2430.toInt()

        if (isVideo) {
            val retriever = MediaMetadataRetriever()
            runCatching {
                if (uri.scheme == "file" && uri.path != null) {
                    retriever.setDataSource(uri.path)
                } else {
                    retriever.setDataSource(context, uri)
                }
                val vw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 1280
                val vh = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 720
                val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                if (rot == 90 || rot == 270) {
                    width = vh
                    height = vw
                } else {
                    width = vw
                    height = vh
                }
                retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { frame ->
                    dominantColor = extractDominantColor(frame)
                    frame.recycle()
                }
            }
            runCatching { retriever.release() }
        } else {
            runCatching {
                openStream(uri)?.use { stream ->
                    val exif = ExifInterface(stream)
                    orientationDeg = when (exif.getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> 90
                        ExifInterface.ORIENTATION_ROTATE_180 -> 180
                        ExifInterface.ORIENTATION_ROTATE_270 -> 270
                        else -> 0
                    }
                    exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)?.let { dateStr ->
                        parseExifDate(dateStr)?.let { dateTakenMs = it }
                    }
                }
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            runCatching {
                openStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                }
            }
            if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                if (orientationDeg == 90 || orientationDeg == 270) {
                    width = bounds.outHeight
                    height = bounds.outWidth
                } else {
                    width = bounds.outWidth
                    height = bounds.outHeight
                }
            }
            // Sample tiny bitmap for dominant color
            runCatching {
                val sampleOpts = BitmapFactory.Options().apply {
                    inSampleSize = max(1, max(width, height) / 32)
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                openStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, sampleOpts)?.let { bmp ->
                        dominantColor = extractDominantColor(bmp)
                        bmp.recycle()
                    }
                }
            }
        }

        val safeW = max(1, width)
        val safeH = max(1, height)
        val aspect = safeW.toFloat() / safeH.toFloat()

        return SpatialMediaItem(
            id = id,
            uriString = uri.toString(),
            displayName = displayName,
            mimeType = mimeType,
            mediaType = if (isVideo) MediaType.VIDEO else MediaType.IMAGE,
            width = safeW,
            height = safeH,
            aspectRatio = aspect,
            orientationDeg = orientationDeg,
            sizeBytes = sizeBytes,
            dateTakenMs = if (dateTakenMs > 0L) dateTakenMs else System.currentTimeMillis(),
            durationMs = durationMs,
            albumId = albumId,
            albumName = albumName,
            folderUri = folderUri,
            dominantColorArgb = dominantColor,
            isFavorite = false,
            worldX = 0f,
            worldY = 0f,
            worldZ = -5f,
            worldWidth = 1.6f,
            worldHeight = 1.6f / aspect,
            rotationDegX = 0f,
            rotationDegY = 0f,
            rotationDegZ = 0f,
            depthLayer = 0.2f,
            phaseOffset = 0f
        )
    }

    private fun extractDominantColor(bitmap: Bitmap): Int {
        val scaled = Bitmap.createScaledBitmap(bitmap, 8, 8, true)
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var count = 0
        for (y in 0 until scaled.height) {
            for (x in 0 until scaled.width) {
                val px = scaled.getPixel(x, y)
                rSum += Color.red(px)
                gSum += Color.green(px)
                bSum += Color.blue(px)
                count++
            }
        }
        if (scaled != bitmap) scaled.recycle()
        if (count == 0) return 0xFF1F2430.toInt()
        return Color.rgb((rSum / count).toInt(), (gSum / count).toInt(), (bSum / count).toInt())
    }

    private fun openStream(uri: Uri) =
        if (uri.scheme == "file" && uri.path != null) File(uri.path!!).inputStream()
        else resolver.openInputStream(uri)

    private fun uriExists(uri: Uri): Boolean = runCatching {
        if (uri.scheme == "file" && uri.path != null) File(uri.path!!).exists()
        else openStream(uri)?.use { true } ?: false
    }.getOrDefault(false)

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    private fun querySizeBytes(uri: Uri): Long = runCatching {
        if (uri.scheme == "file" && uri.path != null) return@runCatching File(uri.path!!).length()
        resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getLong(0) else 0L
        } ?: 0L
    }.getOrDefault(0L)

    private fun parseExifDate(value: String): Long? = runCatching {
        SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).parse(value)?.time
    }.getOrNull()

    private fun isSupportedMime(mime: String): Boolean =
        mime.startsWith("image/") || mime.startsWith("video/")

    private fun resolveEffectiveMime(mime: String, displayName: String): String? {
        if (isSupportedMime(mime)) return mime
        val ext = displayName.substringAfterLast('.', "").lowercase(Locale.US)
        return when (ext) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "heic", "heif" -> "image/heic"
            "gif" -> "image/gif"
            "bmp" -> "image/bmp"
            "mp4", "m4v" -> "video/mp4"
            "mov" -> "video/quicktime"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "3gp" -> "video/3gpp"
            else -> null
        }
    }

    private fun extensionForMime(mime: String): String = when {
        mime.contains("png") -> "png"
        mime.contains("webp") -> "webp"
        mime.contains("mp4") -> "mp4"
        mime.contains("webm") -> "webm"
        else -> "jpg"
    }

    private fun sha1(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-1").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
