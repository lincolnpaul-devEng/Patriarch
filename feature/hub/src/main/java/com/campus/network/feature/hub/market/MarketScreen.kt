package com.campus.network.feature.hub.market

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WorkOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import coil.compose.AsyncImage
import com.campus.network.core.data.RendezvousRepository
import com.campus.network.core.data.RendezvousSpot
import com.campus.network.core.model.GigUrgency
import com.campus.network.core.model.MarketItem
import com.campus.network.core.model.MicroGig
import com.campus.network.core.model.stableUserId
import com.campus.network.core.security.SecurityPreferencesStore
import com.campus.network.core.security.SecurityReminderPolicy
import com.campus.network.core.ui.accessibility.accessibleHeading
import com.campus.network.core.ui.accessibility.accessiblePane
import com.campus.network.core.ui.accessibility.accessibleTouchTarget
import com.campus.network.core.ui.accessibility.decorativeMedia
import com.campus.network.core.ui.components.CampusSuccessSnackBanner
import com.campus.network.core.ui.components.SecurityUpgradeBottomSheet
import com.campus.network.core.ui.theme.CampusThemeController
import com.campus.network.feature.hub.HubEvent
import com.campus.network.feature.hub.HubViewMode
import com.campus.network.feature.hub.HubViewModel
import com.campus.network.feature.hub.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val extraMarketCategories = listOf("Beauty", "Sports", "Services", "Other")

private enum class MarketSort(val label: String) {
    NEWEST("Mpya zaidi"),
    PRICE_ASC("Bei: Chini kwanza"),
    PRICE_DESC("Bei: Juu kwanza")
}

/**
 * Campus Market screen built on a sticky e-commerce header, scrollable real marketplace/gig body,
 * and docked deal bar — synchronized with the Patriarch Light & Dark theme palette with zero overlap
 * and zero mock data.
 */
