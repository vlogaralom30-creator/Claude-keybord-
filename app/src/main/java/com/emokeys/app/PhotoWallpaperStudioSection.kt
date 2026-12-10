package com.emokeys.app

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhotoWallpapersTabContent(
    isBn: Boolean,
    catalog: PhotoWallpaperCatalog,
    isSyncing: Boolean,
    downloadedIds: Set<String>,
    downloadStates: Map<String, PhotoWallpaperDownloadState>,
    selectedCategory: String,
    isPhotoThemeSelected: Boolean,
    activePhotoWallpaperId: String?,
    photoStyleConfig: LiveKeyStyleConfig,
    imgAlphaPct: Int,
    imgDimPct: Int,
    refreshRevision: Int,
    onSelectCategory: (String) -> Unit,
    onRetrySync: () -> Unit,
    onSelectOrDownload: (PhotoWallpaperItem, Boolean) -> Unit,
    onDeleteOffline: (PhotoWallpaperItem) -> Unit,
    onSelectPreset: (LiveKeyPreset) -> Unit,
    onMatchActivePhoto: (PhotoWallpaperItem) -> Unit,
    onChangeAlpha: (Int) -> Unit,
    onChangeDim: (Int) -> Unit,
    onDesignAiWithPhoto: ((PhotoWallpaperItem) -> Unit)?,
) {
    val visibleItems = remember(catalog.items, selectedCategory) {
        if (selectedCategory == "all") catalog.items
        else catalog.items.filter { it.category.equals(selectedCategory, ignoreCase = true) }
    }
    val activeOnlineItem = remember(catalog.items, activePhotoWallpaperId) {
        val target = activePhotoWallpaperId ?: return@remember null
        catalog.items.firstOrNull {
            PhotoWallpaperRepository.sanitizeId(it.id) == PhotoWallpaperRepository.sanitizeId(target)
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth().testTag("photo_wp_tab_content"),
    ) {
        if (isPhotoThemeSelected) {
            val title = activeOnlineItem?.localizedTitle(isBn)
                ?: photoStyleConfig.activeWallpaperTitle.ifBlank {
                    if (isBn) "ফটো থিম" else "Photo Theme"
                }
            LiveStudioMiniKeyboardPreview(
                refreshRevision = refreshRevision,
                wallpaperTitle = title,
                isBn = isBn,
            )
        }

        if (catalog.categories.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = selectedCategory == "all",
                    onClick = { onSelectCategory("all") },
                    label = { Text(if (isBn) "সব (${catalog.items.size})" else "All (${catalog.items.size})") },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("photo_cat_all"),
                )
                catalog.categories.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory.equals(cat.id, ignoreCase = true),
                        onClick = { onSelectCategory(cat.id) },
                        label = { Text(cat.localizedLabel(isBn), maxLines = 1) },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("photo_cat_${cat.id}"),
                    )
                }
            }
        }

        if (visibleItems.isEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("photo_wallpaper_empty_card"),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = when {
                            isSyncing -> if (isBn) "naxxivo.online থেকে ফটো থিম আনা হচ্ছে..." else "Fetching photo wallpapers from naxxivo.online..."
                            !catalog.errorMessage.isNullOrBlank() -> if (isBn) {
                                "ফটো গ্যালারি পাওয়া যায়নি (${catalog.errorMessage})"
                            } else {
                                "Could not load photo wallpapers (${catalog.errorMessage})"
                            }
                            else -> if (isBn) {
                                "naxxivo.online/photo-wallpapers.json থেকে স্থির ছবির থিম লোড করতে সিঙ্ক করুন।"
                            } else {
                                "Sync naxxivo.online/photo-wallpapers.json to browse static HD photo keyboard themes."
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FilledTonalButton(
                        onClick = onRetrySync,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("photo_wallpaper_retry_btn"),
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isBn) "আবার চেষ্টা করুন" else "Retry Sync")
                    }
                }
            }
        } else {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().testTag("photo_wallpaper_grid_2col"),
            ) {
                visibleItems.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        pair.forEach { item ->
                            val safeId = PhotoWallpaperRepository.sanitizeId(item.id)
                            val isSaved = safeId in downloadedIds
                            val isActive = isPhotoThemeSelected &&
                                activePhotoWallpaperId != null &&
                                PhotoWallpaperRepository.sanitizeId(activePhotoWallpaperId) == safeId
                            val dlState = downloadStates[safeId] ?: PhotoWallpaperDownloadState.Idle

                            Box(modifier = Modifier.weight(1f)) {
                                PhotoWallpaperGalleryCard(
                                    item = item,
                                    isBn = isBn,
                                    isDownloaded = isSaved,
                                    isActive = isActive,
                                    downloadState = dlState,
                                    onSelectOrDownload = { onSelectOrDownload(item, isSaved) },
                                    onDeleteOffline = { onDeleteOffline(item) },
                                    onAiDesign = onDesignAiWithPhoto?.let { cb -> { cb(item) } },
                                )
                            }
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        if (isPhotoThemeSelected) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = if (isBn) "🎨 ফটো কী-স্টাইল (স্ট্যাটিক থিম)" else "🎨 Photo Key Style Studio",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LiveKeyPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = photoStyleConfig.preset == preset,
                        onClick = { onSelectPreset(preset) },
                        leadingIcon = if (photoStyleConfig.preset == preset) {
                            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        label = { Text(preset.label(isBn), maxLines = 1) },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("photo_preset_${preset.id}"),
                    )
                }
                if (activeOnlineItem != null) {
                    OutlinedButton(
                        onClick = { onMatchActivePhoto(activeOnlineItem) },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("photo_match_btn"),
                    ) {
                        Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isBn) "অটো ম্যাচ" else "Match Photo")
                    }
                }
            }

            LiveStyleSliderRow(
                label = if (isBn) "বোতামের স্বচ্ছতা: $imgAlphaPct%" else "Key Opacity: $imgAlphaPct%",
                value = imgAlphaPct.toFloat(),
                valueRange = ThemeStore.MIN_ALPHA.toFloat()..ThemeStore.MAX_ALPHA.toFloat(),
                testTag = "photo_slider_opacity",
                onValueChange = { onChangeAlpha(it.roundToInt()) },
            )
            LiveStyleSliderRow(
                label = if (isBn) "ছবির ডিম / অন্ধকার: $imgDimPct%" else "Photo Dim: $imgDimPct%",
                value = imgDimPct.toFloat(),
                valueRange = 0f..70f,
                testTag = "photo_slider_dim",
                onValueChange = { onChangeDim(it.roundToInt()) },
            )
        }
    }
}

