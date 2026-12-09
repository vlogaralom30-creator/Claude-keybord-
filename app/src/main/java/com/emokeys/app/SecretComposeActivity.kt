package com.emokeys.app

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.R
import com.example.ui.theme.BanglaKeysTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Secret Message & AES-256-GCM Vault screen:
 *  - Per-contact passphrase (protected in local AES-256-GCM storage)
 *  - BKEY1: invite generation/sharing/importing + fingerprint verification
 *  - 3 Glyph styles (Runic / Dots / Shapes)
 *  - Manual Encrypt + Decrypt (with sender contact name)
 *  - AES-256-GCM encrypted local Secret Cache (with reveal/hide toggle)
 */
class SecretComposeActivity : ComponentActivity() {
  override fun attachBaseContext(newBase: Context) {
    super.attachBaseContext(AppLocale.wrap(newBase))
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    AppLocale.refresh(this)
    enableEdgeToEdge()
    setContent {
      BanglaKeysTheme {
        SecretComposeScreen(onNavigateBack = { finish() })
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SecretComposeScreen(onNavigateBack: () -> Unit) {
  val context = LocalContext.current
  val appLang by AppLocale.state.collectAsState()
  val isBn = appLang == AppLanguage.BN
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()

  var contacts by remember { mutableStateOf(SecretConfig.getContacts(context)) }
  var activeContact by remember { mutableStateOf(SecretConfig.getActiveContact(context)) }
  var usePinMode by remember { mutableStateOf(SecretConfig.isPinModeEnabled(context)) }
  var selectedStyle by remember { mutableStateOf(SecretConfig.getStyle(context)) }
  var clipboardServiceEnabled by remember { mutableStateOf(SecretConfig.clipboardMonitorEnabled(context)) }
  val clipboardServiceRunning by SecretClipboardMonitorService.running.collectAsState()
  var autoDetect by remember { mutableStateOf(SecretConfig.autoDetectEnabled(context)) }
  var accessibilityOn by remember { mutableStateOf(AssistantSetup.isAccessibilityOn(context)) }
  var aesSecured by remember { mutableStateOf(SecretConfig.isStorageAesSecured(context)) }
  var cacheEntries by remember { mutableStateOf(SecretConfig.getSecretCacheEntries(context)) }

  val notifPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
    onResult = {},
  )

  var contactName by rememberSaveable { mutableStateOf("") }
  var contactPass by rememberSaveable { mutableStateOf("") }
  var showPass by rememberSaveable { mutableStateOf(false) }
  var importCode by rememberSaveable { mutableStateOf("") }

  var plainInput by rememberSaveable { mutableStateOf("") }
  var cipherOutput by rememberSaveable { mutableStateOf("") }
  var cipherInput by rememberSaveable { mutableStateOf("") }
  var decodedSender by rememberSaveable { mutableStateOf<String?>(null) }
  var decodedOutput by rememberSaveable { mutableStateOf("") }
  var revealCacheText by rememberSaveable { mutableStateOf(false) }
  var isBusy by remember { mutableStateOf(false) }

  fun reloadState() {
    AppLocale.refresh(context)
    contacts = SecretConfig.getContacts(context)
    val storedActive = SecretConfig.getActiveContact(context)
    activeContact =
      if (storedActive != null && contacts.containsKey(storedActive)) storedActive
      else contacts.keys.firstOrNull()
    usePinMode = SecretConfig.isPinModeEnabled(context)
    selectedStyle = SecretConfig.getStyle(context)
    clipboardServiceEnabled = SecretConfig.clipboardMonitorEnabled(context)
    autoDetect = SecretConfig.autoDetectEnabled(context)
    accessibilityOn = AssistantSetup.isAccessibilityOn(context)
    aesSecured = SecretConfig.isStorageAesSecured(context)
    cacheEntries = SecretConfig.getSecretCacheEntries(context)
  }

  fun readClipboardText(): String {
    return try {
      val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
      cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
    } catch (_: Exception) {
      ""
    }
  }

  fun copyToClipboard(label: String, text: String, ignoreMemory: Boolean = true) {
    if (text.isBlank()) return
    if (ignoreMemory) ClipboardMemory.ignoreNext(text)
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    scope.launch {
      snackbarHostState.showSnackbar(if (isBn) "Copy হয়েছে" else "Copied")
    }
  }

  fun shareText(title: String, text: String) {
    if (text.isBlank()) return
    val send = Intent(Intent.ACTION_SEND).apply {
      type = "text/plain"
      putExtra(Intent.EXTRA_TEXT, text)
    }
    try {
      context.startActivity(Intent.createChooser(send, title))
    } catch (_: Exception) {
      scope.launch {
        snackbarHostState.showSnackbar(if (isBn) "Share করা গেল না" else "Unable to share")
      }
    }
  }

  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    reloadState()
    val clip = readClipboardText()
    if (importCode.isBlank() && SecretInvite.parse(clip) != null) {
      importCode = clip
      scope.launch {
        snackbarHostState.showSnackbar(
          if (isBn) "Clipboard-এ secret invite code পাওয়া গেছে — Import চাপুন"
          else "Secret invite code found in clipboard — tap Import"
        )
      }
    }
  }

  Scaffold(
    modifier = Modifier.fillMaxSize(),
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    topBar = {
      TopAppBar(
        title = { Text(appStr(R.string.secret_title)) },
        navigationIcon = {
          IconButton(
            onClick = onNavigateBack,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("secret_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = appStr(R.string.cd_back_icon),
            )
          }
        },
      )
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .widthIn(max = 600.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        // 1. AES-256-GCM Security & Auto-detect status
        ElevatedCard(
          modifier = Modifier.fillMaxWidth(),
          colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
          shape = RoundedCornerShape(20.dp),
        ) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            SecretSectionHeader(
              icon = Icons.Filled.Shield,
              title = if (isBn) "AES-256-GCM নিরাপত্তা ও Auto-Detect" else "AES-256-GCM Security & Auto-Detect",
            )
            Text(
              text = if (isBn) {
                "ডিফল্ট মোডে নাম, PIN বা contact ছাড়াই যেকোনো EMO Keys ইউজার secret মেসেজ লিখতে ও ডিকোড করতে পারবে। চাইলে নিচে PIN যোগ করে শুধু নির্দিষ্ট জনের জন্য লকও করতে পারবেন।"
              } else {
                "By default, anyone with EMO Keys can write and decode secret messages without a name, PIN, or contact. Optionally switch to PIN Mode below for private passphrase-locked chats."
              },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Surface(
              color = if (aesSecured) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
              else MaterialTheme.colorScheme.errorContainer,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().testTag("aes_vault_status_card"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  imageVector = if (aesSecured) Icons.Filled.CheckCircle else Icons.Filled.WarningAmber,
                  contentDescription = null,
                  tint = if (aesSecured) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                  modifier = Modifier.size(20.dp),
                )
                Text(
                  text = if (aesSecured) {
                    if (isBn) "AES-256-GCM ভল্ট সক্রিয় (plaintext সংরক্ষণ বন্ধ)"
                    else "AES-256-GCM Vault Active (plaintext storage disabled)"
                  } else {
                    if (isBn) "লিগ্যাসি ডেটা আপগ্রেড অপেক্ষমাণ" else "Legacy data upgrade pending"
                  },
                  style = MaterialTheme.typography.labelLarge,
                  color = if (aesSecured) MaterialTheme.colorScheme.onPrimaryContainer
                  else MaterialTheme.colorScheme.onErrorContainer,
                )
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                  text = appStr(R.string.secret_clipboard_service_title),
                  style = MaterialTheme.typography.bodyLarge,
                  fontWeight = FontWeight.Medium,
                )
                Text(
                  text = appStr(R.string.secret_clipboard_service_desc),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = when {
                    clipboardServiceRunning -> if (isBn) "● ব্যাকগ্রাউন্ড সার্ভিস সক্রিয়" else "● Background service active"
                    clipboardServiceEnabled -> if (isBn) "○ সার্ভিস প্রস্তুত (কিবোর্ড বা নিচে থেকে চালু)" else "○ Service ready (starts with keyboard or toggle)"
                    else -> if (isBn) "○ সার্ভিস বন্ধ" else "○ Service off"
                  },
                  style = MaterialTheme.typography.labelSmall,
                  color = if (clipboardServiceRunning) MaterialTheme.colorScheme.primary
                  else MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.testTag("secret_clipboard_service_status"),
                )
              }
              Switch(
                checked = clipboardServiceEnabled,
                onCheckedChange = { checked ->
                  clipboardServiceEnabled = checked
                  SecretConfig.setClipboardMonitorEnabled(context, checked)
                  if (checked) {
                    if (Build.VERSION.SDK_INT >= 33 &&
                      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                      PackageManager.PERMISSION_GRANTED
                    ) {
                      notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    SecretClipboardMonitorService.start(context)
                    scope.launch {
                      snackbarHostState.showSnackbar(
                        if (isBn) "Clipboard Monitor Service চালু হয়েছে"
                        else "Clipboard Monitor Service started"
                      )
                    }
                  } else {
                    SecretClipboardMonitorService.stop(context)
                    scope.launch {
                      snackbarHostState.showSnackbar(
                        if (isBn) "Clipboard Monitor Service বন্ধ করা হয়েছে"
                        else "Clipboard Monitor Service stopped"
                      )
                    }
                  }
                },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("secret_clipboard_service_switch"),
              )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                  text = if (isBn) "Screen-এ Auto-Detect Bubble" else "On-Screen Auto-Detect Bubble",
                  style = MaterialTheme.typography.bodyLarge,
                  fontWeight = FontWeight.Medium,
                )
                Text(
                  text = if (isBn) {
                    "চ্যাট স্ক্রিনে secret লেখা দেখলে ভাসমান বাবলে আসল লেখা দেখাবে"
                  } else {
                    "Automatically shows a floating decoded bubble when secret cipher text appears in chats"
                  },
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = autoDetect,
                onCheckedChange = { checked ->
                  autoDetect = checked
                  SecretConfig.setAutoDetect(context, checked)
                  if (checked && !accessibilityOn) {
                    scope.launch {
                      snackbarHostState.showSnackbar(
                        if (isBn) "Auto-detect-এর জন্য EMO Robot Accessibility চালু করুন"
                        else "Enable EMO Robot Accessibility for Auto-Detect"
                      )
                    }
                  }
                },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("secret_autodetect_switch"),
              )
            }

            if (!accessibilityOn) {
              OutlinedButton(
                onClick = {
                  context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                },
                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("open_accessibility_settings"),
                shape = RoundedCornerShape(14.dp),
              ) {
                Icon(imageVector = Icons.Filled.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  if (isBn) "Accessibility Settings খুলুন (Auto-Detect-এর জন্য)"
                  else "Open Accessibility Settings (for Auto-Detect)"
                )
              }
            }
          }
        }

        // 1b. Secret Writing Mode (Open No-PIN Default vs Optional PIN)
        ElevatedCard(
          modifier = Modifier.fillMaxWidth().testTag("secret_mode_card"),
          colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
          shape = RoundedCornerShape(20.dp),
        ) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            SecretSectionHeader(
              icon = if (usePinMode && contacts.isNotEmpty()) Icons.Filled.Lock else Icons.Filled.LockOpen,
              title = if (isBn) "Secret Mode ধরন (পিন ছাড়া / PIN)" else "Secret Mode (Open / PIN)",
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              FilterChip(
                selected = !usePinMode,
                onClick = {
                  usePinMode = false
                  SecretConfig.setPinModeEnabled(context, false)
                  scope.launch {
                    snackbarHostState.showSnackbar(
                      if (isBn) "🔓 পিন ছাড়া (Open EMO) মোড চালু হয়েছে"
                      else "🔓 Open (No PIN) mode active"
                    )
                  }
                },
                label = {
                  Text(if (isBn) "🔓 পিন ছাড়া (Default)" else "🔓 Open · No PIN (Default)")
                },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("secret_mode_open_chip"),
              )
              FilterChip(
                selected = usePinMode,
                onClick = {
                  usePinMode = true
                  SecretConfig.setPinModeEnabled(context, true)
                  scope.launch {
                    snackbarHostState.showSnackbar(
                      if (contacts.isEmpty()) {
                        if (isBn) "🔒 নিচে একটি PIN/Passphrase যোগ করুন"
                        else "🔒 Add a PIN/Passphrase below"
                      } else {
                        if (isBn) "🔒 PIN মোড চালু হয়েছে (${activeContact ?: contacts.keys.first()})"
                        else "🔒 PIN mode active (${activeContact ?: contacts.keys.first()})"
                      }
                    )
                  }
                },
                label = {
                  Text(if (isBn) "🔒 PIN / Passphrase মোড" else "🔒 PIN / Passphrase Mode")
                },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("secret_mode_pin_chip"),
              )
            }
            Text(
              text = if (!usePinMode) {
                if (isBn) {
                  "পিন ছাড়া মোড চালু — কিবোর্ডের 🔐 বাটনে চাপলেই নাম বা PIN ছাড়া সরাসরি মেসেজ লিখতে পারবেন এবং যেকোনো EMO Keys ব্যবহারকারী তা ডিকোড করতে পারবে।"
                } else {
                  "Open Mode is active — tap 🔐 on the keyboard to type secret messages without a PIN or contact; anyone using EMO Keys can decode them."
                }
              } else {
                if (isBn) {
                  "PIN মোড চালু — কেবল যাদের কাছে আপনার সেট করা PIN/Passphrase আছে, তারাই মেসেজ ডিকোড করতে পারবে।"
                } else {
                  "PIN Mode is active — only people with the matching PIN/Passphrase can decode your messages."
                }
              },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        // 2. Contacts & Passphrases (Optional PIN protection)
        ElevatedCard(
          modifier = Modifier.fillMaxWidth(),
          colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
          shape = RoundedCornerShape(20.dp),
        ) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            SecretSectionHeader(
              icon = Icons.Filled.PersonAdd,
              title = if (isBn) "ঐচ্ছিক PIN ও Contact ভল্ট" else "Optional PIN & Contacts",
            )

            if (contacts.isEmpty()) {
              Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("secret_empty_contacts_guide"),
              ) {
                Text(
                  text = if (isBn) {
                    "পিন ছাড়া (Open) মোড ইতিমধ্যেই চালু আছে — কিছু সেট না করেও কিবোর্ডের 🔐 দিয়ে লিখতে পারবেন।\n" +
                      "যদি নির্দিষ্ট কারো জন্য PIN দিয়ে লক করতে চান, নিচে PIN লিখে 'Save' চাপুন (নাম না দিলেও চলবে)।"
                  } else {
                    "Open (No PIN) mode is already active — you can tap 🔐 on the keyboard right away.\n" +
                      "If you want extra privacy with a PIN, enter a PIN/Passphrase below and tap 'Save' (name is optional)."
                  },
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSecondaryContainer,
                  modifier = Modifier.padding(12.dp),
                )
              }
            } else {
              Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                contacts.entries.forEachIndexed { index, (name, pass) ->
                  val isActive = usePinMode && name == activeContact
                  val fp = remember(pass) { SecretInvite.fingerprint(pass) }
                  Surface(
                    color = if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                    else MaterialTheme.colorScheme.surfaceContainer,
                    border = if (isActive) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                    shape = RoundedCornerShape(14.dp),
                    modifier =
                      Modifier.fillMaxWidth()
                        .clickable {
                          activeContact = name
                          usePinMode = true
                          SecretConfig.setActiveContact(context, name)
                          SecretConfig.setPinModeEnabled(context, true)
                          scope.launch {
                            snackbarHostState.showSnackbar(
                              if (isBn) "এখন $name (PIN)-এর জন্য encrypt হবে"
                              else "Now encrypting for $name (PIN)"
                            )
                          }
                        }
                        .testTag("contact_row_$index"),
                  ) {
                    Row(
                      modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Column(modifier = Modifier.weight(1f)) {
                        Row(
                          verticalAlignment = Alignment.CenterVertically,
                          horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                          if (isActive) {
                            Icon(
                              imageVector = Icons.Filled.CheckCircle,
                              contentDescription = "Active contact",
                              tint = MaterialTheme.colorScheme.primary,
                              modifier = Modifier.size(16.dp),
                            )
                          }
                          Text(
                            text = name,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                          )
                        }
                        Text(
                          text = "Fingerprint: $fp" + if (isActive) {
                            if (isBn) " · সক্রিয়" else " · Active"
                          } else {
                            if (isBn) " · ট্যাপ করে বেছে নিন" else " · Tap to select"
                          },
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                      IconButton(
                        onClick = {
                          shareText(
                            if (isBn) "$name-কে Secret Code পাঠান" else "Send Secret Code to $name",
                            SecretInvite.shareText(pass, isBn)
                          )
                        },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("share_contact_$index"),
                      ) {
                        Icon(
                          imageVector = Icons.Filled.Share,
                          contentDescription = "Share invite code",
                          tint = MaterialTheme.colorScheme.primary,
                        )
                      }
                      IconButton(
                        onClick = {
                          SecretConfig.removeContact(context, name)
                          reloadState()
                        },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("delete_contact_$index"),
                      ) {
                        Icon(
                          imageVector = Icons.Filled.DeleteOutline,
                          contentDescription = appStr(R.string.cd_delete_icon),
                          tint = MaterialTheme.colorScheme.error,
                        )
                      }
                    }
                  }
                }
              }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            OutlinedTextField(
              value = contactName,
              onValueChange = { contactName = it },
              label = {
                Text(
                  if (isBn) "নাম (ঐচ্ছিক, যেমন: বন্ধু)" else "Name (optional, e.g., Friend)"
                )
              },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("secret_contact_name_input"),
              shape = RoundedCornerShape(14.dp),
            )

            OutlinedTextField(
              value = contactPass,
              onValueChange = { contactPass = it },
              label = { Text(if (isBn) "Secret PIN বা Passphrase" else "Secret PIN or Passphrase") },
              singleLine = true,
              visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
              trailingIcon = {
                IconButton(
                  onClick = { showPass = !showPass },
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("toggle_pass_visibility"),
                ) {
                  Icon(
                    imageVector = if (showPass) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = if (showPass) "Hide passphrase" else "Show passphrase",
                  )
                }
              },
              modifier = Modifier.fillMaxWidth().testTag("secret_contact_pass_input"),
              shape = RoundedCornerShape(14.dp),
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedButton(
                onClick = {
                  contactPass = SecretInvite.generatePassphrase()
                  showPass = true
                  scope.launch {
                    snackbarHostState.showSnackbar(
                      if (isBn) "নতুন random code তৈরি হয়েছে — Save করুন"
                      else "New random code generated — tap Save"
                    )
                  }
                },
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("generate_secret_code_button"),
                shape = RoundedCornerShape(14.dp),
              ) {
                Icon(imageVector = Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Random Code")
              }
              Button(
                onClick = {
                  val p = contactPass
                  if (p.isBlank()) {
                    scope.launch {
                      snackbarHostState.showSnackbar(
                        if (isBn) "PIN বা Passphrase লিখুন" else "Enter a PIN or Passphrase"
                      )
                    }
                    return@Button
                  }
                  val n = contactName.trim().ifBlank { "PIN ${contacts.size + 1}" }
                  SecretConfig.setContact(context, n, p)
                  SecretConfig.setActiveContact(context, n)
                  SecretConfig.setPinModeEnabled(context, true)
                  SecretBannerStateHolder.detector(context).resetDeduplication()
                  scope.launch(Dispatchers.Default) { SecretCipher.warmUp(listOf(p)) }
                  contactName = ""
                  contactPass = ""
                  reloadState()
                  scope.launch {
                    snackbarHostState.showSnackbar(
                      if (isBn) "$n সেভ ও PIN মোড চালু হয়েছে (${SecretInvite.fingerprint(p)})"
                      else "$n saved & PIN mode enabled (${SecretInvite.fingerprint(p)})"
                    )
                  }
                },
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("save_contact_button"),
                shape = RoundedCornerShape(14.dp),
              ) {
                Icon(imageVector = Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isBn) "Save করুন" else "Save")
              }
            }

            Text(
              text = if (isBn) {
                "সতর্কতা: Passphrase বা BKEY1 code একই chat-এ না পাঠিয়ে আলাদা মাধ্যম বা সামনাসামনি দিন।"
              } else {
                "Security tip: Share your passphrase or BKEY1 code in person or via a separate channel—not in the same chat."
              },
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Text(
              text = if (isBn) "বন্ধুর BKEY1 Invite Import করুন" else "Import Friend's BKEY1 Invite",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
            )
            OutlinedTextField(
              value = importCode,
              onValueChange = { importCode = it },
              placeholder = { Text(if (isBn) "BKEY1:... পেস্ট করুন" else "Paste BKEY1:...") },
              trailingIcon = {
                IconButton(
                  onClick = {
                    val clip = readClipboardText()
                    if (clip.isNotBlank()) importCode = clip
                  },
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("paste_import_code_button"),
                ) {
                  Icon(imageVector = Icons.Filled.ContentPaste, contentDescription = "Paste invite code")
                }
              },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("import_code_input"),
              shape = RoundedCornerShape(14.dp),
            )
            FilledTonalButton(
              onClick = {
                val pass = SecretInvite.parse(importCode)
                if (pass == null) {
                  scope.launch {
                    snackbarHostState.showSnackbar(
                      if (isBn) "সঠিক BKEY1 code পাওয়া যায়নি" else "No valid BKEY1 code found"
                    )
                  }
                  return@FilledTonalButton
                }
                val resolvedName = contactName.trim().ifBlank { "Contact ${contacts.size + 1}" }
                SecretConfig.setContact(context, resolvedName, pass)
                SecretConfig.setActiveContact(context, resolvedName)
                SecretConfig.setPinModeEnabled(context, true)
                SecretBannerStateHolder.detector(context).resetDeduplication()
                scope.launch(Dispatchers.Default) { SecretCipher.warmUp(listOf(pass)) }
                contactName = ""
                importCode = ""
                reloadState()
                scope.launch {
                  snackbarHostState.showSnackbar(
                    if (isBn) "$resolvedName সেভ হয়েছে · Fingerprint: ${SecretInvite.fingerprint(pass)}"
                    else "$resolvedName saved · Fingerprint: ${SecretInvite.fingerprint(pass)}"
                  )
                }
              },
              modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("import_code_button"),
              shape = RoundedCornerShape(14.dp),
            ) {
              Text(if (isBn) "Invite Code Import করুন" else "Import Invite Code")
            }
          }
        }

        // 3. Glyph Style
        ElevatedCard(
          modifier = Modifier.fillMaxWidth(),
          colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
          shape = RoundedCornerShape(20.dp),
        ) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            SecretSectionHeader(
              icon = Icons.Filled.EnhancedEncryption,
              title = if (isBn) "পাঠানোর Glyph Style" else "Outgoing Glyph Style",
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              GlyphStyle.entries.forEach { style ->
                FilterChip(
                  selected = style == selectedStyle,
                  onClick = {
                    selectedStyle = style
                    SecretConfig.setStyle(context, style)
                  },
                  label = { Text(style.label) },
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("style_chip_${style.name}"),
                )
              }
            }
          }
        }

        // 4. Manual Encrypt & Decrypt
        ElevatedCard(
          modifier = Modifier.fillMaxWidth(),
          colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
          shape = RoundedCornerShape(20.dp),
        ) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            SecretSectionHeader(
              icon = Icons.Filled.Lock,
              title = if (isBn) "Encrypt ও Decrypt করুন" else "Encrypt & Decrypt",
            )
            val manualTarget = SecretConfig.resolveOutgoingTarget(context)
            Text(
              text = when (manualTarget) {
                is SecretConfig.OutgoingTarget.OpenNoPin ->
                  if (isBn) "সক্রিয় মোড: 🔓 Open (পিন ছাড়া · সব EMO Keys-এ ডিকোড হবে)"
                  else "Active mode: 🔓 Open (No PIN · decodable by any EMO Keys user)"
                is SecretConfig.OutgoingTarget.PinContact ->
                  if (isBn) "সক্রিয় প্রাপক: 🔒 ${manualTarget.name} (PIN)"
                  else "Active recipient: 🔒 ${manualTarget.name} (PIN)"
              },
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary,
            )

            OutlinedTextField(
              value = plainInput,
              onValueChange = { plainInput = it },
              label = { Text(if (isBn) "আসল গোপন বার্তা লিখুন" else "Enter secret message") },
              minLines = 2,
              modifier = Modifier.fillMaxWidth().testTag("manual_plain_input"),
              shape = RoundedCornerShape(14.dp),
            )

            Button(
              enabled = !isBusy,
              onClick = {
                val (targetName, pass) = when (val resolved = SecretConfig.resolveOutgoingTarget(context)) {
                  is SecretConfig.OutgoingTarget.OpenNoPin ->
                    SecretCipher.OPEN_SENDER_LABEL to SecretCipher.OPEN_MODE_PASSPHRASE
                  is SecretConfig.OutgoingTarget.PinContact ->
                    resolved.name to resolved.passphrase
                }
                val text = plainInput.trim()
                if (text.isBlank()) return@Button
                isBusy = true
                scope.launch {
                  val glyph = withContext(Dispatchers.Default) {
                    GlyphAlphabet.encode(SecretCipher.encrypt(text, pass), selectedStyle)
                  }
                  SecretConfig.saveSecretCacheEntry(context, targetName, text, glyph, selectedStyle, isOutgoing = true)
                  cipherOutput = glyph
                  reloadState()
                  isBusy = false
                }
              },
              modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("manual_encrypt_button"),
              shape = RoundedCornerShape(14.dp),
            ) {
              Text(if (isBn) "🔒 Encrypt করুন ও Cache-এ রাখুন" else "🔒 Encrypt & Save to Cache")
            }

            if (cipherOutput.isNotEmpty()) {
              Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Text(
                    text = cipherOutput,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.testTag("manual_cipher_output"),
                  )
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                      onClick = { copyToClipboard("secret", cipherOutput) },
                      modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("copy_cipher_button"),
                      shape = RoundedCornerShape(12.dp),
                    ) {
                      Icon(imageVector = Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                      Spacer(modifier = Modifier.width(6.dp))
                      Text("Copy")
                    }
                    OutlinedButton(
                      onClick = {
                        shareText(
                          if (isBn) "Secret Message পাঠান" else "Share Secret Message",
                          cipherOutput
                        )
                      },
                      modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("share_cipher_button"),
                      shape = RoundedCornerShape(12.dp),
                    ) {
                      Icon(imageVector = Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                      Spacer(modifier = Modifier.width(6.dp))
                      Text("Share")
                    }
                  }
                }
              }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            OutlinedTextField(
              value = cipherInput,
              onValueChange = { cipherInput = it },
              label = { Text(if (isBn) "পাওয়া Secret Ciphertext পেস্ট করুন" else "Paste received Secret Ciphertext") },
              trailingIcon = {
                IconButton(
                  onClick = {
                    val clip = readClipboardText()
                    if (clip.isNotBlank()) cipherInput = clip
                  },
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("paste_cipher_button"),
                ) {
                  Icon(imageVector = Icons.Filled.ContentPaste, contentDescription = "Paste cipher text")
                }
              },
              minLines = 2,
              modifier = Modifier.fillMaxWidth().testTag("manual_cipher_input"),
              shape = RoundedCornerShape(14.dp),
            )