@Composable
fun MarketScreen(
    viewModel: HubViewModel,
    rendezvousRepository: RendezvousRepository,
    onNavigateBack: () -> Unit,
    onNavigateToMySelling: () -> Unit,
    onOpenProduct: (MarketItem) -> Unit,
    onOpenGig: (MicroGig) -> Unit,
    onContactGigPoster: (MicroGig) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val feedback by viewModel.feedbackMessage.collectAsState()
    val isDarkMode by CampusThemeController.isDarkMode.collectAsState()
    val palette = rememberMarketPalette(isDarkMode)

    var isSellSheetOpen by remember { mutableStateOf(false) }
    var rendezvousSpots by remember { mutableStateOf<List<RendezvousSpot>>(emptyList()) }
    var selectedItem by remember { mutableStateOf<MarketItem?>(null) }
    var selectedGig by remember { mutableStateOf<MicroGig?>(null) }
    var isBuyerSheetOpen by remember { mutableStateOf(false) }

    var sort by remember { mutableStateOf(MarketSort.NEWEST) }
    var isMoreTrayOpen by remember { mutableStateOf(false) }
    var isFlashVisible by rememberSaveable { mutableStateOf(true) }
    var countdownSeconds by rememberSaveable { mutableIntStateOf(44 * 60 + 26) }

    val scrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current
    var listingsSectionY by remember { mutableIntStateOf(0) }

    fun scrollToListings() {
        coroutineScope.launch {
            scrollState.animateScrollTo(listingsSectionY.coerceAtLeast(0))
        }
    }

    // Keep system status-bar icons readable over Light (#A969FE) or Dark (#151026) sticky header.
    val view = LocalView.current
    DisposableEffect(view, isDarkMode) {
        var ctx: Context = view.context
        while (ctx is ContextWrapper && ctx !is Activity) {
            ctx = ctx.baseContext
        }
        val window = (ctx as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val previousLightStatus = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = !isDarkMode
        onDispose {
            if (controller != null && previousLightStatus != null) {
                controller.isAppearanceLightStatusBars = previousLightStatus
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.onEvent(HubEvent.SwitchViewMode(HubViewMode.MARKETPLACE_GRID))
        rendezvousSpots = rendezvousRepository.getActiveSpots()
    }

    // Live 1-second flash countdown (ticks continuously; restarts from 60:00 at 0).
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000L)
            countdownSeconds = if (countdownSeconds > 0) countdownSeconds - 1 else 3_600
        }
    }

    // Open listing detail when arriving from a market push notification deep link.
    LaunchedEffect(uiState.pendingOpenItemId, uiState.marketplaceItems) {
        val pendingId = uiState.pendingOpenItemId?.trim().orEmpty()
        if (pendingId.isBlank()) return@LaunchedEffect
        val match = uiState.marketplaceItems.firstOrNull { it.id.equals(pendingId, ignoreCase = true) }
        if (match != null) {
            selectedItem = match
            isBuyerSheetOpen = false
            viewModel.onEvent(HubEvent.ClearPendingOpenItem)
        }
    }

    val browseItems = remember(uiState.marketplaceItems, sort) {
        uiState.marketplaceItems
            .filter { !it.status.equals("SOLD", ignoreCase = true) }
            .let { items ->
                when (sort) {
                    MarketSort.NEWEST -> items.sortedByDescending { it.timestampMs }
                    MarketSort.PRICE_ASC -> items.sortedBy { it.price }
                    MarketSort.PRICE_DESC -> items.sortedByDescending { it.price }
                }
            }
    }

    val currentUserId = uiState.studentProfile?.stableUserId().orEmpty()
    val securityState by remember(context, currentUserId) {
        SecurityPreferencesStore.observeState(context, currentUserId)
    }.collectAsState()
    var showSecurityUpgradeSheet by remember { mutableStateOf(false) }
    var localSecurityToast by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(
        currentUserId,
        securityState,
        selectedItem,
        selectedGig,
        isSellSheetOpen
    ) {
        if (securityState.isFullyConfigured) {
            showSecurityUpgradeSheet = false
            return@LaunchedEffect
        }
        val shouldShow = SecurityReminderPolicy.shouldShowReminder(
            userId = currentUserId,
            state = securityState,
            dismissedThisSession = SecurityPreferencesStore.isDismissedThisSession(currentUserId),
            nowMs = System.currentTimeMillis()
        )
        if (shouldShow && selectedItem == null && selectedGig == null && !isSellSheetOpen) {
            delay(250L)
            showSecurityUpgradeSheet = true
        }
    }

    LaunchedEffect(localSecurityToast) {
        if (localSecurityToast != null) {
            delay(3_200L)
            localSecurityToast = null
        }
    }
    val (myActiveTotal, myActiveCount) = remember(uiState.marketplaceItems, currentUserId) {
        computeUserActiveListingTotal(uiState.marketplaceItems, currentUserId)
    }
    val flashDealItem = remember(uiState.marketplaceItems) {
        selectFlashDealItem(uiState.marketplaceItems)
    }
    val isGigsMode = uiState.activeViewMode == HubViewMode.MICRO_GIG_BOARD
    val hasActiveFilters = uiState.filterCategory != null ||
        uiState.searchQuery.isNotBlank() ||
        sort != MarketSort.NEWEST

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.screenBg)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. STICKY E-COMMERCE TOP HEADER (Pinned during scroll, zero overlap with content below)
            MarketStickyTopHeader(
                palette = palette,
                query = uiState.searchQuery,
                isAiLoading = uiState.isAiLoading,
                aiSuggestions = uiState.aiSuggestions,
                hasElevatedShadow = scrollState.value > 6,
                hasActiveFilters = hasActiveFilters,
                filterCategory = uiState.filterCategory,
                sortLabel = if (sort != MarketSort.NEWEST) sort.label else null,
                resultCount = if (isGigsMode) uiState.microGigs.size else browseItems.size,
                isGigsMode = isGigsMode,
                onNavigateBack = onNavigateBack,
                onQueryChange = { viewModel.onEvent(HubEvent.UpdateSearchQuery(it)) },
                onSubmitSearch = {
                    focusManager.clearFocus()
                    scrollToListings()
                },
                onSelectSuggestion = { suggestion ->
                    viewModel.onEvent(HubEvent.SelectAiSuggestion(suggestion))
                    focusManager.clearFocus()
                    scrollToListings()
                },
                onClearSearch = { viewModel.onEvent(HubEvent.ClearSearch) },
                onResetFilters = {
                    sort = MarketSort.NEWEST
                    viewModel.onEvent(HubEvent.FilterCategory(null))
                    if (uiState.searchQuery.isNotBlank()) {
                        viewModel.onEvent(HubEvent.ClearSearch)
                    }
                },
                onSellClick = { isSellSheetOpen = true },
                onMySellingClick = onNavigateToMySelling
            )

            // 2. SCROLLABLE MARKETPLACE BODY (Strict vertical flow — zero overlapping elements)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Hero Banner
                MarketHeroBannerCard(
                    palette = palette,
                    activeItemsCount = browseItems.size,
                    activeGigsCount = uiState.microGigs.size,
                    onClick = {
                        if (browseItems.isEmpty() && uiState.microGigs.isEmpty()) {
                            isSellSheetOpen = true
                        } else {
                            sort = MarketSort.NEWEST
                            viewModel.onEvent(HubEvent.FilterCategory(null))
                            viewModel.onEvent(HubEvent.SwitchViewMode(HubViewMode.MARKETPLACE_GRID))
                            scrollToListings()
                        }
                    }
                )

                // SafeTrade / Active Listings Wallet Card
                MarketWalletSummaryCard(
                    palette = palette,
                    formattedTotal = formatKes(myActiveTotal),
                    activeCount = myActiveCount,
                    isGigsMode = isGigsMode,
                    onSellClick = { isSellSheetOpen = true },
                    onShopClick = onNavigateToMySelling,
                    onToggleModeClick = {
                        val nextMode = if (isGigsMode) {
                            HubViewMode.MARKETPLACE_GRID
                        } else {
                            HubViewMode.MICRO_GIG_BOARD
                        }
                        viewModel.onEvent(HubEvent.SwitchViewMode(nextMode))
                        scrollToListings()
                    }
                )

                // 2x4 Category & Service Grid (unclipped icons inside crisp pastel tiles)
                MarketCategoryGrid(
                    palette = palette,
                    selectedCategory = uiState.filterCategory,
                    activeViewMode = uiState.activeViewMode,
                    isMoreOpen = isMoreTrayOpen,
                    onSelectCategory = { cat ->
                        viewModel.onEvent(HubEvent.SwitchViewMode(HubViewMode.MARKETPLACE_GRID))
                        viewModel.onEvent(HubEvent.FilterCategory(cat))
                        scrollToListings()
                    },
                    onSelectGigs = {
                        viewModel.onEvent(HubEvent.SwitchViewMode(HubViewMode.MICRO_GIG_BOARD))
                        scrollToListings()
                    },
                    onToggleMore = { isMoreTrayOpen = !isMoreTrayOpen }
                )

                // Expandable Extra Categories + Sort Chips via "Zaidi"
                if (isMoreTrayOpen || uiState.filterCategory in extraMarketCategories || sort != MarketSort.NEWEST) {
                    MarketMoreFilterTray(
                        palette = palette,
                        selectedCategory = uiState.filterCategory,
                        sort = sort,
                        onSelectCategory = { cat ->
                            viewModel.onEvent(HubEvent.SwitchViewMode(HubViewMode.MARKETPLACE_GRID))
                            viewModel.onEvent(HubEvent.FilterCategory(cat))
                            scrollToListings()
                        },
                        onSelectSort = {
                            sort = it
                            scrollToListings()
                        }
                    )
                }

                // SafeTrade Escrow Plus Banner
                MarketEscrowPlusBanner(
                    palette = palette,
                    onOpenShop = onNavigateToMySelling
                )

                // "Maalum kwako" + Dotted Divider + 4 Equal-Width Featured Action Cards
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.market_section_featured),
                            fontFamily = MarketFontFamily,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                            modifier = Modifier.accessibleHeading()
                        )
                        Canvas(
                            modifier = Modifier
                                .weight(1f)
                                .height(2.dp)
                        ) {
                            drawLine(
                                color = palette.divider,
                                start = Offset.Zero,
                                end = Offset(size.width, 0f),
                                strokeWidth = 1.5.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(
                                    intervals = floatArrayOf(3.dp.toPx(), 4.dp.toPx()),
                                    phase = 0f
                                )
                            )
                        }
                    }

                    MarketFeaturedCardsRow(
                        palette = palette,
                        onSelectNewest = {
                            sort = MarketSort.NEWEST
                            viewModel.onEvent(HubEvent.SwitchViewMode(HubViewMode.MARKETPLACE_GRID))
                            viewModel.onEvent(HubEvent.FilterCategory(null))
                            scrollToListings()
                        },
                        onSelectBudget = {
                            sort = MarketSort.PRICE_ASC
                            viewModel.onEvent(HubEvent.SwitchViewMode(HubViewMode.MARKETPLACE_GRID))
                            viewModel.onEvent(HubEvent.FilterCategory(null))
                            scrollToListings()
                        },
                        onSelectFood = {
                            viewModel.onEvent(HubEvent.SwitchViewMode(HubViewMode.MARKETPLACE_GRID))
                            viewModel.onEvent(HubEvent.FilterCategory("Food"))
                            scrollToListings()
                        },
                        onSelectGigs = {
                            viewModel.onEvent(HubEvent.SwitchViewMode(HubViewMode.MICRO_GIG_BOARD))
                            scrollToListings()
                        }
                    )
                }

                // Real Listings Section (anchored for auto-scroll on search / category filter)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { coords ->
                            listingsSectionY = coords.positionInParent().y.toInt()
                        },
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = stringResource(
                            if (isGigsMode) R.string.market_section_gigs_spotlight
                            else R.string.market_section_spotlight
                        ),
                        fontFamily = MarketFontFamily,
                        fontSize = 17.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        modifier = Modifier.accessibleHeading()
                    )

                    MarketSpotlightRow(
                        isGigsMode = isGigsMode,
                        items = browseItems.take(6),
                        gigs = uiState.microGigs.take(6),
                        onOpenProduct = {
                            selectedItem = it
                            onOpenProduct(it)
                        },
                        onOpenGig = {
                            selectedGig = it
                            onOpenGig(it)
                        },
                        onPostFirstClick = { isSellSheetOpen = true }
                    )

                    if (!isGigsMode && browseItems.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.market_section_nearby),
                            fontFamily = MarketFontFamily,
                            fontSize = 17.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                            modifier = Modifier.accessibleHeading()
                        )

                        MarketNearbyListingsRow(
                            palette = palette,
                            items = browseItems,
                            onOpenProduct = {
                                selectedItem = it
                                onOpenProduct(it)
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(
                                if (isGigsMode) R.string.market_section_gigs_quick_pick
                                else R.string.market_section_quick_pick
                            ),
                            fontFamily = MarketFontFamily,
                            fontSize = 17.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                            modifier = Modifier.accessibleHeading()
                        )

                        if (hasActiveFilters) {
                            Text(
                                text = stringResource(R.string.market_reset_filters),
                                fontFamily = MarketFontFamily,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.primaryAccent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        sort = MarketSort.NEWEST
                                        viewModel.onEvent(HubEvent.FilterCategory(null))
                                        if (uiState.searchQuery.isNotBlank()) {
                                            viewModel.onEvent(HubEvent.ClearSearch)
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    MarketQuickPickList(
                        palette = palette,
                        isGigsMode = isGigsMode,
                        items = browseItems,
                        gigs = uiState.microGigs,
                        searchQuery = uiState.searchQuery,
                        onOpenProduct = {
                            selectedItem = it
                            onOpenProduct(it)
                        },
                        onOpenGig = {
                            selectedGig = it
                            onOpenGig(it)
                        },
                        onPostClick = { isSellSheetOpen = true }
                    )
                }

                Spacer(Modifier.height(12.dp))
            }

            // 3. DOCKED BOTTOM DEAL BAR (Sits strictly below scroll viewport; never overlaps cards)
            AnimatedVisibility(
                visible = isFlashVisible,
                exit = shrinkVertically(tween(300)) + fadeOut(tween(250))
            ) {
                MarketDockedFlashBar(
                    palette = palette,
                    countdownSeconds = countdownSeconds,
                    flashItem = flashDealItem,
                    onFlashClick = {
                        if (flashDealItem != null) {
                            selectedItem = flashDealItem
                            onOpenProduct(flashDealItem)
                        } else {
                            isSellSheetOpen = true
                        }
                    },
                    onCloseClick = { isFlashVisible = false }
                )
            }
        }

        // Preserved Marketplace Listing Detail & SafeTrade Escrow Sheets
        selectedItem?.let { item ->
            if (isBuyerSheetOpen) {
                SafeTradeBuyerSheet(
                    item = item,
                    profile = uiState.studentProfile,
                    viewModel = viewModel,
                    onDismiss = {
                        isBuyerSheetOpen = false
                        selectedItem = null
                    }
                )
            } else {
                ProductDetailSheet(
                    item = item,
                    isPaymentProviderReady = uiState.isPaymentProviderReady,
                    paymentProviderName = uiState.paymentProviderName,
                    onDismiss = { selectedItem = null },
                    onStartBuy = { isBuyerSheetOpen = true }
                )
            }
        }

        // Micro-Gig Detail Sheet + Working Direct-Message Poster Action
        selectedGig?.let { gig ->
            GigDetailSheet(
                palette = palette,
                gig = gig,
                onDismiss = { selectedGig = null },
                onContactPoster = {
                    selectedGig = null
                    onContactGigPoster(gig)
                }
            )
        }

        if (isSellSheetOpen) {
            SellSheet(
                profile = uiState.studentProfile,
                rendezvousSpots = rendezvousSpots,
                onEvent = { viewModel.onEvent(it) },
                onDismiss = { isSellSheetOpen = false },
                onOpenMySelling = {
                    isSellSheetOpen = false
                    onNavigateToMySelling()
                }
            )
        }

        if (showSecurityUpgradeSheet && currentUserId.isNotBlank()) {
            SecurityUpgradeBottomSheet(
                userId = currentUserId,
                securityState = securityState,
                onDismiss = {
                    SecurityPreferencesStore.recordReminderDismissed(context, currentUserId)
                    showSecurityUpgradeSheet = false
                },
                onCompleted = { message ->
                    showSecurityUpgradeSheet = false
                    localSecurityToast = message
                }
            )
        }

        val activeBannerMessage = feedback ?: localSecurityToast
        activeBannerMessage?.let { message ->
            CampusSuccessSnackBanner(
                message = message,
                onDismiss = {
                    if (feedback != null) {
                        viewModel.onEvent(HubEvent.ClearFeedback)
                    } else {
                        localSecurityToast = null
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = if (isFlashVisible) 96.dp else 16.dp)
                    .zIndex(30f)
            )
        }
    }
}

