package com.campus.network.feature.profile

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.campus.network.core.model.LocationPrivacyScope
import com.campus.network.core.model.StudentProfile
import com.campus.network.core.model.isRealProfileDisplayName
import com.campus.network.core.model.stableUserId
import com.campus.network.core.security.SecurityPreferencesStore
import com.campus.network.core.ui.accessibility.accessibleFocusIndicator
import com.campus.network.core.ui.accessibility.accessibleHeading
import com.campus.network.core.ui.accessibility.accessiblePane
import com.campus.network.core.ui.accessibility.accessibleTouchTarget
import com.campus.network.core.ui.accessibility.rememberReducedMotionEnabled
import com.campus.network.core.ui.components.CampusStudentAvatar
import com.campus.network.core.ui.components.CampusSuccessSnackBanner
import com.campus.network.core.ui.components.HomescreenBackground
import com.campus.network.core.ui.components.HomescreenInk
import com.campus.network.core.ui.components.HomescreenPurple
import com.campus.network.core.ui.components.MoodCheckIn
import com.campus.network.core.ui.components.SecurityUpgradeBottomSheet
import com.campus.network.core.ui.notifications.CampusSystemNotificationCenter
import com.campus.network.core.ui.theme.BrandBluePrimary
import com.campus.network.core.ui.theme.CampusThemeController
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private enum class SettingsInlineSubView {
    NONE,
    ADDRESS_SETTINGS,
    STORAGE_PLAN
}

