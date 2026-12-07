package com.banglakeys.app

import android.widget.Toast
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
  val isSyncing by WebFeedRepository.isSyncing.collectAsState()
  val hasUnread by WebFeedRepository.hasUnread.collectAsState()

  var selectedCategory by rememberSaveable { mutableStateOf<WebFeedCategory?>(null) }
  var showAllItems by rememberSaveable { mutableStateOf(highlightUpdates) }

  LaunchedEffect(highlightUpdates) {
    WebFeedRepository.loadCached(context)
    val res = WebFeedRepository.syncIfDue(context, force = highlightUpdates)
    if (highlightUpdates && res.items.isNotEmpty()) {
      WebFeedRepository.markAllSeen(context)
    }
  }

  val baseUrl = remember(snapshot?.baseUrl) {
    snapshot?.baseUrl ?: AssistantPrefs.webFeedBaseUrl(context)
  }

  ElevatedCard(
    modifier = Modifier.fillMaxWidth().testTag("web_feed_hub_card"),
    colors = CardDefaults.elevatedCardColors(
      containerColor = if (highlightUpdates) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.42f)
      } else {
        MaterialTheme.colorScheme.surfaceContainerLow
      },
    ),
    shape = RoundedCornerShape(22.dp),
  ) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          SectionTitle(
            icon = Icons.Filled.Campaign,
            title = if (isBn) "নিউজ, ফিচার ও আপডেট হাব" else "News, Features & Updates",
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
        IconButton(
          onClick = {
            scope.launch {
              val res = WebFeedRepository.syncIfDue(context, force = true)
              val msg = if (res.errorMessage == null && res.items.isNotEmpty()) {
                if (isBn) "✓ ${res.items.size}টি আপডেট সিঙ্ক হয়েছে (${res.sourceKind.id})"
                else "✓ Synced ${res.items.size} items (${res.sourceKind.id})"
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

      // Spotlight Banner
      val banner = snapshot?.latestBanner
      if (banner != null) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
              Brush.linearGradient(
                colors = listOf(
                  MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                  MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.75f),
                ),
              ),
            )
            .clickable {
              WebFeedRepository.markAllSeen(context)
              WebFeedRepository.openUrlInBrowser(context, banner.url, baseUrl)
            }
            .padding(14.dp)
            .testTag("web_feed_banner_card"),
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
              }
              Text(
                text = if (isBn) "ট্যাপ করে পড়ুন ↗" else "Open ↗",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            }
            Text(
              text = banner.resolvedTitle(isBn),
              style = MaterialTheme.typography.titleSmall,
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

      // Category filter row
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        FilterChip(
          selected = selectedCategory == null,
          onClick = { selectedCategory = null },
          label = { Text(if (isBn) "সব" else "All") },
          modifier = Modifier.minimumInteractiveComponentSize().testTag("feed_filter_all"),
        )
        WebFeedCategory.entries.forEach { cat ->
          FilterChip(
            selected = selectedCategory == cat,
            onClick = { selectedCategory = cat },
            label = { Text("${cat.emoji} ${cat.label(isBn)}") },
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

      val allItems = snapshot?.items.orEmpty()
      val filtered = remember(allItems, selectedCategory) {
        if (selectedCategory == null) allItems else allItems.filter { it.category == selectedCategory }
      }

      if (filtered.isEmpty()) {
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().testTag("web_feed_empty_state"),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = when {
                isSyncing -> if (isBn) "ওয়েবসাইট থেকে নতুন আপডেট খোঁজা হচ্ছে..." else "Checking website for latest updates..."
                snapshot?.errorMessage != null -> if (isBn) {
                  "অফলাইন বা সার্ভার পাওয়া যায়নি (${snapshot?.errorMessage}) — রিফ্রেশ চাপুন বা নিচের পেজ খুলুন।"
                } else {
                  "Unable to reach portal (${snapshot?.errorMessage}) — tap Refresh or open a page below."
                }
                else -> if (isBn) {
                  "আপনার ওয়েবসাইট (${baseUrl}) থেকে নিউজ, ফিচার ও আপডেট দেখাতে রিফ্রেশ চাপুন।"
                } else {
                  "Tap Refresh to load News, Features & Updates from ${baseUrl}."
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

      // Quick Page Links (/news, /features, /update) + Sync Meta
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
          modifier = Modifier.weight(1f),
        ) {
          listOf(WebFeedCategory.NEWS, WebFeedCategory.FEATURE, WebFeedCategory.UPDATE).forEach { cat ->
            AssistChip(
              onClick = {
                WebFeedRepository.openUrlInBrowser(
                  context,
                  WebFeedRepository.pageUrlForCategory(cat, baseUrl),
                  baseUrl,
                )
              },
              label = { Text("${cat.emoji} /${cat.id}") },
              trailingIcon = {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                  contentDescription = null,
                  modifier = Modifier.size(13.dp),
                )
              },
            )
          }
        }
      }

      val statusLabel = buildString {
        append(baseUrl.removePrefix("https://"))
        snapshot?.let { s ->
          append(" · ${s.sourceKind.id}")
          if (s.feedRevision > 0) append(" #${s.feedRevision}")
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

@Composable
private fun WebFeedItemCard(
  item: WebFeedItem,
  isBn: Boolean,
  onOpen: () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    shape = RoundedCornerShape(14.dp),
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .clickable(onClick = onOpen)
      .testTag("web_feed_item_${item.id}"),
  ) {
    Row(
      modifier = Modifier.padding(12.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(6.dp),
          ) {
            Text(
              text = "${item.category.emoji} ${item.category.label(isBn)}",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
          if (item.versionTag.isNotBlank()) {
            Surface(
              color = MaterialTheme.colorScheme.tertiaryContainer,
              shape = RoundedCornerShape(6.dp),
            ) {
              Text(
                text = item.versionTag,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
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
  val isSyncing by WebFeedRepository.isSyncing.collectAsState()

  var urlInput by rememberSaveable { mutableStateOf(AssistantPrefs.webFeedBaseUrl(context)) }
  var notifyKeyboard by remember { mutableStateOf(AssistantPrefs.webFeedNotifyInKeyboard(context)) }

  ElevatedCard(
    modifier = Modifier.fillMaxWidth().testTag("web_feed_settings_card"),
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    shape = RoundedCornerShape(22.dp),
  ) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      SectionTitle(
        icon = Icons.Filled.Language,
        title = if (isBn) "ওয়েবসাইট আপডেট ও ডোমেইন সিঙ্ক" else "Website Updates & Domain Sync",
      )
      Text(
        text = if (isBn) {
          "Netlify ওয়েবসাইটের `/feed.json` (অথবা `/news`, `/features`, `/update` পেজ) থেকে স্বয়ংক্রিয়ভাবে নতুন আপডেট, ফিচার ও নিউজ সংগ্রহ করে কিবোর্ডে জানাবে। পরে এখানে ডোমেইন বদলাতে পারবেন।"
        } else {
          "Indexes `/feed.json` (with `/news`, `/features`, `/update` fallback) as a zero-database update feed. Update the domain anytime below."
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      OutlinedTextField(
        value = urlInput,
        onValueChange = { urlInput = it },
        label = { Text(if (isBn) "ওয়েবসাইট ডোমেইন URL" else "Portal Base URL") },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().testTag("web_feed_domain_input"),
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(
          onClick = {
            scope.launch {
              val res = WebFeedRepository.updateBaseUrlAndSync(context, urlInput)
              urlInput = AssistantPrefs.webFeedBaseUrl(context)
              val msg = if (res.errorMessage == null && res.items.isNotEmpty()) {
                if (isBn) "✓ ${res.items.size}টি আইটেম লোড হয়েছে (${res.sourceKind.id})"
                else "✓ Indexed ${res.items.size} items (${res.sourceKind.id})"
              } else {
                res.errorMessage ?: if (isBn) "সিঙ্ক ব্যর্থ হয়েছে" else "Sync returned no items"
              }
              Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
          },
          enabled = !isSyncing,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("web_feed_save_sync_button"),
        ) {
          Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(if (isBn) "সেভ ও টেস্ট" else "Save & Sync", maxLines = 1)
        }
        OutlinedButton(
          onClick = {
            urlInput = AssistantPrefs.DEFAULT_FEED_BASE_URL
            scope.launch {
              WebFeedRepository.updateBaseUrlAndSync(context, AssistantPrefs.DEFAULT_FEED_BASE_URL)
            }
          },
          enabled = !isSyncing,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.minimumInteractiveComponentSize().testTag("web_feed_reset_domain_button"),
        ) {
          Text(if (isBn) "ডিফল্ট" else "Default", maxLines = 1)
        }
      }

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

      snapshot?.let { snap ->
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = if (isBn) {
              "সোর্স: ${snap.sourceKind.id} · আইটেম: ${snap.items.size}টি · ডোমেইন: ${snap.baseUrl}"
            } else {
              "Source: ${snap.sourceKind.id} · Items: ${snap.items.size} · Host: ${snap.baseUrl}"
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          )
        }
      }
    }
  }
}