@Composable
private fun MarketStickyTopHeader(
    palette: MarketPalette,
    query: String,
    isAiLoading: Boolean,
    aiSuggestions: List<String>,
    hasElevatedShadow: Boolean,
    hasActiveFilters: Boolean,
    filterCategory: String?,
    sortLabel: String?,
    resultCount: Int,
    isGigsMode: Boolean,
    onNavigateBack: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onSelectSuggestion: (String) -> Unit,
    onClearSearch: () -> Unit,
    onResetFilters: () -> Unit,
    onSellClick: () -> Unit,
    onMySellingClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    Surface(
        color = palette.headerBg,
        shadowElevation = if (hasElevatedShadow) 6.dp else 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Back circle (40dp inside 48dp accessible hit zone)
                PressableScaleBox(
                    onClick = onNavigateBack,
                    contentDescriptionLabel = stringResource(R.string.market_back_cd),
                    modifier = Modifier
                        .accessibleTouchTarget()
                        .size(40.dp)
                        .shadow(2.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.08f))
                        .clip(CircleShape)
                        .background(palette.cardBg)
                        .border(1.dp, palette.searchBorder, CircleShape)
                ) {
                    BackArrowArt(
                        tint = palette.primaryAccent,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(20.dp)
                    )
                }

                // Expandable Interactive Search Bar (weight(1f) prevents overlap at any width)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .shadow(2.dp, RoundedCornerShape(21.dp), ambientColor = Color.Black.copy(alpha = 0.08f))
                        .clip(RoundedCornerShape(21.dp))
                        .background(palette.searchBg)
                        .border(1.dp, palette.searchBorder, RoundedCornerShape(21.dp))
                        .semantics { contentDescription = "Tafuta bidhaa na kazi chuoni" }
                ) {
                    SearchMagnifierArt(
                        tint = palette.textMuted,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 11.dp)
                            .size(20.dp)
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 38.dp, end = 34.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (query.isEmpty() && !isFocused) {
                            Text(
                                text = stringResource(R.string.market_search_placeholder),
                                fontFamily = MarketFontFamily,
                                fontSize = 13.5.sp,
                                color = palette.searchPlaceholder,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { onSubmitSearch() }),
                            cursorBrush = SolidColor(palette.primaryAccent),
                            textStyle = TextStyle(
                                fontFamily = MarketFontFamily,
                                fontSize = 14.5.sp,
                                color = palette.textPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { isFocused = it.isFocused }
                        )
                    }

                    if (isAiLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 10.dp)
                                .size(15.dp),
                            color = palette.primaryAccent,
                            strokeWidth = 1.8.dp
                        )
                    } else if (query.isNotEmpty()) {
                        IconButton(
                            onClick = onClearSearch,
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .size(38.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.market_clear_search_cd),
                                tint = palette.textMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                // Golden Sell CTA Pill ("Uza")
                PressableScaleBox(
                    onClick = onSellClick,
                    contentDescriptionLabel = stringResource(R.string.market_sell_pill_cd),
                    modifier = Modifier
                        .accessibleTouchTarget(minHeight = 48.dp)
                        .height(42.dp)
                        .shadow(2.dp, RoundedCornerShape(21.dp))
                        .clip(RoundedCornerShape(21.dp))
                        .background(palette.sellPillBrush)
                        .border(1.5.dp, palette.sellPillBorder, RoundedCornerShape(21.dp))
                        .padding(horizontal = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        StarMascotArt(modifier = Modifier.size(20.dp))
                        Text(
                            text = stringResource(R.string.market_sell_pill_short),
                            fontFamily = MarketFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.sellPillText,
                            maxLines = 1
                        )
                    }
                }

                // My Selling / Shop Circle
                PressableScaleBox(
                    onClick = onMySellingClick,
                    contentDescriptionLabel = stringResource(R.string.market_my_selling_cd),
                    modifier = Modifier
                        .accessibleTouchTarget()
                        .size(40.dp)
                        .shadow(2.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.08f))
                        .clip(CircleShape)
                        .background(palette.cardBg)
                        .border(1.dp, palette.searchBorder, CircleShape)
                ) {
                    ProfileGlyphArt(
                        tint = palette.primaryAccent,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(20.dp)
                    )
                }
            }

            // AI Suggestions inside header Column (pushes body down instead of overlapping content)
            if (aiSuggestions.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.cardBg)
                        .border(1.dp, palette.cardBorder, RoundedCornerShape(14.dp))
                        .padding(vertical = 4.dp)
                ) {
                    aiSuggestions.take(4).forEachIndexed { idx, suggestion ->
                        Text(
                            text = suggestion,
                            fontFamily = MarketFontFamily,
                            color = palette.textPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectSuggestion(suggestion) }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                        if (idx < aiSuggestions.take(4).lastIndex) {
                            HorizontalDivider(thickness = 0.6.dp, color = palette.divider)
                        }
                    }
                }
            }

            // Active Filter / Search Status Strip
            if (hasActiveFilters) {
                val activeTags = listOfNotNull(
                    filterCategory,
                    sortLabel,
                    if (isGigsMode) "Kazi" else null
                ).joinToString(" · ")
                val countLabel = if (resultCount > 0) "Matokeo $resultCount" else "Hakuna matokeo"

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.cardBg.copy(alpha = 0.92f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (activeTags.isNotBlank()) "$countLabel · $activeTags" else countLabel,
                        fontFamily = MarketFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Ondoa",
                        fontFamily = MarketFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.primaryAccent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onResetFilters)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MarketHeroBannerCard(
    palette: MarketPalette,
    activeItemsCount: Int,
    activeGigsCount: Int,
    onClick: () -> Unit
) {
    val liveSub = if (activeItemsCount > 0 || activeGigsCount > 0) {
        "Bidhaa $activeItemsCount · Kazi $activeGigsCount chuoni"
    } else {
        stringResource(R.string.market_banner_sub_open)
    }

    PressableScaleBox(
        onClick = onClick,
        contentDescriptionLabel = "Soko la chuo — bidhaa $activeItemsCount na kazi $activeGigsCount",
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.heroBannerBrush)
            .border(1.dp, palette.heroBannerBorder, RoundedCornerShape(16.dp))
            .padding(start = 16.dp, top = 14.dp, bottom = 14.dp, end = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.heroBannerText.copy(alpha = 0.12f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = stringResource(R.string.market_banner_peek),
                        fontFamily = MarketFontFamily,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = palette.heroBannerText,
                        maxLines = 1
                    )
                }

                Text(
                    text = stringResource(R.string.market_banner_heading),
                    fontFamily = MarketFontFamily,
                    fontSize = 17.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.3).sp,
                    color = palette.heroBannerText
                )

                Text(
                    text = liveSub,
                    fontFamily = MarketFontFamily,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.heroBannerText.copy(alpha = 0.88f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .size(width = 142.dp, height = 114.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.market_hero_collage),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .decorativeMedia()
                )
            }
        }
    }
}