/**
 * Settings screen modeled pixel-accurately after the Daily UI 007 Settings reference:
 *  - Clean top header with back arrow + bold "Settings"
 *  - Signature Patriarch dot-grid theme canvas (Light violet / Dark night obsidian)
 *  - Card 1: Expandable "General Settings" accordion card with User row, Account Settings,
 *    Push Notifications toggle, Dark Mode toggle, and Address Settings trigger
 *  - Cards 2–6: Stacked rounded floating pill rows ("Storage & Plan", "Security",
 *    "Redeem a code", "Contact us", "Log out"), each wired to live app actions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: ProfileViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToNotificationSettings: () -> Unit,
    onUpdateLocationScope: (LocationPrivacyScope) -> Unit = {},
    currentLocationScope: LocationPrivacyScope = LocationPrivacyScope.VERIFIED_CAMPUS_PEERS,
    onRedeemServerInvite: (String) -> Unit = {},
    onRedeemLocationToken: (String) -> Unit = {},
    onSignOut: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val profile = uiState.profile
    val snackbarHostState = remember { SnackbarHostState() }

    val isDarkMode by CampusThemeController.isDarkMode.collectAsState()
    val autoMoodEnabled by MoodCheckIn.autoPromptEnabled.collectAsState()
    val currentUserId = profile?.stableUserId().orEmpty()
    val securityState by remember(context, currentUserId) {
        SecurityPreferencesStore.observeState(context, currentUserId)
    }.collectAsState()

    var pushNotificationsEnabled by remember {
        mutableStateOf(
            CampusSystemNotificationCenter.isPushEnabled(context) &&
                CampusSystemNotificationCenter.hasNotificationPermission(context)
        )
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        pushNotificationsEnabled = granted
        CampusSystemNotificationCenter.setPushEnabled(context, granted)
        if (profile != null) {
            viewModel.onEvent(
                ProfileEvent.UpdateNotifications(
                    notificationsEnabled = granted,
                    escrowAlertsEnabled = profile.escrowAlertsEnabled,
                    questRemindersEnabled = profile.questRemindersEnabled
                )
            )
        }
        scope.launch {
            snackbarHostState.showSnackbar(
                if (granted) "Push notifications enabled"
                else "Notification permission was denied in system settings"
            )
        }
    }

    val togglePushNotifications: (Boolean) -> Unit = { enabled ->
        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val hasPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasPerm) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                pushNotificationsEnabled = true
                CampusSystemNotificationCenter.setPushEnabled(context, true)
                if (profile != null) {
                    viewModel.onEvent(
                        ProfileEvent.UpdateNotifications(
                            notificationsEnabled = true,
                            escrowAlertsEnabled = profile.escrowAlertsEnabled,
                            questRemindersEnabled = profile.questRemindersEnabled
                        )
                    )
                }
            }
        } else {
            pushNotificationsEnabled = enabled
            CampusSystemNotificationCenter.setPushEnabled(context, enabled)
            if (profile != null) {
                viewModel.onEvent(
                    ProfileEvent.UpdateNotifications(
                        notificationsEnabled = enabled,
                        escrowAlertsEnabled = profile.escrowAlertsEnabled,
                        questRemindersEnabled = profile.questRemindersEnabled
                    )
                )
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.userMessage.collectLatest { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(uiState.isAccountDeleted) {
        if (uiState.isAccountDeleted) {
            viewModel.resetDeletionState()
            onSignOut()
        }
    }

    var isGeneralExpanded by rememberSaveable { mutableStateOf(true) }
    var activeSubView by remember { mutableStateOf(SettingsInlineSubView.NONE) }
    var showEditProfileSheet by remember { mutableStateOf(false) }
    var showSecuritySheet by remember { mutableStateOf(false) }
    var showSecurityUpgradeSheet by remember { mutableStateOf(false) }
    var showRedeemCodeSheet by remember { mutableStateOf(false) }
    var showContactSheet by remember { mutableStateOf(false) }
    var showLogOutDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = activeSubView != SettingsInlineSubView.NONE) {
        activeSubView = SettingsInlineSubView.NONE
    }

    when (activeSubView) {
        SettingsInlineSubView.ADDRESS_SETTINGS -> {
            RendezvousPointsScreen(
                profile = profile,
                onBackClick = { activeSubView = SettingsInlineSubView.NONE },
                onSelectSpot = { spotName ->
                    viewModel.onEvent(ProfileEvent.SelectRendezvousPoint(spotName))
                },
                onShowFeedback = { msg ->
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                }
            )
            return
        }
        SettingsInlineSubView.STORAGE_PLAN -> {
            Box(modifier = Modifier.fillMaxSize()) {
                StorageManagerScreen(
                    storage = uiState.storage,
                    isLoading = uiState.isStorageLoading,
                    onBackClick = { activeSubView = SettingsInlineSubView.NONE },
                    onRefresh = { viewModel.onEvent(ProfileEvent.RefreshStorage) },
                    onClearCache = { viewModel.onEvent(ProfileEvent.ClearCache) },
                    onUpgradeStorage = { viewModel.onEvent(ProfileEvent.UpgradeStorage) },
                    onShowFeedback = { msg ->
                        scope.launch { snackbarHostState.showSnackbar(msg) }
                    }
                )
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                ) { data ->
                    CampusSuccessSnackBanner(
                        message = data.visuals.message,
                        onDismiss = { data.dismiss() }
                    )
                }
            }
            return
        }
        SettingsInlineSubView.NONE -> Unit
    }

    // Palette tokens synced with Patriarch Light/Dark modes while matching Daily UI 007 geometry
    val cardBg = if (isDarkMode) Color(0xFF18142B) else Color.White
    val cardBorder = if (isDarkMode) BorderStroke(1.dp, Color(0xFF2A2346)) else BorderStroke(0.5.dp, Color(0xFFEAECEF))
    val titleInk = if (isDarkMode) Color(0xFFF8FAFC) else HomescreenInk
    val mutedInk = if (isDarkMode) Color(0xFFCBD5E1) else Color(0xFF334155)
    val chevronTint = if (isDarkMode) Color(0xFFCBD5E1) else Color(0xFF334155)
    val trackOn = if (isDarkMode) HomescreenPurple else BrandBluePrimary
    val trackOff = if (isDarkMode) Color(0xFF2B3142) else Color(0xFFECEEF2)
    val thumbOn = if (isDarkMode) Color(0xFF0E0B1A) else Color.White
    val thumbOff = if (isDarkMode) Color(0xFFCBD5E1) else HomescreenInk

    HomescreenBackground(modifier = modifier) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Top App Bar — Back Arrow + Bold "Settings" matching video proportions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.accessibleTouchTarget()
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = titleInk,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Settings",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = titleInk,
                        letterSpacing = (-0.3).sp,
                        modifier = Modifier.accessibleHeading()
                    )
                }

                // Main Scrollable Card Stack
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val chevronRotation by animateFloatAsState(
                        targetValue = if (isGeneralExpanded) 0f else 180f,
                        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                        label = "generalSettingsChevron"
                    )

                    // Card 1: Expandable "General Settings" Accordion Card
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cardBg,
                        shadowElevation = 6.dp,
                        border = cardBorder,
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize(
                                animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f)
                            )
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            // Accordion Header
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .accessibleTouchTarget(minHeight = 52.dp)
                                    .accessibleFocusIndicator()
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        stateDescription = if (isGeneralExpanded) "Expanded" else "Collapsed"
                                    }
                                    .clickable { isGeneralExpanded = !isGeneralExpanded }
                                    .padding(horizontal = 18.dp, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "General Settings",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = titleInk,
                                    modifier = Modifier.accessibleHeading()
                                )
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowUp,
                                    contentDescription = null,
                                    tint = chevronTint,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .graphicsLayer { rotationZ = chevronRotation }
                                )
                            }

                            if (isGeneralExpanded) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 18.dp, end = 18.dp, bottom = 18.dp)
                                ) {
                                    val displayName = profile?.fullName
                                        ?.takeIf(String::isRealProfileDisplayName)
                                        ?: profile?.universityEmail?.substringBefore('@')?.takeIf { it.isNotBlank() }
                                        ?: "Your Account"

                                    // Profile Row (Real avatar + Name + "Edit Your Profile")
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .accessibleTouchTarget(minHeight = 56.dp)
                                            .accessibleFocusIndicator(shape = RoundedCornerShape(12.dp))
                                            .clip(RoundedCornerShape(12.dp))
                                            .semantics(mergeDescendants = true) { role = Role.Button }
                                            .clickable { showEditProfileSheet = true }
                                            .padding(top = 4.dp, bottom = 16.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        CampusStudentAvatar(
                                            avatarUrl = profile?.avatarUrl,
                                            fullName = displayName,
                                            modifier = Modifier.size(52.dp),
                                            fontSize = 18.sp
                                        )
                                        Spacer(modifier = Modifier.width(14.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = displayName,
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = titleInk,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = "Edit Your Profile",
                                                fontSize = 13.sp,
                                                color = mutedInk
                                            )
                                        }
                                    }

                                    // Sub-header: Account Settings
                                    Text(
                                        text = "Account Settings",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = mutedInk,
                                        modifier = Modifier.padding(bottom = 10.dp)
                                    )

                                    // Toggle Row 1: Push Notifications
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .accessibleTouchTarget(minHeight = 48.dp)
                                            .accessibleFocusIndicator(shape = RoundedCornerShape(8.dp))
                                            .clip(RoundedCornerShape(8.dp))
                                            .toggleable(
                                                value = pushNotificationsEnabled,
                                                role = Role.Switch,
                                                onValueChange = togglePushNotifications
                                            )
                                            .padding(vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Push Notifications",
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = titleInk,
                                            modifier = Modifier.weight(1f)
                                        )
                                        DailyUiToggleSwitch(
                                            checked = pushNotificationsEnabled,
                                            onCheckedChange = togglePushNotifications,
                                            checkedTrackColor = trackOn,
                                            uncheckedTrackColor = trackOff,
                                            checkedThumbColor = thumbOn,
                                            uncheckedThumbColor = thumbOff,
                                            interactive = false
                                        )
                                    }

                                    // Toggle Row 2: Dark Mode
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .accessibleTouchTarget(minHeight = 48.dp)
                                            .accessibleFocusIndicator(shape = RoundedCornerShape(8.dp))
                                            .clip(RoundedCornerShape(8.dp))
                                            .toggleable(
                                                value = isDarkMode,
                                                role = Role.Switch,
                                                onValueChange = { enabled ->
                                                    CampusThemeController.setDarkMode(context, enabled)
                                                }
                                            )
                                            .padding(vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Dark Mode",
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = titleInk,
                                            modifier = Modifier.weight(1f)
                                        )
                                        DailyUiToggleSwitch(
                                            checked = isDarkMode,
                                            onCheckedChange = { enabled ->
                                                CampusThemeController.setDarkMode(context, enabled)
                                            },
                                            checkedTrackColor = trackOn,
                                            uncheckedTrackColor = trackOff,
                                            checkedThumbColor = thumbOn,
                                            uncheckedThumbColor = thumbOff,
                                            interactive = false
                                        )
                                    }

                                    // Row 3: Address Settings
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .accessibleTouchTarget(minHeight = 48.dp)
                                            .accessibleFocusIndicator(shape = RoundedCornerShape(8.dp))
                                            .clip(RoundedCornerShape(8.dp))
                                            .semantics(mergeDescendants = true) { role = Role.Button }
                                            .clickable { activeSubView = SettingsInlineSubView.ADDRESS_SETTINGS }
                                            .padding(top = 12.dp, bottom = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Address Settings",
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = mutedInk
                                        )
                                        val savedSpot = profile?.preferredRendezvousPoint?.takeIf { it.isNotBlank() }
                                            ?: profile?.campusResidence?.takeIf { it.isNotBlank() }
                                        if (!savedSpot.isNullOrBlank()) {
                                            Text(
                                                text = savedSpot,
                                                fontSize = 12.5.sp,
                                                color = trackOn,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(start = 12.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Cards 2–6: Stacked Floating Pill Rows matching Daily UI 007
                    SettingsPillCard(
                        icon = Icons.Outlined.Subscriptions,
                        title = "Storage & Plan",
                        cardBg = cardBg,
                        cardBorder = cardBorder,
                        titleColor = titleInk,
                        iconTint = titleInk,
                        chevronTint = chevronTint,
                        onClick = { activeSubView = SettingsInlineSubView.STORAGE_PLAN }
                    )

                    SettingsPillCard(
                        icon = Icons.Outlined.VerifiedUser,
                        title = "Security",
                        cardBg = cardBg,
                        cardBorder = cardBorder,
                        titleColor = titleInk,
                        iconTint = titleInk,
                        chevronTint = chevronTint,
                        onClick = { showSecuritySheet = true }
                    )

                    SettingsPillCard(
                        icon = Icons.Outlined.CardGiftcard,
                        title = "Redeem a code",
                        cardBg = cardBg,
                        cardBorder = cardBorder,
                        titleColor = titleInk,
                        iconTint = titleInk,
                        chevronTint = chevronTint,
                        onClick = { showRedeemCodeSheet = true }
                    )

                    SettingsPillCard(
                        icon = Icons.Outlined.ChatBubbleOutline,
                        title = "Contact us",
                        cardBg = cardBg,
                        cardBorder = cardBorder,
                        titleColor = titleInk,
                        iconTint = titleInk,
                        chevronTint = chevronTint,
                        onClick = { showContactSheet = true }
                    )

                    SettingsPillCard(
                        icon = Icons.AutoMirrored.Outlined.Logout,
                        title = "Log out",
                        cardBg = cardBg,
                        cardBorder = cardBorder,
                        titleColor = titleInk,
                        iconTint = titleInk,
                        chevronTint = chevronTint,
                        onClick = { showLogOutDialog = true }
                    )
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
            ) { data ->
                CampusSuccessSnackBanner(
                    message = data.visuals.message,
                    onDismiss = { data.dismiss() }
                )
            }
        }
    }

    // =================================================================
    // REAL INTERACTIVE SHEETS & DIALOGS
    // =================================================================

    if (showEditProfileSheet) {
        EditProfileDrawerSheet(
            profile = profile ?: StudentProfile(),
            onDismiss = { showEditProfileSheet = false },
            onSave = { name, university, program, year, residence, phone, bio, interests, avatarUrl ->
                viewModel.saveProfile(
                    fullName = name,
                    universityName = university,
                    degreeProgram = program,
                    academicYear = year,
                    campusResidence = residence,
                    phoneNumber = phone,
                    bio = bio,
                    interests = interests,
                    avatarUrl = avatarUrl
                )
            }
        )
    }

    if (showSecuritySheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val dangerRed = if (isDarkMode) Color(0xFFF87171) else Color(0xFFDC2626)
        ModalBottomSheet(
            onDismissRequest = { showSecuritySheet = false },
            sheetState = sheetState,
            containerColor = cardBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .accessiblePane("Security and Privacy")
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Security & Privacy",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = titleInk,
                        modifier = Modifier.accessibleHeading()
                    )
                    IconButton(
                        onClick = { showSecuritySheet = false },
                        modifier = Modifier.accessibleTouchTarget()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close security sheet",
                            tint = titleInk
                        )
                    }
                }

                Text(
                    text = "Account & Payment Security",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = mutedInk,
                    modifier = Modifier.accessibleHeading()
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = trackOff.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, trackOn.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .accessibleTouchTarget(minHeight = 52.dp)
                        .accessibleFocusIndicator(shape = RoundedCornerShape(14.dp))
                        .clickable {
                            if (currentUserId.isNotBlank()) {
                                showSecuritySheet = false
                                showSecurityUpgradeSheet = true
                            } else {
                                scope.launch {
                                    snackbarHostState.showSnackbar("Sign in to configure account security")
                                }
                            }
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = if (securityState.isFullyConfigured) "Manage Security Upgrade" else "Set Up Security Upgrade",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = titleInk
                            )
                            Text(
                                text = "Phone unlock: ${if (securityState.isPhoneUnlockEnabled) "Enabled" else "Not set"} • PIN: ${if (securityState.isPinSet) "Active" else "Not set"}",
                                fontSize = 12.5.sp,
                                color = mutedInk
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = chevronTint
                        )
                    }
                }

                HorizontalDivider(color = trackOff)

                Text(
                    text = "Live Location Privacy",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = mutedInk,
                    modifier = Modifier.accessibleHeading()
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LocationPrivacyScope.entries.forEach { scopeOption ->
                        val selected = scopeOption == currentLocationScope
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) trackOn.copy(alpha = 0.12f) else trackOff.copy(alpha = 0.55f),
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) trackOn else Color.Transparent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .accessibleTouchTarget(minHeight = 52.dp)
                                .accessibleFocusIndicator(shape = RoundedCornerShape(12.dp))
                                .selectable(
                                    selected = selected,
                                    role = Role.RadioButton,
                                    onClick = {
                                        onUpdateLocationScope(scopeOption)
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Location scope: ${scopeOption.badgeLabel}")
                                        }
                                    }
                                )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = scopeOption.title,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = titleInk
                                    )
                                    Text(
                                        text = scopeOption.subtitle,
                                        fontSize = 12.5.sp,
                                        color = mutedInk,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (selected) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = trackOn,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = trackOff)

                // Public Trust Score
                val trustChecked = profile?.isTrustScorePublic ?: true
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .accessibleTouchTarget(minHeight = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .toggleable(
                            value = trustChecked,
                            role = Role.Switch,
                            onValueChange = { checked ->
                                if (profile != null) {
                                    viewModel.onEvent(
                                        ProfileEvent.UpdatePrivacy(
                                            isTrustScorePublic = checked,
                                            isOnlineStatusVisible = profile.isOnlineStatusVisible,
                                            activityLedgerVisibility = profile.activityLedgerVisibility
                                        )
                                    )
                                }
                            }
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Show Public Trust Score",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = titleInk,
                        modifier = Modifier.weight(1f)
                    )
                    DailyUiToggleSwitch(
                        checked = trustChecked,
                        onCheckedChange = { },
                        checkedTrackColor = trackOn,
                        uncheckedTrackColor = trackOff,
                        checkedThumbColor = thumbOn,
                        uncheckedThumbColor = thumbOff,
                        interactive = false
                    )
                }

                // Online status
                val onlineChecked = profile?.isOnlineStatusVisible ?: true
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .accessibleTouchTarget(minHeight = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .toggleable(
                            value = onlineChecked,
                            role = Role.Switch,
                            onValueChange = { checked ->
                                if (profile != null) {
                                    viewModel.onEvent(
                                        ProfileEvent.UpdatePrivacy(
                                            isTrustScorePublic = profile.isTrustScorePublic,
                                            isOnlineStatusVisible = checked,
                                            activityLedgerVisibility = profile.activityLedgerVisibility
                                        )
                                    )
                                }
                            }
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Share In-Campus Active Status",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = titleInk,
                        modifier = Modifier.weight(1f)
                    )
                    DailyUiToggleSwitch(
                        checked = onlineChecked,
                        onCheckedChange = { },
                        checkedTrackColor = trackOn,
                        uncheckedTrackColor = trackOff,
                        checkedThumbColor = thumbOn,
                        uncheckedThumbColor = thumbOff,
                        interactive = false
                    )
                }

                // Mood Check-in Prompts opt-in / opt-out
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .accessibleTouchTarget(minHeight = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .toggleable(
                            value = autoMoodEnabled,
                            role = Role.Switch,
                            onValueChange = { enabled ->
                                MoodCheckIn.setAutoPromptEnabled(context, enabled)
                            }
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Mood Check-in Prompts",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = titleInk,
                        modifier = Modifier.weight(1f)
                    )
                    DailyUiToggleSwitch(
                        checked = autoMoodEnabled,
                        onCheckedChange = { },
                        checkedTrackColor = trackOn,
                        uncheckedTrackColor = trackOff,
                        checkedThumbColor = thumbOn,
                        uncheckedThumbColor = thumbOff,
                        interactive = false
                    )
                }

                HorizontalDivider(color = trackOff)

                // Detailed Notification Preferences link
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .accessibleTouchTarget(minHeight = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .semantics(mergeDescendants = true) { role = Role.Button }
                        .clickable {
                            showSecuritySheet = false
                            onNavigateToNotificationSettings()
                        }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Notifications,
                        contentDescription = null,
                        tint = titleInk,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Detailed Notification Preferences",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = titleInk,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = chevronTint
                    )
                }

                // Danger zone: Delete Account
                if (profile != null) {
                    OutlinedButton(
                        onClick = {
                            showSecuritySheet = false
                            showDeleteAccountDialog = true
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = dangerRed),
                        border = BorderStroke(1.dp, dangerRed.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .accessibleTouchTarget()
                    ) {
                        Text("Delete Account", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    if (showSecurityUpgradeSheet && currentUserId.isNotBlank()) {
        SecurityUpgradeBottomSheet(
            userId = currentUserId,
            securityState = securityState,
            onDismiss = { showSecurityUpgradeSheet = false },
            onCompleted = { message ->
                showSecurityUpgradeSheet = false
                scope.launch {
                    snackbarHostState.showSnackbar(message)
                }
            }
        )
    }

    if (showRedeemCodeSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var codeInput by remember { mutableStateOf("") }
        ModalBottomSheet(
            onDismissRequest = { showRedeemCodeSheet = false },
            sheetState = sheetState,
            containerColor = cardBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .accessiblePane("Redeem a code")
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Redeem a code",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = titleInk,
                        modifier = Modifier.accessibleHeading()
                    )
                    IconButton(
                        onClick = { showRedeemCodeSheet = false },
                        modifier = Modifier.accessibleTouchTarget()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close redeem sheet",
                            tint = titleInk
                        )
                    }
                }
                Text(
                    text = "Enter a campus server invite code or paste a friend's live location share link.",
                    fontSize = 14.5.sp,
                    lineHeight = 20.sp,
                    color = mutedInk
                )
                val submitRedeemCode: () -> Unit = {
                    val trimmed = codeInput.trim()
                    if (trimmed.isNotBlank()) {
                        showRedeemCodeSheet = false
                        val isLocationShare = trimmed.startsWith("patriarch://map/share", ignoreCase = true) ||
                            trimmed.contains("tok=", ignoreCase = true) ||
                            trimmed.startsWith("SHARE-", ignoreCase = true)
                        if (isLocationShare) {
                            val token = if (trimmed.contains("tok=")) {
                                trimmed.substringAfter("tok=").substringBefore("&")
                            } else {
                                trimmed
                            }
                            onRedeemLocationToken(token)
                        } else {
                            onRedeemServerInvite(trimmed)
                            scope.launch {
                                snackbarHostState.showSnackbar("Redeeming invite code \"$trimmed\"...")
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = codeInput,
                    onValueChange = { codeInput = it },
                    label = { Text("Invite or share code") },
                    placeholder = { Text("e.g. CODESISTENCY-2026 or share token") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submitRedeemCode() }),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = titleInk,
                        unfocusedTextColor = titleInk,
                        focusedLabelColor = trackOn,
                        unfocusedLabelColor = mutedInk,
                        focusedBorderColor = trackOn,
                        unfocusedBorderColor = mutedInk.copy(alpha = 0.6f)
                    )
                )
                Button(
                    onClick = submitRedeemCode,
                    enabled = codeInput.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = trackOn),
                    modifier = Modifier
                        .fillMaxWidth()
                        .accessibleTouchTarget()
                ) {
                    Text("Redeem Code", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (showContactSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val stableId = profile?.stableUserId().orEmpty()
        ModalBottomSheet(
            onDismissRequest = { showContactSheet = false },
            sheetState = sheetState,
            containerColor = cardBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .accessiblePane("Contact and Support")
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Contact & Support",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = titleInk,
                        modifier = Modifier.accessibleHeading()
                    )
                    IconButton(
                        onClick = { showContactSheet = false },
                        modifier = Modifier.accessibleTouchTarget()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close contact sheet",
                            tint = titleInk
                        )
                    }
                }
                Text(
                    text = "Need help with account access, safety, or location sharing? Reach the Patriarch team directly.",
                    fontSize = 14.5.sp,
                    lineHeight = 20.sp,
                    color = mutedInk
                )

                Button(
                    onClick = {
                        showContactSheet = false
                        val intent = Intent(Intent.ACTION_SENDTO).apply {
                            data = Uri.parse("mailto:support@patriarch.campus")
                            putExtra(Intent.EXTRA_SUBJECT, "Patriarch Campus Support (${stableId.ifBlank { "Student" }})")
                        }
                        runCatching { context.startActivity(intent) }.onFailure {
                            scope.launch {
                                snackbarHostState.showSnackbar("Email us at support@patriarch.campus")
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = trackOn),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Email support@patriarch.campus", color = Color.White, fontWeight = FontWeight.SemiBold)
                }

                if (stableId.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(stableId))
                            showContactSheet = false
                            scope.launch {
                                snackbarHostState.showSnackbar("Copied support ID: $stableId")
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, tint = titleInk, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Copy Support ID ($stableId)", color = titleInk)
                    }
                }
            }
        }
    }

    if (showLogOutDialog) {
        AlertDialog(
            onDismissRequest = { showLogOutDialog = false },
            title = { Text("Log out?", fontWeight = FontWeight.Bold, fontSize = 18.sp) },
            text = {
                Text(
                    "You will need to sign in again to access your messages and live friend map.",
                    fontSize = 14.sp,
                    color = mutedInk
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLogOutDialog = false
                        onSignOut()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFDC2626),
                        contentColor = Color.White
                    )
                ) {
                    Text("Log out", color = Color.White, fontWeight = FontWeight.Medium)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogOutDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDeleteAccountDialog && profile != null) {
        DeleteAccountDialog(
            studentId = profile.studentId,
            onDismiss = { showDeleteAccountDialog = false },
            onConfirmDelete = { reason ->
                viewModel.onEvent(ProfileEvent.DeleteAccount(reason))
                showDeleteAccountDialog = false
            }
        )
    }

    if (uiState.isDeletingAccount) {
        AccountDeletionProgressDialog(
            progress = uiState.deletionProgress,
            stageText = uiState.deletionStageText
        )
    }
}

@Composable
private fun SettingsPillCard(
    icon: ImageVector,
    title: String,
    cardBg: Color,
    cardBorder: BorderStroke,
    titleColor: Color,
    iconTint: Color,
    chevronTint: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cardBg,
        shadowElevation = 5.dp,
        border = cardBorder,
        modifier = Modifier
            .fillMaxWidth()
            .accessibleTouchTarget(minHeight = 52.dp)
            .accessibleFocusIndicator(shape = RoundedCornerShape(14.dp))
            .semantics(mergeDescendants = true) { role = Role.Button }
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = titleColor,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = chevronTint,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * Custom animated pill toggle matching Daily UI 007 proportions (50dp x 28dp)
 * with spring thumb travel and Patriarch palette states.
 */
