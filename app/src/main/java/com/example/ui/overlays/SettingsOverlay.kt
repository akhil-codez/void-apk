package com.example.ui.overlays

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ArrangementMode
import com.example.model.BuiltInVoidThemes
import com.example.model.FolderSource
import com.example.model.FrameMaterial
import com.example.model.QualityPreset
import com.example.model.TypographyStyle
import com.example.model.VoidSettings
import com.example.model.VoidThemePreset
import com.example.ui.components.VoidCollapsibleSection
import com.example.ui.components.VoidColorSwatchesRow
import com.example.ui.components.VoidGlassSurface
import com.example.ui.components.VoidSegmentedOptions
import com.example.ui.components.VoidSliderRow
import com.example.ui.components.VoidToggleRow
import com.example.ui.theme.LocalVoidTokens
import kotlin.math.roundToInt

@Composable
fun SettingsOverlay(
    settings: VoidSettings,
    customThemes: List<VoidThemePreset>,
    folderSources: List<FolderSource>,
    hasGyroSensor: Boolean,
    isExpandedWidth: Boolean,
    onDismiss: () -> Unit,
    onUpdateSettings: (Boolean, (VoidSettings) -> VoidSettings) -> Unit,
    onApplyTheme: (VoidThemePreset) -> Unit,
    onSaveCustomTheme: (String) -> Unit,
    onRenameTheme: (String, String) -> Unit,
    onDuplicateTheme: (VoidThemePreset) -> Unit,
    onDeleteTheme: (String) -> Unit,
    onResetDefault: () -> Unit,
    onExportThemeJson: () -> Unit,
    onImportThemeJson: (String) -> Unit,
    onAuthorizeFolder: () -> Unit,
    onSelectMemories: () -> Unit,
    onRefreshCollection: () -> Unit,
    onToggleFolder: (String, Boolean) -> Unit,
    onRemoveFolder: (String) -> Unit,
    onClearCache: () -> Unit
) {
    val tokens = LocalVoidTokens.current
    var expandedThemes by remember { mutableStateOf(true) }
    var expandedUniverse by remember { mutableStateOf(false) }
    var expandedSpatial by remember { mutableStateOf(false) }
    var expandedMotion by remember { mutableStateOf(false) }
    var expandedMaterials by remember { mutableStateOf(false) }
    var expandedInterface by remember { mutableStateOf(false) }
    var expandedSources by remember { mutableStateOf(false) }
    var expandedPerformance by remember { mutableStateOf(false) }

    var showSaveThemeDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<VoidThemePreset?>(null) }
    var showImportDialog by remember { mutableStateOf(false) }

    BackHandler { onDismiss() }

    Box(modifier = Modifier.fillMaxSize()) {
        // Transparent top/side area lets the user inspect live spatial preview changes immediately
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(onClick = onDismiss)
        )

        val panelModifier = if (isExpandedWidth) {
            Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .widthIn(max = 420.dp)
                .padding(16.dp)
                .navigationBarsPadding()
        } else {
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.68f)
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .navigationBarsPadding()
        }

        VoidGlassSurface(
            modifier = panelModifier.clickable(enabled = false) {},
            shape = RoundedCornerShape(24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "VOID ENVIRONMENT",
                            style = MaterialTheme.typography.titleSmall,
                            color = tokens.primaryContent
                        )
                        Text(
                            text = settings.activeThemeName,
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.secondaryContent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("settings_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.cd_close),
                            tint = tokens.primaryContent
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 1. Themes
                    VoidCollapsibleSection(
                        title = "Themes",
                        subtitle = settings.activeThemeName,
                        expanded = expandedThemes,
                        onToggle = { expandedThemes = !expandedThemes },
                        testTag = "section_themes"
                    ) {
                        val allPresets = BuiltInVoidThemes.all + customThemes
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            allPresets.forEach { preset ->
                                val active = settings.activeThemeId == preset.id
                                val bgPreview = if (preset.settings.amoledBlack) Color.Black else Color(preset.settings.backgroundColorArgb)
                                Column(
                                    modifier = Modifier
                                        .width(136.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (active) tokens.primaryContent.copy(alpha = 0.14f)
                                            else tokens.primaryContent.copy(alpha = 0.04f)
                                        )
                                        .border(
                                            width = if (active) 1.dp else 0.7.dp,
                                            color = if (active) tokens.primaryContent.copy(alpha = 0.65f) else tokens.glassBorder,
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                        .clickable { onApplyTheme(preset) }
                                        .padding(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clip(CircleShape)
                                                .background(bgPreview)
                                                .border(0.75.dp, tokens.glassBorder, CircleShape)
                                        )
                                        Text(
                                            text = preset.name,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tokens.primaryContent,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = preset.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.secondaryContent,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!preset.isBuiltIn) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            IconButton(
                                                onClick = { renameTarget = preset },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(
                                                    Icons.Outlined.DriveFileRenameOutline,
                                                    contentDescription = "Rename theme",
                                                    tint = tokens.secondaryContent,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { onDeleteTheme(preset.id) },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(
                                                    Icons.Outlined.DeleteOutline,
                                                    contentDescription = "Delete theme",
                                                    tint = tokens.secondaryContent,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ThemeActionChip("Save", Icons.Outlined.Add) { showSaveThemeDialog = true }
                            val currentPreset = allPresets.find { it.id == settings.activeThemeId } ?: BuiltInVoidThemes.AbsoluteVoid
                            ThemeActionChip("Duplicate", Icons.Outlined.ContentCopy) { onDuplicateTheme(currentPreset) }
                            ThemeActionChip("Export", Icons.Outlined.FileUpload) { onExportThemeJson() }
                            ThemeActionChip("Import", Icons.Outlined.FileDownload) { showImportDialog = true }
                            ThemeActionChip("Reset", Icons.Outlined.RestartAlt) { onResetDefault() }
                        }
                    }

                    // 2. Universe
                    VoidCollapsibleSection(
                        title = "Universe",
                        subtitle = "Atmosphere, darkness & illumination",
                        expanded = expandedUniverse,
                        onToggle = { expandedUniverse = !expandedUniverse },
                        testTag = "section_universe"
                    ) {
                        VoidColorSwatchesRow(
                            label = "Void Foundation",
                            colors = listOf(
                                0xFF030305.toInt(),
                                0xFF000000.toInt(),
                                0xFF07050D.toInt(),
                                0xFF040812.toInt(),
                                0xFF0C0A08.toInt(),
                                0xFFF6F6F8.toInt()
                            ),
                            selectedArgb = settings.backgroundColorArgb,
                            onSelect = { c ->
                                onUpdateSettings(false) { it.copy(backgroundColorArgb = c, amoledBlack = c == 0xFF000000.toInt()) }
                            }
                        )
                        VoidToggleRow(
                            label = "True AMOLED Black",
                            checked = settings.amoledBlack,
                            onCheckedChange = { v -> onUpdateSettings(false) { it.copy(amoledBlack = v) } }
                        )
                        VoidColorSwatchesRow(
                            label = "Ambient Glow Hue",
                            colors = listOf(
                                0xFFB8C4DC.toInt(),
                                0xFFA78BFA.toInt(),
                                0xFF60A5FA.toInt(),
                                0xFFD6B894.toInt(),
                                0xFF94D2BD.toInt(),
                                0xFFE2E8F0.toInt()
                            ),
                            selectedArgb = settings.ambientGlowColorArgb,
                            onSelect = { c -> onUpdateSettings(false) { it.copy(ambientGlowColorArgb = c) } }
                        )
                        VoidSliderRow(
                            label = "Ambient Glow Intensity",
                            value = settings.ambientGlowIntensity,
                            valueRange = 0f..0.45f,
                            valueLabel = "${(settings.ambientGlowIntensity * 100f).roundToInt()}%",
                            onValueChange = { v -> onUpdateSettings(false) { it.copy(ambientGlowIntensity = v) } }
                        )
                        VoidSliderRow(
                            label = "Atmospheric Diffusion",
                            value = settings.atmosphericDiffusion,
                            valueRange = 0f..1f,
                            onValueChange = { v -> onUpdateSettings(false) { it.copy(atmosphericDiffusion = v) } }
                        )
                        VoidSliderRow(
                            label = "Depth Fog",
                            value = settings.depthFogIntensity,
                            valueRange = 0f..1f,
                            onValueChange = { v -> onUpdateSettings(false) { it.copy(depthFogIntensity = v) } }
                        )
                        VoidSliderRow(
                            label = "Vignette",
                            value = settings.vignetteIntensity,
                            valueRange = 0f..1f,
                            onValueChange = { v -> onUpdateSettings(false) { it.copy(vignetteIntensity = v) } }
                        )
                        VoidToggleRow(
                            label = "Background Illumination",
                            checked = settings.backgroundLighting,
                            onCheckedChange = { v -> onUpdateSettings(false) { it.copy(backgroundLighting = v) } }
                        )
                        VoidToggleRow(
                            label = "Memory-Derived Glow",
                            subtitle = "Derives subtle environmental tint from nearby memories",
                            checked = settings.dynamicMediaGlow,
                            onCheckedChange = { v -> onUpdateSettings(false) { it.copy(dynamicMediaGlow = v) } }
                        )
                    }

                    // 3. Spatial Arrangement
                    VoidCollapsibleSection(
                        title = "Spatial Arrangement",
                        subtitle = settings.arrangementMode.label,
                        expanded = expandedSpatial,
                        onToggle = { expandedSpatial = !expandedSpatial },
                        testTag = "section_spatial"
                    ) {
                        VoidSegmentedOptions(
                            label = "Organization Mode",
                            options = ArrangementMode.entries.map { it to it.label },
                            selected = settings.arrangementMode,
                            onSelect = { mode ->
                                onUpdateSettings(true) { it.copy(arrangementMode = mode) }
                            }
                        )
                        VoidSliderRow(
                            label = "Spatial Depth",
                            value = settings.spatialDepthScale,
                            valueRange = 0.5f..1.6f,
                            valueLabel = "${(settings.spatialDepthScale * 100f).roundToInt()}%",
                            onValueChange = { v -> onUpdateSettings(true) { it.copy(spatialDepthScale = v) } }
                        )
                        VoidSliderRow(
                            label = "Photograph Density",
                            value = settings.photoDensity,
                            valueRange = 0.5f..1.4f,
                            valueLabel = "${(settings.photoDensity * 100f).roundToInt()}%",
                            onValueChange = { v -> onUpdateSettings(true) { it.copy(photoDensity = v) } }
                        )
                        VoidSliderRow(
                            label = "Photograph Size",
                            value = settings.photoSizeScale,
                            valueRange = 0.65f..1.45f,
                            valueLabel = "${(settings.photoSizeScale * 100f).roundToInt()}%",
                            onValueChange = { v -> onUpdateSettings(true) { it.copy(photoSizeScale = v) } }
                        )
                        VoidSliderRow(
                            label = "Photograph Spacing",
                            value = settings.photoSpacingScale,
                            valueRange = 0.7f..1.7f,
                            valueLabel = "${(settings.photoSpacingScale * 100f).roundToInt()}%",
                            onValueChange = { v -> onUpdateSettings(true) { it.copy(photoSpacingScale = v) } }
                        )
                        VoidSliderRow(
                            label = "Plane Tilt & Rotation",
                            value = settings.photoRotationScale,
                            valueRange = 0f..1f,
                            onValueChange = { v -> onUpdateSettings(true) { it.copy(photoRotationScale = v) } }
                        )
                        VoidSliderRow(
                            label = "Camera Field of View",
                            value = settings.cameraFovDeg,
                            valueRange = 40f..72f,
                            valueLabel = "${settings.cameraFovDeg.roundToInt()}°",
                            onValueChange = { v -> onUpdateSettings(false) { it.copy(cameraFovDeg = v) } }
                        )
                        VoidSliderRow(
                            label = "Perspective Strength",
                            value = settings.perspectiveStrength,
                            valueRange = 0.6f..1.4f,
                            valueLabel = "${(settings.perspectiveStrength * 100f).roundToInt()}%",
                            onValueChange = { v -> onUpdateSettings(false) { it.copy(perspectiveStrength = v) } }
                        )
                    }

                    // 4. Motion
                    VoidCollapsibleSection(
                        title = "Motion",
                        subtitle = if (settings.reducedMotion) "Reduced motion active" else "Parallax & zero-gravity drift",
                        expanded = expandedMotion,
                        onToggle = { expandedMotion = !expandedMotion },
                        testTag = "section_motion"
                    ) {
                        VoidToggleRow(
                            label = "Reduced Motion Mode",
                            subtitle = "Minimizes parallax, disables ambient floating",
                            checked = settings.reducedMotion,
                            onCheckedChange = { v -> onUpdateSettings(false) { it.copy(reducedMotion = v) } }
                        )
                        VoidToggleRow(
                            label = "Gyroscopic Parallax",
                            subtitle = if (hasGyroSensor) "Tilting device shifts spatial perspective" else "Motion sensor unavailable on this device",
                            checked = settings.gyroEnabled,
                            onCheckedChange = { v -> onUpdateSettings(false) { it.copy(gyroEnabled = v) } }
                        )
                        VoidSliderRow(
                            label = "Touch Parallax Intensity",
                            value = settings.touchParallaxIntensity,
                            valueRange = 0.3f..1.5f,
                            valueLabel = "${(settings.touchParallaxIntensity * 100f).roundToInt()}%",
                            onValueChange = { v -> onUpdateSettings(false) { it.copy(touchParallaxIntensity = v) } }
                        )
                        VoidSliderRow(
                            label = "Gyroscopic Intensity",
                            value = settings.gyroParallaxIntensity,
                            valueRange = 0f..1.4f,
                            valueLabel = "${(settings.gyroParallaxIntensity * 100f).roundToInt()}%",
                            onValueChange = { v -> onUpdateSettings(false) { it.copy(gyroParallaxIntensity = v) } }
                        )
                        VoidSliderRow(
                            label = "Camera Movement Speed",
                            value = settings.cameraSpeed,
                            valueRange = 0.4f..1.7f,
                            onValueChange = { v -> onUpdateSettings(false) { it.copy(cameraSpeed = v) } }
                        )
                        VoidSliderRow(
                            label = "Camera Inertia",
                            value = settings.cameraInertia,
                            valueRange = 0.55f..0.95f,
                            onValueChange = { v -> onUpdateSettings(false) { it.copy(cameraInertia = v) } }
                        )
                        VoidSliderRow(
                            label = "Zoom Sensitivity",
                            value = settings.zoomSensitivity,
                            valueRange = 0.4f..1.7f,
                            onValueChange = { v -> onUpdateSettings(false) { it.copy(zoomSensitivity = v) } }
                        )
                        VoidToggleRow(
                            label = "Zero-Gravity Floating",
                            checked = settings.ambientFloatingEnabled,
                            onCheckedChange = { v -> onUpdateSettings(false) { it.copy(ambientFloatingEnabled = v) } }
                        )
                        VoidSliderRow(
                            label = "Floating Amplitude",
                            value = settings.ambientFloatingIntensity,
                            valueRange = 0f..1f,
                            onValueChange = { v -> onUpdateSettings(false) { it.copy(ambientFloatingIntensity = v) } }
                        )
                        VoidSliderRow(
                            label = "Floating Speed",
                            value = settings.ambientFloatingSpeed,
                            valueRange = 0.1f..1.2f,
                            onValueChange = { v -> onUpdateSettings(false) { it.copy(ambientFloatingSpeed = v) } }
                        )
                        VoidSliderRow(
                            label = "Focus Transition Duration",
                            value = settings.transitionDurationMs.toFloat(),
                            valueRange = 220f..850f,
                            valueLabel = "${settings.transitionDurationMs} ms",
                            onValueChange = { v -> onUpdateSettings(false) { it.copy(transitionDurationMs = v.roundToInt()) } }
                        )
                    }

                    // 5. Photograph Materials
                    VoidCollapsibleSection(
                        title = "Photograph Materials",
                        subtitle = settings.frameMaterial.label,
                        expanded = expandedMaterials,
                        onToggle = { expandedMaterials = !expandedMaterials },
                        testTag = "section_materials"
                    ) {
                        VoidSegmentedOptions(
                            label = "Surface Material",
                            options = FrameMaterial.entries.map { it to it.label },
                            selected = settings.frameMaterial,
                            onSelect = { m -> onUpdateSettings(false) { it.copy(frameMaterial = m) } }
                        )
                        VoidSliderRow(
                            label = "Frame Thickness",
                            value = settings.frameThickness,
                            valueRange = 0.1f..1f,
                            onValueChange = { v -> onUpdateSettings(false) { it.copy(frameThickness = v) } }
                        )
                        VoidSliderRow(
                            label = "Corner Curvature",
                            value = settings.cornerRadius,
                            valueRange = 0f..1f,
                            onValueChange = { v -> onUpdateSettings(false) { it.copy(cornerRadius = v) } }
                        )
                        VoidSliderRow(
                            label = "Glass Reflection",
                            value = settings.glassReflectionIntensity,
                            valueRange = 0f..1f,
                            onValueChange = { v -> onUpdateSettings(false) { it.copy(glassReflectionIntensity = v) } }
                        )
                        VoidSliderRow(
                            label = "Edge Highlight",
                            value = settings.edgeHighlightIntensity,
                            valueRange = 0f..1f,
                            onValueChange = { v -> onUpdateSettings(false) { it.copy(edgeHighlightIntensity = v) } }
                        )
                        VoidSliderRow(
                            label = "Photograph Brightness",
                            value = settings.photoBrightness,
                            valueRange = 0.7f..1.25f,
                            onValueChange = { v -> onUpdateSettings(false) { it.copy(photoBrightness = v) } }
                        )
                        VoidSliderRow(
                            label = "Distance Fading",
                            value = settings.distanceFading,
                            valueRange = 0.1f..1f,
                            onValueChange = { v -> onUpdateSettings(false) { it.copy(distanceFading = v) } }
                        )
                        VoidToggleRow(
                            label = "Optical Depth of Field",
                            checked = settings.depthOfFieldEnabled,
                            onCheckedChange = { v -> onUpdateSettings(false) { it.copy(depthOfFieldEnabled = v) } }
                        )
                    }

                    // 6. Interface
                    VoidCollapsibleSection(
                        title = "Interface",
                        subtitle = "Wordmark, visibility & typography",
                        expanded = expandedInterface,
                        onToggle = { expandedInterface = !expandedInterface },
                        testTag = "section_interface"
                    ) {
                        VoidSegmentedOptions(
                            label = "Typography",
                            options = TypographyStyle.entries.map { it to it.label },
                            selected = settings.typographyStyle,
                            onSelect = { t -> onUpdateSettings(false) { it.copy(typographyStyle = t) } }
                        )
                        VoidToggleRow(
                            label = "VOID Branding",
                            checked = settings.showBranding,
                            onCheckedChange = { v -> onUpdateSettings(false) { it.copy(showBranding = v) } }
                        )
                        VoidToggleRow(
                            label = "Creator Signature",
                            checked = settings.showSignature,
                            onCheckedChange = { v -> onUpdateSettings(false) { it.copy(showSignature = v) } }
                        )
                        if (settings.showSignature) {
                            OutlinedTextField(
                                value = settings.creatorSignature,
                                onValueChange = { txt -> onUpdateSettings(false) { it.copy(creatorSignature = txt.take(40)) } },
                                label = { Text("Signature line") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        VoidToggleRow(
                            label = "Search Icon",
                            checked = settings.showSearchIcon,
                            onCheckedChange = { v -> onUpdateSettings(false) { it.copy(showSearchIcon = v) } }
                        )
                        VoidToggleRow(
                            label = "Album Label",
                            checked = settings.showAlbumLabel,
                            onCheckedChange = { v -> onUpdateSettings(false) { it.copy(showAlbumLabel = v) } }
                        )
                        VoidToggleRow(
                            label = "Memory Count",
                            checked = settings.showMediaCount,
                            onCheckedChange = { v -> onUpdateSettings(false) { it.copy(showMediaCount = v) } }
                        )
                        VoidToggleRow(
                            label = "Gesture Hints",
                            checked = settings.showGestureHints,
                            onCheckedChange = { v -> onUpdateSettings(false) { it.copy(showGestureHints = v) } }
                        )
                        VoidToggleRow(
                            label = "Auto-Hide Controls",
                            subtitle = "Tap empty void anytime to reveal controls",
                            checked = settings.autoHideInterface,
                            onCheckedChange = { v -> onUpdateSettings(false) { it.copy(autoHideInterface = v) } }
                        )
                        VoidSliderRow(
                            label = "Icon Opacity",
                            value = settings.iconOpacity,
                            valueRange = 0.35f..1f,
                            onValueChange = { v -> onUpdateSettings(false) { it.copy(iconOpacity = v) } }
                        )
                        VoidToggleRow(
                            label = "Haptic Feedback",
                            checked = settings.hapticFeedback,
                            onCheckedChange = { v -> onUpdateSettings(false) { it.copy(hapticFeedback = v) } }
                        )
                    }

                    // 7. Media Sources
                    VoidCollapsibleSection(
                        title = "Media Sources",
                        subtitle = "${folderSources.size} folder(s) linked",
                        expanded = expandedSources,
                        onToggle = { expandedSources = !expandedSources },
                        testTag = "section_sources"
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ThemeActionChip("Add Folder", Icons.Outlined.CreateNewFolder, onAuthorizeFolder)
                            ThemeActionChip("Pick Media", Icons.Outlined.PhotoLibrary, onSelectMemories)
                            ThemeActionChip("Refresh", Icons.Outlined.Refresh, onRefreshCollection)
                        }
                        if (folderSources.isEmpty()) {
                            Text(
                                text = "No folders linked yet. Authorize any folder or select individual memories.",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.secondaryContent
                            )
                        } else {
                            folderSources.forEach { source ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = source.displayName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = tokens.primaryContent,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${source.itemCount} items",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tokens.secondaryContent
                                        )
                                    }
                                    Switch(
                                        checked = source.isEnabled,
                                        onCheckedChange = { onToggleFolder(source.treeUri, it) }
                                    )
                                    IconButton(onClick = { onRemoveFolder(source.treeUri) }) {
                                        Icon(
                                            Icons.Outlined.DeleteOutline,
                                            contentDescription = "Remove ${source.displayName}",
                                            tint = tokens.secondaryContent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 8. Performance
                    VoidCollapsibleSection(
                        title = "Performance",
                        subtitle = settings.qualityPreset.label,
                        expanded = expandedPerformance,
                        onToggle = { expandedPerformance = !expandedPerformance },
                        testTag = "section_performance"
                    ) {
                        VoidSegmentedOptions(
                            label = "Rendering Quality",
                            options = QualityPreset.entries.map { it to it.label },
                            selected = settings.qualityPreset,
                            onSelect = { q -> onUpdateSettings(false) { it.copy(qualityPreset = q) } }
                        )
                        VoidSliderRow(
                            label = "Max Visible Photographs",
                            value = settings.maxVisiblePhotos.toFloat(),
                            valueRange = 24f..180f,
                            valueLabel = "${settings.maxVisiblePhotos}",
                            onValueChange = { v -> onUpdateSettings(false) { it.copy(maxVisiblePhotos = v.roundToInt()) } }
                        )
                        ThemeActionChip("Clear Thumbnail Cache", Icons.Outlined.RestartAlt, onClearCache)
                    }
                }
            }
        }
    }

    if (showSaveThemeDialog) {
        var themeName by remember { mutableStateOf("My Void") }
        AlertDialog(
            onDismissRequest = { showSaveThemeDialog = false },
            title = { Text("Save Custom Theme") },
            text = {
                OutlinedTextField(
                    value = themeName,
                    onValueChange = { themeName = it },
                    label = { Text("Theme name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSaveCustomTheme(themeName)
                        showSaveThemeDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveThemeDialog = false }) { Text("Cancel") }
            }
        )
    }

    renameTarget?.let { target ->
        var editedName by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Theme") },
            text = {
                OutlinedTextField(
                    value = editedName,
                    onValueChange = { editedName = it },
                    label = { Text("New name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRenameTheme(target.id, editedName)
                        renameTarget = null
                    }
                ) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    if (showImportDialog) {
        var rawJson by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Import Theme JSON") },
            text = {
                OutlinedTextField(
                    value = rawJson,
                    onValueChange = { rawJson = it },
                    label = { Text("Paste exported VOID theme JSON") },
                    minLines = 3,
                    maxLines = 6
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onImportThemeJson(rawJson)
                        showImportDialog = false
                    }
                ) { Text("Import") }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ThemeActionChip(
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
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tokens.primaryContent, modifier = Modifier.size(15.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = tokens.primaryContent)
    }
}