@Composable
private fun MarketWalletSummaryCard(
    palette: MarketPalette,
    formattedTotal: String,
    activeCount: Int,
    isGigsMode: Boolean,
    onSellClick: () -> Unit,
    onShopClick: () -> Unit,
    onToggleModeClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(2.dp, RoundedCornerShape(18.dp), ambientColor = Color.Black.copy(alpha = 0.08f))
            .clip(RoundedCornerShape(18.dp))
            .background(palette.cardBg)
            .border(1.dp, palette.cardBorder, RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(palette.walletCircleBg),
            contentAlignment = Alignment.Center
        ) {
            WalletBlueGlyph(
                tint = palette.walletActionBg,
                dotColor = palette.walletCircleBg,
                modifier = Modifier.size(width = 18.dp, height = 16.dp)
            )
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = formattedTotal,
                fontFamily = MarketFontFamily,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.2).sp,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${stringResource(R.string.market_wallet_action_items)} $activeCount",
                fontFamily = MarketFontFamily,
                fontSize = 12.sp,
                color = palette.textMuted,
                maxLines = 1
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WalletActionChip(
                label = stringResource(R.string.market_wallet_action_sell),
                bgColor = palette.walletActionBg,
                labelColor = palette.textSecondary,
                isCircle = false,
                onClick = onSellClick
            ) {
                WalletUpArrowGlyph(modifier = Modifier.fillMaxSize())
            }
            WalletActionChip(
                label = stringResource(R.string.market_wallet_action_shop),
                bgColor = palette.walletActionBg,
                labelColor = palette.textSecondary,
                isCircle = false,
                onClick = onShopClick
            ) {
                WalletPlusGlyph(modifier = Modifier.fillMaxSize())
            }
            val modeLabel = stringResource(
                if (isGigsMode) R.string.market_wallet_action_items else R.string.market_wallet_action_gigs
            )
            WalletActionChip(
                label = modeLabel,
                bgColor = palette.walletActionBg,
                labelColor = palette.textSecondary,
                isCircle = true,
                onClick = onToggleModeClick
            ) {
                WalletDotsGlyph(modifier = Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun WalletActionChip(
    label: String,
    bgColor: Color,
    labelColor: Color,
    isCircle: Boolean,
    onClick: () -> Unit,
    glyph: @Composable () -> Unit
) {
    PressableScaleBox(
        onClick = onClick,
        contentDescriptionLabel = label,
        modifier = Modifier
            .accessibleTouchTarget(minHeight = 48.dp)
            .widthIn(min = 44.dp)
    ) {
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(if (isCircle) CircleShape else RoundedCornerShape(7.dp))
                    .background(bgColor),
                contentAlignment = Alignment.Center
            ) {
                glyph()
            }
            Text(
                text = label,
                fontFamily = MarketFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = labelColor,
                maxLines = 1
            )
        }
    }
}

private data class CategoryTileSpec(
    val labelRes: Int,
    val bgColor: Color,
    val isCircle: Boolean = false,
    val isSelected: Boolean = false,
    val onClick: () -> Unit,
    val art: @Composable () -> Unit
)

@Composable
private fun MarketCategoryGrid(
    palette: MarketPalette,
    selectedCategory: String?,
    activeViewMode: HubViewMode,
    isMoreOpen: Boolean,
    onSelectCategory: (String?) -> Unit,
    onSelectGigs: () -> Unit,
    onToggleMore: () -> Unit
) {
    val isItemsMode = activeViewMode == HubViewMode.MARKETPLACE_GRID

    val row1 = listOf(
        CategoryTileSpec(
            labelRes = R.string.market_svc_all,
            bgColor = palette.tilePurple,
            isSelected = isItemsMode && selectedCategory == null,
            onClick = { onSelectCategory(null) },
            art = {
                Image(
                    painter = painterResource(id = R.drawable.ic_market_cat_all),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(52.dp)
                        .decorativeMedia()
                )
            }
        ),
        CategoryTileSpec(
            labelRes = R.string.market_svc_electronics,
            bgColor = palette.tileBlue,
            isSelected = isItemsMode && selectedCategory.equals("Electronics", ignoreCase = true),
            onClick = { onSelectCategory("Electronics") },
            art = {
                Image(
                    painter = painterResource(id = R.drawable.ic_market_cat_electronics),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(54.dp)
                        .decorativeMedia()
                )
            }
        ),
        CategoryTileSpec(
            labelRes = R.string.market_svc_food,
            bgColor = palette.tileCoral,
            isSelected = isItemsMode && selectedCategory.equals("Food", ignoreCase = true),
            onClick = { onSelectCategory("Food") },
            art = {
                Image(
                    painter = painterResource(id = R.drawable.ic_market_cat_food),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(50.dp)
                        .decorativeMedia()
                )
            }
        ),
        CategoryTileSpec(
            labelRes = R.string.market_svc_books,
            bgColor = palette.tileGold,
            isSelected = isItemsMode && selectedCategory.equals("Books", ignoreCase = true),
            onClick = { onSelectCategory("Books") },
            art = {
                Image(
                    painter = painterResource(id = R.drawable.ic_market_cat_books),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(52.dp)
                        .decorativeMedia()
                )
            }
        )
    )

    val row2 = listOf(
        CategoryTileSpec(
            labelRes = R.string.market_svc_fashion,
            bgColor = palette.tileCoral,
            isSelected = isItemsMode && selectedCategory.equals("Fashion", ignoreCase = true),
            onClick = { onSelectCategory("Fashion") },
            art = {
                Image(
                    painter = painterResource(id = R.drawable.ic_market_cat_fashion),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(52.dp)
                        .decorativeMedia()
                )
            }
        ),
        CategoryTileSpec(
            labelRes = R.string.market_svc_dorm,
            bgColor = palette.tileBlue,
            isSelected = isItemsMode && selectedCategory.equals("Furniture", ignoreCase = true),
            onClick = { onSelectCategory("Furniture") },
            art = {
                Image(
                    painter = painterResource(id = R.drawable.ic_market_cat_dorm),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(52.dp)
                        .decorativeMedia()
                )
            }
        ),
        CategoryTileSpec(
            labelRes = R.string.market_svc_gigs,
            bgColor = palette.tilePurple,
            isSelected = activeViewMode == HubViewMode.MICRO_GIG_BOARD,
            onClick = onSelectGigs,
            art = {
                Image(
                    painter = painterResource(id = R.drawable.ic_market_cat_gigs),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(54.dp)
                        .decorativeMedia()
                )
            }
        ),
        CategoryTileSpec(
            labelRes = R.string.market_svc_more,
            bgColor = palette.tileNeutral,
            isCircle = true,
            isSelected = isMoreOpen,
            onClick = onToggleMore,
            art = { ServiceMoreDotsArt(modifier = Modifier.size(30.dp)) }
        )
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(row1, row2).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowItems.forEach { spec ->
                    val label = stringResource(spec.labelRes)
                    val tileShape = if (spec.isCircle) CircleShape else RoundedCornerShape(14.dp)
                    PressableScaleBox(
                        onClick = spec.onClick,
                        contentDescriptionLabel = label,
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // Unclipped 56dp stage lets the glossy 3D asset pop slightly above the 48dp colored squircle.
                            Box(
                                modifier = Modifier.size(56.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(if (spec.isCircle) 46.dp else 48.dp)
                                        .clip(tileShape)
                                        .background(spec.bgColor)
                                        .then(
                                            if (spec.isSelected) {
                                                Modifier.border(2.dp, palette.activeBorder, tileShape)
                                            } else {
                                                Modifier
                                            }
                                        )
                                )
                                spec.art()
                            }
                            Text(
                                text = label,
                                fontFamily = MarketFontFamily,
                                fontSize = 11.5.sp,
                                fontWeight = if (spec.isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (spec.isSelected) palette.primaryAccent else palette.textSecondary,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MarketEscrowPlusBanner(
    palette: MarketPalette,
    onOpenShop: () -> Unit
) {
    PressableScaleBox(
        onClick = onOpenShop,
        contentDescriptionLabel = stringResource(R.string.market_plus_banner_title),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(palette.plusBannerBrush)
            .border(1.dp, palette.cardBorder, RoundedCornerShape(15.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.market_escrow_ticket),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(width = 30.dp, height = 42.dp)
                    .rotate(-12f)
                    .decorativeMedia()
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.market_plus_banner_title),
                    fontFamily = MarketFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(13.dp))
                        .background(palette.plusCtaBrush)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.market_plus_banner_cta_prefix) +
                                stringResource(R.string.market_plus_banner_cta_brand),
                            fontFamily = MarketFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        WhiteRightArrowArt(modifier = Modifier.size(14.dp))
                    }
                }
            }
            Image(
                painter = painterResource(id = R.drawable.market_escrow_ticket),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(width = 30.dp, height = 42.dp)
                    .rotate(12f)
                    .decorativeMedia()
            )
        }
    }
}

@Composable
private fun MarketFeaturedCardsRow(
    palette: MarketPalette,
    onSelectNewest: () -> Unit,
    onSelectBudget: () -> Unit,
    onSelectFood: () -> Unit,
    onSelectGigs: () -> Unit
) {
    val cardShape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. Newest listings
        PressableScaleBox(
            onClick = onSelectNewest,
            contentDescriptionLabel = stringResource(R.string.market_card_newest_title),
            modifier = Modifier
                .weight(1f)
                .height(126.dp)
                .clip(cardShape)
                .background(palette.featuredCardBrush)
                .border(1.dp, palette.cardBorder, cardShape)
                .padding(horizontal = 6.dp, vertical = 10.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.market_card_newest_title),
                    fontFamily = MarketFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Image(
                    painter = painterResource(id = R.drawable.market_feat_newest),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(58.dp)
                        .decorativeMedia()
                )
            }
        }

        // 2. Budget ("Bei Nafuu / +KSh")
        PressableScaleBox(
            onClick = onSelectBudget,
            contentDescriptionLabel = stringResource(R.string.market_card_budget_top),
            modifier = Modifier
                .weight(1f)
                .height(126.dp)
                .clip(cardShape)
                .background(palette.featuredCardBrush)
                .border(1.dp, palette.cardBorder, cardShape)
                .padding(horizontal = 6.dp, vertical = 10.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.market_card_budget_top),
                        fontFamily = MarketFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.market_card_budget_brand),
                        fontFamily = MarketFontFamily,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = palette.primaryAccent,
                        maxLines = 1
                    )
                }
                Image(
                    painter = painterResource(id = R.drawable.market_feat_budget),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(54.dp)
                        .decorativeMedia()
                )
            }
        }

        // 3. Campus Food deals
        PressableScaleBox(
            onClick = onSelectFood,
            contentDescriptionLabel = stringResource(R.string.market_card_food_highlight),
            modifier = Modifier
                .weight(1f)
                .height(126.dp)
                .clip(cardShape)
                .background(palette.featuredCardBrush)
                .border(1.dp, palette.cardBorder, cardShape)
                .padding(horizontal = 6.dp, vertical = 10.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.market_card_food_top),
                        fontFamily = MarketFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textSecondary,
                        maxLines = 1
                    )
                    Text(
                        text = stringResource(R.string.market_card_food_highlight),
                        fontFamily = MarketFontFamily,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MarketCardRed,
                        maxLines = 1
                    )
                }
                Image(
                    painter = painterResource(id = R.drawable.market_feat_food),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(58.dp)
                        .decorativeMedia()
                )
            }
        }

        // 4. Campus Micro-Gigs
        PressableScaleBox(
            onClick = onSelectGigs,
            contentDescriptionLabel = stringResource(R.string.market_card_gigs_top),
            modifier = Modifier
                .weight(1f)
                .height(126.dp)
                .clip(cardShape)
                .background(palette.featuredCardBrush)
                .border(1.dp, palette.cardBorder, cardShape)
                .padding(horizontal = 6.dp, vertical = 10.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.market_card_gigs_top),
                        fontFamily = MarketFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.market_card_gigs_sub),
                        fontFamily = MarketFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        maxLines = 1
                    )
                }
                Image(
                    painter = painterResource(id = R.drawable.market_feat_gigs),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(56.dp)
                        .decorativeMedia()
                )
            }
        }
    }
}

