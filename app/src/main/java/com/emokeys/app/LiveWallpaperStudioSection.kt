package com.emokeys.app

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private data class StudioColorSwatch(
    val label: String,
    val colorInt: Int,
)

private val KEY_TINT_SWATCHES = listOf(
    StudioColorSwatch("Dark Smoke", 0xFF141724.toInt()),
    StudioColorSwatch("Midnight Violet", 0xFF1E1332.toInt()),
    StudioColorSwatch("Crimson Ink", 0xFF281018.toInt()),
    StudioColorSwatch("Cyber Teal", 0xFF0B222A.toInt()),
    StudioColorSwatch("Obsidian", 0xFF0A0B0F.toInt()),
    StudioColorSwatch("Frosted Pearl", 0xFFF2F4FB.toInt()),
)

private val ACCENT_SWATCHES = listOf(
    StudioColorSwatch("Electric Violet", 0xFF8C62FF.toInt()),
    StudioColorSwatch("Crimson Gaze", 0xFFFF3B6B.toInt()),
    StudioColorSwatch("Neon Cyan", 0xFF00E5FF.toInt()),
    StudioColorSwatch("Sakura Pink", 0xFFFF6EC7.toInt()),
    StudioColorSwatch("Solar Amber", 0xFFFFB300.toInt()),
    StudioColorSwatch("Emerald Pulse", 0xFF00E676.toInt()),
)

private val BORDER_SWATCHES = listOf(
    StudioColorSwatch("Violet Glow", 0xFF8C62FF.toInt()),
    StudioColorSwatch("Crimson Rim", 0xFFFF3B6B.toInt()),
    StudioColorSwatch("Ice Cyan", 0xFF38E8FF.toInt()),
    StudioColorSwatch("Frosted White", 0xFFFFFFFF.toInt()),
    StudioColorSwatch("Gold Rim", 0xFFFFD54F.toInt()),
    StudioColorSwatch("Warm Rose", 0xFFFF80AB.toInt()),
)

private val TEXT_SWATCHES = listOf(
    StudioColorSwatch("Crisp White", 0xFFF5F7FF.toInt()),
    StudioColorSwatch("Ice Cyan", 0xFFB8F7FF.toInt()),
    StudioColorSwatch("Soft Lavender", 0xFFE6D6FF.toInt()),
    StudioColorSwatch("Warm Cream", 0xFFFFF3E0.toInt()),
    StudioColorSwatch("Obsidian Ink", 0xFF12141C.toInt()),
)