@Composable
private fun PhotoWallpaperGalleryCard(
    item: PhotoWallpaperItem,
    isBn: Boolean,
    isDownloaded: Boolean,
    isActive: Boolean,
    downloadState: PhotoWallpaperDownloadState,
    onSelectOrDownload: () -> Unit,
    onDeleteOffline: () -> Unit,
    onAiDesign: (() -> Unit)?,
) {
    val ctx = LocalContext.current
    val thumbBitmap by produceState<Bitmap?>(initialValue = null, key1 = item.id, key2 = item.thumbnailUrl) {
        value = withContext(Dispatchers.IO) {
            PhotoWallpaperRepository.loadOrDownloadThumbnail(ctx, item, targetWidthPx = 360)
        }
    }
    val borderStroke = if (isActive) {
        BorderStroke(2.2.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = borderStroke,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(enabled = downloadState !is PhotoWallpaperDownloadState.Downloading, onClick = onSelectOrDownload)
            .testTag("photo_wp_card_${item.id}"),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(106.dp)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(item.accentColor), Color(item.keyTintColor), Color(item.secondaryColor)),
                        ),
                    ),
            ) {
                if (thumbBitmap != null && !thumbBitmap!!.isRecycled) {
                    Image(
                        bitmap = thumbBitmap!!.asImageBitmap(),
                        contentDescription = item.localizedTitle(isBn),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Black.copy(alpha = 0.25f), Color.Transparent, Color.Black.copy(alpha = 0.72f)),
                            ),
                        ),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = if (isBn) "🖼️ ছবি" else "🖼️ Photo",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (isDownloaded) {
                            Surface(
                                color = Color(0xCC0D5C46),
                                shape = RoundedCornerShape(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.OfflinePin,
                                    contentDescription = if (isBn) "অফলাইন সংরক্ষিত" else "Saved offline",
                                    tint = Color(0xFFA7F3D0),
                                    modifier = Modifier.padding(4.dp).size(13.dp),
                                )
                            }
                        } else if (item.formattedSize().isNotBlank()) {
                            Surface(
                                color = Color.Black.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(6.dp),
                            ) {
                                Text(
                                    text = item.formattedSize(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = item.localizedTitle(isBn),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Color(item.accentColor))
                                .border(1.dp, Color.White, CircleShape),
                        )
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Color(item.secondaryColor))
                                .border(1.dp, Color.White, CircleShape),
                        )
                        Text(
                            text = item.recommendedPreset.label(isBn),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.85f),
                            maxLines = 1,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                when (downloadState) {
                    is PhotoWallpaperDownloadState.Downloading -> {
                        LinearProgressIndicator(
                            progress = { (downloadState.percent / 100f).coerceIn(0.05f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                        )
                        Text(
                            text = if (isBn) "ডাউনলোড: ${downloadState.percent}%" else "Downloading ${downloadState.percent}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    else -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Button(
                                onClick = onSelectOrDownload,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("photo_wp_action_${item.id}"),
                            ) {
                                if (!isDownloaded) {
                                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                }
                                Text(
                                    text = when {
                                        isActive -> if (isBn) "চালু ✓" else "Active"
                                        isDownloaded -> if (isBn) "ব্যবহার" else "Apply"
                                        else -> if (isBn) "সেট" else "Apply"
                                    },
                                    maxLines = 1,
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                            if (onAiDesign != null) {
                                IconButton(
                                    onClick = onAiDesign,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("photo_wp_ai_${item.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = if (isBn) "AI দিয়ে কাস্টমাইজ" else "Customize with AI Studio",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            if (isDownloaded) {
                                IconButton(
                                    onClick = onDeleteOffline,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("photo_wp_delete_${item.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = if (isBn) "অফলাইন ছবি মুছুন" else "Delete offline photo",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