@Composable
private fun MarketMoreFilterTray(
    palette: MarketPalette,
    selectedCategory: String?,
    sort: MarketSort,
    onSelectCategory: (String?) -> Unit,
    onSelectSort: (MarketSort) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        extraMarketCategories.forEach { category ->
            val isSelected = selectedCategory.equals(category, ignoreCase = true)
            Box(
                modifier = Modifier
                    .accessibleTouchTarget(minHeight = 40.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isSelected) palette.primaryAccent else palette.tilePurple)
                    .selectable(
                        selected = isSelected,
                        role = Role.Tab,
                        onClick = { onSelectCategory(if (isSelected) null else category) }
                    )
                    .padding(horizontal = 14.dp, vertical = 9.dp)
            ) {
                Text(
                    text = category,
                    fontFamily = MarketFontFamily,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isSelected) Color.White else palette.textPrimary
                )
            }
        }
        MarketSort.entries.forEach { option ->
            val isSelected = sort == option
            Box(
                modifier = Modifier
                    .accessibleTouchTarget(minHeight = 40.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isSelected) palette.textPrimary else palette.cardBg)
                    .border(
                        1.dp,
                        if (isSelected) palette.textPrimary else palette.cardBorder,
                        RoundedCornerShape(16.dp)
                    )
                    .selectable(
                        selected = isSelected,
                        role = Role.RadioButton,
                        onClick = { onSelectSort(option) }
                    )
                    .padding(horizontal = 14.dp, vertical = 9.dp)
            ) {
                Text(
                    text = option.label,
                    fontFamily = MarketFontFamily,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isSelected) palette.screenBg else palette.textSecondary
                )
            }
        }
    }
}

