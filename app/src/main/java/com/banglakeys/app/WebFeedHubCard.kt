package com.banglakeys.app

import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WebFeedNewsHubCard(
  isBn: Boolean,
  highlightUpdates: Boolean = false,
  onShowSnackbar: (String) -> Unit = {},
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val snapshot by WebFeedRepository.snapshot.collectAsState()
  val isFeedSyncing by WebFeedRepository.isSyncing.collectAsState()
  val hasUnread by WebFeedRepository.hasUnread.collectAsState()
  val webStickers by WebStickerRepository.stickers.collectAsState()
  val isStickersSyncing by WebStickerRepository.isSyncing.collectAsState()
  val isSyncing = isFeedSyncing || isStickersSyncing

  var selectedCategory by rememberSaveable { mutableStateOf<WebFeedCategory?>(null) }
  var showAllItems by rememberSaveable { mutableStateOf(highlightUpdates) }

  LaunchedEffect(highlightUpdates) {
    WebFeedRepository.loadCached(context)
    WebStickerRepository.loadCached(context)
    val feedDeferred = async { WebFeedRepository.syncIfDue(context, force = highlightUpdates) }
    val stickersDeferred = async { WebStickerRepository.syncIfDue(context, force = highlightUpdates) }
    val res = feedDeferred.await()
    stickersDeferred.await()
    if (highlightUpdates && res.items.isNotEmpty()) {
      WebFeedRepository.markAllSeen(context)
    }
  }

  val baseUrl = AssistantPrefs.DEFAULT_FEED_BASE_URL

  ElevatedCard(
    modifier = Modifier
      .fillMaxWidth()
      .animateContentSize()
      .testTag("web_feed_hub_card"),
    colors = CardDefaults.elevatedCardColors(
      containerColor = if (highlightUpdates) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
      } else {
        MaterialTheme.colorScheme.surfaceContainerLow
      },
    ),
    shape = RoundedCornerShape(24.dp),
  ) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Header bar: Title + NEW badge + Web Stickers count badge + Sync button
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            SectionTitle(
              icon = Icons.Filled.Campaign,
              title = if (isBn) "অফিশিয়াল আপডেট হাব" else "Official Updates Hub",
            )
            if (hasUnread) {
              Surface(
                color = MaterialTheme.colorScheme.primary,
                shape = RoundedCornerShape(99.dp),
                modifier = Modifier.testTag("web_feed_unread_badge"),
              ) {
                Text(
                  text = if (isBn) "নতুন" else "NEW",
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onPrimary,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
              }
            }
          }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Surface(
              color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
              shape = RoundedCornerShape(99.dp),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.Verified,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(12.dp),
                )
                Text(
                  text = "naxxivo.online",
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
              }
            }
            if (webStickers.isNotEmpty()) {
              Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.78f),
                shape = RoundedCornerShape(99.dp),
                modifier = Modifier.testTag("web_feed_sticker_count_pill"),
              ) {
                Text(
                  text = if (isBn) "🌐 ${webStickers.size} স্টিকার" else "🌐 ${webStickers.size} Stickers",
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Medium,
                  color = MaterialTheme.colorScheme.onTertiaryContainer,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
              }
            }
          }
        }

        Surface(
          color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
          shape = CircleShape,
        ) {
          IconButton(
            onClick = {
              scope.launch {
                val feedJob = async { WebFeedRepository.forceRefreshOfficialPortal(context) }
                val stickersJob = async { WebStickerRepository.syncIfDue(context, force = true) }
                val res = feedJob.await()
                val stRes = stickersJob.await()
                val msg = if (res.errorMessage == null && (res.items.isNotEmpty() || stRes.stickers.isNotEmpty())) {
                  if (isBn) {
                    "✓ ${res.items.size}টি পোস্ট ও ${stRes.stickers.size}টি স্টিকার সিঙ্ক হয়েছে"
                  } else {
                    "✓ Synced ${res.items.size} posts & ${stRes.stickers.size} stickers"
                  }
                } else {
                  res.errorMessage ?: if (isBn) "এখন কোনো নতুন পোস্ট নেই" else "No items returned"
                }
                onShowSnackbar(msg)
              }
            },
            enabled = !isSyncing,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("web_feed_sync_button"),
          ) {
            if (isSyncing) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
              Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = if (isBn) "রিফ্রেশ করুন" else "Sync updates",
                tint = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }
      }

      // Spotlight Hero Card
      val banner = snapshot?.latestBanner
      if (banner != null) {
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer,
          shape = RoundedCornerShape(18.dp),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)),
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable {
              WebFeedRepository.markAllSeen(context)
              WebFeedRepository.openUrlInBrowser(context, banner.url, baseUrl)
            }
            .testTag("web_feed_banner_card"),
        ) {
          Box(
            modifier = Modifier
              .background(
                Brush.linearGradient(
                  colors = listOf(
                    MaterialTheme.colorScheme.primaryContainer,
                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f),
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                  ),
                ),
              )
              .padding(16.dp),
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Surface(
                  color = MaterialTheme.colorScheme.primary,
                  shape = RoundedCornerShape(99.dp),
                ) {
                  Text(
                    text = "${banner.category.emoji} ${banner.badge}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                  )
                }
                Surface(
                  color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                  shape = RoundedCornerShape(99.dp),
                ) {
                  Text(
                    text = if (isBn) "পড়ুন ↗" else "Read ↗",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                  )
                }
              }
              Text(
                text = banner.resolvedTitle(isBn),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
              val sub = banner.resolvedSubtitle(isBn)
              if (sub.isNotBlank()) {
                Text(
                  text = sub,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.90f),
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }

      // Category filter pills
      val allItems = snapshot?.items.orEmpty()
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        FilterChip(
          selected = selectedCategory == null,
          onClick = { selectedCategory = null },
          label = {
            Text(
              if (allItems.isNotEmpty()) {
                if (isBn) "সব (${allItems.size})" else "All (${allItems.size})"
              } else {
                if (isBn) "সব" else "All"
              },
            )
          },
          modifier = Modifier.minimumInteractiveComponentSize().testTag("feed_filter_all"),
        )
        WebFeedCategory.entries.forEach { cat ->
          val count = allItems.count { it.category == cat }
          FilterChip(
            selected = selectedCategory == cat,
            onClick = { selectedCategory = cat },
            label = {
              Text(
                if (count > 0) "${cat.emoji} ${cat.label(isBn)} ($count)"
                else "${cat.emoji} ${cat.label(isBn)}",
              )
            },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("feed_filter_${cat.id}"),
          )
        }
        if (hasUnread) {
          AssistChip(
            onClick = { WebFeedRepository.markAllSeen(context) },
            leadingIcon = { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) },
            label = { Text(if (isBn) "পড়া হয়েছে" else "Mark Read") },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("feed_mark_read_chip"),
          )
        }
      }

      val filtered = remember(allItems, selectedCategory) {
        if (selectedCategory == null) allItems else allItems.filter { it.category == selectedCategory }
      }

      if (filtered.isEmpty()) {
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth().testTag("web_feed_empty_state"),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = when {
                isSyncing -> if (isBn) "naxxivo.online থেকে নতুন আপডেট ও স্টিকার লোড হচ্ছে..." else "Syncing latest updates & stickers from naxxivo.online..."
                snapshot?.errorMessage != null -> if (isBn) {
                  "অফলাইন বা সার্ভার পাওয়া যায়নি (${snapshot?.errorMessage}) — রিফ্রেশ চাপুন বা নিচের পেজ খুলুন।"
                } else {
                  "Offline or server unreachable (${snapshot?.errorMessage}) — tap Refresh or open naxxivo.online below."
                }
                else -> if (isBn) {
                  "অফিশিয়াল পোর্টাল naxxivo.online থেকে নিউজ, ফিচার ও স্টিকার লোড করতে রিফ্রেশ চাপুন।"
                } else {
                  "Tap Refresh to load News, Features, Updates & Stickers from naxxivo.online."
                }
              },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      } else {
        val visibleItems = if (showAllItems) filtered else filtered.take(3)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          visibleItems.forEach { item ->
            WebFeedItemCard(
              item = item,
              isBn = isBn,
              onOpen = {
                WebFeedRepository.markAllSeen(context)
                WebFeedRepository.openUrlInBrowser(context, item.url, baseUrl)
              },
            )
          }
        }
        if (filtered.size > 3) {
          TextButton(
            onClick = { showAllItems = !showAllItems },
            modifier = Modifier.align(Alignment.End).minimumInteractiveComponentSize(),
          ) {
            Text(
              if (showAllItems) {
                if (isBn) "কম দেখান" else "Show Less"
              } else {
                if (isBn) "সবগুলো দেখুন (${filtered.size})" else "Show All (${filtered.size})"
              },
            )
          }
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

      // Clean Official Quick Links (naxxivo.online) — no editable URL box
      OfficialPortalQuickLinksRow(isBn = isBn, baseUrl = baseUrl)

      val statusLabel = buildString {
        append(if (isBn) "অফিশিয়াল পোর্টাল: naxxivo.online" else "Official Portal: naxxivo.online")
        snapshot?.let { s ->
          append(" · ${s.sourceKind.id}")
          if (s.feedRevision > 0) append(" #${s.feedRevision}")
        }
        if (webStickers.isNotEmpty()) {
          append(" · ${webStickers.size} stickers")
        }
      }
      Text(
        text = statusLabel,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OfficialPortalQuickLinksRow(
  isBn: Boolean,
  baseUrl: String,
) {
  val context = LocalContext.current
  val links = remember(baseUrl, isBn) {
    listOf(
      Triple("📰 ${if (isBn) "নিউজ" else "News"}", WebFeedRepository.pageUrlForCategory(WebFeedCategory.NEWS, baseUrl), "news"),
      Triple("✨ ${if (isBn) "ফিচার" else "Features"}", WebFeedRepository.pageUrlForCategory(WebFeedCategory.FEATURE, baseUrl), "features"),
      Triple("🚀 ${if (isBn) "আপডেট" else "Updates"}", WebFeedRepository.pageUrlForCategory(WebFeedCategory.UPDATE, baseUrl), "update"),
      Triple("🎨 ${if (isBn) "স্টিকার" else "Stickers"}", WebFeedRepository.stickersPageUrl(baseUrl), "stickers"),
    )
  }
  FlowRow(
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    links.forEach { (label, targetUrl, slug) ->
      AssistChip(
        onClick = { WebFeedRepository.openUrlInBrowser(context, targetUrl, baseUrl) },
        label = { Text(label) },
        trailingIcon = {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
            contentDescription = null,
            modifier = Modifier.size(13.dp),
          )
        },
        modifier = Modifier.minimumInteractiveComponentSize().testTag("official_portal_chip_$slug"),
      )
    }
  }
}

@Composable
private fun WebFeedItemCard(
  item: WebFeedItem,
  isBn: Boolean,
  onOpen: () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    shape = RoundedCornerShape(16.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(16.dp))
      .clickable(onClick = onOpen)
      .testTag("web_feed_item_${item.id}"),
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(8.dp),
          ) {
            Text(
              text = "${item.category.emoji} ${item.category.label(isBn)}",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            )
          }
          if (item.versionTag.isNotBlank()) {
            Surface(
              color = MaterialTheme.colorScheme.tertiaryContainer,
              shape = RoundedCornerShape(8.dp),
            ) {
              Text(
                text = item.versionTag,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
              )
            }
          }
          if (item.publishedAt.isNotBlank()) {
            Text(
              text = item.publishedAt,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        Text(
          text = item.resolvedTitle(isBn),
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = item.resolvedSummary(isBn),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 3,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Icon(
        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
        contentDescription = if (isBn) "পোস্ট খুলুন" else "Open post",
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}

@Composable
fun WebFeedPortalSettingsCard(
  isBn: Boolean,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val snapshot by WebFeedRepository.snapshot.collectAsState()
  val isFeedSyncing by WebFeedRepository.isSyncing.collectAsState()
  val webStickers by WebStickerRepository.stickers.collectAsState()
  val isStickersSyncing by WebStickerRepository.isSyncing.collectAsState()
  val isSyncing = isFeedSyncing || isStickersSyncing

  var notifyKeyboard by remember { mutableStateOf(AssistantPrefs.webFeedNotifyInKeyboard(context)) }
  val officialUrl = AssistantPrefs.DEFAULT_FEED_BASE_URL

  LaunchedEffect(Unit) {
    WebFeedRepository.loadCached(context)
    WebStickerRepository.loadCached(context)
  }

  ElevatedCard(
    modifier = Modifier
      .fillMaxWidth()
      .animateContentSize()
      .testTag("web_feed_settings_card"),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    shape = RoundedCornerShape(24.dp),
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
        SectionTitle(
          icon = Icons.Filled.Language,
          title = if (isBn) "অফিশিয়াল আপডেট ও ওয়েব স্টিকার" else "Official Updates & Web Stickers",
        )
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer,
          shape = RoundedCornerShape(99.dp),
          modifier = Modifier.testTag("official_domain_verified_badge"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Verified,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(14.dp),
            )
            Text(
              text = "naxxivo.online",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
          }
        }
      }

      Text(
        text = if (isBn) {
          "অফিশিয়াল পোর্টাল www.naxxivo.online থেকে রিয়েল-টাইম নিউজ, ফিচার আপডেট এবং নতুন EMO ওয়েব স্টিকার প্যাক সরাসরি কিবোর্ডে সিঙ্ক হয়।"
        } else {
          "Automatically syncs live updates, release notes (/feed.json) and Web Sticker packs (/stickers.json) from www.naxxivo.online."
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      // Compact metrics row
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.weight(1f),
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Text(
              text = if (isBn) "আপডেট পোস্ট" else "Feed Posts",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = "${snapshot?.items?.size ?: 0}",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.weight(1f),
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Text(
              text = if (isBn) "ওয়েব স্টিকার" else "Web Stickers",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = "${webStickers.size}",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }

      Button(
        onClick = {
          scope.launch {
            val feedJob = async { WebFeedRepository.forceRefreshOfficialPortal(context) }
            val stickersJob = async { WebStickerRepository.syncIfDue(context, force = true) }
            val res = feedJob.await()
            val stRes = stickersJob.await()
            val msg = if (res.errorMessage == null && (res.items.isNotEmpty() || stRes.stickers.isNotEmpty())) {
              if (isBn) "✓ ${res.items.size}টি আপডেট ও ${stRes.stickers.size}টি স্টিকার সিঙ্ক হয়েছে"
              else "✓ Synced ${res.items.size} updates & ${stRes.stickers.size} stickers"
            } else {
              res.errorMessage ?: stRes.errorMessage ?: if (isBn) "সিঙ্ক ব্যর্থ হয়েছে" else "Sync returned no items"
            }
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
          }
        },
        enabled = !isSyncing,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("web_feed_save_sync_button"),
      ) {
        if (isSyncing) {
          CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.onPrimary,
          )
        } else {
          Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = if (isBn) "আপডেট ও স্টিকার সিঙ্ক করুন" else "Sync Updates & Stickers",
          maxLines = 1,
        )
      }

      OfficialPortalQuickLinksRow(isBn = isBn, baseUrl = officialUrl)

      PreferenceToggleRow(
        title = if (isBn) "কিবোর্ড EMO বোর্ডে নতুন নিউজ/আপডেট দেখাবে" else "Notify on Keyboard EMO Board",
        subtitle = if (isBn) {
          "ওয়েবসাইটে নতুন আপডেট বা নিউজ এলে কিবোর্ড EMO সাবটাইটেল ও ব্যাজ দেখাবে"
        } else {
          "Show unread News/Feature alerts on the EMO Board & expand chevron"
        },
        checked = notifyKeyboard,
        testTag = "toggle_web_feed_keyboard_notify",
        onCheckedChange = { checked ->
          notifyKeyboard = checked
          AssistantPrefs.setWebFeedNotifyInKeyboard(context, checked)
        },
      )
    }
  }
}
