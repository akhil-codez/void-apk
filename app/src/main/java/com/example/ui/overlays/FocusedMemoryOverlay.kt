package com.example.ui.overlays

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.model.MediaType
import com.example.model.SpatialMediaItem
import com.example.ui.components.VoidGlassSurface
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.LocalVoidTokens
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun FocusedMemoryOverlay(
    item: SpatialMediaItem,
    onDismiss: () -> Unit,
    onSwipeRelative: (Int) -> Unit,
    onToggleFavorite: () -> Unit,
    onShare: () -> Unit,
    onEdit: () -> Unit,
    onOpenInfo: () -> Unit,
    onConfirmDelete: () -> Unit,
    onJumpToAlbum: () -> Unit
) {
    val tokens = LocalVoidTokens.current
    var controlsVisible by remember { mutableStateOf(true) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }

    BackHandler {
        onDismiss()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background.copy(alpha = 0.94f))
    ) {
        if (item.mediaType == MediaType.VIDEO) {
            FocusedVideoSurface(
                item = item,
                controlsVisible = controlsVisible,
                onToggleControls = { controlsVisible = !controlsVisible },
                onDismiss = onDismiss
            )
        } else {
            FocusedPhotoSurface(
                item = item,
                onTap = { controlsVisible = !controlsVisible },
                onSwipeRelative = onSwipeRelative,
                onDismiss = onDismiss
            )
        }

        // Top contextual bar
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("focused_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.cd_close),
                        tint = tokens.primaryContent
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                ) {
                    Text(
                        text = item.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        color = tokens.primaryContent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = item.albumName,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.secondaryContent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box {
                    IconButton(
                        onClick = { showMoreMenu = true },
                        modifier = Modifier.testTag("focused_more_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MoreVert,
                            contentDescription = stringResource(R.string.cd_more_options),
                            tint = tokens.primaryContent
                        )
                    }
                    DropdownMenu(
                        expanded = showMoreMenu,
                        onDismissRequest = { showMoreMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Jump to ${item.albumName}") },
                            onClick = {
                                showMoreMenu = false
                                onJumpToAlbum()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Previous memory") },
                            onClick = {
                                showMoreMenu = false
                                onSwipeRelative(-1)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Next memory") },
                            onClick = {
                                showMoreMenu = false
                                onSwipeRelative(1)
                            }
                        )
                    }
                }
            }
        }

        // Bottom minimal floating action dock
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 18.dp)
        ) {
            VoidGlassSurface(shape = CircleShape) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.testTag("focused_favorite_button")
                    ) {
                        Icon(
                            imageVector = if (item.isFavorite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = stringResource(R.string.cd_favorite),
                            tint = if (item.isFavorite) Color(0xFFF472B6) else tokens.primaryContent
                        )
                    }
                    IconButton(
                        onClick = onShare,
                        modifier = Modifier.testTag("focused_share_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = stringResource(R.string.cd_share),
                            tint = tokens.primaryContent
                        )
                    }
                    if (item.mediaType == MediaType.IMAGE) {
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier.testTag("focused_edit_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = stringResource(R.string.cd_edit),
                                tint = tokens.primaryContent
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenInfo,
                        modifier = Modifier.testTag("focused_info_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = stringResource(R.string.cd_info),
                            tint = tokens.primaryContent
                        )
                    }
                    IconButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.testTag("focused_delete_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete),
                            tint = tokens.primaryContent
                        )
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Remove memory?") },
            text = { Text("\"${item.displayName}\" will be removed from this device or collection.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onConfirmDelete()
                    }
                ) {
                    Text("Delete", color = Color(0xFFEF4444))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun FocusedPhotoSurface(
    item: SpatialMediaItem,
    onTap: () -> Unit,
    onSwipeRelative: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var scale by remember(item.id) { mutableFloatStateOf(1f) }
    var panX by remember(item.id) { mutableFloatStateOf(0f) }
    var panY by remember(item.id) { mutableFloatStateOf(0f) }
    var dismissOffsetY by remember(item.id) { mutableFloatStateOf(0f) }
    var swipeAccumX by remember(item.id) { mutableFloatStateOf(0f) }

    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        val nextScale = (scale * zoomChange).coerceIn(1f, 5f)
        scale = nextScale
        if (nextScale > 1.02f) {
            panX += panChange.x
            panY += panChange.y
        } else {
            panX = 0f
            panY = 0f
        }
    }

    val swipeModifier = if (scale <= 1.04f) {
        Modifier.pointerInput(item.id) {
            detectDragGestures(
                onDragEnd = {
                    if (dismissOffsetY > 180f) {
                        onDismiss()
                    } else if (abs(swipeAccumX) > 150f) {
                        onSwipeRelative(if (swipeAccumX < 0f) 1 else -1)
                    }
                    dismissOffsetY = 0f
                    swipeAccumX = 0f
                },
                onDragCancel = {
                    dismissOffsetY = 0f
                    swipeAccumX = 0f
                }
            ) { change, dragAmount ->
                change.consume()
                if (abs(dragAmount.y) >= abs(dragAmount.x)) {
                    if (dragAmount.y > 0f || dismissOffsetY > 0f) {
                        dismissOffsetY = (dismissOffsetY + dragAmount.y).coerceAtLeast(0f)
                    }
                } else {
                    swipeAccumX += dragAmount.x
                }
            }
        }
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(item.id) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = {
                        if (scale > 1.15f) {
                            scale = 1f
                            panX = 0f
                            panY = 0f
                        } else {
                            scale = 2.6f
                        }
                    }
                )
            }
            .then(swipeModifier)
            .transformable(state = transformState),
        contentAlignment = Alignment.Center
    ) {
        val alphaFade = (1f - (dismissOffsetY / 520f)).coerceIn(0.35f, 1f)
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(Uri.parse(item.uriString))
                .crossfade(true)
                .build(),
            contentDescription = item.displayName,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .offset { IntOffset(0, dismissOffsetY.roundToInt()) }
                .alpha(alphaFade)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = panX
                    translationY = panY
                }
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun FocusedVideoSurface(
    item: SpatialMediaItem,
    controlsVisible: Boolean,
    onToggleControls: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val tokens = LocalVoidTokens.current

    val exoPlayer = remember(item.uriString) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.parse(item.uriString)))
            repeatMode = Player.REPEAT_MODE_ONE
            prepare()
            playWhenReady = true
        }
    }

    var isPlaying by remember { mutableStateOf(true) }
    var isMuted by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(item.durationMs.coerceAtLeast(1L)) }
    var dismissOffsetY by remember { mutableFloatStateOf(0f) }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (exoPlayer.duration > 0L) durationMs = exoPlayer.duration
            }
        }
        exoPlayer.addListener(listener)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                exoPlayer.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(exoPlayer, isPlaying) {
        while (true) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            if (exoPlayer.duration > 0L) durationMs = exoPlayer.duration
            delay(200L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(item.id) {
                detectTapGestures(onTap = { onToggleControls() })
            }
            .pointerInput(item.id) {
                detectDragGestures(
                    onDragEnd = {
                        if (dismissOffsetY > 180f) onDismiss()
                        dismissOffsetY = 0f
                    },
                    onDragCancel = { dismissOffsetY = 0f }
                ) { change, drag ->
                    change.consume()
                    if (drag.y > 0f || dismissOffsetY > 0f) {
                        dismissOffsetY = (dismissOffsetY + drag.y).coerceAtLeast(0f)
                    }
                }
            }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    player = exoPlayer
                }
            },
            update = { view ->
                if (view.player != exoPlayer) view.player = exoPlayer
            },
            modifier = Modifier
                .fillMaxSize()
                .offset { IntOffset(0, dismissOffsetY.roundToInt()) }
        )

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 84.dp)
        ) {
            VoidGlassSurface(shape = RoundedCornerShape(16.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            },
                            modifier = Modifier.testTag("video_play_pause_button")
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                contentDescription = stringResource(R.string.cd_play_pause),
                                tint = tokens.primaryContent
                            )
                        }
                        Text(
                            text = "${formatDurationMs(positionMs)} / ${formatDurationMs(durationMs)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.secondaryContent
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        IconButton(
                            onClick = {
                                isMuted = !isMuted
                                exoPlayer.volume = if (isMuted) 0f else 1f
                            }
                        ) {
                            Icon(
                                imageVector = if (isMuted) Icons.Outlined.VolumeOff else Icons.Outlined.VolumeUp,
                                contentDescription = if (isMuted) "Unmute" else "Mute",
                                tint = tokens.primaryContent
                            )
                        }
                    }
                    Slider(
                        value = positionMs.toFloat().coerceIn(0f, durationMs.toFloat()),
                        onValueChange = { exoPlayer.seekTo(it.toLong()) },
                        valueRange = 0f..durationMs.toFloat().coerceAtLeast(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = tokens.primaryContent,
                            activeTrackColor = tokens.primaryContent.copy(alpha = 0.8f),
                            inactiveTrackColor = tokens.primaryContent.copy(alpha = 0.18f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                    )
                }
            }
        }
    }
}