@Composable
private fun MarketSpotlightRow(
    isGigsMode: Boolean,
    items: List<MarketItem>,
    gigs: List<MicroGig>,
    onOpenProduct: (MarketItem) -> Unit,
    onOpenGig: (MicroGig) -> Unit,
    onPostFirstClick: () -> Unit
) {
    val hasAny = if (isGigsMode) gigs.isNotEmpty() else items.isNotEmpty()
    if (!hasAny) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 0.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "empty_cta") {
                PressableScaleBox(
                    onClick = onPostFirstClick,
                    contentDescriptionLabel = stringResource(R.string.market_empty_cta_post),
                    modifier = Modifier
                        .size(width = 300.dp, height = 134.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(diagonalPromoBrush(MarketPromoGradientPalette[0]))
                        .padding(16.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(
                                if (isGigsMode) R.string.market_empty_gigs_title else R.string.market_empty_title
                            ),
                            fontFamily = MarketFontFamily,
                            fontSize = 19.sp,
                            lineHeight = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            modifier = Modifier.widthIn(max = 220.dp)
                        )
                        Text(
                            text = stringResource(
                                if (isGigsMode) R.string.market_empty_gigs_subtitle else R.string.market_empty_subtitle
                            ),
                            fontFamily = MarketFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.92f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        return
    }

    if (isGigsMode) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(gigs, key = { _, g -> g.id }) { index, gig ->
                val gradient = MarketPromoGradientPalette[index % MarketPromoGradientPalette.size]
                PressableScaleBox(
                    onClick = { onOpenGig(gig) },
                    contentDescriptionLabel = gig.title,
                    modifier = Modifier
                        .size(width = 290.dp, height = 134.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(diagonalPromoBrush(gradient))
                        .padding(16.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = gig.title,
                            fontFamily = MarketFontFamily,
                            fontSize = 18.sp,
                            lineHeight = 21.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 240.dp)
                        )
                        Text(
                            text = "${formatKes(gig.payoutAmount, gig.currency)} · ${gig.estimatedDuration.ifBlank { gig.tag }}",
                            fontFamily = MarketFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.92f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    } else {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
                val gradient = MarketPromoGradientPalette[index % MarketPromoGradientPalette.size]
                PressableScaleBox(
                    onClick = { onOpenProduct(item) },
                    contentDescriptionLabel = item.title,
                    modifier = Modifier
                        .size(width = 290.dp, height = 134.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(diagonalPromoBrush(gradient))
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = item.title,
                                fontFamily = MarketFontFamily,
                                fontSize = 18.sp,
                                lineHeight = 21.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 180.dp)
                            )
                            Text(
                                text = "${formatKes(item.price, item.currency)} · ${item.campusHallLocation.ifBlank { item.category }}",
                                fontFamily = MarketFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White.copy(alpha = 0.92f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (item.imageUrls.isNotEmpty()) {
                            Spacer(Modifier.width(12.dp))
                            AsyncImage(
                                model = item.imageUrls.first(),
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(84.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White.copy(alpha = 0.25f))
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MarketNearbyListingsRow(
    palette: MarketPalette,
    items: List<MarketItem>,
    onOpenProduct: (MarketItem) -> Unit
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(items, key = { _, item -> "nearby_${item.id}" }) { index, item ->
            val fallbackGrad = MarketCardFallbackPalette[index % MarketCardFallbackPalette.size]
            PressableScaleBox(
                onClick = { onOpenProduct(item) },
                contentDescriptionLabel = item.title,
                modifier = Modifier.width(150.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .size(width = 150.dp, height = 100.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(diagonalPromoBrush(fallbackGrad))
                    ) {
                        if (item.imageUrls.isNotEmpty()) {
                            AsyncImage(
                                model = item.imageUrls.first(),
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Sell,
                                contentDescription = null,
                                tint = palette.textPrimary.copy(alpha = 0.4f),
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(28.dp)
                            )
                        }

                        if (item.status.equals("RESERVED", ignoreCase = true)) {
                            Text(
                                text = "RESERVED",
                                fontFamily = MarketFontFamily,
                                color = Color.White,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFF0B0612))
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = item.title,
                        fontFamily = MarketFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = listOf(
                            formatKes(item.price, item.currency),
                            item.campusHallLocation.ifBlank { item.category }
                        ).filter { it.isNotBlank() }.joinToString(" · "),
                        fontFamily = MarketFontFamily,
                        fontSize = 11.5.sp,
                        color = palette.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun MarketQuickPickList(
    palette: MarketPalette,
    isGigsMode: Boolean,
    items: List<MarketItem>,
    gigs: List<MicroGig>,
    searchQuery: String,
    onOpenProduct: (MarketItem) -> Unit,
    onOpenGig: (MicroGig) -> Unit,
    onPostClick: () -> Unit
) {
    val isEmpty = if (isGigsMode) gigs.isEmpty() else items.isEmpty()
    if (isEmpty) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(palette.cardBg)
                .border(1.dp, palette.cardBorder, RoundedCornerShape(18.dp))
                .padding(horizontal = 16.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(palette.tilePurple),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isGigsMode) Icons.Default.WorkOutline else Icons.Default.Sell,
                    contentDescription = null,
                    tint = palette.primaryAccent,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = if (searchQuery.isNotBlank()) {
                    stringResource(R.string.market_empty_search_title)
                } else if (isGigsMode) {
                    stringResource(R.string.market_empty_gigs_title)
                } else {
                    stringResource(R.string.market_empty_title)
                },
                fontFamily = MarketFontFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (searchQuery.isNotBlank()) {
                    "Hakuna matokeo ya \"$searchQuery\". Jaribu neno jingine."
                } else if (isGigsMode) {
                    stringResource(R.string.market_empty_gigs_subtitle)
                } else {
                    stringResource(R.string.market_empty_subtitle)
                },
                fontFamily = MarketFontFamily,
                fontSize = 12.5.sp,
                color = palette.textMuted,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(12.dp))
            PressableScaleBox(
                onClick = onPostClick,
                contentDescriptionLabel = stringResource(R.string.market_empty_cta_post),
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.plusCtaBrush)
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Text(
                    text = stringResource(R.string.market_empty_cta_post),
                    fontFamily = MarketFontFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(palette.cardBg)
            .border(1.dp, palette.cardBorder, RoundedCornerShape(18.dp))
            .padding(horizontal = 12.dp)
    ) {
        if (isGigsMode) {
            gigs.forEachIndexed { index, gig ->
                val thumbBg = MarketThumbFallbackPalette[index % MarketThumbFallbackPalette.size]
                val metaText = listOfNotNull(
                    formatKes(gig.payoutAmount, gig.currency),
                    gig.estimatedDuration.takeIf { it.isNotBlank() },
                    when (gig.urgencyLevel) {
                        GigUrgency.FLASH_URGENT -> "Haraka sana"
                        GigUrgency.HIGH -> "Haraka"
                        GigUrgency.NORMAL -> gig.tag.takeIf { it.isNotBlank() }
                    },
                    "Nafasi ${gig.spotsAvailable}"
                ).joinToString(" · ")

                PressableScaleBox(
                    onClick = { onOpenGig(gig) },
                    contentDescriptionLabel = gig.title,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 13.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(thumbBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.WorkOutline,
                                contentDescription = null,
                                tint = Color(0xFF0B0612),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = gig.title,
                                fontFamily = MarketFontFamily,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = metaText,
                                fontFamily = MarketFontFamily,
                                fontSize = 12.sp,
                                color = palette.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (index < gigs.lastIndex) {
                    HorizontalDivider(thickness = 1.dp, color = palette.divider)
                }
            }
        } else {
            items.forEachIndexed { index, item ->
                val thumbBg = MarketThumbFallbackPalette[index % MarketThumbFallbackPalette.size]
                val metaText = listOfNotNull(
                    formatKes(item.price, item.currency),
                    item.condition.takeIf { it.isNotBlank() },
                    item.campusHallLocation.takeIf { it.isNotBlank() } ?: item.category.takeIf { it.isNotBlank() }
                ).joinToString(" · ")

                PressableScaleBox(
                    onClick = { onOpenProduct(item) },
                    contentDescriptionLabel = item.title,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 13.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(thumbBg),
                            contentAlignment = Alignment.Center
                        ) {
                            if (item.imageUrls.isNotEmpty()) {
                                AsyncImage(
                                    model = item.imageUrls.first(),
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Sell,
                                    contentDescription = null,
                                    tint = Color(0xFF0B0612),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                fontFamily = MarketFontFamily,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = metaText,
                                fontFamily = MarketFontFamily,
                                fontSize = 12.sp,
                                color = palette.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (index < items.lastIndex) {
                    HorizontalDivider(thickness = 1.dp, color = palette.divider)
                }
            }
        }
    }
}

@Composable
private fun MarketDockedFlashBar(
    palette: MarketPalette,
    countdownSeconds: Int,
    flashItem: MarketItem?,
    onFlashClick: () -> Unit,
    onCloseClick: () -> Unit
) {
    val subtitleText = if (flashItem != null) {
        "${flashItem.title} · ${formatKes(flashItem.price, flashItem.currency)}"
    } else {
        stringResource(R.string.market_flash_empty_sub)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .background(palette.flashBarBrush)
            .border(
                width = 1.dp,
                color = palette.divider,
                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
            )
            .navigationBarsPadding()
            .height(78.dp)
    ) {
        FlashBarBackgroundArt(modifier = Modifier.fillMaxSize())

        Row(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.market_flash_open_cd),
                    onClick = onFlashClick
                )
                .padding(start = 52.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.market_flash_title),
                        fontFamily = MarketFontFamily,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.flashTitle,
                        maxLines = 1
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.flashBadgeBg)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = formatCountdown(countdownSeconds),
                            fontFamily = MarketFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            maxLines = 1
                        )
                    }
                }
                Text(
                    text = subtitleText,
                    fontFamily = MarketFontFamily,
                    fontSize = 12.5.sp,
                    color = palette.flashSubtitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .size(width = 38.dp, height = 30.dp)
                    .shadow(2.dp, RoundedCornerShape(15.dp))
                    .clip(RoundedCornerShape(15.dp))
                    .background(palette.flashArrowBg),
                contentAlignment = Alignment.Center
            ) {
                RightArrowArt(
                    tint = palette.primaryAccent,
                    modifier = Modifier.size(16.dp)
                )
            }

            IconButton(
                onClick = onCloseClick,
                modifier = Modifier.accessibleTouchTarget()
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.market_flash_close_cd),
                    tint = palette.flashTitle,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GigDetailSheet(
    palette: MarketPalette,
    gig: MicroGig,
    onDismiss: () -> Unit,
    onContactPoster: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.cardBg,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .accessiblePane(stringResource(R.string.market_gig_detail_title))
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.market_gig_detail_title),
                    fontFamily = MarketFontFamily,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    modifier = Modifier
                        .weight(1f)
                        .accessibleHeading()
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.accessibleTouchTarget()
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.market_gig_close_cta),
                        tint = palette.textMuted
                    )
                }
            }

            Text(
                text = gig.title,
                fontFamily = MarketFontFamily,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = palette.textPrimary
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.tilePurple)
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.market_gig_payout_label),
                        fontFamily = MarketFontFamily,
                        fontSize = 11.5.sp,
                        color = palette.textMuted
                    )
                    Text(
                        text = formatKes(gig.payoutAmount, gig.currency),
                        fontFamily = MarketFontFamily,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = palette.primaryAccent
                    )
                }
                if (gig.estimatedDuration.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = null,
                            tint = palette.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = gig.estimatedDuration,
                            fontFamily = MarketFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textSecondary
                        )
                    }
                }
                Text(
                    text = "${stringResource(R.string.market_gig_spots_label)}: ${gig.spotsAvailable}",
                    fontFamily = MarketFontFamily,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textSecondary
                )
            }

            if (gig.description.isNotBlank()) {
                Text(
                    text = gig.description,
                    fontFamily = MarketFontFamily,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = palette.textSecondary
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Verified,
                    contentDescription = null,
                    tint = palette.primaryAccent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "${gig.posterName.ifBlank { "Campus Peer" }} · Trust ${gig.posterTrustScore}%",
                    fontFamily = MarketFontFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary
                )
            }

            Button(
                onClick = onContactPoster,
                enabled = gig.posterUserId.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.primaryAccent,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text(
                    text = stringResource(R.string.market_gig_contact_cta),
                    fontFamily = MarketFontFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.navigationBarsPadding())
        }
    }
}