@Composable
private fun DailyUiToggleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    checkedTrackColor: Color,
    uncheckedTrackColor: Color,
    checkedThumbColor: Color,
    uncheckedThumbColor: Color,
    interactive: Boolean = true
) {
    val reducedMotion = rememberReducedMotionEnabled()
    val trackColor by animateColorAsState(
        targetValue = if (checked) checkedTrackColor else uncheckedTrackColor,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 200),
        label = "toggleTrackColor"
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) checkedThumbColor else uncheckedThumbColor,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 200),
        label = "toggleThumbColor"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 25.dp else 3.dp,
        animationSpec = if (reducedMotion) {
            tween(durationMillis = 0)
        } else {
            spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium
            )
        },
        label = "toggleThumbOffset"
    )

    val interactiveModifier = if (interactive) {
        Modifier
            .accessibleTouchTarget(minWidth = 50.dp, minHeight = 48.dp)
            .toggleable(
                value = checked,
                role = Role.Switch,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onValueChange = onCheckedChange
            )
    } else {
        Modifier
    }

    Box(
        modifier = interactiveModifier
            .width(50.dp)
            .height(28.dp)
            .clip(CircleShape)
            .background(trackColor)
            .border(
                width = 1.dp,
                color = if (checked) Color.Transparent else Color.Black.copy(alpha = 0.06f),
                shape = CircleShape
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(22.dp)
                .clip(CircleShape)
                .background(thumbColor)
        )
    }
}