            FilledTonalButton(
              enabled = !isBusy,
              onClick = {
                val rawCipher = cipherInput.trim()
                if (rawCipher.isBlank()) return@FilledTonalButton
                isBusy = true
                scope.launch {
                  val cleanGlyph = GlyphAlphabet.extractGlyphRun(rawCipher) ?: rawCipher
                  val match = withContext(Dispatchers.Default) {
                    val bytes = GlyphAlphabet.decodeAny(rawCipher)
                    bytes?.let { SecretCipher.decryptSmart(it, contacts) }
                  }
                  if (match != null) {
                    val style = GlyphAlphabet.detectStyle(cleanGlyph) ?: GlyphStyle.RUNIC
                    SecretConfig.saveSecretCacheEntry(
                      context,
                      match.senderName,
                      match.plainText,
                      cleanGlyph,
                      style,
                      isOutgoing = false,
                    )
                    decodedSender = if (match.isOpenMode) {
                      if (isBn) "পিন ছাড়া (EMO Open)" else "EMO Open (No PIN)"
                    } else {
                      match.senderName
                    }
                    decodedOutput = match.plainText
                    reloadState()
                  } else {
                    decodedSender = null
                    decodedOutput = if (isBn) {
                      "পড়া গেল না — কোনো সেভ করা PIN/passphrase মিলছে না, বা লেখা অসম্পূর্ণ।"
                    } else {
                      "Could not decrypt — no saved PIN/passphrase matched, or the text is incomplete."
                    }
                  }
                  isBusy = false
                }
              },
              modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("manual_decrypt_button"),
              shape = RoundedCornerShape(14.dp),
            ) {
              Text(if (isBn) "🔓 Decrypt করুন" else "🔓 Decrypt")
            }

