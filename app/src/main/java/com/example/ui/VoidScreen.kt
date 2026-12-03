package com.example.ui

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CenterFocusWeak
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.SpatialMediaItem
import com.example.model.VoidSettings
import com.example.spatial.FocusPhase
import com.example.spatial.VoidGLSurfaceView
import com.example.ui.components.VoidGlassSurface
import com.example.ui.overlays.AlbumSelectorOverlay
import com.example.ui.overlays.CompactAccessibleBrowserOverlay
import com.example.ui.overlays.FocusedMemoryOverlay
import com.example.ui.overlays.MediaInfoOverlay
import com.example.ui.overlays.MultiSelectionDock
import com.example.ui.overlays.SearchOverlay
import com.example.ui.overlays.SettingsOverlay
import com.example.ui.theme.LocalVoidTokens
import com.example.ui.theme.VoidTheme
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.util.Locale

@Composable
fun VoidScreen(viewModel: VoidViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = uiState.settings
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current

    val folderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            viewModel.authorizeFolderTree(uri)
        }
    }

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.ingestPickedMedia(uris)
        }
    }

    fun shareItems(items: List<SpatialMediaItem>) {
        if (items.isEmpty()) return
        runCatching {
            if (items.size == 1) {
                val item = items.first()
                val shareUri = viewModel.discoveryManager.getShareableUri(item)
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = item.mimeType
                    putExtra(Intent.EXTRA_STREAM, shareUri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, "Share memory"))
            } else {
                val uris = ArrayList(items.map { viewModel.discoveryManager.getShareableUri(it) })
                val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = "*/*"
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, "Share memories"))
            }
        }.onFailure {
            Toast.makeText(context, "Unable to share selected item", Toast.LENGTH_SHORT).show()
        }
    }

    fun editItem(item: SpatialMediaItem) {
        runCatching {
            val uri = viewModel.discoveryManager.getShareableUri(item)
            val intent = Intent(Intent.ACTION_EDIT).apply {
                setDataAndType(uri, item.mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Edit memory"))
        }.onFailure {
            Toast.makeText(context, "No compatible photo editor found", Toast.LENGTH_SHORT).show()
        }
    }

    fun exportThemeJson() {
        val json = viewModel.exportCurrentThemeJson()
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_SUBJECT, "VOID Theme — ${settings.activeThemeName}")
            putExtra(Intent.EXTRA_TEXT, json)
        }
        context.startActivity(Intent.createChooser(intent, "Export VOID theme"))
    }

    LaunchedEffect(uiState.statusMessage) {
        if (uiState.statusMessage != null) {
            delay(2600L)
            viewModel.clearStatusMessage()
        }
    }

    VoidTheme(settings = settings) {
        val tokens = LocalVoidTokens.current

        val glSurfaceView = remember {
            VoidGLSurfaceView(
                context = context,
                camera = viewModel.camera,
                renderer = viewModel.renderer,
                getSettings = { viewModel.uiState.value.settings },
                onTapMemory = { hit ->
                    if (hit != null && viewModel.uiState.value.settings.hapticFeedback) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    viewModel.onTapMemory(hit)
                },
                onLongPressMemory = { hit ->
                    if (viewModel.uiState.value.settings.hapticFeedback) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    viewModel.onLongPressMemory(hit)
                }
            )
        }

        LaunchedEffect(settings, uiState.focusPhase) {
            glSurfaceView.updateRenderMode(settings, uiState.focusPhase == FocusPhase.FOCUSED)
        }

        DisposableEffect(lifecycleOwner, glSurfaceView) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> {
                        glSurfaceView.onResume()
                        viewModel.gyroController.start()
                    }
                    Lifecycle.Event.ON_PAUSE -> {
                        viewModel.gyroController.stop()
                        glSurfaceView.onPause()
                    }
                    Lifecycle.Event.ON_STOP -> {
                        viewModel.persistActiveCameraPosition()
                    }
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
                viewModel.gyroController.stop()
            }
        }

        if (uiState.selectedIds.isNotEmpty()) {
            BackHandler { viewModel.clearSelection() }
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(tokens.background)
        ) {
            val isExpandedWidth = maxWidth >= 600.dp

            // 1. Central OpenGL ES 3.0 Infinite Spatial Universe
            AndroidView(
                factory = { glSurfaceView },
                modifier = Modifier.fillMaxSize()
            )

            // 2. Empty state inside the Void when no local media has been authorized yet
            if (!uiState.isLoading && uiState.allItems.isEmpty() && !uiState.isSettingsOpen) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.empty_state_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = tokens.primaryContent,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = stringResource(R.string.empty_state_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.secondaryContent,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        VoidGlassSurface(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(CircleShape)
                                .clickable { folderLauncher.launch(null) }
                                .testTag("authorize_folder_button"),
                            shape = CircleShape
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.CreateNewFolder,
                                    contentDescription = null,
                                    tint = tokens.primaryContent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.action_authorize_folder),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.primaryContent
                                )
                            }
                        }

                        VoidGlassSurface(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(CircleShape)
                                .clickable {
                                    mediaPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                    )
                                }
                                .testTag("select_memories_button"),
                            shape = CircleShape
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.PhotoLibrary,
                                    contentDescription = null,
                                    tint = tokens.primaryContent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.action_select_memories),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.primaryContent
                                )
                            }
                        }
                    }
                }
            }

            // 3. Minimal Edge-to-Edge Chrome (Top Bar + Bottom Floating Album Label)
            val showChrome = uiState.focusPhase == FocusPhase.IDLE &&
                !uiState.isSettingsOpen &&
                !uiState.isCompactBrowserOpen

            AnimatedVisibility(
                visible = showChrome && uiState.isHudVisible && !uiState.isSearchOpen,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(settings.iconOpacity)
                ) {
                    // Top-left Search Icon (no container)
                    if (settings.showSearchIcon) {
                        IconButton(
                            onClick = { viewModel.setSearchOpen(true) },
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .testTag("top_search_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = stringResource(R.string.cd_search),
                                tint = tokens.primaryContent,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    // Top-center VOID orbital wordmark + tracked uppercase subtitle
                    if (settings.showBranding) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 10.dp, start = 56.dp, end = 56.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                val letterStyle = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Normal,
                                    letterSpacing = 0.sp
                                )
                                Text(
                                    text = "V",
                                    style = letterStyle,
                                    color = tokens.primaryContent
                                )
                                Box(contentAlignment = Alignment.Center) {
                                    Canvas(modifier = Modifier.size(20.dp)) {
                                        val pivot = Offset(size.width * 0.5f, size.height * 0.5f)
                                        rotate(degrees = -42f, pivot = pivot) {
                                            val ovalTopLeft = Offset(-13.dp.toPx(), 1.dp.toPx())
                                            val ovalSize = Size(46.dp.toPx(), 17.5.dp.toPx())
                                            val arcBrush = Brush.linearGradient(
                                                colors = listOf(
                                                    tokens.primaryContent.copy(alpha = 0.14f),
                                                    tokens.primaryContent.copy(alpha = 0.42f),
                                                    Color(0xFFF2F0FF).copy(alpha = 0.96f)
                                                ),
                                                start = Offset(ovalTopLeft.x, ovalTopLeft.y + ovalSize.height),
                                                end = Offset(ovalTopLeft.x + ovalSize.width, ovalTopLeft.y)
                                            )
                                            val haloBrush = Brush.linearGradient(
                                                colors = listOf(
                                                    Color.Transparent,
                                                    tokens.ambientGlow.copy(alpha = 0.34f)
                                                ),
                                                start = Offset(ovalTopLeft.x, ovalTopLeft.y + ovalSize.height),
                                                end = Offset(ovalTopLeft.x + ovalSize.width, ovalTopLeft.y)
                                            )
                                            drawOval(
                                                brush = haloBrush,
                                                topLeft = ovalTopLeft,
                                                size = ovalSize,
                                                style = Stroke(width = 3.2.dp.toPx())
                                            )
                                            drawOval(
                                                brush = arcBrush,
                                                topLeft = ovalTopLeft,
                                                size = ovalSize,
                                                style = Stroke(width = 1.15.dp.toPx())
                                            )
                                        }
                                    }
                                    Text(
                                        text = "O",
                                        style = letterStyle,
                                        color = tokens.primaryContent
                                    )
                                }
                                Text(
                                    text = "I",
                                    style = letterStyle,
                                    color = tokens.primaryContent
                                )
                                Text(
                                    text = "D",
                                    style = letterStyle,
                                    color = tokens.primaryContent
                                )
                            }
                            if (settings.showSignature && settings.creatorSignature.isNotBlank()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = settings.creatorSignature.uppercase(Locale.getDefault()),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Normal,
                                        letterSpacing = 3.1.sp
                                    ),
                                    color = tokens.secondaryContent.copy(alpha = 0.86f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    // Top-right Customization / Settings Icon (no container)
                    IconButton(
                        onClick = { viewModel.setSettingsOpen(true) },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .testTag("top_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = stringResource(R.string.cd_settings),
                            tint = tokens.primaryContent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // Always-accessible invisible corner trigger to reopen settings even if HUD is hidden
            if (showChrome && !uiState.isHudVisible) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(10.dp)
                        .size(48.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            viewModel.revealHud()
                            viewModel.setSettingsOpen(true)
                        }
                )
            }

            // Bottom floating region: Overview clusters, Multi-selection dock, Recenter, Smoked-glass Pill & 3-dash indicator
            if (showChrome) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(bottom = 8.dp, start = 16.dp, end = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (uiState.isIndexing) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                strokeWidth = 1.5.dp,
                                color = tokens.primaryContent,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = uiState.statusMessage ?: "Synchronizing…",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.secondaryContent
                            )
                        }
                    } else if (uiState.statusMessage != null) {
                        Text(
                            text = uiState.statusMessage!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.secondaryContent
                        )
                    }

                    // Spatial overview clusters when zoomed far out
                    AnimatedVisibility(
                        visible = uiState.isOverviewZoom && uiState.overviewClusters.isNotEmpty(),
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        Row(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            uiState.overviewClusters.forEach { cluster ->
                                VoidGlassSurface(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { viewModel.travelToCluster(cluster) },
                                    shape = CircleShape
                                ) {
                                    Text(
                                        text = "${cluster.label} · ${cluster.itemCount}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.primaryContent,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (uiState.selectedIds.isNotEmpty()) {
                        MultiSelectionDock(
                            selectedCount = uiState.selectedIds.size,
                            onFavoriteSelected = { viewModel.setSelectedFavorite(true) },
                            onShareSelected = {
                                val selected = uiState.allItems.filter { uiState.selectedIds.contains(it.id) }
                                shareItems(selected)
                            },
                            onDeleteSelected = {
                                val selected = uiState.allItems.filter { uiState.selectedIds.contains(it.id) }
                                viewModel.deleteItems(selected)
                            },
                            onClearSelection = { viewModel.clearSelection() }
                        )
                    } else if (uiState.isHudVisible) {
                        AnimatedVisibility(visible = uiState.showRecenter && uiState.allItems.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 44.dp)
                                    .clip(CircleShape)
                                    .background(tokens.glassSurface.copy(alpha = 0.62f))
                                    .border(0.6.dp, tokens.glassBorder, CircleShape)
                                    .clickable { viewModel.recenterCamera() }
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                                    .testTag("recenter_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CenterFocusWeak,
                                        contentDescription = stringResource(R.string.cd_recenter),
                                        tint = tokens.primaryContent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.action_recenter),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.primaryContent
                                    )
                                }
                            }
                        }

                        if (settings.showAlbumLabel && uiState.allItems.isNotEmpty()) {
                            val count = uiState.visibleAlbumItems.size
                            val formattedCount = remember(count) {
                                NumberFormat.getIntegerInstance(Locale.getDefault()).format(count)
                            }
                            val pillLabel = if (settings.showMediaCount) {
                                "${uiState.activeAlbum.name}  ·  $formattedCount"
                            } else {
                                uiState.activeAlbum.name
                            }
                            val pillFill = if (tokens.isLightEnvironment) {
                                Color(0xD9FFFFFF)
                            } else {
                                Color(0xC20D0E15)
                            }
                            val pillBorderBrush = Brush.linearGradient(
                                colors = listOf(
                                    tokens.primaryContent.copy(alpha = 0.52f),
                                    tokens.glassBorder.copy(alpha = 0.55f),
                                    tokens.primaryContent.copy(alpha = 0.14f)
                                ),
                                start = Offset(0f, 0f),
                                end = Offset(220f, 95f)
                            )

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.alpha(settings.iconOpacity)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .heightIn(min = 46.dp)
                                        .clip(CircleShape)
                                        .background(pillFill)
                                        .border(0.85.dp, pillBorderBrush, CircleShape)
                                        .clickable { viewModel.setAlbumSheetOpen(true) }
                                        .padding(horizontal = 18.dp, vertical = 11.dp)
                                        .testTag("bottom_album_selector"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Layers,
                                            contentDescription = null,
                                            tint = tokens.primaryContent.copy(alpha = 0.88f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = pillLabel,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Normal,
                                                letterSpacing = 0.25.sp
                                            ),
                                            color = tokens.primaryContent.copy(alpha = 0.92f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Icon(
                                            imageVector = Icons.Outlined.KeyboardArrowDown,
                                            contentDescription = "Choose universe",
                                            tint = tokens.secondaryContent.copy(alpha = 0.88f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }

                                // 3-dash universe indicator strip directly beneath pill
                                val activeDash = when (uiState.activeAlbum.id) {
                                    VoidSettings.ALBUM_FAVORITES_ID -> 0
                                    VoidSettings.ALBUM_ALL_ID -> 1
                                    else -> 2
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    for (slot in 0..2) {
                                        val isActive = slot == activeDash
                                        Box(
                                            modifier = Modifier
                                                .defaultMinSize(minWidth = 30.dp, minHeight = 28.dp)
                                                .clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null
                                                ) {
                                                    when (slot) {
                                                        0 -> {
                                                            val fav = uiState.albums.find { it.id == VoidSettings.ALBUM_FAVORITES_ID }
                                                            if (fav != null) viewModel.switchAlbum(fav.id)
                                                            else viewModel.setAlbumSheetOpen(true)
                                                        }
                                                        1 -> viewModel.switchAlbum(VoidSettings.ALBUM_ALL_ID)
                                                        2 -> {
                                                            val nextTarget = uiState.albums.find { it.id == VoidSettings.ALBUM_VIDEOS_ID }
                                                                ?: uiState.albums.firstOrNull { !it.isVirtual }
                                                            if (nextTarget != null) viewModel.switchAlbum(nextTarget.id)
                                                            else viewModel.setAlbumSheetOpen(true)
                                                        }
                                                    }
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(width = 20.dp, height = 2.5.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (isActive) tokens.primaryContent.copy(alpha = 0.92f)
                                                        else tokens.secondaryContent.copy(alpha = 0.34f)
                                                    )
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (settings.showGestureHints && uiState.allItems.isNotEmpty() && !uiState.showRecenter) {
                            Text(
                                text = "Drag to drift · Pinch to travel · Tap memory to enter",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.secondaryContent.copy(alpha = 0.45f),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            // 4. Spatial Search Overlay
            if (uiState.isSearchOpen) {
                SearchOverlay(
                    query = uiState.searchQuery,
                    results = uiState.searchResults,
                    onQueryChange = { viewModel.updateSearchQuery(it) },
                    onTravelToItem = { viewModel.travelToMemory(it) },
                    onFocusItem = { viewModel.openMemoryFocus(it) },
                    onDismiss = { viewModel.setSearchOpen(false) }
                )
            }

            // 5. Album Universe Selector Overlay
            if (uiState.isAlbumSheetOpen) {
                AlbumSelectorOverlay(
                    albums = uiState.albums,
                    activeAlbumId = uiState.activeAlbum.id,
                    onSelectAlbum = { viewModel.switchAlbum(it) },
                    onAuthorizeFolder = { folderLauncher.launch(null) },
                    onSelectMemories = {
                        mediaPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    },
                    onOpenCompactBrowser = { viewModel.setCompactBrowserOpen(true) },
                    onDismiss = { viewModel.setAlbumSheetOpen(false) }
                )
            }

            // 6. Accessible Compact Browser Overlay
            if (uiState.isCompactBrowserOpen) {
                CompactAccessibleBrowserOverlay(
                    items = uiState.visibleAlbumItems,
                    albumName = uiState.activeAlbum.name,
                    onSelectItem = { viewModel.openMemoryFocus(it) },
                    onDismiss = { viewModel.setCompactBrowserOpen(false) }
                )
            }

            // 7. Focused Memory Immersive Viewer (Stage 3 & 4)
            AnimatedVisibility(
                visible = uiState.focusPhase == FocusPhase.FOCUSED && uiState.focusedItem != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                uiState.focusedItem?.let { focused ->
                    FocusedMemoryOverlay(
                        item = focused,
                        onDismiss = { viewModel.dismissFocus() },
                        onSwipeRelative = { delta -> viewModel.navigateFocusedRelative(delta) },
                        onToggleFavorite = { viewModel.toggleFavorite(focused) },
                        onShare = { shareItems(listOf(focused)) },
                        onEdit = { editItem(focused) },
                        onOpenInfo = { viewModel.setInfoSheetOpen(true) },
                        onConfirmDelete = { viewModel.deleteItems(listOf(focused)) },
                        onJumpToAlbum = {
                            viewModel.dismissFocus()
                            viewModel.switchAlbum(focused.albumId)
                        }
                    )
                }
            }

            // 8. Media Information Floating Panel
            if (uiState.isInfoSheetOpen && uiState.focusedItem != null) {
                MediaInfoOverlay(
                    item = uiState.focusedItem!!,
                    exif = uiState.focusedExif,
                    onDismiss = { viewModel.setInfoSheetOpen(false) }
                )
            }

            // 9. Smoked Glass Settings & Live Customization Overlay
            if (uiState.isSettingsOpen) {
                SettingsOverlay(
                    settings = settings,
                    customThemes = uiState.customThemes,
                    folderSources = uiState.folderSources,
                    hasGyroSensor = viewModel.gyroController.hasSensor,
                    isExpandedWidth = isExpandedWidth,
                    onDismiss = { viewModel.setSettingsOpen(false) },
                    onUpdateSettings = { rearrange, block ->
                        viewModel.updateSettings(rearrange, block)
                    },
                    onApplyTheme = { viewModel.applyThemePreset(it) },
                    onSaveCustomTheme = { viewModel.saveCustomTheme(it) },
                    onRenameTheme = { id, name -> viewModel.renameCustomTheme(id, name) },
                    onDuplicateTheme = { viewModel.duplicateTheme(it) },
                    onDeleteTheme = { viewModel.deleteCustomTheme(it) },
                    onResetDefault = { viewModel.resetToDefaultTheme() },
                    onExportThemeJson = { exportThemeJson() },
                    onImportThemeJson = { raw ->
                        if (!viewModel.importThemeJson(raw)) {
                            Toast.makeText(context, "Invalid VOID theme JSON", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onAuthorizeFolder = { folderLauncher.launch(null) },
                    onSelectMemories = {
                        mediaPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    },
                    onRefreshCollection = { viewModel.refreshCollection() },
                    onToggleFolder = { uri, en -> viewModel.setFolderEnabled(uri, en) },
                    onRemoveFolder = { uri -> viewModel.removeFolderSource(uri) },
                    onClearCache = { viewModel.clearThumbnailCache() }
                )
            }
        }
    }
}
