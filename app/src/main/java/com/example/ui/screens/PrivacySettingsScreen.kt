package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.UiState
import com.example.data.normalizeUsername
import com.example.ui.NeonChatViewModel
import com.example.ui.components.BlueTickBadge
import com.example.ui.components.LiveUserAvatar
import com.example.ui.components.NeonIcons

private val SkyDeep = Color(0xFF0369A1)
private val SkyDark = Color(0xFF0284C7)
private val SkyMain = Color(0xFF0EA5E9)
private val SkyBright = Color(0xFF38BDF8)
private val SkyLight = Color(0xFFE0F2FE)
private val SkyBg = Color(0xFFF0F9FF)

@Composable
fun PrivacySettingsScreen(
    viewModel: NeonChatViewModel,
    onBack: () -> Unit,
    onOpenChat: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val myProfileState by viewModel.myProfileState.collectAsStateWithLifecycle()
    val liveProfiles by viewModel.liveProfiles.collectAsStateWithLifecycle()
    val prefs by viewModel.chatPrefsState.collectAsStateWithLifecycle()
    val iBlockedUids by viewModel.iBlockedUids.collectAsStateWithLifecycle()
    val mutualBlockedUids by viewModel.mutualBlockedUids.collectAsStateWithLifecycle()

    val profile = (myProfileState as? UiState.Success)?.data
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.4f
    val pageBg = if (isDark) MaterialTheme.colorScheme.background else SkyBg
    val cardBg = if (isDark) MaterialTheme.colorScheme.surfaceContainer else Color.White
    val borderColor = if (isDark) MaterialTheme.colorScheme.outlineVariant else SkyLight
    val badgeBg = if (isDark) Color(0xFF0C4A6E) else SkyLight
    val badgeFg = if (isDark) SkyBright else SkyDark

    val showOnline = profile?.showOnlineStatus ?: true
    val visibility = profile?.profileVisibility?.takeIf { it in setOf("everyone", "selected", "nobody") } ?: "everyone"
    val maxAllowed = (profile?.profileMaxAllowed ?: 0L).coerceAtLeast(0L)
    val allowedUids = profile?.profileAllowedUids.orEmpty()
    val readReceipts = profile?.readReceiptsEnabled ?: true

    var showBlockedExpanded by remember { mutableStateOf(false) }
    var limitNotice by remember { mutableStateOf<String?>(null) }

    // Username Sync (Save & Add Chat) state
    var myUsernameInput by remember { mutableStateOf("") }
    var myUsernameEdited by remember { mutableStateOf(false) }
    LaunchedEffect(profile?.username) {
        if (!myUsernameEdited && !profile?.username.isNullOrBlank()) {
            myUsernameInput = profile?.username.orEmpty()
        }
    }
    var friendUsernameInput by remember { mutableStateOf("") }
    var isSavingUsername by remember { mutableStateOf(false) }
    var isAddingFriend by remember { mutableStateOf(false) }
    var usernameSyncMsg by remember { mutableStateOf<String?>(null) }
    var usernameSyncIsError by remember { mutableStateOf(false) }

    val availableContacts = remember(liveProfiles, viewModel.currentUserId, mutualBlockedUids) {
        liveProfiles.values
            .filter { it.resolvedUid != viewModel.currentUserId && it.resolvedUid !in mutualBlockedUids && !it.isBanned }
            .sortedBy { it.displayName.lowercase() }
    }
    val blockedContacts = remember(liveProfiles, iBlockedUids) {
        iBlockedUids.mapNotNull { uid -> liveProfiles[uid] }
    }
    val selectedVisibleCount = remember(allowedUids, mutualBlockedUids) {
        allowedUids.count { it !in mutualBlockedUids }
    }

    val headerSub = when (visibility) {
        "selected" -> "Show Profile: Selected People"
        "nobody" -> "Show Profile: No (Nobody)"
        else -> "Show Profile: Yes (Everyone)"
    }
    val headerPill = when (visibility) {
        "selected" -> "Custom"
        "nobody" -> "No"
        else -> "Yes"
    }

    val persistPrivacy: (Boolean, String, Long, List<String>) -> Unit = { online, vis, max, uids ->
        limitNotice = null
        viewModel.savePrivacySettings(
            showOnlineStatus = online,
            profileVisibility = vis,
            profileMaxAllowed = max,
            profileAllowedUids = uids,
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(pageBg),
    ) {
        // Sky-Blue Gradient Header matching NeonChat design
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(listOf(SkyDeep, SkyMain, SkyBright)))
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("privacy_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Settings",
                            tint = Color.White,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Privacy Settings",
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        Text(
                            text = headerSub,
                            color = Color.White.copy(alpha = 0.94f),
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White.copy(alpha = 0.22f),
                    modifier = Modifier.padding(end = 8.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = NeonIcons.AdminShieldFilled,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = headerPill,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Card 1: Show Online Status + Read Receipts
            item(key = "online_status") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, borderColor),
                    shadowElevation = if (isDark) 0.dp else 1.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f).padding(end = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(badgeBg),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Public,
                                        contentDescription = null,
                                        tint = badgeFg,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Show Online Status",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "Allow contacts to see when you are active",
                                        fontSize = 12.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Switch(
                                checked = showOnline,
                                onCheckedChange = { checked ->
                                    persistPrivacy(checked, visibility, maxAllowed, allowedUids)
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = SkyMain,
                                ),
                                modifier = Modifier.testTag("privacy_online_toggle"),
                            )
                        }
                        HorizontalDivider(
                            color = borderColor.copy(alpha = 0.8f),
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f).padding(end = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(11.dp))
                                        .background(badgeBg),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DoneAll,
                                        contentDescription = null,
                                        tint = badgeFg,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Read Receipts",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "Show blue checkmarks when messages are read",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Switch(
                                checked = readReceipts,
                                onCheckedChange = { viewModel.togglePreference("readReceiptsEnabled", it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = SkyMain,
                                ),
                                modifier = Modifier.testTag("privacy_receipts_toggle"),
                            )
                        }
                    }
                }
            }

            // Card 2: Show Profile to Others
            item(key = "visibility_card") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, borderColor),
                    shadowElevation = if (isDark) 0.dp else 1.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = badgeFg,
                                modifier = Modifier.size(19.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Show Profile to Others",
                                fontSize = 16.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Choose whether other users can see your profile photo, custom banner, and bio.",
                            fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        VisibilityOptionCard(
                            icon = Icons.Filled.Public,
                            title = "Yes (Everyone)",
                            badge = "Yes",
                            description = "Everyone can view your profile photo, banner, and bio.",
                            selected = visibility == "everyone",
                            isDark = isDark,
                            onClick = { persistPrivacy(showOnline, "everyone", maxAllowed, allowedUids) },
                            tag = "privacy_opt_everyone",
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        VisibilityOptionCard(
                            icon = Icons.Filled.Group,
                            title = "Selected People",
                            badge = "Custom",
                            description = "Only selected contacts (within your custom limit) can view your profile.",
                            selected = visibility == "selected",
                            isDark = isDark,
                            onClick = { persistPrivacy(showOnline, "selected", maxAllowed, allowedUids) },
                            tag = "privacy_opt_selected",
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        VisibilityOptionCard(
                            icon = Icons.Filled.VisibilityOff,
                            title = "No (Nobody)",
                            badge = "No",
                            description = "Hide your profile photo, banner, and bio from all other users.",
                            selected = visibility == "nobody",
                            isDark = isDark,
                            onClick = { persistPrivacy(showOnline, "nobody", maxAllowed, allowedUids) },
                            tag = "privacy_opt_nobody",
                        )
                    }
                }
            }

            // Card 3: Username Sync (Save & Add Chat)
            item(key = "username_sync_card") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, borderColor),
                    shadowElevation = if (isDark) 0.dp else 1.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(11.dp))
                                        .background(badgeBg),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AlternateEmail,
                                        contentDescription = null,
                                        tint = badgeFg,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Username Sync (Save & Add Chat)",
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = badgeBg,
                            ) {
                                Text(
                                    text = "Live Sync",
                                    color = badgeFg,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = badgeBg.copy(alpha = 0.72f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "Update your @username or add friends directly by @username with fast timeout-safe Firebase sync.",
                                color = if (isDark) SkyLight else SkyDeep,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Your @username",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SkyCompactInput(
                                value = myUsernameInput,
                                onValueChange = {
                                    myUsernameEdited = true
                                    myUsernameInput = normalizeUsername(it)
                                    usernameSyncMsg = null
                                },
                                placeholder = "@your.username",
                                isDark = isDark,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("privacy_my_username_input"),
                            )
                            Button(
                                enabled = !isSavingUsername && !isAddingFriend,
                                onClick = {
                                    val target = myUsernameInput.trim()
                                    if (target.isEmpty()) {
                                        usernameSyncIsError = true
                                        usernameSyncMsg = "Enter a valid @username first."
                                        return@Button
                                    }
                                    isSavingUsername = true
                                    usernameSyncIsError = false
                                    usernameSyncMsg = "Saving @$target…"
                                    viewModel.saveUsernameQuick(target) { isErr, msg ->
                                        isSavingUsername = false
                                        usernameSyncIsError = isErr
                                        usernameSyncMsg = msg
                                        if (!isErr) myUsernameEdited = false
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SkyMain,
                                    contentColor = Color.White,
                                ),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("privacy_save_username_button"),
                            ) {
                                if (isSavingUsername) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp),
                                    )
                                } else {
                                    Text("Save", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Add friend by @username",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SkyCompactInput(
                                value = friendUsernameInput,
                                onValueChange = {
                                    friendUsernameInput = normalizeUsername(it)
                                    usernameSyncMsg = null
                                },
                                placeholder = "@ali.khan",
                                isDark = isDark,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("privacy_friend_username_input"),
                            )
                            Button(
                                enabled = !isAddingFriend && !isSavingUsername,
                                onClick = {
                                    val target = friendUsernameInput.trim()
                                    if (target.isEmpty()) {
                                        usernameSyncIsError = true
                                        usernameSyncMsg = "Enter a friend's @username."
                                        return@Button
                                    }
                                    isAddingFriend = true
                                    usernameSyncIsError = false
                                    usernameSyncMsg = "Looking up @$target…"
                                    viewModel.addChatByUsername(
                                        rawUsername = target,
                                        onOpenChat = { chatId ->
                                            isAddingFriend = false
                                            friendUsernameInput = ""
                                            usernameSyncIsError = false
                                            usernameSyncMsg = "Chat added with @$target!"
                                            onOpenChat(chatId)
                                        },
                                        onResult = { isErr, msg ->
                                            isAddingFriend = false
                                            usernameSyncIsError = isErr
                                            usernameSyncMsg = msg
                                        },
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SkyDark,
                                    contentColor = Color.White,
                                ),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("privacy_add_chat_button"),
                            ) {
                                if (isAddingFriend) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp),
                                    )
                                } else {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.PersonAdd,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Text("Add Chat", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                }
                            }
                        }

                        if (!usernameSyncMsg.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = when {
                                    usernameSyncIsError -> Color(0xFFFEF2F2)
                                    isSavingUsername || isAddingFriend -> badgeBg
                                    else -> Color(0xFFECFDF5)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("privacy_username_status"),
                            ) {
                                Text(
                                    text = usernameSyncMsg.orEmpty(),
                                    color = when {
                                        usernameSyncIsError -> Color(0xFFB91C1C)
                                        isSavingUsername || isAddingFriend -> badgeFg
                                        else -> Color(0xFF065F46)
                                    },
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Card 4: Custom Limit / Select Contacts (100% live Firebase users)
            item(key = "custom_limit_card") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, borderColor),
                    shadowElevation = if (isDark) 0.dp else 1.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text(
                                    text = "Custom Limit / Select Contacts",
                                    fontSize = 16.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                val summaryLimit = if (maxAllowed == 0L) "No limit" else "Limit $maxAllowed"
                                Text(
                                    text = "$summaryLimit • $selectedVisibleCount selected",
                                    fontSize = 12.5.sp,
                                    color = badgeFg,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = badgeBg,
                            ) {
                                Text(
                                    text = if (maxAllowed == 0L) "No Limit" else "$maxAllowed Max",
                                    color = badgeFg,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = badgeBg.copy(alpha = 0.72f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = limitNotice ?: "Changing the limit or selecting contacts will switch visibility to Selected People automatically.",
                                color = if (isDark) SkyLight else SkyDeep,
                                fontSize = 12.5.sp,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isDark) MaterialTheme.colorScheme.surfaceVariant else SkyBg,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Maximum Allowed People",
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "0 = Unlimited selected contacts",
                                        fontSize = 11.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    IconButton(
                                        onClick = {
                                            val next = (maxAllowed - 1L).coerceAtLeast(0L)
                                            persistPrivacy(showOnline, "selected", next, allowedUids)
                                        },
                                        modifier = Modifier.testTag("privacy_limit_minus"),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (isDark) MaterialTheme.colorScheme.surface else Color.White)
                                                .border(1.dp, Color(0xFFBAE6FD), RoundedCornerShape(8.dp)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(Icons.Filled.Remove, contentDescription = "Decrease limit", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    Text(
                                        text = if (maxAllowed == 0L) "∞" else maxAllowed.toString(),
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = badgeFg,
                                        modifier = Modifier.padding(horizontal = 4.dp),
                                    )
                                    IconButton(
                                        onClick = {
                                            val next = (maxAllowed + 1L).coerceAtMost(200L)
                                            persistPrivacy(showOnline, "selected", next, allowedUids)
                                        },
                                        modifier = Modifier.testTag("privacy_limit_plus"),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (isDark) MaterialTheme.colorScheme.surface else Color.White)
                                                .border(1.dp, Color(0xFFBAE6FD), RoundedCornerShape(8.dp)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(Icons.Filled.Add, contentDescription = "Increase limit", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        if (availableContacts.isEmpty()) {
                            Text(
                                text = "Registered NeonChat contacts will appear here automatically.",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 12.dp),
                            )
                        } else {
                            availableContacts.forEachIndexed { idx, contact ->
                                val isChecked = contact.resolvedUid in allowedUids
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            val nextList = if (isChecked) {
                                                allowedUids - contact.resolvedUid
                                            } else {
                                                if (maxAllowed > 0L && selectedVisibleCount >= maxAllowed) {
                                                    limitNotice = "Maximum Allowed People ($maxAllowed) limit reached."
                                                    return@clickable
                                                }
                                                (allowedUids + contact.resolvedUid).distinct()
                                            }
                                            persistPrivacy(showOnline, "selected", maxAllowed, nextList)
                                        }
                                        .padding(vertical = 10.dp)
                                        .testTag("privacy_contact_${contact.resolvedUid}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        LiveUserAvatar(
                                            db = viewModel.repository.db,
                                            profile = contact,
                                            fallbackName = contact.displayName,
                                            size = 44.dp,
                                            viewerUid = viewModel.currentUserId,
                                            isAdminViewer = viewModel.isAdmin,
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = contact.displayName.ifBlank { contact.username },
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                if (contact.verified) {
                                                    Spacer(modifier = Modifier.width(5.dp))
                                                    BlueTickBadge(size = 14.dp)
                                                }
                                            }
                                            Text(
                                                text = "@${contact.username}",
                                                fontSize = 12.5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (isChecked) SkyMain else Color.Transparent)
                                            .border(
                                                width = 2.dp,
                                                color = if (isChecked) SkyMain else Color(0xFF94A3B8),
                                                shape = RoundedCornerShape(6.dp),
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (isChecked) {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = "Selected",
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                                if (idx < availableContacts.lastIndex) {
                                    HorizontalDivider(color = borderColor.copy(alpha = 0.7f))
                                }
                            }
                        }
                    }
                }
            }

            // Card 5: Blocked Contacts
            item(key = "blocked_card") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, borderColor),
                    shadowElevation = if (isDark) 0.dp else 1.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showBlockedExpanded = !showBlockedExpanded }
                                .padding(vertical = 2.dp)
                                .testTag("privacy_blocked_header"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFFEE2E2)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Block,
                                        contentDescription = null,
                                        tint = Color(0xFFB91C1C),
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Blocked Contacts",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = if (iBlockedUids.isEmpty()) {
                                            "You have not blocked any contacts"
                                        } else {
                                            "${iBlockedUids.size} blocked • Unblock to restore in chat"
                                        },
                                        fontSize = 12.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = badgeBg,
                                ) {
                                    Text(
                                        text = iBlockedUids.size.toString(),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = badgeFg,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                                Icon(
                                    imageVector = if (showBlockedExpanded) Icons.Filled.ExpandMore else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        AnimatedVisibility(visible = showBlockedExpanded && iBlockedUids.isNotEmpty()) {
                            Column(
                                modifier = Modifier.padding(top = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                iBlockedUids.forEach { uid ->
                                    val user = blockedContacts.firstOrNull { it.resolvedUid == uid }
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color(0xFFFEF2F2),
                                        border = BorderStroke(1.dp, Color(0xFFFECACA)),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = user?.displayName?.ifBlank { "@${user.username}" } ?: "User (${uid.take(6)})",
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF0F172A),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                if (user != null) {
                                                    Text(
                                                        text = "@${user.username}",
                                                        fontSize = 12.sp,
                                                        color = Color(0xFF64748B),
                                                    )
                                                }
                                            }
                                            Button(
                                                onClick = { viewModel.setBlockState(uid, false) },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = SkyMain,
                                                    contentColor = Color.White,
                                                ),
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                modifier = Modifier
                                                    .height(48.dp)
                                                    .testTag("privacy_unblock_$uid"),
                                            ) {
                                                Text("Unblock", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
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
private fun SkyCompactInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (isDark) Color(0xFF0F172A) else SkyBg)
            .border(1.5.dp, if (isDark) Color(0xFF0284C7) else Color(0xFFBAE6FD), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            ),
            cursorBrush = SolidColor(SkyMain),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun VisibilityOptionCard(
    icon: ImageVector,
    title: String,
    badge: String,
    description: String,
    selected: Boolean,
    isDark: Boolean,
    onClick: () -> Unit,
    tag: String,
) {
    val bg = when {
        selected && isDark -> Color(0xFF0C4A6E).copy(alpha = 0.55f)
        selected -> SkyBg
        isDark -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        else -> Color.White
    }
    val border = if (selected) SkyMain else if (isDark) MaterialTheme.colorScheme.outlineVariant else Color(0xFFE0F2FE)

    Surface(
        shape = RoundedCornerShape(15.dp),
        color = bg,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, border),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(tag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) SkyMain else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(21.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) SkyMain else Color(0xFFE0F2FE),
                    ) {
                        Text(
                            text = badge,
                            color = if (selected) Color.White else SkyDark,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = description,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 16.sp,
                )
            }
            Box(
                modifier = Modifier
                    .size(21.dp)
                    .clip(CircleShape)
                    .border(
                        width = 2.dp,
                        color = if (selected) SkyMain else Color(0xFF94A3B8),
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(SkyMain),
                    )
                }
            }
        }
    }
}
