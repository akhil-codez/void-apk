package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.model.FolderSource
import com.example.model.MediaType
import com.example.model.SpatialMediaItem
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "media_items")
data class MediaEntity(
    @PrimaryKey val id: String,
    val uriString: String,
    val displayName: String,
    val mimeType: String,
    val mediaType: String,
    val width: Int,
    val height: Int,
    val aspectRatio: Float,
    val orientationDeg: Int,
    val sizeBytes: Long,
    val dateTakenMs: Long,
    val durationMs: Long,
    val albumId: String,
    val albumName: String,
    val folderUri: String?,
    val dominantColorArgb: Int,
    val isFavorite: Boolean,
    val worldX: Float,
    val worldY: Float,
    val worldZ: Float,
    val worldWidth: Float,
    val worldHeight: Float,
    val rotationDegX: Float,
    val rotationDegY: Float,
    val rotationDegZ: Float,
    val depthLayer: Float,
    val phaseOffset: Float
) {
    fun toDomain(): SpatialMediaItem = SpatialMediaItem(
        id = id,
        uriString = uriString,
        displayName = displayName,
        mimeType = mimeType,
        mediaType = if (mediaType == MediaType.VIDEO.name) MediaType.VIDEO else MediaType.IMAGE,
        width = width,
        height = height,
        aspectRatio = aspectRatio,
        orientationDeg = orientationDeg,
        sizeBytes = sizeBytes,
        dateTakenMs = dateTakenMs,
        durationMs = durationMs,
        albumId = albumId,
        albumName = albumName,
        folderUri = folderUri,
        dominantColorArgb = dominantColorArgb,
        isFavorite = isFavorite,
        worldX = worldX,
        worldY = worldY,
        worldZ = worldZ,
        worldWidth = worldWidth,
        worldHeight = worldHeight,
        rotationDegX = rotationDegX,
        rotationDegY = rotationDegY,
        rotationDegZ = rotationDegZ,
        depthLayer = depthLayer,
        phaseOffset = phaseOffset
    )

    companion object {
        fun fromDomain(item: SpatialMediaItem): MediaEntity = MediaEntity(
            id = item.id,
            uriString = item.uriString,
            displayName = item.displayName,
            mimeType = item.mimeType,
            mediaType = item.mediaType.name,
            width = item.width,
            height = item.height,
            aspectRatio = item.aspectRatio,
            orientationDeg = item.orientationDeg,
            sizeBytes = item.sizeBytes,
            dateTakenMs = item.dateTakenMs,
            durationMs = item.durationMs,
            albumId = item.albumId,
            albumName = item.albumName,
            folderUri = item.folderUri,
            dominantColorArgb = item.dominantColorArgb,
            isFavorite = item.isFavorite,
            worldX = item.worldX,
            worldY = item.worldY,
            worldZ = item.worldZ,
            worldWidth = item.worldWidth,
            worldHeight = item.worldHeight,
            rotationDegX = item.rotationDegX,
            rotationDegY = item.rotationDegY,
            rotationDegZ = item.rotationDegZ,
            depthLayer = item.depthLayer,
            phaseOffset = item.phaseOffset
        )
    }
}

@Entity(tableName = "folder_sources")
data class FolderSourceEntity(
    @PrimaryKey val treeUri: String,
    val displayName: String,
    val isEnabled: Boolean = true,
    val itemCount: Int = 0
) {
    fun toDomain(): FolderSource = FolderSource(
        treeUri = treeUri,
        displayName = displayName,
        isEnabled = isEnabled,
        itemCount = itemCount
    )
}

@Entity(tableName = "album_camera_states")
data class AlbumCameraStateEntity(
    @PrimaryKey val albumId: String,
    val camX: Float,
    val camY: Float,
    val camZ: Float
)

@Dao
interface MediaDao {
    @Query("SELECT * FROM media_items ORDER BY dateTakenMs DESC")
    fun observeAllMedia(): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media_items ORDER BY dateTakenMs DESC")
    suspend fun getAllMediaSnapshot(): List<MediaEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<MediaEntity>)

    @Query("UPDATE media_items SET isFavorite = :isFavorite WHERE id = :id")
    suspend fun updateFavorite(id: String, isFavorite: Boolean)

    @Query("UPDATE media_items SET isFavorite = :isFavorite WHERE id IN (:ids)")
    suspend fun updateFavorites(ids: List<String>, isFavorite: Boolean)

    @Query("DELETE FROM media_items WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM media_items WHERE folderUri = :folderUri")
    suspend fun deleteByFolder(folderUri: String)

    @Query("SELECT * FROM folder_sources ORDER BY displayName ASC")
    fun observeFolderSources(): Flow<List<FolderSourceEntity>>

    @Query("SELECT * FROM folder_sources")
    suspend fun getFolderSourcesSnapshot(): List<FolderSourceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFolderSource(source: FolderSourceEntity)

    @Query("UPDATE folder_sources SET isEnabled = :enabled WHERE treeUri = :treeUri")
    suspend fun setFolderEnabled(treeUri: String, enabled: Boolean)

    @Query("DELETE FROM folder_sources WHERE treeUri = :treeUri")
    suspend fun deleteFolderSource(treeUri: String)

    @Query("SELECT * FROM album_camera_states WHERE albumId = :albumId LIMIT 1")
    suspend fun getCameraState(albumId: String): AlbumCameraStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveCameraState(state: AlbumCameraStateEntity)
}

@Database(
    entities = [MediaEntity::class, FolderSourceEntity::class, AlbumCameraStateEntity::class],
    version = 1,
    exportSchema = false
)
abstract class VoidDatabase : RoomDatabase() {
    abstract fun mediaDao(): MediaDao

    companion object {
        @Volatile
        private var INSTANCE: VoidDatabase? = null

        fun getInstance(context: Context): VoidDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VoidDatabase::class.java,
                    "void_universe.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
