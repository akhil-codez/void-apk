package com.example.ui.overlays

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.model.AlbumUniverse
import com.example.model.ExifMetadata
import com.example.model.MediaType
import com.example.model.SpatialMediaItem
import com.example.ui.components.VoidGlassSurface
import com.example.ui.components.formatBytes
import com.example.ui.components.formatDateTime
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.LocalVoidTokens

@Composable
fun SearchOverlay(
    query: String,
    results: List<SpatialMediaItem>,
    onQueryChange: (String) -> Unit,
    onTravelToItem: (SpatialMediaItem) -> Unit,
    onFocusItem: (SpatialMediaItem) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalVoidTokens.current
    val context = LocalContext.current
    val focusRequester = remember { FocusRequester() }

    BackHandler { onDismiss() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        VoidGlassSurface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .align(Alignment.CenterHorizontally),
            shape = CircleShape
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = tokens.secondaryContent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = stringResource(R.string.search_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.secondaryContent.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = tokens.primaryContent),
                        cursorBrush = SolidColor(tokens.primaryContent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                            .testTag("search_input")
                    )
                }
                if (query.isNotEmpty()) {
                    Text(
                        text = "${results.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.secondaryContent,
                        modifier = Modifier.padding(end = 4.dp)
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("search_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.cd_close),
                        tint = tokens.primaryContent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (query.isNotBlank() && results.isNotEmpty()) {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(horizontal = 2.dp)
            ) {
                items(results.take(40), key = { it.id }) { item ->
                    VoidGlassSurface(
                        modifier = Modifier
                            .width(118.dp)
                            .clickable { onTravelToItem(item) },
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(modifier = Modifier.padding(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(78.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable { onFocusItem(item) }
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(Uri.parse(item.uriString))
                                        .size(220)
                                        .build(),
                                    contentDescription = item.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (item.mediaType == MediaType.VIDEO) {
                                    Icon(
                                        imageVector = Icons.Outlined.PlayArrow,
                                        contentDescription = null,
                                        tint = tokens.primaryContent,
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(4.dp)
                                            .size(16.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(5.dp))
                            Text(
                                text = item.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.primaryContent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Travel · ${item.albumName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.secondaryContent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AlbumSelectorOverlay(
    albums: List<AlbumUniverse>,
    activeAlbumId: String,
    onSelectAlbum: (String) -> Unit,
    onAuthorizeFolder: () -> Unit,
    onSelectMemories: () -> Unit,
    onOpenCompactBrowser: () -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalVoidTokens.current
    BackHandler { onDismiss() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(onClick = onDismiss)
    ) {
        VoidGlassSurface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .fillMaxHeight(0.55f)
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .navigationBarsPadding()
                .clickable(enabled = false) {},
            shape = RoundedCornerShape(22.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "UNIVERSES",
                        style = MaterialTheme.typography.titleSmall,
                        color = tokens.primaryContent,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onOpenCompactBrowser,
                        modifier = Modifier.testTag("open_compact_browser_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.GridView,
                            contentDescription = "Accessible compact browser",
                            tint = tokens.primaryContent,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.cd_close),
                            tint = tokens.primaryContent,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MiniSourcePill("Add Folder", Icons.Outlined.CreateNewFolder, onAuthorizeFolder)
                    MiniSourcePill("Pick Media", Icons.Outlined.PhotoLibrary, onSelectMemories)
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(albums, key = { it.id }) { album ->
                        val active = album.id == activeAlbumId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (active) tokens.primaryContent.copy(alpha = 0.14f)
                                    else tokens.primaryContent.copy(alpha = 0.03f)
                                )
                                .border(
                                    0.7.dp,
                                    if (active) tokens.primaryContent.copy(alpha = 0.45f) else tokens.glassBorder.copy(alpha = 0.5f),
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onSelectAlbum(album.id) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = album.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.primaryContent,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${album.count}",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.secondaryContent
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CompactAccessibleBrowserOverlay(
    items: List<SpatialMediaItem>,
    albumName: String,
    onSelectItem: (SpatialMediaItem) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalVoidTokens.current
    val context = LocalContext.current
    BackHandler { onDismiss() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background.copy(alpha = 0.92f))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(albumName, style = MaterialTheme.typography.titleMedium, color = tokens.primaryContent)
                    Text("Accessible compact index · ${items.size} items", style = MaterialTheme.typography.labelSmall, color = tokens.secondaryContent)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.cd_close), tint = tokens.primaryContent)
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 104.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(items, key = { it.id }) { item ->
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .border(0.6.dp, tokens.glassBorder, RoundedCornerShape(10.dp))
                            .clickable { onSelectItem(item) }
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(Uri.parse(item.uriString))
                                .size(240)
                                .build(),
                            contentDescription = "${item.displayName}, ${item.albumName}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (item.mediaType == MediaType.VIDEO) {
                            Text(
                                text = formatDurationMs(item.durationMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.primaryContent,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(4.dp)
                                    .background(tokens.background.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MediaInfoOverlay(
    item: SpatialMediaItem,
    exif: ExifMetadata?,
    onDismiss: () -> Unit
) {
    val tokens = LocalVoidTokens.current
    BackHandler { onDismiss() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(onClick = onDismiss)
    ) {
        VoidGlassSurface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .padding(16.dp)
                .navigationBarsPadding()
                .clickable(enabled = false) {},
            shape = RoundedCornerShape(22.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "MEMORY DETAILS",
                        style = MaterialTheme.typography.titleSmall,
                        color = tokens.primaryContent,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.cd_close),
                            tint = tokens.primaryContent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                InfoLine("Filename", item.displayName)
                InfoLine("Captured", formatDateTime(item.dateTakenMs))
                InfoLine("Dimensions", "${item.width} × ${item.height}")
                InfoLine("Size", formatBytes(item.sizeBytes))
                InfoLine("Format", item.mimeType)
                InfoLine("Universe", item.albumName)
                if (item.mediaType == MediaType.VIDEO && item.durationMs > 0L) {
                    InfoLine("Duration", formatDurationMs(item.durationMs))
                }
                if (exif != null) {
                    val camera = listOfNotNull(exif.cameraMake, exif.cameraModel).joinToString(" ").trim()
                    if (camera.isNotEmpty()) InfoLine("Camera", camera)
                    val exposure = listOfNotNull(exif.focalLength, exif.aperture, exif.shutterSpeed, exif.iso)
                        .joinToString(" · ")
                    if (exposure.isNotEmpty()) InfoLine("Optics", exposure)
                }
            }
        }
    }
}

@Composable
fun MultiSelectionDock(
    selectedCount: Int,
    onFavoriteSelected: () -> Unit,
    onShareSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    onClearSelection: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalVoidTokens.current
    VoidGlassSurface(modifier = modifier, shape = CircleShape) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "$selectedCount selected",
                style = MaterialTheme.typography.labelMedium,
                color = tokens.primaryContent,
                modifier = Modifier.padding(end = 6.dp)
            )
            IconButton(onClick = onFavoriteSelected) {
                Icon(Icons.Outlined.Favorite, contentDescription = "Favorite selected", tint = tokens.primaryContent)
            }
            IconButton(onClick = onShareSelected) {
                Icon(Icons.Outlined.Share, contentDescription = "Share selected", tint = tokens.primaryContent)
            }
            IconButton(onClick = onDeleteSelected) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete selected", tint = tokens.primaryContent)
            }
            IconButton(onClick = onClearSelection) {
                Icon(Icons.Outlined.Close, contentDescription = "Clear selection", tint = tokens.secondaryContent)
            }
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    val tokens = LocalVoidTokens.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tokens.secondaryContent
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = tokens.primaryContent,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MiniSourcePill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    val tokens = LocalVoidTokens.current
    Row(
        modifier = Modifier
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(tokens.primaryContent.copy(alpha = 0.08f))
            .border(0.7.dp, tokens.glassBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tokens.primaryContent, modifier = Modifier.size(16.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = tokens.primaryContent)
    }
}