/**
 * Live Video Wallpapers gallery synced from `https://www.naxxivo.online/wallpapers.json`
 * plus a live interactive **Key Style Studio** (Glass, 3D, Neon, Clear presets + custom sliders
 * + color swatches) with an inline looping preview of the keyboard.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiveWallpaperStudioCard(
    isBn: Boolean,
    refreshKey: Int,
    onChanged: () -> Unit,
    onShowMessage: (String) -> Unit,
    onDesignAiWithPhoto: ((AttachedAiMedia) -> Unit)? = null,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    val catalog by LiveWallpaperRepository.catalog.collectAsState()
    val isSyncing by LiveWallpaperRepository.isSyncing.collectAsState()
    val downloadStates by LiveWallpaperRepository.downloadStates.collectAsState()
    val downloadedIds by LiveWallpaperRepository.downloadedIds.collectAsState()

    val photoCatalog by PhotoWallpaperRepository.catalog.collectAsState()
    val isPhotoSyncing by PhotoWallpaperRepository.isSyncing.collectAsState()
    val photoDownloadStates by PhotoWallpaperRepository.downloadStates.collectAsState()
    val photoDownloadedIds by PhotoWallpaperRepository.downloadedIds.collectAsState()

    var wallpaperTab by remember { mutableIntStateOf(0) } // 0 = Live Videos, 1 = Online Photo Themes, 2 = My Gallery
    var selectedCategory by remember { mutableStateOf("all") }
    var selectedPhotoCategory by remember { mutableStateOf("all") }
    var selectedThemeId by remember { mutableStateOf(ThemeStore.selectedId(ctx)) }
    var styleConfig by remember { mutableStateOf(ThemeStore.liveKeyStyleConfig(ctx)) }
    var photoStyleConfig by remember { mutableStateOf(ThemeStore.photoKeyStyleConfig(ctx)) }
    var activePhotoWallpaperId by remember { mutableStateOf(ThemeStore.activePhotoWallpaperId(ctx)) }
    var studioExpanded by remember { mutableStateOf(true) }
    var localPreviewTick by remember { mutableIntStateOf(0) }

    var savedImages by remember { mutableStateOf(ImageWallpaperRepository.list(ctx)) }
    var activeImageId by remember { mutableStateOf(ImageWallpaperRepository.activeId(ctx)) }
    var imgAlphaPct by remember { mutableIntStateOf(ThemeStore.imageAlpha(ctx)) }
    var imgDimPct by remember { mutableIntStateOf(ThemeStore.imageDim(ctx)) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        LauncherIconController.markExternalPickerFinished()
        if (uri != null) {
            scope.launch {
                val imported = withContext(Dispatchers.IO) {
                    ImageWallpaperRepository.importFromUri(ctx, uri)
                }
                if (imported != null) {
                    savedImages = ImageWallpaperRepository.list(ctx)
                    activeImageId = imported.id
                    selectedThemeId = Themes.CUSTOM_ID
                    localPreviewTick++
                    onChanged()
                    onShowMessage(
                        if (isBn) "🖼️ ছবির ওয়ালপেপার সেট হয়েছে: ${imported.title}"
                        else "🖼️ Image wallpaper applied: ${imported.title}",
                    )
                } else {
                    onShowMessage(if (isBn) "ছবি লোড করা যায়নি" else "Could not import selected photo")
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        LiveWallpaperRepository.loadCached(ctx)
        LiveWallpaperRepository.syncIfDue(ctx, force = false)
        PhotoWallpaperRepository.loadCached(ctx)
        PhotoWallpaperRepository.syncIfDue(ctx, force = false)
    }

    LaunchedEffect(refreshKey) {
        selectedThemeId = ThemeStore.selectedId(ctx)
        styleConfig = ThemeStore.liveKeyStyleConfig(ctx)
        photoStyleConfig = ThemeStore.photoKeyStyleConfig(ctx)
        activePhotoWallpaperId = ThemeStore.activePhotoWallpaperId(ctx)
        LiveWallpaperRepository.refreshDownloadedIds(ctx)
        PhotoWallpaperRepository.refreshDownloadedIds(ctx)
        savedImages = ImageWallpaperRepository.list(ctx)
        activeImageId = ImageWallpaperRepository.activeId(ctx)
        imgAlphaPct = ThemeStore.imageAlpha(ctx)
        imgDimPct = ThemeStore.imageDim(ctx)
        localPreviewTick++
    }

    val isLiveThemeSelected = selectedThemeId == Themes.LIVE_VIDEO_ID &&
        LiveWallpaperRepository.hasActiveDownloadedVideo(ctx)
    val isImageThemeSelected = selectedThemeId == Themes.CUSTOM_ID &&
        ThemeStore.hasCustomImage(ctx) &&
        !ThemeStore.hasStyledPhotoTheme(ctx)
    val isOnlinePhotoThemeSelected = selectedThemeId == Themes.CUSTOM_ID &&
        ThemeStore.hasCustomImage(ctx) &&
        ThemeStore.hasStyledPhotoTheme(ctx)
    val activeWallpaper = remember(catalog.items, styleConfig.activeWallpaperId) {
        catalog.items.firstOrNull {
            LiveWallpaperRepository.sanitizeId(it.id) == styleConfig.activeWallpaperId
        }
    }

    val visibleWallpapers = remember(catalog.items, selectedCategory) {
        if (selectedCategory == "all") catalog.items
        else catalog.items.filter { it.category.equals(selectedCategory, ignoreCase = true) }
    }

    val saveAndApplyLiveStyle: (LiveKeyStyleConfig) -> Unit = { next ->
        styleConfig = next
        ThemeStore.saveLiveKeyStyleConfig(ctx, next)
        if (selectedThemeId != Themes.LIVE_VIDEO_ID && LiveWallpaperRepository.hasActiveDownloadedVideo(ctx)) {
            ThemeStore.setSelectedId(ctx, Themes.LIVE_VIDEO_ID)
            selectedThemeId = Themes.LIVE_VIDEO_ID
        }
        localPreviewTick++
        onChanged()
    }

    ElevatedCard(
        modifier = Modifier.fillMaxWidth().testTag("live_wallpaper_studio_card"),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = RoundedCornerShape(22.dp),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = if (wallpaperTab == 0) Icons.Filled.Movie else Icons.Filled.Image,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Column {
                        Text(
                            text = if (isBn) "🎬 লাইভ, ফটো ও গ্যালারি থিম" else "🎬 Live, Photo & Gallery Themes",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = when (wallpaperTab) {
                                0 -> if (isBn) "অফলাইন লুপিং ভিডিও • অ্যাপ সাইজ বাড়ে না" else "Offline muted loop • Zero APK bloat"
                                1 -> if (isBn) "স্ট্যাটিক HD ফটো থিম (ভিডিও নয়) • অটো কী-ম্যাচ" else "Static HD photo themes (not live) • Smart key match"
                                else -> if (isBn) "গ্যালারি ছবি • ট্রান্সপারেন্সি ও AI থিম মেকার" else "Your gallery photos • Opacity & AI theme studio"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val activeBadge = (wallpaperTab == 0 && isLiveThemeSelected) ||
                        (wallpaperTab == 1 && isOnlinePhotoThemeSelected) ||
                        (wallpaperTab == 2 && isImageThemeSelected)
                    if (activeBadge) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(99.dp),
                        ) {
                            Text(
                                text = if (isBn) "চালু ✓" else "Active ✓",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            )
                        }
                    }
                    if (wallpaperTab == 0 || wallpaperTab == 1) {
                        val activeSyncing = if (wallpaperTab == 0) isSyncing else isPhotoSyncing
                        IconButton(
                            onClick = {
                                scope.launch {
                                    if (wallpaperTab == 0) {
                                        val res = LiveWallpaperRepository.syncIfDue(ctx, force = true)
                                        if (res.errorMessage != null && res.items.isEmpty()) {
                                            onShowMessage(
                                                if (isBn) "ওয়ালপেপার লোড হয়নি: ${res.errorMessage}"
                                                else "Sync failed: ${res.errorMessage}",
                                            )
                                        } else {
                                            onShowMessage(
                                                if (isBn) "${res.items.size}টি লাইভ ওয়ালপেপার সিঙ্ক হয়েছে"
                                                else "Synced ${res.items.size} live wallpapers",
                                            )
                                        }
                                    } else {
                                        val res = PhotoWallpaperRepository.syncIfDue(ctx, force = true)
                                        if (res.errorMessage != null && res.items.isEmpty()) {
                                            onShowMessage(
                                                if (isBn) "ফটো থিম লোড হয়নি: ${res.errorMessage}"
                                                else "Photo sync failed: ${res.errorMessage}",
                                            )
                                        } else {
                                            onShowMessage(
                                                if (isBn) "${res.items.size}টি ফটো থিম সিঙ্ক হয়েছে"
                                                else "Synced ${res.items.size} photo themes",
                                            )
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("live_wallpaper_refresh_btn"),
                        ) {
                            if (activeSyncing) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = if (isBn) "ওয়ালপেপার রিফ্রেশ" else "Refresh wallpapers",
                                )
                            }
                        }
                    }
                }
            }

            // 3-way switcher: Live Videos <-> Online Photo Themes <-> My Gallery
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Surface(
                        color = if (wallpaperTab == 0) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { wallpaperTab = 0 }
                            .testTag("live_wp_tab_video"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Movie,
                                contentDescription = null,
                                tint = if (wallpaperTab == 0) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (isBn) "লাইভ" else "Live",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (wallpaperTab == 0) FontWeight.Bold else FontWeight.Medium,
                                color = if (wallpaperTab == 0) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Surface(
                        color = if (wallpaperTab == 1) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { wallpaperTab = 1 }
                            .testTag("live_wp_tab_photo"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Image,
                                contentDescription = null,
                                tint = if (wallpaperTab == 1) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (isBn) "ফটো (${photoCatalog.items.size})" else "Photo (${photoCatalog.items.size})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (wallpaperTab == 1) FontWeight.Bold else FontWeight.Medium,
                                color = if (wallpaperTab == 1) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Surface(
                        color = if (wallpaperTab == 2) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { wallpaperTab = 2 }
                            .testTag("live_wp_tab_image"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AddPhotoAlternate,
                                contentDescription = null,
                                tint = if (wallpaperTab == 2) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (isBn) "গ্যালারি (${savedImages.size})" else "Gallery (${savedImages.size})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (wallpaperTab == 2) FontWeight.Bold else FontWeight.Medium,
                                color = if (wallpaperTab == 2) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            if (wallpaperTab == 1) {
                PhotoWallpapersTabContent(
                    isBn = isBn,
                    catalog = photoCatalog,
                    isSyncing = isPhotoSyncing,
                    downloadedIds = photoDownloadedIds,
                    downloadStates = photoDownloadStates,
                    selectedCategory = selectedPhotoCategory,
                    isPhotoThemeSelected = isOnlinePhotoThemeSelected,
                    activePhotoWallpaperId = activePhotoWallpaperId,
                    photoStyleConfig = photoStyleConfig,
                    imgAlphaPct = imgAlphaPct,
                    imgDimPct = imgDimPct,
                    refreshRevision = localPreviewTick + refreshKey,
                    onSelectCategory = { selectedPhotoCategory = it },
                    onRetrySync = {
                        scope.launch { PhotoWallpaperRepository.syncIfDue(ctx, force = true) }
                    },
                    onSelectOrDownload = { item, isSaved ->
                        scope.launch {
                            if (isSaved) {
                                if (PhotoWallpaperRepository.applyPhotoWallpaper(ctx, item)) {
                                    selectedThemeId = Themes.CUSTOM_ID
                                    activePhotoWallpaperId = ThemeStore.activePhotoWallpaperId(ctx)
                                    photoStyleConfig = ThemeStore.photoKeyStyleConfig(ctx)
                                    imgAlphaPct = ThemeStore.imageAlpha(ctx)
                                    imgDimPct = ThemeStore.imageDim(ctx)
                                    localPreviewTick++
                                    onChanged()
                                    onShowMessage(
                                        if (isBn) "🖼️ ফটো থিম চালু: ${item.localizedTitle(true)}"
                                        else "🖼️ Photo theme active: ${item.localizedTitle(false)}",
                                    )
                                }
                            } else {
                                val res = PhotoWallpaperRepository.downloadPhoto(ctx, item)
                                res.onSuccess {
                                    PhotoWallpaperRepository.applyPhotoWallpaper(ctx, item)
                                    selectedThemeId = Themes.CUSTOM_ID
                                    activePhotoWallpaperId = ThemeStore.activePhotoWallpaperId(ctx)
                                    photoStyleConfig = ThemeStore.photoKeyStyleConfig(ctx)
                                    imgAlphaPct = ThemeStore.imageAlpha(ctx)
                                    imgDimPct = ThemeStore.imageDim(ctx)
                                    localPreviewTick++
                                    onChanged()
                                    Toast.makeText(
                                        ctx,
                                        if (isBn) "✓ স্ট্যাটিক ফটো থিম ডাউনলোড ও সেট সম্পন্ন"
                                        else "✓ Photo theme saved offline & applied",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }.onFailure { err ->
                                    onShowMessage(
                                        if (isBn) "ডাউনলোড ব্যর্থ: ${err.message ?: "Error"}"
                                        else "Download failed: ${err.message ?: "Network error"}",
                                    )
                                }
                            }
                        }
                    },
                    onDeleteOffline = { item ->
                        PhotoWallpaperRepository.deleteDownloadedPhoto(ctx, item.id)
                        selectedThemeId = ThemeStore.selectedId(ctx)
                        activePhotoWallpaperId = ThemeStore.activePhotoWallpaperId(ctx)
                        photoStyleConfig = ThemeStore.photoKeyStyleConfig(ctx)
                        localPreviewTick++
                        onChanged()
                        onShowMessage(if (isBn) "ফটো ওয়ালপেপার মুছে ফেলা হয়েছে" else "Removed offline photo wallpaper")
                    },
                    onSelectPreset = { preset ->
                        ThemeStore.applyPhotoWallpaperPreset(ctx, preset)
                        photoStyleConfig = ThemeStore.photoKeyStyleConfig(ctx)
                        imgAlphaPct = ThemeStore.imageAlpha(ctx)
                        imgDimPct = ThemeStore.imageDim(ctx)
                        localPreviewTick++
                        onChanged()
                    },
                    onMatchActivePhoto = { item ->
                        ThemeStore.applyPhotoWallpaperSuggestion(ctx, item)
                        photoStyleConfig = ThemeStore.photoKeyStyleConfig(ctx)
                        imgAlphaPct = ThemeStore.imageAlpha(ctx)
                        imgDimPct = ThemeStore.imageDim(ctx)
                        localPreviewTick++
                        onChanged()
                        onShowMessage(
                            if (isBn) "ছবির সাথে রঙ ম্যাচ করা হয়েছে"
                            else "Matched key colors to ${item.localizedTitle(false)}",
                        )
                    },
                    onChangeAlpha = { pct ->
                        imgAlphaPct = pct
                        ThemeStore.setImageAlpha(ctx, pct)
                        localPreviewTick++
                        onChanged()
                    },
                    onChangeDim = { pct ->
                        imgDimPct = pct
                        ThemeStore.setImageDim(ctx, pct)
                        localPreviewTick++
                        onChanged()
                    },
                    onDesignAiWithPhoto = onDesignAiWithPhoto?.let { handler ->
                        { item ->
                            scope.launch {
                                val attached = withContext(Dispatchers.IO) {
                                    AiWallpaperMediaManager.buildAttachedFromPhotoWallpaperSync(ctx, item, applyAsBackdrop = true)
                                }
                                if (attached != null) {
                                    handler(attached)
                                } else {
                                    onShowMessage(if (isBn) "ছবিটি AI স্টুডিওতে আনা যায়নি" else "Could not open photo in AI Studio")
                                }
                            }
                        }
                    },
                )
            } else if (wallpaperTab == 2) {
                ImageWallpapersTabContent(
                    isBn = isBn,
                    savedImages = savedImages,
                    activeImageId = activeImageId,
                    isImageThemeSelected = isImageThemeSelected,
                    imgAlphaPct = imgAlphaPct,
                    imgDimPct = imgDimPct,
                    refreshRevision = localPreviewTick + refreshKey,
                    onPickPhoto = {
                        LauncherIconController.markExternalPickerStarted()
                        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onApplyImage = { item ->
                        if (ImageWallpaperRepository.apply(ctx, item)) {
                            activeImageId = item.id
                            activePhotoWallpaperId = null
                            selectedThemeId = Themes.CUSTOM_ID
                            localPreviewTick++
                            onChanged()
                            onShowMessage(
                                if (isBn) "🖼️ চালু হয়েছে: ${item.title}"
                                else "🖼️ Applied photo: ${item.title}",
                            )
                        }
                    },
                    onDeleteImage = { item ->
                        ImageWallpaperRepository.delete(ctx, item.id)
                        savedImages = ImageWallpaperRepository.list(ctx)
                        activeImageId = ImageWallpaperRepository.activeId(ctx)
                        selectedThemeId = ThemeStore.selectedId(ctx)
                        localPreviewTick++
                        onChanged()
                        onShowMessage(if (isBn) "ছবির ওয়ালপেপার মুছে ফেলা হয়েছে" else "Removed photo wallpaper")
                    },
                    onChangeAlpha = { pct ->
                        imgAlphaPct = pct
                        ThemeStore.setImageAlpha(ctx, pct)
                        localPreviewTick++
                        onChanged()
                    },
                    onChangeDim = { pct ->
                        imgDimPct = pct
                        ThemeStore.setImageDim(ctx, pct)
                        localPreviewTick++
                        onChanged()
                    },
                    onDesignAiWithPhoto = onDesignAiWithPhoto?.let { handler ->
                        { item ->
                            scope.launch {
                                val attached = withContext(Dispatchers.IO) {
                                    AiWallpaperMediaManager.buildAttachedFromSavedImage(ctx, item, applyAsBackdrop = true)
                                }
                                if (attached != null) {
                                    handler(attached)
                                } else {
                                    onShowMessage(if (isBn) "ছবিটি AI-এর জন্য প্রস্তুত করা যায়নি" else "Could not open image in AI Studio")
                                }
                            }
                        }
                    },
                )
            } else {
                if (isLiveThemeSelected) {
                    LiveStudioMiniKeyboardPreview(
                        refreshRevision = localPreviewTick + refreshKey,
                        wallpaperTitle = styleConfig.activeWallpaperTitle,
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
                        onClick = { selectedCategory = "all" },
                        label = { Text(if (isBn) "সব (${catalog.items.size})" else "All (${catalog.items.size})") },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("live_cat_all"),
                    )
                    catalog.categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory.equals(cat.id, ignoreCase = true),
                            onClick = { selectedCategory = cat.id },
                            label = { Text(cat.localizedLabel(isBn), maxLines = 1) },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("live_cat_${cat.id}"),
                        )
                    }
                }
            }

            if (visibleWallpapers.isEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("live_wallpaper_empty_card"),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = when {
                                isSyncing -> if (isBn) "naxxivo.online থেকে ভিডিও গ্যালারি আনা হচ্ছে..." else "Fetching live wallpapers from naxxivo.online..."
                                !catalog.errorMessage.isNullOrBlank() -> if (isBn) {
                                    "অনলাইন গ্যালারি পাওয়া যায়নি (${catalog.errorMessage})"
                                } else {
                                    "Could not load online gallery (${catalog.errorMessage})"
                                }
                                else -> if (isBn) {
                                    "naxxivo.online/wallpapers.json থেকে লাইভ ওয়ালপেপার লোড করতে সিঙ্ক করুন।"
                                } else {
                                    "Sync naxxivo.online/wallpapers.json to browse lightweight looping video themes."
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FilledTonalButton(
                            onClick = {
                                scope.launch { LiveWallpaperRepository.syncIfDue(ctx, force = true) }
                            },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("live_wallpaper_retry_btn"),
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
                    modifier = Modifier.fillMaxWidth().testTag("live_wallpaper_grid_2col"),
                ) {
                    visibleWallpapers.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            pair.forEach { item ->
                                val safeId = LiveWallpaperRepository.sanitizeId(item.id)
                                val isSaved = safeId in downloadedIds
                                val isActive = isLiveThemeSelected && styleConfig.activeWallpaperId == safeId
                                val dlState = downloadStates[safeId] ?: LiveWallpaperDownloadState.Idle

                                Box(modifier = Modifier.weight(1f)) {
                                    LiveWallpaperGalleryCard(
                                        item = item,
                                        isBn = isBn,
                                        isDownloaded = isSaved,
                                        isActive = isActive,
                                        downloadState = dlState,
                                        modifier = Modifier.fillMaxWidth(),
                                        onSelectOrDownload = {
                                            scope.launch {
                                                if (isSaved) {
                                                    LiveWallpaperRepository.applyWallpaper(ctx, item)
                                                    selectedThemeId = Themes.LIVE_VIDEO_ID
                                                    styleConfig = ThemeStore.liveKeyStyleConfig(ctx)
                                                    localPreviewTick++
                                                    onChanged()
                                                    onShowMessage(
                                                        if (isBn) "🎬 চালু হয়েছে: ${item.localizedTitle(true)}"
                                                        else "🎬 Applied: ${item.localizedTitle(false)}"
                                                    )
                                                } else {
                                                    val res = LiveWallpaperRepository.downloadWallpaper(ctx, item)
                                                    res.onSuccess {
                                                        LiveWallpaperRepository.applyWallpaper(ctx, item)
                                                        selectedThemeId = Themes.LIVE_VIDEO_ID
                                                        styleConfig = ThemeStore.liveKeyStyleConfig(ctx)
                                                        localPreviewTick++
                                                        onChanged()
                                                        Toast.makeText(
                                                            ctx,
                                                            if (isBn) "✓ ডাউনলোড ও সেট সম্পন্ন (অফলাইনেও চলবে)"
                                                            else "✓ Saved offline & applied to keyboard",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }.onFailure { err ->
                                                        onShowMessage(
                                                            if (isBn) "ডাউনলোড ব্যর্থ: ${err.message ?: "Error"}"
                                                            else "Download failed: ${err.message ?: "Network error"}"
                                                        )
                                                    }
                                                }
                                            }
                                        },
                                        onDeleteOffline = {
                                            LiveWallpaperRepository.deleteDownloadedWallpaper(ctx, item.id)
                                            selectedThemeId = ThemeStore.selectedId(ctx)
                                            styleConfig = ThemeStore.liveKeyStyleConfig(ctx)
                                            localPreviewTick++
                                            onChanged()
                                            onShowMessage(
                                                if (isBn) "অফলাইন ভিডিও মুছে ফেলা হয়েছে"
                                                else "Removed offline video"
                                            )
                                        },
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

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (isBn) "🎨 কী-স্টাইল স্টুডিও (লাইভ ম্যাচ)" else "🎨 Live Key Style Studio",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                TextButton(
                    onClick = { studioExpanded = !studioExpanded },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("live_studio_toggle_btn"),
                ) {
                    Text(if (studioExpanded) (if (isBn) "লুকান" else "Collapse") else (if (isBn) "কাস্টমাইজ" else "Customize"))
                }
            }

            // 4 Quick Preset Chips always one tap away
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LiveKeyPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = styleConfig.preset == preset,
                        onClick = {
                            saveAndApplyLiveStyle(
                                styleConfig.copy(
                                    preset = preset,
                                    keyAlphaPct = preset.defaultAlpha,
                                    bgDimPct = preset.defaultDim,
                                    borderDp = preset.defaultBorderDp,
                                    shadowDp = preset.defaultShadowDp,
                                    radiusDp = preset.defaultRadiusDp,
                                    autoMatched = false,
                                )
                            )
                        },
                        leadingIcon = if (styleConfig.preset == preset) {
                            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        label = { Text(preset.label(isBn), maxLines = 1) },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("live_preset_${preset.id}"),
                    )
                }

                if (activeWallpaper != null) {
                    OutlinedButton(
                        onClick = {
                            ThemeStore.applyLiveWallpaperSuggestion(ctx, activeWallpaper)
                            styleConfig = ThemeStore.liveKeyStyleConfig(ctx)
                            localPreviewTick++
                            onChanged()
                            onShowMessage(
                                if (isBn) "ওয়ালপেপারের রঙের সাথে ম্যাচ করা হয়েছে"
                                else "Matched colors & style to ${activeWallpaper.localizedTitle(false)}"
                            )
                        },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("live_match_wallpaper_btn"),
                    ) {
                        Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isBn) "অটো ম্যাচ" else "Match Wallpaper")
                    }
                }
            }

            AnimatedVisibility(visible = studioExpanded) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth().testTag("live_style_sliders_box"),
                ) {
                    LiveStyleSliderRow(
                        label = if (isBn) "বোতামের স্বচ্ছতা: ${styleConfig.keyAlphaPct}%" else "Key Opacity: ${styleConfig.keyAlphaPct}%",
                        value = styleConfig.keyAlphaPct.toFloat(),
                        valueRange = ThemeStore.MIN_LIVE_ALPHA.toFloat()..ThemeStore.MAX_LIVE_ALPHA.toFloat(),
                        testTag = "live_slider_opacity",
                        onValueChange = { v ->
                            saveAndApplyLiveStyle(
                                styleConfig.copy(
                                    keyAlphaPct = v.roundToInt().coerceIn(ThemeStore.MIN_LIVE_ALPHA, ThemeStore.MAX_LIVE_ALPHA),
                                    autoMatched = false,
                                )
                            )
                        },
                    )
                    LiveStyleSliderRow(
                        label = if (isBn) "ভিডিও ডিম / অন্ধকার: ${styleConfig.bgDimPct}%" else "Wallpaper Dim: ${styleConfig.bgDimPct}%",
                        value = styleConfig.bgDimPct.toFloat(),
                        valueRange = 0f..ThemeStore.MAX_LIVE_DIM.toFloat(),
                        testTag = "live_slider_dim",
                        onValueChange = { v ->
                            saveAndApplyLiveStyle(
                                styleConfig.copy(
                                    bgDimPct = v.roundToInt().coerceIn(0, ThemeStore.MAX_LIVE_DIM),
                                    autoMatched = false,
                                )
                            )
                        },
                    )
                    LiveStyleSliderRow(
                        label = if (isBn) {
                            "বর্ডার পুরুত্ব: ${String.format("%.1f", styleConfig.borderDp)} dp"
                        } else {
                            "Border Width: ${String.format("%.1f", styleConfig.borderDp)} dp"
                        },
                        value = styleConfig.borderDp,
                        valueRange = 0f..3.5f,
                        testTag = "live_slider_border",
                        onValueChange = { v ->
                            saveAndApplyLiveStyle(
                                styleConfig.copy(
                                    borderDp = (v * 10f).roundToInt() / 10f,
                                    autoMatched = false,
                                )
                            )
                        },
                    )
                    LiveStyleSliderRow(
                        label = if (isBn) {
                            "৩ডি / ছায়ার গভীরতা: ${String.format("%.1f", styleConfig.shadowDp)} dp"
                        } else {
                            "3D / Shadow Depth: ${String.format("%.1f", styleConfig.shadowDp)} dp"
                        },
                        value = styleConfig.shadowDp,
                        valueRange = 0f..6.0f,
                        testTag = "live_slider_shadow",
                        onValueChange = { v ->
                            saveAndApplyLiveStyle(
                                styleConfig.copy(
                                    shadowDp = (v * 10f).roundToInt() / 10f,
                                    autoMatched = false,
                                )
                            )
                        },
                    )
                    LiveStyleSliderRow(
                        label = if (isBn) {
                            "কোণার রাউন্ড: ${styleConfig.radiusDp.roundToInt()} dp"
                        } else {
                            "Corner Radius: ${styleConfig.radiusDp.roundToInt()} dp"
                        },
                        value = styleConfig.radiusDp,
                        valueRange = 2f..18f,
                        testTag = "live_slider_radius",
                        onValueChange = { v ->
                            saveAndApplyLiveStyle(
                                styleConfig.copy(
                                    radiusDp = v.roundToInt().toFloat(),
                                    autoMatched = false,
                                )
                            )
                        },
                    )

                    LiveSwatchPickerRow(
                        title = if (isBn) "কী-টিন্ট রঙ" else "Key Tint",
                        swatches = KEY_TINT_SWATCHES,
                        selectedColor = styleConfig.keyTintColor,
                        tagPrefix = "live_swatch_key",
                        onSelect = { col ->
                            saveAndApplyLiveStyle(styleConfig.copy(keyTintColor = col, autoMatched = false))
                        },
                    )
                    LiveSwatchPickerRow(
                        title = if (isBn) "অ্যাক্সেন্ট / স্পেশাল কী" else "Accent & Enter Glow",
                        swatches = ACCENT_SWATCHES,
                        selectedColor = styleConfig.accentColor,
                        tagPrefix = "live_swatch_accent",
                        onSelect = { col ->
                            saveAndApplyLiveStyle(styleConfig.copy(accentColor = col, autoMatched = false))
                        },
                    )
                    LiveSwatchPickerRow(
                        title = if (isBn) "বর্ডার গ্লো" else "Border Glow",
                        swatches = BORDER_SWATCHES,
                        selectedColor = styleConfig.borderColor,
                        tagPrefix = "live_swatch_border",
                        onSelect = { col ->
                            saveAndApplyLiveStyle(styleConfig.copy(borderColor = col, autoMatched = false))
                        },
                    )
                    LiveSwatchPickerRow(
                        title = if (isBn) "অক্ষরের রঙ" else "Key Text Color",
                        swatches = TEXT_SWATCHES,
                        selectedColor = styleConfig.textColor,
                        tagPrefix = "live_swatch_text",
                        onSelect = { col ->
                            saveAndApplyLiveStyle(styleConfig.copy(textColor = col, autoMatched = false))
                        },
                    )
                }
            }
            } // end Live Videos tab branch
        }
    }
}

@Composable
private fun ImageWallpapersTabContent(
    isBn: Boolean,
    savedImages: List<SavedImageWallpaper>,
    activeImageId: String?,
    isImageThemeSelected: Boolean,
    imgAlphaPct: Int,
    imgDimPct: Int,
    refreshRevision: Int,
    onPickPhoto: () -> Unit,
    onApplyImage: (SavedImageWallpaper) -> Unit,
    onDeleteImage: (SavedImageWallpaper) -> Unit,
    onChangeAlpha: (Int) -> Unit,
    onChangeDim: (Int) -> Unit,
    onDesignAiWithPhoto: ((SavedImageWallpaper) -> Unit)?,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth().testTag("image_wp_tab_content"),
    ) {
        if (isImageThemeSelected) {
            val activeTitle = savedImages.firstOrNull { it.id == activeImageId }?.title
                ?: if (isBn) "আমার ছবি" else "Custom Photo"
            LiveStudioMiniKeyboardPreview(
                refreshRevision = refreshRevision,
                wallpaperTitle = activeTitle,
                isBn = isBn,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onPickPhoto,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("image_wp_pick_btn"),
            ) {
                Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isBn) "গ্যালারি থেকে ছবি নিন" else "Pick Photo from Gallery",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (savedImages.isEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("image_wp_empty_card"),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = if (isBn) {
                            "এখনো কোনো ছবি যোগ করা হয়নি। উপরের বাটন থেকে ছবি নিলে কিবোর্ডের পেছনে সেট হবে এবং সরাসরি AI দিয়ে সেই ছবির সাথে ম্যাচিং থিমও বানাতে পারবেন।"
                        } else {
                            "No saved image wallpapers yet. Pick any photo above to mount it behind your keys or hand it to AI Theme Studio to match its colors & glow."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().testTag("image_wp_grid_2col"),
            ) {
                savedImages.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        pair.forEach { item ->
                            val isActive = isImageThemeSelected && (activeImageId == item.id || (activeImageId == null && item == savedImages.first()))
                            Box(modifier = Modifier.weight(1f)) {
                                ImageWallpaperGalleryCard(
                                    item = item,
                                    isBn = isBn,
                                    isActive = isActive,
                                    onApply = { onApplyImage(item) },
                                    onDelete = { onDeleteImage(item) },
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

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            LiveStyleSliderRow(
                label = if (isBn) "বোতামের স্বচ্ছতা: $imgAlphaPct%" else "Key Opacity: $imgAlphaPct%",
                value = imgAlphaPct.toFloat(),
                valueRange = ThemeStore.MIN_ALPHA.toFloat()..ThemeStore.MAX_ALPHA.toFloat(),
                testTag = "image_wp_alpha_slider",
                onValueChange = { v -> onChangeAlpha(v.roundToInt()) },
            )
            LiveStyleSliderRow(
                label = if (isBn) "ছবির ডিম / অন্ধকার: $imgDimPct%" else "Photo Dim: $imgDimPct%",
                value = imgDimPct.toFloat(),
                valueRange = 0f..70f,
                testTag = "image_wp_dim_slider",
                onValueChange = { v -> onChangeDim(v.roundToInt()) },
            )

            val preferredForAi = savedImages.firstOrNull { it.id == activeImageId } ?: savedImages.firstOrNull()
            if (preferredForAi != null && onDesignAiWithPhoto != null) {
                FilledTonalButton(
                    onClick = { onDesignAiWithPhoto(preferredForAi) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("image_wp_ai_design_btn"),
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isBn) "✨ ছবিটি দিয়ে AI কাস্টম থিম বানান" else "✨ Design AI Theme from Photo",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ImageWallpaperGalleryCard(
    item: SavedImageWallpaper,
    isBn: Boolean,
    isActive: Boolean,
    onApply: () -> Unit,
    onDelete: () -> Unit,
    onAiDesign: (() -> Unit)?,
) {
    val thumbBitmap by produceState<Bitmap?>(initialValue = null, key1 = item.id, key2 = item.filePath) {
        value = withContext(Dispatchers.IO) {
            AiWallpaperMediaManager.loadBitmapScaled(item.filePath, maxEdgePx = 360)
        }
    }
    val borderStroke = if (isActive) {
        BorderStroke(2.2.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = borderStroke,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onApply)
            .testTag("image_wp_card_${item.id}"),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                if (thumbBitmap != null && !thumbBitmap!!.isRecycled) {
                    Image(
                        bitmap = thumbBitmap!!.asImageBitmap(),
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.68f)),
                            ),
                        ),
                )
                if (isActive) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                    ) {
                        Text(
                            text = if (isBn) "চালু ✓" else "Active ✓",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onApply,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("image_wp_apply_${item.id}"),
                ) {
                    Text(
                        text = if (isActive) (if (isBn) "চালু ✓" else "Active") else (if (isBn) "ব্যবহার" else "Apply"),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                }
                if (onAiDesign != null) {
                    IconButton(
                        onClick = onAiDesign,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("image_wp_ai_btn_${item.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = if (isBn) "AI দিয়ে থিম বানান" else "Design AI theme from photo",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("image_wp_delete_${item.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = if (isBn) "ছবি মুছুন" else "Delete photo wallpaper",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun LiveStudioMiniKeyboardPreview(
    refreshRevision: Int,
    wallpaperTitle: String,
    isBn: Boolean,
) {
    val ctx = LocalContext.current
    val rows = remember { Layouts.english(false) }

    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth().testTag("live_studio_mini_preview"),
    ) {
        Text(
            text = if (isBn) {
                "লাইভ প্রিভিউ${if (wallpaperTitle.isNotBlank()) " · $wallpaperTitle" else ""}"
            } else {
                "Live Preview${if (wallpaperTitle.isNotBlank()) " · $wallpaperTitle" else ""}"
            },
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
        ) {
            var hostRef by remember { mutableStateOf<KeyboardHostLayout?>(null) }
            DisposableEffect(Unit) {
                onDispose { hostRef?.pauseLiveVideo() }
            }
            AndroidView(
                modifier = Modifier.fillMaxWidth(),
                factory = { context ->
                    KeyboardHostLayout(context).apply {
                        keyboardView.setLayout(rows, "English", 0.90f)
                        reloadTheme()
                        hostRef = this
                    }
                },
                update = { host ->
                    hostRef = host
                    if (host.tag != refreshRevision) {
                        host.tag = refreshRevision
                        host.reloadTheme()
                        host.keyboardView.setLayout(rows, "English", 0.90f)
                    }
                },
            )
        }
    }
}

@Composable
private fun LiveWallpaperGalleryCard(
    item: LiveWallpaperItem,
    isBn: Boolean,
    isDownloaded: Boolean,
    isActive: Boolean,
    downloadState: LiveWallpaperDownloadState,
    modifier: Modifier = Modifier,
    onSelectOrDownload: () -> Unit,
    onDeleteOffline: () -> Unit,
) {
    val ctx = LocalContext.current
    val thumbBitmap by produceState<Bitmap?>(initialValue = null, key1 = item.id, key2 = item.thumbnailUrl) {
        value = withContext(Dispatchers.IO) {
            LiveWallpaperRepository.loadOrDownloadThumbnail(ctx, item, targetWidthPx = 360)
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
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(enabled = downloadState !is LiveWallpaperDownloadState.Downloading, onClick = onSelectOrDownload)
            .testTag("live_wallpaper_card_${item.id}"),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(106.dp)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(item.accentColor), Color(item.keyTintColor), Color(item.secondaryColor))
                        )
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
                                colors = listOf(Color.Black.copy(alpha = 0.25f), Color.Transparent, Color.Black.copy(alpha = 0.72f))
                            )
                        )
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
                            text = item.formattedDuration(),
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
                    is LiveWallpaperDownloadState.Downloading -> {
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
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Button(
                                onClick = onSelectOrDownload,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("live_wp_action_${item.id}"),
                            ) {
                                if (!isDownloaded) {
                                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                }
                                Text(
                                    text = when {
                                        isActive -> if (isBn) "চালু ✓" else "Active"
                                        isDownloaded -> if (isBn) "ব্যবহার" else "Apply"
                                        else -> if (isBn) "ডাউনলোড" else "Apply"
                                    },
                                    maxLines = 1,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                            if (isDownloaded) {
                                IconButton(
                                    onClick = onDeleteOffline,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("live_wp_delete_${item.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = if (isBn) "অফলাইন ভিডিও মুছুন" else "Delete offline wallpaper",
                                        tint = MaterialTheme.colorScheme.error,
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

@Composable
internal fun LiveStyleSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    testTag: String,
    onValueChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier.fillMaxWidth().testTag(testTag),
        )
    }
}

@Composable
private fun LiveSwatchPickerRow(
    title: String,
    swatches: List<StudioColorSwatch>,
    selectedColor: Int,
    tagPrefix: String,
    onSelect: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            swatches.forEachIndexed { idx, sw ->
                val active = sw.colorInt == selectedColor
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable { onSelect(sw.colorInt) }
                        .semantics { contentDescription = "$title: ${sw.label}" }
                        .testTag("${tagPrefix}_$idx"),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(sw.colorInt))
                            .border(
                                width = if (active) 3.dp else 1.2.dp,
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                shape = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (active) {
                            val isBright = (((sw.colorInt shr 16) and 0xFF) + ((sw.colorInt shr 8) and 0xFF) + (sw.colorInt and 0xFF)) > 400
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = if (isBright) Color.Black else Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