            if (decodedOutput.isNotEmpty()) {
              Surface(
                color = if (decodedSender != null) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                else MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("manual_decoded_box"),
              ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  if (decodedSender != null) {
                    Text(
                      text = if (isBn) "প্রেরক: $decodedSender" else "Sender: $decodedSender",
                      style = MaterialTheme.typography.labelLarge,
                      color = MaterialTheme.colorScheme.primary,
                    )
                  }
                  Text(
                    text = decodedOutput,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (decodedSender != null) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.testTag("manual_decoded_output"),
                  )
                }
              }
            }
          }
        }

        // 5. AES-256-GCM Encrypted Local Message Cache
        ElevatedCard(
          modifier = Modifier.fillMaxWidth(),
          colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
          shape = RoundedCornerShape(20.dp),
        ) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
              ) {
                Icon(
                  imageVector = Icons.Filled.Shield,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(20.dp),
                )
                Text(
                  text = "AES Encrypted Local Cache",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.SemiBold,
                )
              }
              IconButton(
                onClick = { revealCacheText = !revealCacheText },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("toggle_cache_reveal"),
              ) {
                Icon(
                  imageVector = if (revealCacheText) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                  contentDescription = if (revealCacheText) "Hide decrypted cache" else "Reveal decrypted cache",
                )
              }
              if (cacheEntries.isNotEmpty()) {
                TextButton(
                  onClick = {
                    SecretConfig.clearSecretCache(context)
                    reloadState()
                  },
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("clear_secret_cache_button"),
                ) {
                  Text(if (isBn) "সব মুছুন" else "Clear All")
                }
              }
            }

            Text(
              text = if (isBn) {
                "সাম্প্রতিক পাঠানো ও ডিক্রিপ্ট করা মেসেজ লোকাল cache-এ AES-256-GCM দিয়ে এনক্রিপ্ট করে রাখা হয়।"
              } else {
                "Recent sent and decrypted messages are stored locally encrypted with AES-256-GCM."
              },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (cacheEntries.isEmpty()) {
              Text(
                text = if (isBn) "এখনো কোনো encrypted cache এন্ট্রি নেই।" else "No encrypted cache entries yet.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 6.dp),
              )
            } else {
              val fmt = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }
              Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                cacheEntries.forEachIndexed { idx, entry ->
                  Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("secret_cache_row_$idx"),
                  ) {
                    Row(
                      modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                          text = (if (entry.isOutgoing) {
                            if (isBn) "প্রেরিত → " else "Sent → "
                          } else {
                            if (isBn) "প্রাপ্ত ← " else "Received ← "
                          }) + "${entry.contactName} · ${fmt.format(Date(entry.timestampMs))}",
                          style = MaterialTheme.typography.labelMedium,
                          color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                          text = if (revealCacheText) entry.plainText
                          else if (isBn) "•••••••• (চোখের আইকনে ট্যাপ করে দেখুন)"
                          else "•••••••• (Tap eye icon to reveal)",
                          style = MaterialTheme.typography.bodyMedium,
                          maxLines = 2,
                          overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                          text = "${entry.styleName}: ${entry.glyphText.take(28)}…",
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                      IconButton(
                        onClick = { copyToClipboard("secret", entry.glyphText) },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("cache_copy_$idx"),
                      ) {
                        Icon(
                          imageVector = Icons.Filled.ContentCopy,
                          contentDescription = appStr(R.string.cd_copy_icon),
                          tint = MaterialTheme.colorScheme.primary,
                        )
                      }
                      IconButton(
                        onClick = {
                          SecretConfig.removeSecretCacheEntry(context, entry.id)
                          reloadState()
                        },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("cache_delete_$idx"),
                      ) {
                        Icon(
                          imageVector = Icons.Filled.DeleteOutline,
                          contentDescription = appStr(R.string.cd_delete_icon),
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

        Spacer(modifier = Modifier.height(8.dp))
      }
    }
  }
}

@Composable
private fun SecretSectionHeader(
  icon: ImageVector,
  title: String,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.primary,
      modifier = Modifier.size(20.dp),
    )
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.SemiBold,
    )
  }
}
