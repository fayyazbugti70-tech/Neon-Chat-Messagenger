package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Publish
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.ADMIN_EMAIL
import com.example.data.isModeratorEmail
import com.example.data.AdminReport
import com.example.data.ConnectionState
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.ui.NeonChatViewModel
import com.example.ui.components.BlueTickBadge
import com.example.ui.components.LiveUserAvatar
import com.example.ui.components.NeonIcons
import com.example.ui.components.VersionedBannerCard
import com.example.ui.theme.DangerRed
import com.example.ui.theme.WarningAmber

private val SkyHeaderStart = Color(0xFF0369A1)
private val SkyHeaderMid = Color(0xFF0EA5E9)
private val SkyHeaderEnd = Color(0xFF38BDF8)
private val SkyPrimaryBlue = Color(0xFF2563EB)
private val SkyBadgeBg = Color(0xFFE0F2FE)
private val SkyBadgeFg = Color(0xFF0369A1)
private val SkyUnbanBg = Color(0xFFDBEAFE)
private val SkyUnbanFg = Color(0xFF1D4ED8)
private val SkyDotColor = Color(0xFFE0F2FE)

private enum class AdminFilterTab {
    PENDING,
    BANNED,
    USERS,
    BANNER,
    NOTICES,
}

@Composable
fun AdminPanelScreen(
    viewModel: NeonChatViewModel,
    onOpenChat: (String) -> Unit = {},
    onClose: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    if (!viewModel.isAdmin) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Access Denied: Only Admin can view this panel.", color = DangerRed)
        }
        return
    }

    val liveProfiles by viewModel.liveProfiles.collectAsStateWithLifecycle()
    val isProfilesSynced by viewModel.isProfilesSynced.collectAsStateWithLifecycle()
    val profileSyncError by viewModel.profileSyncError.collectAsStateWithLifecycle()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val banner by viewModel.bannerState.collectAsStateWithLifecycle()
    val announcementsState by viewModel.announcementsState.collectAsStateWithLifecycle()
    val inboxState by viewModel.adminInboxState.collectAsStateWithLifecycle()
    val userReportSummaries by viewModel.userReportSummariesState.collectAsStateWithLifecycle()
    val uploadProgress by viewModel.uploadProgress.collectAsStateWithLifecycle()

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.4f
    val pageBg = if (isDark) MaterialTheme.colorScheme.background else Color(0xFFEEF3F8)

    var selectedTab by remember { mutableStateOf(AdminFilterTab.USERS) }
    var searchQuery by remember { mutableStateOf("") }
    var isSearchExpanded by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }
    var addUsernameInput by remember { mutableStateOf("") }
    var isLookingUpUsername by remember { mutableStateOf(false) }
    var lookupFeedback by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var selectedUserForAction by remember { mutableStateOf<UserProfile?>(null) }
    var selectedReportForAction by remember { mutableStateOf<AdminReport?>(null) }
    var showResolvedReports by remember { mutableStateOf(false) }

    BackHandler(enabled = isSearchExpanded) {
        searchQuery = ""
        isSearchExpanded = false
    }

    LaunchedEffect(isSearchExpanded) {
        if (isSearchExpanded) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(Unit) {
        if (!isProfilesSynced || liveProfiles.isEmpty()) {
            viewModel.refreshUsersDirectory()
        }
    }

    // Hide all whitelisted moderator Gmail accounts from the moderation user list
    val allUsers = remember(liveProfiles, viewModel.currentUserId) {
        liveProfiles.values
            .filter { user ->
                user.resolvedUid != viewModel.currentUserId &&
                    !isModeratorEmail(user.email)
            }
            .sortedWith(
                compareByDescending<UserProfile> { it.isBanned }
                    .thenByDescending { it.verified }
                    .thenBy { it.displayName.lowercase() }
            )
    }
    val bannedUsers = remember(allUsers) { allUsers.filter { it.isBanned } }
    val allReports = remember(inboxState) { (inboxState as? UiState.Success)?.data.orEmpty() }
    val pendingReports = remember(allReports) { allReports.filter { !it.resolved } }

    val q = searchQuery.trim().removePrefix("@").lowercase()
    val filteredUsers = remember(allUsers, bannedUsers, selectedTab, q) {
        val base = if (selectedTab == AdminFilterTab.BANNED) bannedUsers else allUsers
        if (q.isEmpty()) base
        else base.filter {
            it.displayName.lowercase().contains(q) ||
                it.usernameLower.contains(q) ||
                it.username.lowercase().contains(q) ||
                it.resolvedUid.lowercase().contains(q) ||
                (it.isBanned && "banned".contains(q))
        }
    }

    val filteredReports = remember(allReports, pendingReports, showResolvedReports, liveProfiles, q) {
        val base = if (showResolvedReports) allReports else pendingReports
        if (q.isEmpty()) base
        else base.filter {
            val reporter = liveProfiles[it.reporterUid]
            it.subject.lowercase().contains(q) ||
                it.details.lowercase().contains(q) ||
                it.reporterUid.lowercase().contains(q) ||
                it.targetUid.lowercase().contains(q) ||
                it.category.lowercase().contains(q) ||
                reporter?.displayName?.lowercase()?.contains(q) == true ||
                reporter?.usernameLower?.contains(q) == true
        }
    }

    val syncDotColor = when {
        profileSyncError != null -> Color(0xFFFCA5A5)
        connectionState == ConnectionState.OFFLINE -> WarningAmber
        isProfilesSynced -> SkyDotColor
        else -> Color.White.copy(alpha = 0.7f)
    }
    val syncLabel = when {
        profileSyncError != null -> "Sync Error"
        connectionState == ConnectionState.OFFLINE -> "Offline"
        isProfilesSynced -> "Live Sync"
        else -> "Syncing…"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(pageBg),
    ) {
        // Sky-Blue Header matching screenshot exactly
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(SkyHeaderStart, SkyHeaderMid, SkyHeaderEnd)))
                .statusBarsPadding()
                .padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 16.dp),
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = NeonIcons.AdminShieldFilled,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Admin Moderation\nAlerts",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 22.sp,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "✓ Admin Mode Active...",
                                color = Color.White.copy(alpha = 0.95f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.48f)),
                            modifier = Modifier
                                .clickable { viewModel.refreshUsersDirectory() }
                                .testTag("admin_live_sync_pill"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(syncDotColor),
                                )
                                Text(
                                    text = syncLabel,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                if (isSearchExpanded) {
                                    searchQuery = ""
                                    isSearchExpanded = false
                                } else {
                                    isSearchExpanded = true
                                }
                            },
                            modifier = Modifier.testTag("admin_header_search_button"),
                        ) {
                            Icon(
                                imageVector = if (isSearchExpanded) Icons.Filled.Close else Icons.Filled.Search,
                                contentDescription = if (isSearchExpanded) "Close search" else "Search users",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }

                // Toggleable inline live search bar inside the blue header
                AnimatedVisibility(
                    visible = isSearchExpanded,
                    enter = fadeIn() + expandVertically(expandFrom = Alignment.Top),
                    exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Top),
                ) {
                    val activeBaseCount = when (selectedTab) {
                        AdminFilterTab.PENDING -> if (showResolvedReports) allReports.size else pendingReports.size
                        AdminFilterTab.BANNED -> bannedUsers.size
                        else -> allUsers.size
                    }
                    val activeMatchCount = if (selectedTab == AdminFilterTab.PENDING) filteredReports.size else filteredUsers.size
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp, end = 6.dp)
                            .height(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White)
                            .padding(start = 12.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            tint = SkyHeaderStart,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = if (selectedTab == AdminFilterTab.PENDING) {
                                        "Search alerts, @handle, or user ID..."
                                    } else {
                                        "Search name, @handle, or user ID..."
                                    },
                                    color = Color(0xFF64748B),
                                    fontSize = 13.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = Color(0xFF0F172A),
                                    fontSize = 14.sp,
                                ),
                                cursorBrush = SolidColor(SkyHeaderStart),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(searchFocusRequester)
                                    .testTag("admin_search_input"),
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = SkyBadgeBg,
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .testTag("admin_search_count"),
                        ) {
                            Text(
                                text = "$activeMatchCount/$activeBaseCount",
                                color = SkyBadgeFg,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                        IconButton(
                            onClick = {
                                searchQuery = ""
                                isSearchExpanded = false
                            },
                            modifier = Modifier.testTag("admin_search_close_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Clear and close search",
                                tint = Color(0xFF475569),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 3 Stat Cards (Pending, Banned, Users)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AdminStatCard(
                        count = pendingReports.size,
                        label = "Pending",
                        active = selectedTab == AdminFilterTab.PENDING,
                        onClick = { selectedTab = AdminFilterTab.PENDING },
                        modifier = Modifier.weight(1f).testTag("admin_stat_pending"),
                    )
                    AdminStatCard(
                        count = bannedUsers.size,
                        label = "Banned",
                        active = selectedTab == AdminFilterTab.BANNED,
                        onClick = { selectedTab = AdminFilterTab.BANNED },
                        modifier = Modifier.weight(1f).testTag("admin_stat_banned"),
                    )
                    AdminStatCard(
                        count = allUsers.size,
                        label = "Users",
                        active = selectedTab == AdminFilterTab.USERS,
                        onClick = { selectedTab = AdminFilterTab.USERS },
                        modifier = Modifier.weight(1f).testTag("admin_stat_users"),
                    )
                }
            }
        }

        if (uploadProgress != null) {
            LinearProgressIndicator(color = SkyPrimaryBlue, modifier = Modifier.fillMaxWidth())
            Text(
                uploadProgress.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = SkyPrimaryBlue,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        when (selectedTab) {
            AdminFilterTab.PENDING -> {
                AdminPendingTab(
                    viewModel = viewModel,
                    reports = filteredReports,
                    showResolved = showResolvedReports,
                    onToggleShowResolved = { showResolvedReports = !showResolvedReports },
                    liveProfiles = liveProfiles,
                    reportSummaries = userReportSummaries,
                    onReviewReport = { selectedReportForAction = it },
                    onManageUser = { selectedUserForAction = it },
                )
            }
            AdminFilterTab.BANNED, AdminFilterTab.USERS -> {
                AdminUsersList(
                    viewModel = viewModel,
                    users = filteredUsers,
                    reportSummaries = userReportSummaries,
                    isBannedTab = selectedTab == AdminFilterTab.BANNED,
                    searchQuery = q,
                    syncError = profileSyncError,
                    onRetrySync = { viewModel.refreshUsersDirectory() },
                    onSelectUser = { selectedUserForAction = it },
                )
            }
            AdminFilterTab.BANNER -> AdminBannerTab(
                viewModel = viewModel,
                banner = banner,
                busy = uploadProgress != null,
            )
            AdminFilterTab.NOTICES -> AdminUpdatesTab(
                viewModel = viewModel,
                announcementsState = announcementsState,
            )
        }
    }

    // Real Moderation Popup (Ban/Unban, Blue Tick ✓, Direct Chat, Ignore) - No Email Exposed
    selectedUserForAction?.let { initialUser ->
        val user = liveProfiles[initialUser.resolvedUid] ?: initialUser
        var banReasonInput by remember(user.resolvedUid) { mutableStateOf(user.banReason) }
        AlertDialog(
            onDismissRequest = { selectedUserForAction = null },
            shape = RoundedCornerShape(18.dp),
            containerColor = if (isDark) MaterialTheme.colorScheme.surfaceContainer else Color.White,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    LiveUserAvatar(
                        db = viewModel.repository.db,
                        profile = user,
                        fallbackName = user.displayName,
                        size = 44.dp,
                        showOnlineDot = true,
                        viewerUid = viewModel.currentUserId,
                        isAdminViewer = true,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(
                                text = user.displayName.ifBlank { user.username },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (user.verified) BlueTickBadge(size = 16.dp)
                        }
                        Text(
                            text = "@${user.username}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val audit = userReportSummaries[user.resolvedUid]
                    if (audit != null || (user.isBanned && user.banReason.isNotBlank())) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (user.isBanned) Color(0xFFFEF2F2) else Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, if (user.isBanned) Color(0xFFFECACA) else Color(0xFFE2E8F0)),
                            modifier = Modifier.fillMaxWidth().testTag("admin_report_audit_box"),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if (user.isBanned && user.banReason.isNotBlank()) {
                                    Text(
                                        text = user.banReason,
                                        color = Color(0xFF991B1B),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                if (audit != null) {
                                    Text(
                                        text = "Unique Reports: ${audit.uniqueReportCount} / ${audit.autoBanThreshold} (${audit.status.uppercase()})",
                                        color = Color(0xFF334155),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    val latestReason = audit.reasons.lastOrNull().orEmpty()
                                    if (latestReason.isNotBlank()) {
                                        Text(
                                            text = "Latest: $latestReason",
                                            color = Color(0xFF64748B),
                                            fontSize = 11.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (!user.isBanned) {
                        OutlinedTextField(
                            value = banReasonInput,
                            onValueChange = { banReasonInput = it.take(300) },
                            label = { Text("Ban reason (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("admin_ban_reason_input"),
                        )
                    }
                    Button(
                        onClick = {
                            viewModel.toggleUserBan(
                                user.resolvedUid,
                                !user.isBanned,
                                if (!user.isBanned) banReasonInput.trim() else "",
                            )
                            selectedUserForAction = null
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (user.isBanned) SkyUnbanBg else Color(0xFFFEE2E2),
                            contentColor = if (user.isBanned) SkyUnbanFg else Color(0xFFB91C1C),
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_action_ban"),
                    ) {
                        Icon(
                            if (user.isBanned) Icons.Filled.CheckCircle else Icons.Filled.Block,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (user.isBanned) "Unban User" else "Ban User",
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    Button(
                        onClick = {
                            viewModel.toggleUserVerified(user.resolvedUid, !user.verified)
                            selectedUserForAction = null
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SkyBadgeBg,
                            contentColor = SkyBadgeFg,
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_action_verify"),
                    ) {
                        BlueTickBadge(size = 16.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (user.verified) "Remove Blue Tick (✓)" else "Blue Tick (✓)",
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    if (!user.isBanned) {
                        Button(
                            onClick = {
                                selectedUserForAction = null
                                viewModel.startChatWith(user.resolvedUid, onOpenChat)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFF1F5F9),
                                contentColor = Color(0xFF334155),
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_action_chat"),
                        ) {
                            Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Open Chat", fontWeight = FontWeight.Bold)
                        }
                    }

                    Button(
                        onClick = { selectedUserForAction = null },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFF1F5F9),
                            contentColor = Color(0xFF334155),
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        Text("Ignore", fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {},
        )
    }

    // Incoming Report / Help & Support Moderation Popup
    selectedReportForAction?.let { rep ->
        val isFeedback = rep.category.equals("FEEDBACK", ignoreCase = true)
        val targetUser = rep.targetUid.takeIf { it.isNotBlank() }?.let { liveProfiles[it] }
        val reporterUser = rep.reporterUid.takeIf { it.isNotBlank() }?.let { liveProfiles[it] }
        val targetAudit = rep.targetUid.takeIf { it.isNotBlank() }?.let { userReportSummaries[it] }
        val headerSubLabel = if (isFeedback && rep.targetUid.isBlank()) {
            val name = reporterUser?.displayName?.ifBlank { "User" } ?: "User"
            val handle = reporterUser?.username?.takeIf { it.isNotBlank() }?.let { " (@$it)" }.orEmpty()
            "From: $name$handle • ${if (rep.resolved) "Resolved" else "Pending"}"
        } else {
            val targetLabel = targetUser?.displayName?.ifBlank { "@${targetUser.username}" }
                ?: rep.targetUid.takeIf { it.isNotBlank() }?.let { "User (${it.take(8)})" }
                ?: "Reported Account"
            targetLabel + if (targetAudit != null) {
                " • Reports: ${targetAudit.uniqueReportCount}/${targetAudit.autoBanThreshold}"
            } else ""
        }
        AlertDialog(
            onDismissRequest = { selectedReportForAction = null },
            shape = RoundedCornerShape(18.dp),
            containerColor = if (isDark) MaterialTheme.colorScheme.surfaceContainer else Color.White,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (isFeedback && rep.targetUid.isBlank()) {
                        LiveUserAvatar(
                            db = viewModel.repository.db,
                            profile = reporterUser,
                            fallbackName = reporterUser?.displayName?.ifBlank { "U" } ?: "U",
                            size = 38.dp,
                            viewerUid = viewModel.currentUserId,
                            isAdminViewer = true,
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                        Text(
                            text = rep.subject.ifBlank { if (isFeedback) "Help & Support" else "Moderation Report" },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            text = headerSubLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = rep.details,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (rep.targetUid.isNotBlank() && targetUser?.isProtectedAccount != true) {
                        Button(
                            onClick = {
                                viewModel.handleReportAction(rep, "Ban") {
                                    selectedReportForAction = null
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFFEE2E2),
                                contentColor = Color(0xFFB91C1C),
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("report_popup_ban"),
                        ) {
                            Icon(Icons.Filled.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Ban", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = {
                                viewModel.handleReportAction(rep, "Blue Tick") {
                                    selectedReportForAction = null
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SkyBadgeBg,
                                contentColor = SkyBadgeFg,
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("report_popup_blue_tick"),
                        ) {
                            BlueTickBadge(size = 16.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Blue Tick", fontWeight = FontWeight.Bold)
                        }
                    }
                    Button(
                        onClick = {
                            viewModel.handleReportAction(rep, "Ignore") {
                                selectedReportForAction = null
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFF1F5F9),
                            contentColor = Color(0xFF334155),
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("report_popup_ignore"),
                    ) {
                        Text("Ignore", fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {},
        )
    }
}

@Composable
private fun AdminStatCard(
    count: Int,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = if (active) 0.28f else 0.16f),
        border = BorderStroke(
            width = if (active) 2.dp else 1.dp,
            color = if (active) Color.White else Color.White.copy(alpha = 0.34f),
        ),
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp)) {
            Text(
                text = count.toString(),
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 25.sp,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                color = Color.White.copy(alpha = 0.94f),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun AdminPillTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) SkyPrimaryBlue else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (selected) SkyPrimaryBlue else Color(0xFFCBD5E1)),
        modifier = Modifier
            .height(40.dp)
            .clickable(onClick = onClick)
            .testTag(tag),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 13.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun AdminSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    isDark: Boolean,
    horizontalPadding: androidx.compose.ui.unit.Dp = 14.dp,
) {
    val bg = if (isDark) MaterialTheme.colorScheme.surfaceContainer else Color.White
    val borderColor = if (isDark) MaterialTheme.colorScheme.outlineVariant else Color(0xFFCBD5E1)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(1.2.dp, borderColor, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(19.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 14.sp,
                ),
                cursorBrush = SolidColor(SkyPrimaryBlue),
                modifier = Modifier.fillMaxWidth().testTag("admin_search_input"),
            )
        }
        if (query.isNotEmpty()) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Clear search",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(18.dp)
                    .clickable { onQueryChange("") },
            )
        }
    }
}

@Composable
private fun AdminAddByUsernameRow(
    value: String,
    onValueChange: (String) -> Unit,
    busy: Boolean,
    isDark: Boolean,
    onAddClick: () -> Unit,
) {
    val bg = if (isDark) MaterialTheme.colorScheme.surfaceContainer else Color.White
    val borderColor = if (isDark) MaterialTheme.colorScheme.outlineVariant else Color(0xFFCBD5E1)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(bg)
                .border(1.2.dp, borderColor, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (value.isEmpty()) {
                Text(
                    text = "Add user by @username (e.g. @ali_khan)",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = { onValueChange(it.take(24)) },
                singleLine = true,
                textStyle = TextStyle(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 13.5.sp,
                ),
                cursorBrush = SolidColor(SkyPrimaryBlue),
                modifier = Modifier.fillMaxWidth().testTag("admin_add_username_input"),
            )
        }
        Button(
            onClick = onAddClick,
            enabled = !busy && value.isNotBlank(),
            colors = ButtonDefaults.buttonColors(
                containerColor = SkyPrimaryBlue,
                contentColor = Color.White,
            ),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 18.dp),
            modifier = Modifier.height(48.dp).testTag("admin_add_username_button"),
        ) {
            if (busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = Color.White,
                    strokeWidth = 2.dp,
                )
            } else {
                Text("Add", fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun AdminEmptyState(
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(SkyBadgeBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                tint = SkyBadgeFg,
                modifier = Modifier.size(30.dp),
            )
        }
        Text(
            text = title,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Text(
            text = subtitle,
            fontSize = 13.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedButton(
                onClick = onAction,
                shape = RoundedCornerShape(10.dp),
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun AdminUsersList(
    viewModel: NeonChatViewModel,
    users: List<UserProfile>,
    reportSummaries: Map<String, com.example.data.UserReportSummary> = emptyMap(),
    isBannedTab: Boolean,
    searchQuery: String = "",
    syncError: String?,
    onRetrySync: () -> Unit,
    onSelectUser: (UserProfile) -> Unit,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.4f
    val cardBg = if (isDark) MaterialTheme.colorScheme.surfaceContainer else Color.White
    val borderColor = if (isDark) MaterialTheme.colorScheme.outlineVariant else Color(0xFFE2E8F0)
    val nowMs = remember { System.currentTimeMillis() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (syncError != null) {
            item {
                AdminEmptyState(
                    title = "Sync Interrupted",
                    subtitle = syncError,
                    actionLabel = "Retry Sync",
                    onAction = onRetrySync,
                )
            }
        } else if (users.isEmpty()) {
            item {
                AdminEmptyState(
                    title = when {
                        searchQuery.isNotBlank() -> "No Matching Users"
                        isBannedTab -> "No Banned Users"
                        else -> "No Users Found"
                    },
                    subtitle = when {
                        searchQuery.isNotBlank() -> "No users matched \"$searchQuery\" by name, @handle, or ID."
                        isBannedTab -> "No accounts are currently suspended."
                        else -> "Registered NeonChat users will sync here automatically."
                    },
                    actionLabel = if (searchQuery.isBlank()) "Refresh Live Sync" else null,
                    onAction = if (searchQuery.isBlank()) onRetrySync else null,
                )
            }
        } else {
            items(users, key = { it.resolvedUid }) { user ->
                val reportAudit = reportSummaries[user.resolvedUid]
                val isAutoBanned = user.isBanned && (
                    user.banReason.contains("Robot", ignoreCase = true) ||
                        user.banReason.contains("Auto-Banned", ignoreCase = true) ||
                        user.banReason.contains("Automatically banned", ignoreCase = true)
                    )
                val lastSeenMs = user.lastSeen?.toDate()?.time ?: 0L
                val isRecentlyActive = lastSeenMs == 0L || (nowMs - lastSeenMs) <= 24L * 60L * 60L * 1000L
                val pillText = when {
                    isAutoBanned -> "AUTO-BANNED"
                    user.isBanned -> "BANNED"
                    user.online -> "ONLINE"
                    isRecentlyActive -> "ACTIVE"
                    else -> "OFFLINE"
                }
                val pillBg = when (pillText) {
                    "AUTO-BANNED", "BANNED" -> Color(0xFFFEE2E2)
                    "OFFLINE" -> if (isDark) MaterialTheme.colorScheme.surfaceVariant else Color(0xFFF1F5F9)
                    else -> SkyBadgeBg
                }
                val pillFg = when (pillText) {
                    "AUTO-BANNED", "BANNED" -> Color(0xFF991B1B)
                    "OFFLINE" -> if (isDark) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFF475569)
                    else -> SkyBadgeFg
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, borderColor),
                    shadowElevation = if (isDark) 0.dp else 0.5.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectUser(user) }
                        .testTag("admin_user_card_${user.resolvedUid}"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LiveUserAvatar(
                            db = viewModel.repository.db,
                            profile = user,
                            fallbackName = user.displayName,
                            size = 48.dp,
                            showOnlineDot = false,
                            viewerUid = viewModel.currentUserId,
                            isAdminViewer = true,
                        )
                        Spacer(modifier = Modifier.width(13.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Text(
                                    text = user.displayName.ifBlank { user.username },
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isDark) MaterialTheme.colorScheme.onSurface else Color(0xFF0F172A),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (user.verified) BlueTickBadge(size = 16.dp)
                            }
                            Spacer(modifier = Modifier.height(1.dp))
                            Text(
                                text = "@${user.username}",
                                fontSize = 13.5.sp,
                                color = if (isDark) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFF475569),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val uniqueCount = reportAudit?.uniqueReportCount ?: 0L
                            val threshold = reportAudit?.autoBanThreshold ?: 0L
                            if (user.isBanned && user.banReason.isNotBlank()) {
                                Text(
                                    text = "[${user.banReason}]" + if (uniqueCount > 0L) " (Reports: $uniqueCount/$threshold)" else "",
                                    fontSize = 11.5.sp,
                                    color = Color(0xFFB91C1C),
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            } else if (uniqueCount > 0L) {
                                Text(
                                    text = "Unique Reports: $uniqueCount/$threshold",
                                    fontSize = 11.5.sp,
                                    color = WarningAmber,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = pillBg,
                        ) {
                            Text(
                                text = pillText,
                                color = pillFg,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminPendingTab(
    viewModel: NeonChatViewModel,
    reports: List<AdminReport>,
    showResolved: Boolean,
    onToggleShowResolved: () -> Unit,
    liveProfiles: Map<String, UserProfile>,
    reportSummaries: Map<String, com.example.data.UserReportSummary> = emptyMap(),
    onReviewReport: (AdminReport) -> Unit = {},
    onManageUser: (UserProfile) -> Unit,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.4f
    val cardBg = if (isDark) MaterialTheme.colorScheme.surfaceContainer else Color.White
    val borderColor = if (isDark) MaterialTheme.colorScheme.outlineVariant else Color(0xFFE2E8F0)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (showResolved) "All Alerts & Reports" else "Pending Alerts & Reports",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onToggleShowResolved) {
                    Text(
                        text = if (showResolved) "Hide Resolved" else "Show Resolved",
                        color = SkyPrimaryBlue,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        if (reports.isEmpty()) {
            item {
                AdminEmptyState(
                    title = if (showResolved) "Inbox Clear" else "No Pending Alerts",
                    subtitle = "New user reports and feedback will sync here automatically.",
                )
            }
        } else {
            items(reports, key = { it.id }) { rep ->
                val isFeedback = rep.category.equals("FEEDBACK", ignoreCase = true)
                val targetUser = rep.targetUid.takeIf { it.isNotBlank() }?.let { liveProfiles[it] }
                val targetAudit = rep.targetUid.takeIf { it.isNotBlank() }?.let { reportSummaries[it] }
                val reporterUser = liveProfiles[rep.reporterUid]
                LaunchedEffect(rep.reporterUid) {
                    if (rep.reporterUid.isNotBlank() && liveProfiles[rep.reporterUid] == null) {
                        viewModel.ensureProfileSynced(rep.reporterUid)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, borderColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onReviewReport(rep) }
                        .testTag("admin_report_card_${rep.id}"),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = when {
                                    rep.resolved -> SkyBadgeBg
                                    isFeedback -> Color(0xFFDBEAFE)
                                    else -> Color(0xFFFEF9C3)
                                },
                            ) {
                                Text(
                                    text = when {
                                        rep.resolved -> "RESOLVED"
                                        isFeedback -> "HELP & SUPPORT"
                                        else -> rep.category
                                    },
                                    color = when {
                                        rep.resolved -> SkyBadgeFg
                                        isFeedback -> Color(0xFF1D4ED8)
                                        else -> Color(0xFF854D0E)
                                    },
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                            if (!rep.resolved) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color(0xFFFEE2E2),
                                ) {
                                    Text(
                                        text = "PENDING",
                                        color = Color(0xFFB91C1C),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    )
                                }
                            }
                            if (targetAudit != null && targetAudit.uniqueReportCount > 0L) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Reports: ${targetAudit.uniqueReportCount}/${targetAudit.autoBanThreshold}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DangerRed,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            Text(
                                formatRelativeTimestamp(rep.createdAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        // Reporter profile header (photo, display name, @username)
                        val reporterName = reporterUser?.displayName?.ifBlank { "User" } ?: "User"
                        val reporterUsername = reporterUser?.username?.takeIf { it.isNotBlank() }?.let { "@$it" }.orEmpty()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            LiveUserAvatar(
                                db = viewModel.repository.db,
                                profile = reporterUser,
                                fallbackName = reporterName,
                                size = 34.dp,
                                viewerUid = viewModel.currentUserId,
                                isAdminViewer = true,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = reporterName,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (reporterUsername.isNotEmpty()) {
                                    Text(
                                        text = reporterUsername,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SkyPrimaryBlue,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        Text(rep.subject, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                        Text(
                            rep.details,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (!rep.resolved && rep.category.equals("REPORT", ignoreCase = true) && targetUser?.isProtectedAccount != true) {
                                TextButton(onClick = { onReviewReport(rep) }) {
                                    Text("Review Actions", color = DangerRed, fontWeight = FontWeight.Bold)
                                }
                            } else if (targetUser != null && !targetUser.isProtectedAccount) {
                                TextButton(onClick = { onManageUser(targetUser) }) {
                                    Text("Manage User", color = DangerRed, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            TextButton(onClick = { viewModel.markReportResolved(rep.id, !rep.resolved) }) {
                                Text(
                                    if (rep.resolved) "Mark Unresolved" else "Mark Resolved",
                                    color = SkyPrimaryBlue,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminBannerTab(
    viewModel: NeonChatViewModel,
    banner: com.example.data.AppBanner?,
    busy: Boolean,
) {
    var title by remember { mutableStateOf("") }
    var subtitle by remember { mutableStateOf("") }
    var imageUrl by remember { mutableStateOf("") }
    var active by remember { mutableStateOf(true) }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(banner?.mediaVersion) {
        if (banner != null) {
            title = banner.title
            subtitle = banner.subtitle
            imageUrl = banner.imageUrl
            active = banner.active
        }
    }

    val bannerPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedUri = uri
            imageUrl = ""
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Live Preview", style = MaterialTheme.typography.titleSmall, color = SkyPrimaryBlue)
            Spacer(modifier = Modifier.height(6.dp))
            if (pickedUri != null) {
                AsyncImage(
                    model = pickedUri,
                    contentDescription = "New banner preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(20.dp)),
                )
            } else {
                VersionedBannerCard(db = viewModel.repository.db, banner = banner)
            }
        }
        item {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(100) },
                label = { Text("Banner Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            OutlinedTextField(
                value = subtitle,
                onValueChange = { subtitle = it.take(180) },
                label = { Text("Banner Subtitle") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            OutlinedTextField(
                value = imageUrl,
                onValueChange = {
                    imageUrl = it
                    if (it.isNotBlank()) pickedUri = null
                },
                label = { Text("Optional HTTPS Image URL") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            OutlinedButton(
                onClick = { bannerPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.Filled.Image, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (pickedUri != null) "Gallery Photo Selected (Tap to Change)" else "Pick Banner Photo from Gallery")
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Show banner to all users", style = MaterialTheme.typography.titleSmall)
                Switch(checked = active, onCheckedChange = { active = it })
            }
        }
        item {
            Button(
                enabled = !busy,
                onClick = {
                    viewModel.updateGlobalBanner(
                        title = title,
                        subtitle = subtitle,
                        active = active,
                        imageUrl = imageUrl,
                        imageUri = pickedUri,
                    ) { pickedUri = null }
                },
                colors = ButtonDefaults.buttonColors(containerColor = SkyPrimaryBlue),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_banner_button"),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.Filled.Publish, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Publish Banner Live")
            }
        }
    }
}

@Composable
private fun AdminUpdatesTab(
    viewModel: NeonChatViewModel,
    announcementsState: UiState<List<com.example.data.Announcement>>,
) {
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var important by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Publish Announcement", style = MaterialTheme.typography.titleSmall, color = SkyPrimaryBlue)
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it.take(120) },
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it.take(1000) },
                        label = { Text("Message body") },
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Mark as IMPORTANT", modifier = Modifier.weight(1f))
                        Switch(checked = important, onCheckedChange = { important = it })
                    }
                    Button(
                        enabled = title.isNotBlank() && body.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = SkyPrimaryBlue),
                        onClick = {
                            viewModel.publishAnnouncement(title, body, if (important) "IMPORTANT" else "NORMAL") {
                                title = ""
                                body = ""
                                important = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Publish to All Phones") }
                }
            }
        }
        val list = (announcementsState as? UiState.Success)?.data.orEmpty()
        items(list, key = { it.id }) { ann ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(ann.title, style = MaterialTheme.typography.titleSmall)
                        Text(
                            ann.body,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                        )
                    }
                    IconButton(onClick = { viewModel.deleteAnnouncement(ann.id) }) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete announcement", tint = DangerRed)
                    }
                }
            }
        }
    }
}
