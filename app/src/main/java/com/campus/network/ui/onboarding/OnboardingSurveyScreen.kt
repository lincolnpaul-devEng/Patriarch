package com.campus.network.ui.onboarding

import com.campus.network.core.ui.components.HomescreenInk
import com.campus.network.core.ui.components.HomescreenPurple
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.window.Dialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.campus.network.core.data.CampusDirectoryRepository
import com.campus.network.core.data.StudentProfileRepository
import com.campus.network.core.model.CountryDirectoryEntry
import com.campus.network.core.model.OnboardingPreferences
import com.campus.network.core.model.UniversityDirectoryEntry
import com.campus.network.core.ui.accessibility.accessibleFocusIndicator
import com.campus.network.core.ui.accessibility.accessibleHeading
import com.campus.network.core.ui.accessibility.accessibleLiveRegion
import com.campus.network.core.ui.accessibility.accessiblePane
import com.campus.network.core.ui.accessibility.accessibleTouchTarget
import com.campus.network.core.ui.theme.BorderStrong
import com.campus.network.core.ui.theme.BorderSubtle
import com.campus.network.core.ui.theme.BrandBlueAction
import com.campus.network.core.ui.theme.BrandBlueInteractive
import com.campus.network.core.ui.theme.BrandBlueLight
import com.campus.network.core.ui.theme.BrandBluePrimary
import com.campus.network.core.ui.theme.BrandGreen
import com.campus.network.core.ui.theme.BrandGreenSoft
import com.campus.network.core.ui.theme.SurfaceElevated
import com.campus.network.core.ui.theme.SurfaceSubtle
import com.campus.network.core.ui.theme.SurfaceWhite
import com.campus.network.core.ui.theme.TextMuted
import com.campus.network.core.ui.theme.TextPrimary
import com.campus.network.core.ui.theme.TextSecondary
import kotlinx.coroutines.launch

// Global Theme Color Tokens from Patriarch Design System (Color.kt / Theme.kt)
private val PureWhite = SurfaceWhite
private val InkBlack = HomescreenInk             // Deep crisp ink (#0B0612)
private val BrandPrimary = BrandBluePrimary      // Patriarch Brand Blue (#014784)
private val BrandAction = BrandBlueAction        // Interactive CTA Blue (#2658B7)
private val BrandSelectedBg = BrandBlueLight     // Solid blue tint for selected cards (#E0EDFA)
private val OnPurpleSubtitle = Color(0xFF1F1233) // High-contrast dark violet ink directly on HomescreenPurple
private val CardSubtitleInk = Color(0xFF334155)  // Dark Slate 700 on white cards (7.2:1+ contrast)
private val MutedText = TextSecondary
private val SubtleGrey = TextMuted
private val UnselectedBorder = BorderStrong      // Slate 300 (#CBD5E1)
private val DividerHairline = Color(0x330B0612)  // Visible subtle ink hairline on HomescreenPurple
private val DisabledPillGrey = Color(0x73FFFFFF) // Frosted translucent white pill when disabled
private val CalloutBubbleBg = PureWhite          // Crisp white bubble matching triangle tail
private val VerifiedGreenBg = BrandGreenSoft
private val VerifiedGreenText = Color(0xFF15803D) // Deeper emerald for sharp legibility on green pill

enum class OnboardingStep {
    LANGUAGE,
    COUNTRY,
    REGION,
    UNIVERSITY,
    WELCOME,
    SURVEY_1_ACADEMIC,
    SURVEY_2_INTENT,
    SURVEY_3_CATEGORIES,
    SURVEY_4_PRIORITIES,
    PUSH_OPT_IN,
    PERSONALIZED_NEWS
}

@Composable
fun OnboardingSurveyScreen(
    studentProfileRepository: StudentProfileRepository,
    directoryRepository: CampusDirectoryRepository,
    onSurveyCompleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val profile by studentProfileRepository.getProfile().collectAsState(initial = null)
    val initialPrefs = profile?.onboardingPreferences ?: OnboardingPreferences()

    var currentStepName by rememberSaveable { mutableStateOf(OnboardingStep.LANGUAGE.name) }
    val currentStep = runCatching { OnboardingStep.valueOf(currentStepName) }
        .getOrDefault(OnboardingStep.LANGUAGE)
    var isSaving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }

    // Survey state preserved across configuration changes / process death
    var languageCode by rememberSaveable { mutableStateOf(initialPrefs.languageCode.ifBlank { "en" }) }
    var selectedCountryCode by rememberSaveable { mutableStateOf(initialPrefs.countryCode.ifBlank { "KE" }) }
    var selectedCountryName by rememberSaveable { mutableStateOf(initialPrefs.countryName.ifBlank { "Kenya" }) }
    var selectedCurrencyCode by rememberSaveable { mutableStateOf(initialPrefs.currencyCode.ifBlank { "KES" }) }
    var selectedRegion by rememberSaveable { mutableStateOf(initialPrefs.regionName) }
    var selectedUniversityName by rememberSaveable { mutableStateOf(initialPrefs.universityName) }
    var selectedUniversityDomain by rememberSaveable { mutableStateOf(initialPrefs.universityDomain) }
    var isCustomUniversity by rememberSaveable { mutableStateOf(initialPrefs.isCustomUniversity) }
    var isVerifiedStudentEmail by rememberSaveable { mutableStateOf(initialPrefs.isVerifiedStudentEmail) }

    var selectedFaculty by rememberSaveable { mutableStateOf(initialPrefs.faculty) }
    var selectedYear by rememberSaveable { mutableStateOf(initialPrefs.yearOfStudy) }
    val selectedIntents = rememberSaveable(
        saver = listSaver(
            save = { it.toList() },
            restore = { mutableStateListOf<String>().apply { addAll(it) } }
        )
    ) { mutableStateListOf<String>().apply { addAll(initialPrefs.intents) } }
    val selectedCategories = rememberSaveable(
        saver = listSaver(
            save = { it.toList() },
            restore = { mutableStateListOf<String>().apply { addAll(it) } }
        )
    ) { mutableStateListOf<String>().apply { addAll(initialPrefs.favoriteCategories) } }
    val selectedPriorities = rememberSaveable(
        saver = listSaver(
            save = { it.toList() },
            restore = { mutableStateListOf<String>().apply { addAll(it) } }
        )
    ) { mutableStateListOf<String>().apply { addAll(initialPrefs.priorities) } }
    var pushNotificationsOptIn by rememberSaveable { mutableStateOf(initialPrefs.pushNotificationsOptIn) }

    // Directory data
    var countries by remember { mutableStateOf<List<CountryDirectoryEntry>>(emptyList()) }
    var regionsForCountry by remember { mutableStateOf<List<String>>(emptyList()) }
    var universitiesForSelection by remember { mutableStateOf<List<UniversityDirectoryEntry>>(emptyList()) }
    var universitySearchQuery by rememberSaveable { mutableStateOf("") }

    fun matchesSignedInEmailDomain(uniDomain: String): Boolean {
        val cleanUniDomain = uniDomain.trim().lowercase()
        val emailDomain = profile?.universityEmail?.trim()?.lowercase()?.substringAfter("@", "") ?: ""
        return cleanUniDomain.isNotEmpty() &&
            emailDomain.isNotEmpty() &&
            (emailDomain == cleanUniDomain || emailDomain.endsWith(".$cleanUniDomain"))
    }

    // Sync email-verified prefill if profile loads
    LaunchedEffect(profile?. onboardingPreferences) {
        val prefs = profile?.onboardingPreferences ?: return@LaunchedEffect
        if (prefs.isVerifiedStudentEmail) {
            selectedCountryCode = prefs.countryCode
            selectedCountryName = prefs.countryName
            selectedCurrencyCode = prefs.currencyCode
            if (prefs.regionName.isNotBlank()) selectedRegion = prefs.regionName
            selectedUniversityName = prefs.universityName
            selectedUniversityDomain = prefs.universityDomain
            isVerifiedStudentEmail = true
        }
    }

    LaunchedEffect(Unit) {
        countries = directoryRepository.getCountries()
    }

    LaunchedEffect(selectedCountryCode) {
        val regs = directoryRepository.getRegionsForCountry(selectedCountryCode)
        regionsForCountry = regs
        if (regs.isNotEmpty() && selectedRegion !in regs) {
            selectedRegion = regs.first()
        } else if (regs.isEmpty()) {
            selectedRegion = ""
        }
    }

    LaunchedEffect(selectedCountryCode, selectedRegion, universitySearchQuery) {
        val list = directoryRepository.getUniversitiesForCountry(
            countryCode = selectedCountryCode,
            regionName = selectedRegion,
            searchQuery = universitySearchQuery
        )
        universitiesForSelection = list
        if (!isCustomUniversity && list.isNotEmpty() && list.none { it.name == selectedUniversityName }) {
            val first = list.first()
            selectedUniversityName = first.name
            selectedUniversityDomain = first.domain
        }
    }

    val strings = remember(languageCode) { OnboardingSurveyCatalog.stringsFor(languageCode) }

    fun persistAndFinish(completedConsent: Boolean = true) {
        val hasPersonalizationInputs = selectedIntents.isNotEmpty() || selectedCategories.isNotEmpty()
        val effectiveConsent = completedConsent && hasPersonalizationInputs
        val finalPrefs = OnboardingPreferences(
            languageCode = languageCode,
            countryCode = selectedCountryCode,
            countryName = selectedCountryName,
            currencyCode = selectedCurrencyCode,
            regionName = selectedRegion,
            universityName = selectedUniversityName,
            universityDomain = selectedUniversityDomain,
            isCustomUniversity = isCustomUniversity,
            isVerifiedStudentEmail = isVerifiedStudentEmail,
            faculty = selectedFaculty,
            yearOfStudy = selectedYear,
            intents = if (completedConsent) selectedIntents.toList() else emptyList(),
            favoriteCategories = if (completedConsent) selectedCategories.toList() else emptyList(),
            priorities = if (completedConsent) selectedPriorities.toList() else emptyList(),
            pushNotificationsOptIn = pushNotificationsOptIn,
            personalizedNewsConsent = effectiveConsent,
            hasCompletedSurvey = true
        )
        if (isSaving) return
        isSaving = true
        saveError = null
        coroutineScope.launch {
            val completedPrefs = finalPrefs.copy(hasCompletedSurvey = true)
            val result = studentProfileRepository.saveOnboardingPreferences(completedPrefs)
            result.fold(
                onSuccess = {
                    val synced = studentProfileRepository.getProfileSync()?.syncStatus == "SYNCED"
                    if (synced) {
                        onSurveyCompleted()
                    } else {
                        saveError = "Your survey could not be synchronized to the remote database. Please check your internet connection and tap Continue to retry."
                        isSaving = false
                    }
                },
                onFailure = { error ->
                    saveError = error.localizedMessage
                        ?: "Your survey could not be synchronized to the remote database. Please check your internet connection and tap Continue to retry."
                    isSaving = false
                }
            )
        }
    }

    fun stepBack() {
        currentStepName = when (currentStep) {
            OnboardingStep.LANGUAGE -> OnboardingStep.LANGUAGE
            OnboardingStep.COUNTRY -> OnboardingStep.LANGUAGE
            OnboardingStep.REGION -> OnboardingStep.COUNTRY
            OnboardingStep.UNIVERSITY -> if (regionsForCountry.isNotEmpty()) OnboardingStep.REGION else OnboardingStep.COUNTRY
            OnboardingStep.WELCOME -> OnboardingStep.UNIVERSITY
            OnboardingStep.SURVEY_1_ACADEMIC -> OnboardingStep.WELCOME
            OnboardingStep.SURVEY_2_INTENT -> OnboardingStep.SURVEY_1_ACADEMIC
            OnboardingStep.SURVEY_3_CATEGORIES -> OnboardingStep.SURVEY_2_INTENT
            OnboardingStep.SURVEY_4_PRIORITIES -> OnboardingStep.SURVEY_3_CATEGORIES
            OnboardingStep.PUSH_OPT_IN -> OnboardingStep.SURVEY_4_PRIORITIES
            OnboardingStep.PERSONALIZED_NEWS -> OnboardingStep.PUSH_OPT_IN
        }.name
    }

    BackHandler(enabled = currentStep != OnboardingStep.LANGUAGE) {
        stepBack()
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        pushNotificationsOptIn = granted
        com.campus.network.core.ui.notifications.CampusSystemNotificationCenter.setPushEnabled(context, granted)
        currentStepName = OnboardingStep.PERSONALIZED_NEWS.name
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .background(com.campus.network.core.ui.components.HomescreenPurple)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        color = com.campus.network.core.ui.components.HomescreenPurple
    ) {
        AnimatedContent(
            targetState = currentStep,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "OnboardingSurveyStep"
        ) { step ->
            when (step) {
                OnboardingStep.LANGUAGE -> LanguageSelectionStep(
                    strings = strings,
                    selectedLanguageCode = languageCode,
                    onSelectLanguage = { languageCode = it },
                    onContinue = { currentStepName = OnboardingStep.COUNTRY.name }
                )

                OnboardingStep.COUNTRY -> CountrySelectionStep(
                    strings = strings,
                    countries = countries,
                    selectedCountryCode = selectedCountryCode,
                    onSelectCountry = { entry ->
                        selectedCountryCode = entry.code
                        selectedCountryName = entry.name
                        selectedCurrencyCode = entry.currencyCode
                    },
                    onBack = { stepBack() },
                    onContinue = {
                        currentStepName = if (regionsForCountry.isNotEmpty()) {
                            OnboardingStep.REGION.name
                        } else {
                            OnboardingStep.UNIVERSITY.name
                        }
                    }
                )

                OnboardingStep.REGION -> RegionSelectionStep(
                    strings = strings,
                    regionLabel = directoryRepository.getRegionLabelForCountry(selectedCountryCode, languageCode),
                    countryName = selectedCountryName,
                    regions = regionsForCountry,
                    selectedRegion = selectedRegion,
                    onSelectRegion = { selectedRegion = it },
                    onBack = { stepBack() },
                    onContinue = { currentStepName = OnboardingStep.UNIVERSITY.name }
                )

                OnboardingStep.UNIVERSITY -> UniversitySelectionStep(
                    strings = strings,
                    countryName = selectedCountryName,
                    regionName = selectedRegion,
                    universities = universitiesForSelection,
                    searchQuery = universitySearchQuery,
                    onSearchQueryChange = { universitySearchQuery = it },
                    selectedUniversityName = selectedUniversityName,
                    isCustomUniversity = isCustomUniversity,
                    isVerifiedStudentEmail = isVerifiedStudentEmail,
                    onSelectUniversity = { uni ->
                        selectedUniversityName = uni.name
                        selectedUniversityDomain = uni.domain
                        isCustomUniversity = false
                        isVerifiedStudentEmail = matchesSignedInEmailDomain(uni.domain)
                    },
                    onSelectCustomUniversity = { customName ->
                        selectedUniversityName = customName
                        selectedUniversityDomain = ""
                        isCustomUniversity = true
                        isVerifiedStudentEmail = false
                    },
                    onBack = { stepBack() },
                    onContinue = { currentStepName = OnboardingStep.WELCOME.name }
                )

                OnboardingStep.WELCOME -> WelcomeSurveyStep(
                    strings = strings,
                    universityName = selectedUniversityName,
                    onContinue = { currentStepName = OnboardingStep.SURVEY_1_ACADEMIC.name },
                    onSkip = { currentStepName = OnboardingStep.SURVEY_1_ACADEMIC.name }
                )

                OnboardingStep.SURVEY_1_ACADEMIC -> SurveyAcademicStep(
                    strings = strings,
                    languageCode = languageCode,
                    selectedFaculty = selectedFaculty,
                    selectedYear = selectedYear,
                    onSelectFaculty = { selectedFaculty = it },
                    onSelectYear = { selectedYear = it },
                    onBack = { stepBack() },
                    onSkip = {
                        selectedFaculty = ""
                        selectedYear = ""
                        currentStepName = OnboardingStep.SURVEY_2_INTENT.name
                    },
                    onContinue = { currentStepName = OnboardingStep.SURVEY_2_INTENT.name }
                )

                OnboardingStep.SURVEY_2_INTENT -> SurveyIntentStep(
                    strings = strings,
                    languageCode = languageCode,
                    selectedIntents = selectedIntents,
                    onToggleIntent = { id ->
                        if (id in selectedIntents) selectedIntents.remove(id) else selectedIntents.add(id)
                    },
                    onBack = { stepBack() },
                    onSkip = {
                        selectedIntents.clear()
                        currentStepName = OnboardingStep.SURVEY_3_CATEGORIES.name
                    },
                    onContinue = { currentStepName = OnboardingStep.SURVEY_3_CATEGORIES.name }
                )

                OnboardingStep.SURVEY_3_CATEGORIES -> SurveyCategoriesStep(
                    strings = strings,
                    languageCode = languageCode,
                    selectedCategories = selectedCategories,
                    onToggleCategory = { id ->
                        if (id in selectedCategories) selectedCategories.remove(id) else selectedCategories.add(id)
                    },
                    onBack = { stepBack() },
                    onSkip = {
                        selectedCategories.clear()
                        currentStepName = OnboardingStep.SURVEY_4_PRIORITIES.name
                    },
                    onContinue = { currentStepName = OnboardingStep.SURVEY_4_PRIORITIES.name }
                )

                OnboardingStep.SURVEY_4_PRIORITIES -> SurveyPrioritiesStep(
                    strings = strings,
                    languageCode = languageCode,
                    selectedPriorities = selectedPriorities,
                    onTogglePriority = { id ->
                        if (id in selectedPriorities) selectedPriorities.remove(id) else selectedPriorities.add(id)
                    },
                    onBack = { stepBack() },
                    onSkip = {
                        selectedPriorities.clear()
                        currentStepName = OnboardingStep.PUSH_OPT_IN.name
                    },
                    onContinue = { currentStepName = OnboardingStep.PUSH_OPT_IN.name }
                )

                OnboardingStep.PUSH_OPT_IN -> PushOptInStep(
                    strings = strings,
                    onBack = { stepBack() },
                    onContinue = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val hasPerm = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) == PackageManager.PERMISSION_GRANTED
                            if (!hasPerm) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                pushNotificationsOptIn = true
                                com.campus.network.core.ui.notifications.CampusSystemNotificationCenter.setPushEnabled(context, true)
                                currentStepName = OnboardingStep.PERSONALIZED_NEWS.name
                            }
                        } else {
                            pushNotificationsOptIn = true
                            com.campus.network.core.ui.notifications.CampusSystemNotificationCenter.setPushEnabled(context, true)
                            currentStepName = OnboardingStep.PERSONALIZED_NEWS.name
                        }
                    },
                    onSkip = {
                        pushNotificationsOptIn = false
                        com.campus.network.core.ui.notifications.CampusSystemNotificationCenter.setPushEnabled(context, false)
                        currentStepName = OnboardingStep.PERSONALIZED_NEWS.name
                    }
                )

                OnboardingStep.PERSONALIZED_NEWS -> PersonalizedNewsConsentStep(
                    strings = strings,
                    isSaving = isSaving,
                    saveError = saveError,
                    onBack = { stepBack() },
                    onContinue = { persistAndFinish(completedConsent = true) },
                    onDecline = { persistAndFinish(completedConsent = false) }
                )
            }
        }
    }

    if (isSaving) {
        Dialog(
            onDismissRequest = { /* non-dismissible */ }
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White,
                shadowElevation = 8.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CircularProgressIndicator(
                        color = Color(0xFF1E3A8A),
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = "Saving onboarding preferences...",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF0F172A)
                    )
                }
            }
        }
    }
}

/**
 * Shared Top Navigation Bar matching Reference Images 1, 4, 5, 6, 7:
 * Left: `<` back chevron, Center: `1 / 4` step counter, Right: blue `Skip` text link.
 */
@Composable
private fun SurveyTopBar(
    showBack: Boolean,
    stepText: String? = null,
    skipLabel: String? = null,
    onBack: () -> Unit = {},
    onSkip: () -> Unit = {}
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .padding(horizontal = 8.dp)
    ) {
        if (showBack) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .accessibleTouchTarget()
                    .accessibleFocusIndicator(shape = CircleShape)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "Navigate back",
                    tint = InkBlack,
                    modifier = Modifier.size(30.dp)
                )
            }
        }

        if (!stepText.isNullOrEmpty()) {
            Text(
                text = stepText,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = InkBlack,
                modifier = Modifier
                    .align(Alignment.Center)
                    .semantics { contentDescription = "Survey step $stepText" }
            )
        }

        if (!skipLabel.isNullOrEmpty()) {
            Surface(
                onClick = onSkip,
                shape = CircleShape,
                color = PureWhite,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .accessibleTouchTarget()
                    .accessibleFocusIndicator(shape = CircleShape)
            ) {
                Text(
                    text = skipLabel,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = InkBlack,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
    }
}

/**
 * Shared Question Header Row matching Reference Images 4, 5, 6, 7, 8:
 * Left: `CampusGuidePointingAvatar` mascot, Right: Bold 16.sp prompt text.
 */
@Composable
private fun QuestionHeaderWithMascot(prompt: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CampusGuidePointingAvatar(
            modifier = Modifier.size(width = 72.dp, height = 80.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = prompt,
            fontSize = 19.sp,
            lineHeight = 26.sp,
            fontWeight = FontWeight.Bold,
            color = InkBlack,
            modifier = Modifier
                .weight(1f)
                .accessibleHeading()
        )
    }
}

/**
 * Shared Full-Width Square Selection Card matching Reference Images 4, 5, 7:
 * 0.dp sharp corners, 1.dp #CCCCCC border when unselected, 2.dp #000000 border + Bold text when selected.
 */
@Composable
private fun SquareSurveyOptionCard(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingBadge: (@Composable () -> Unit)? = null,
    trailingBadge: (@Composable () -> Unit)? = null
) {
    val borderWidth = if (selected) 2.5.dp else 1.dp
    val borderColor = if (selected) InkBlack else UnselectedBorder
    val bgColor = if (selected) BrandSelectedBg else PureWhite

    Row(
        modifier = modifier
            .fillMaxWidth()
            .border(width = borderWidth, color = borderColor, shape = RectangleShape)
            .background(bgColor)
            .accessibleTouchTarget(minHeight = 52.dp)
            .accessibleFocusIndicator(shape = RectangleShape)
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {
                this.selected = selected
                role = Role.RadioButton
            }
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingBadge != null) {
            leadingBadge()
            Spacer(modifier = Modifier.width(14.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = text,
                fontSize = 16.5.sp,
                lineHeight = 22.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = InkBlack
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    color = CardSubtitleInk
                )
            }
        }
        if (trailingBadge != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailingBadge()
        }
    }
}

/**
 * Shared Bottom Sticky Action Bar with top hairline divider & full-width pill CONTINUE button
 * using the global Patriarch theme primary CTA color.
 */
@Composable
private fun StickyContinueFooter(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(com.campus.network.core.ui.components.HomescreenPurple)
    ) {
        HorizontalDivider(thickness = 1.dp, color = DividerHairline)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            Button(
                onClick = onClick,
                enabled = enabled,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = com.campus.network.core.ui.components.HomescreenInk,
                    disabledContainerColor = DisabledPillGrey,
                    disabledContentColor = InkBlack.copy(alpha = 0.6f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(
                    text = label,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.4.sp
                )
            }
        }
    }
}

/**
 * Shared Side-by-Side CONTINUE (solid BrandPrimary pill) + SKIP (outlined BrandPrimary pill) footer
 * with top hairline divider matching Reference Images 1 and 6.
 */
@Composable
private fun DualActionFooter(
    continueLabel: String,
    skipLabel: String,
    onContinue: () -> Unit,
    onSkip: () -> Unit,
    enabled: Boolean = true
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(com.campus.network.core.ui.components.HomescreenPurple)
    ) {
        HorizontalDivider(thickness = 1.dp, color = DividerHairline)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Button(
                onClick = onContinue,
                enabled = enabled,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = com.campus.network.core.ui.components.HomescreenInk
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
            ) {
                Text(
                    text = continueLabel,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            OutlinedButton(
                onClick = onSkip,
                enabled = enabled,
                shape = CircleShape,
                border = BorderStroke(1.5.dp, InkBlack),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = PureWhite,
                    contentColor = InkBlack
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
            ) {
                Text(
                    text = skipLabel,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Side-by-side Outlined Speech Bubble on the left (with right-pointing triangle tail)
 * and the Campus Advisor Mascot with floating bubbles on the right,
 * matching Reference Images 2 and 3 (`uploaded_media_2` & `uploaded_media_3`).
 */
@Composable
private fun RecommendationCalloutWithMascotRow(
    text: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left: Outlined rectangular box with right-pointing triangle tail
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .border(1.5.dp, InkBlack, RectangleShape)
                    .background(CalloutBubbleBg)
                    .padding(horizontal = 14.dp, vertical = 18.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = text,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Medium,
                    color = InkBlack,
                    textAlign = TextAlign.Center
                )
            }
            Canvas(modifier = Modifier.size(width = 12.dp, height = 22.dp)) {
                val path = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(size.width, size.height / 2f)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(path, color = PureWhite, style = Fill)
                drawLine(
                    color = InkBlack,
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height / 2f),
                    strokeWidth = 3.2f
                )
                drawLine(
                    color = InkBlack,
                    start = Offset(size.width, size.height / 2f),
                    end = Offset(0f, size.height),
                    strokeWidth = 3.2f
                )
            }
        }

        Spacer(modifier = Modifier.width(6.dp))

        // Right: Hand-drawn Campus Advisor Mascot with 3 floating bubbles
        CampusGuideRecommendationScene(
            modifier = Modifier.size(width = 148.dp, height = 165.dp)
        )
    }
}

/**
 * Clean square search box for Country / County / University steps.
 */
@Composable
private fun SquareSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    fieldLabel: String = placeholder
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .border(1.5.dp, InkBlack, RectangleShape)
            .background(PureWhite)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.Search,
            contentDescription = null,
            tint = InkBlack,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = fieldLabel,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = CardSubtitleInk
            )
            Box(modifier = Modifier.fillMaxWidth()) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        fontSize = 15.5.sp,
                        color = Color(0xFF475569)
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    textStyle = TextStyle(
                        fontSize = 16.sp,
                        color = InkBlack,
                        fontWeight = FontWeight.Normal
                    ),
                    cursorBrush = SolidColor(BrandPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = fieldLabel }
                )
            }
        }
        if (value.isNotEmpty()) {
            IconButton(
                onClick = { onValueChange("") },
                modifier = Modifier.accessibleTouchTarget()
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Clear search",
                    tint = InkBlack,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

// ============================================================================
// STEP A: Language Selection (English & Kiswahili)
// ============================================================================
@Composable
private fun LanguageSelectionStep(
    strings: OnboardingSurveyStrings,
    selectedLanguageCode: String,
    onSelectLanguage: (String) -> Unit,
    onContinue: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        SurveyTopBar(showBack = false)

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            QuestionHeaderWithMascot(prompt = strings.selectLanguageTitle)

            Text(
                text = strings.selectLanguageSubtitle,
                fontSize = 15.5.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Medium,
                color = OnPurpleSubtitle
            )

            Spacer(modifier = Modifier.height(4.dp))

            SquareSurveyOptionCard(
                text = "English",
                subtitle = "Default international campus language",
                selected = selectedLanguageCode == "en",
                onClick = { onSelectLanguage("en") },
                leadingBadge = { CountryFlagVectorBadge(countryCode = "GB") }
            )

            SquareSurveyOptionCard(
                text = "Kiswahili",
                subtitle = "Lugha ya Afrika Mashariki na vyuo vikuu",
                selected = selectedLanguageCode == "sw",
                onClick = { onSelectLanguage("sw") },
                leadingBadge = { CountryFlagVectorBadge(countryCode = "KE") }
            )
        }

        StickyContinueFooter(
            label = strings.continueBtn,
            enabled = true,
            onClick = onContinue
        )
    }
}

// ============================================================================
// STEP B: Global Country Selection
// ============================================================================
@Composable
private fun CountrySelectionStep(
    strings: OnboardingSurveyStrings,
    countries: List<CountryDirectoryEntry>,
    selectedCountryCode: String,
    onSelectCountry: (CountryDirectoryEntry) -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(countries, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) countries
        else countries.filter {
            it.name.lowercase().contains(q) ||
                it.code.lowercase().contains(q) ||
                it.currencyCode.lowercase().contains(q)
        }
    }
    val featured = remember(filtered) { filtered.filter { it.isFeatured } }
    val others = remember(filtered) { filtered.filterNot { it.isFeatured } }

    Column(modifier = Modifier.fillMaxSize()) {
        SurveyTopBar(showBack = true, onBack = onBack)

        QuestionHeaderWithMascot(prompt = strings.selectCountryTitle)

        Text(
            text = strings.selectCountrySubtitle,
            fontSize = 15.sp,
            lineHeight = 21.sp,
            fontWeight = FontWeight.Medium,
            color = OnPurpleSubtitle,
            modifier = Modifier.padding(horizontal = 20.dp)
        )

        Spacer(modifier = Modifier.height(10.dp))

        SquareSearchField(
            value = query,
            onValueChange = { query = it },
            placeholder = strings.searchCountryPlaceholder,
            modifier = Modifier.padding(horizontal = 20.dp)
        )

        Spacer(modifier = Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (featured.isNotEmpty()) {
                item {
                    Text(
                        text = strings.featuredCountriesHeader,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = InkBlack,
                        letterSpacing = 0.6.sp,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
                items(featured, key = { "feat_${it.code}" }) { entry ->
                    SquareSurveyOptionCard(
                        text = entry.name,
                        subtitle = "Currency: ${entry.currencyCode}",
                        selected = entry.code == selectedCountryCode,
                        onClick = { onSelectCountry(entry) },
                        leadingBadge = { CountryFlagVectorBadge(countryCode = entry.code) }
                    )
                }
            }

            if (others.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = strings.allCountriesHeader,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = InkBlack,
                        letterSpacing = 0.6.sp,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
                items(others, key = { "all_${it.code}" }) { entry ->
                    SquareSurveyOptionCard(
                        text = entry.name,
                        subtitle = "Currency: ${entry.currencyCode}",
                        selected = entry.code == selectedCountryCode,
                        onClick = { onSelectCountry(entry) },
                        leadingBadge = { CountryFlagVectorBadge(countryCode = entry.code) }
                    )
                }
            }
        }

        StickyContinueFooter(
            label = strings.continueBtn,
            enabled = selectedCountryCode.isNotBlank(),
            onClick = onContinue
        )
    }
}

// ============================================================================
// STEP C: County / State / Province Selection (47 Kenyan Counties, 50 US States, etc.)
// ============================================================================
@Composable
private fun RegionSelectionStep(
    strings: OnboardingSurveyStrings,
    regionLabel: String,
    countryName: String,
    regions: List<String>,
    selectedRegion: String,
    onSelectRegion: (String) -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(regions, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) regions else regions.filter { it.lowercase().contains(q) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SurveyTopBar(showBack = true, onBack = onBack)

        QuestionHeaderWithMascot(
            prompt = String.format(strings.selectRegionTitleFormat, regionLabel.lowercase())
        )

        Text(
            text = "$countryName — ${strings.selectRegionSubtitleFormat}",
            fontSize = 15.sp,
            lineHeight = 21.sp,
            fontWeight = FontWeight.Medium,
            color = OnPurpleSubtitle,
            modifier = Modifier.padding(horizontal = 20.dp)
        )

        Spacer(modifier = Modifier.height(10.dp))

        SquareSearchField(
            value = query,
            onValueChange = { query = it },
            placeholder = String.format(strings.searchRegionPlaceholderFormat, regionLabel.lowercase()),
            modifier = Modifier.padding(horizontal = 20.dp)
        )

        Spacer(modifier = Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(filtered, key = { it }) { reg ->
                SquareSurveyOptionCard(
                    text = reg,
                    selected = reg.equals(selectedRegion, ignoreCase = true),
                    onClick = { onSelectRegion(reg) }
                )
            }
        }

        StickyContinueFooter(
            label = strings.continueBtn,
            enabled = selectedRegion.isNotBlank(),
            onClick = onContinue
        )
    }
}

// ============================================================================
// STEP D: University Selection (Featured + Full Directory + Self-Service Custom Input)
// ============================================================================
@Composable
private fun UniversitySelectionStep(
    strings: OnboardingSurveyStrings,
    countryName: String,
    regionName: String,
    universities: List<UniversityDirectoryEntry>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    selectedUniversityName: String,
    isCustomUniversity: Boolean,
    isVerifiedStudentEmail: Boolean,
    onSelectUniversity: (UniversityDirectoryEntry) -> Unit,
    onSelectCustomUniversity: (String) -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit
) {
    var showCustomDialog by remember { mutableStateOf(false) }
    var customInputText by remember { mutableStateOf(if (isCustomUniversity) selectedUniversityName else "") }

    val featuredUnis = remember(universities) { universities.filter { it.featuredOrder > 0 } }
    val otherUnis = remember(universities) { universities.filter { it.featuredOrder == 0 } }
    val locationContext = if (regionName.isNotBlank()) "$regionName, $countryName" else countryName

    Column(modifier = Modifier.fillMaxSize()) {
        SurveyTopBar(showBack = true, onBack = onBack)

        QuestionHeaderWithMascot(prompt = strings.selectUniversityTitle)

        Text(
            text = String.format(strings.selectUniversitySubtitleFormat, locationContext),
            fontSize = 15.sp,
            lineHeight = 21.sp,
            fontWeight = FontWeight.Medium,
            color = OnPurpleSubtitle,
            modifier = Modifier.padding(horizontal = 20.dp)
        )

        if (isVerifiedStudentEmail) {
            Row(
                modifier = Modifier
                    .padding(horizontal = 20.dp, vertical = 6.dp)
                    .background(VerifiedGreenBg, RoundedCornerShape(4.dp))
                    .border(1.dp, VerifiedGreenText.copy(alpha = 0.35f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = VerifiedGreenText,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "${strings.verifiedEmailBadge}: $selectedUniversityName",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = VerifiedGreenText
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        SquareSearchField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = strings.searchUniversityPlaceholder,
            modifier = Modifier.padding(horizontal = 20.dp)
        )

        Spacer(modifier = Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "self_service_custom_uni") {
                val customLabel = if (isCustomUniversity && selectedUniversityName.isNotBlank()) {
                    "$selectedUniversityName (Custom)"
                } else {
                    strings.unlistedUniversityOption
                }
                SquareSurveyOptionCard(
                    text = customLabel,
                    selected = isCustomUniversity,
                    onClick = { showCustomDialog = true },
                    trailingBadge = {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            tint = BrandPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                )
            }

            if (featuredUnis.isNotEmpty()) {
                item(key = "header_featured_unis") {
                    Text(
                        text = strings.featuredCampusesHeader,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = InkBlack,
                        letterSpacing = 0.6.sp,
                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                    )
                }
                items(featuredUnis, key = { "feat_uni_${it.name}_${it.domain}" }) { uni ->
                    val sub = buildString {
                        if (uni.region.isNotBlank()) append(uni.region)
                        if (uni.domain.isNotBlank()) {
                            if (isNotEmpty()) append(" • ")
                            append(uni.domain)
                        }
                    }
                    SquareSurveyOptionCard(
                        text = uni.name,
                        subtitle = sub.ifBlank { null },
                        selected = !isCustomUniversity && uni.name == selectedUniversityName,
                        onClick = { onSelectUniversity(uni) }
                    )
                }
            }

            if (otherUnis.isNotEmpty()) {
                item(key = "header_other_unis") {
                    Text(
                        text = strings.allCampusesHeader,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = InkBlack,
                        letterSpacing = 0.6.sp,
                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                    )
                }
                items(otherUnis, key = { "other_uni_${it.name}_${it.domain}" }) { uni ->
                    val sub = buildString {
                        if (uni.region.isNotBlank()) append(uni.region)
                        if (uni.domain.isNotBlank()) {
                            if (isNotEmpty()) append(" • ")
                            append(uni.domain)
                        }
                    }
                    SquareSurveyOptionCard(
                        text = uni.name,
                        subtitle = sub.ifBlank { null },
                        selected = !isCustomUniversity && uni.name == selectedUniversityName,
                        onClick = { onSelectUniversity(uni) }
                    )
                }
            }
        }

        StickyContinueFooter(
            label = strings.continueBtn,
            enabled = selectedUniversityName.isNotBlank(),
            onClick = onContinue
        )
    }

    if (showCustomDialog) {
        Dialog(onDismissRequest = { showCustomDialog = false }) {
            Surface(
                shape = RectangleShape,
                color = PureWhite,
                modifier = Modifier
                    .fillMaxWidth()
                    .accessiblePane("Add unlisted university")
                    .border(2.dp, InkBlack, RectangleShape)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = strings.customUniversityDialogTitle,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = InkBlack,
                            modifier = Modifier
                                .weight(1f)
                                .accessibleHeading()
                        )
                        IconButton(
                            onClick = { showCustomDialog = false },
                            modifier = Modifier.accessibleTouchTarget()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close dialog",
                                tint = InkBlack
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    SquareSearchField(
                        value = customInputText,
                        onValueChange = { customInputText = it },
                        placeholder = strings.customUniversityInputPlaceholder,
                        fieldLabel = "University name"
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    Button(
                        onClick = {
                            val clean = customInputText.trim()
                            if (clean.isNotEmpty()) {
                                onSelectCustomUniversity(clean)
                                showCustomDialog = false
                            }
                        },
                        enabled = customInputText.trim().isNotEmpty(),
                        shape = CircleShape,
                        border = BorderStroke(1.5.dp, InkBlack),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = com.campus.network.core.ui.components.HomescreenInk,
                            disabledContainerColor = Color(0xFFE2E8F0),
                            disabledContentColor = Color(0xFF475569)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Text(
                            text = strings.customUniversityConfirmBtn,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

// ============================================================================
// STEP E: Welcome to Campus Network (Exact Replica of Reference Image 1)
// ============================================================================
@Composable
private fun WelcomeSurveyStep(
    strings: OnboardingSurveyStrings,
    universityName: String,
    onContinue: () -> Unit,
    onSkip: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.weight(0.9f))

        CampusGuideNotepadIllustration(
            modifier = Modifier.size(width = 200.dp, height = 220.dp)
        )

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = strings.welcomeTitle,
            fontSize = 24.sp,
            lineHeight = 31.sp,
            fontWeight = FontWeight.Bold,
            color = InkBlack,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp)
        )

        if (universityName.isNotBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = CircleShape,
                color = PureWhite,
                border = BorderStroke(1.dp, InkBlack.copy(alpha = 0.12f)),
                modifier = Modifier.padding(horizontal = 24.dp)
            ) {
                Text(
                    text = universityName,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = InkBlack,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = strings.welcomeBody,
            fontSize = 16.5.sp,
            lineHeight = 25.sp,
            fontWeight = FontWeight.Medium,
            color = InkBlack,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 28.dp)
        )

        Spacer(modifier = Modifier.weight(1.1f))

        DualActionFooter(
            continueLabel = strings.continueBtn,
            skipLabel = strings.skipBtn,
            onContinue = onContinue,
            onSkip = onSkip
        )
    }
}

// ============================================================================
// STEP F: Survey 1 / 4 — Faculty & Year of Study
// ============================================================================
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SurveyAcademicStep(
    strings: OnboardingSurveyStrings,
    languageCode: String,
    selectedFaculty: String,
    selectedYear: String,
    onSelectFaculty: (String) -> Unit,
    onSelectYear: (String) -> Unit,
    onBack: () -> Unit,
    onSkip: () -> Unit,
    onContinue: () -> Unit
) {
    val scrollState = rememberScrollState()
    Column(modifier = Modifier.fillMaxSize()) {
        SurveyTopBar(
            showBack = true,
            stepText = "1 / 4",
            skipLabel = strings.skipTop,
            onBack = onBack,
            onSkip = onSkip
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(scrollState)
                .padding(bottom = 16.dp)
        ) {
            QuestionHeaderWithMascot(prompt = strings.q1Prompt)

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = strings.q1YearSectionLabel,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = InkBlack,
                letterSpacing = 0.6.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
            )

            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OnboardingSurveyCatalog.yearsOfStudy.forEach { option ->
                    val isSelected = selectedYear == option.id
                    Box(
                        modifier = Modifier
                            .accessibleTouchTarget(minHeight = 48.dp)
                            .accessibleFocusIndicator(shape = RectangleShape)
                            .border(
                                width = if (isSelected) 2.5.dp else 1.dp,
                                color = if (isSelected) InkBlack else UnselectedBorder,
                                shape = RectangleShape
                            )
                            .background(if (isSelected) BrandSelectedBg else PureWhite)
                            .clickable(role = Role.RadioButton) { onSelectYear(option.id) }
                            .semantics(mergeDescendants = true) { selected = isSelected }
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = option.label(languageCode),
                            fontSize = 15.5.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = InkBlack
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = strings.q1FacultySectionLabel,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = InkBlack,
                letterSpacing = 0.6.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OnboardingSurveyCatalog.faculties.forEach { faculty ->
                    SquareSurveyOptionCard(
                        text = faculty.label(languageCode),
                        selected = selectedFaculty == faculty.id,
                        onClick = { onSelectFaculty(faculty.id) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            RecommendationCalloutWithMascotRow(text = strings.q1CalloutBubble)
        }

        StickyContinueFooter(
            label = strings.continueBtn,
            enabled = selectedFaculty.isNotBlank() && selectedYear.isNotBlank(),
            onClick = onContinue
        )
    }
}

// ============================================================================
// STEP G: Survey 2 / 4 — Primary Intent (Exact Replica of Reference Images 2 & 3)
// ============================================================================
@Composable
private fun SurveyIntentStep(
    strings: OnboardingSurveyStrings,
    languageCode: String,
    selectedIntents: List<String>,
    onToggleIntent: (String) -> Unit,
    onBack: () -> Unit,
    onSkip: () -> Unit,
    onContinue: () -> Unit
) {
    val scrollState = rememberScrollState()
    Column(modifier = Modifier.fillMaxSize()) {
        SurveyTopBar(
            showBack = true,
            stepText = "2 / 4",
            skipLabel = strings.skipTop,
            onBack = onBack,
            onSkip = onSkip
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(scrollState)
                .padding(bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            QuestionHeaderWithMascot(prompt = strings.q2Prompt)

            Spacer(modifier = Modifier.height(8.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OnboardingSurveyCatalog.intents.forEach { option ->
                    val isSelected = option.id in selectedIntents
                    SquareSurveyOptionCard(
                        text = option.label(languageCode),
                        selected = isSelected,
                        onClick = { onToggleIntent(option.id) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            RecommendationCalloutWithMascotRow(text = strings.q2CalloutBubble)
        }

        StickyContinueFooter(
            label = strings.continueBtn,
            enabled = selectedIntents.isNotEmpty(),
            onClick = onContinue
        )
    }
}

// ============================================================================
// STEP H: Survey 3 / 4 — Category Interests (Exact Replica of Reference Image 4)
// ============================================================================
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SurveyCategoriesStep(
    strings: OnboardingSurveyStrings,
    languageCode: String,
    selectedCategories: List<String>,
    onToggleCategory: (String) -> Unit,
    onBack: () -> Unit,
    onSkip: () -> Unit,
    onContinue: () -> Unit
) {
    val scrollState = rememberScrollState()
    Column(modifier = Modifier.fillMaxSize()) {
        SurveyTopBar(
            showBack = true,
            stepText = "3 / 4",
            skipLabel = strings.skipTop,
            onBack = onBack,
            onSkip = onSkip
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(scrollState)
                .padding(bottom = 20.dp)
        ) {
            QuestionHeaderWithMascot(prompt = strings.q3Prompt)

            Spacer(modifier = Modifier.height(12.dp))

            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                OnboardingSurveyCatalog.categories.forEach { cat ->
                    val isSelected = cat.id in selectedCategories
                    Box(
                        modifier = Modifier
                            .accessibleTouchTarget(minHeight = 48.dp)
                            .accessibleFocusIndicator(shape = RectangleShape)
                            .border(
                                width = if (isSelected) 2.5.dp else 1.dp,
                                color = if (isSelected) InkBlack else UnselectedBorder,
                                shape = RectangleShape
                            )
                            .background(if (isSelected) BrandSelectedBg else PureWhite)
                            .clickable(role = Role.Checkbox) { onToggleCategory(cat.id) }
                            .semantics(mergeDescendants = true) { selected = isSelected }
                            .padding(horizontal = 20.dp, vertical = 15.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = cat.label(languageCode),
                            fontSize = 16.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = InkBlack,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        StickyContinueFooter(
            label = strings.continueBtn,
            enabled = selectedCategories.isNotEmpty(),
            onClick = onContinue
        )
    }
}

// ============================================================================
// STEP I: Survey 4 / 4 — Marketplace Priorities (Exact Replica of Reference Image 5)
// ============================================================================
@Composable
private fun SurveyPrioritiesStep(
    strings: OnboardingSurveyStrings,
    languageCode: String,
    selectedPriorities: List<String>,
    onTogglePriority: (String) -> Unit,
    onBack: () -> Unit,
    onSkip: () -> Unit,
    onContinue: () -> Unit
) {
    val scrollState = rememberScrollState()
    Column(modifier = Modifier.fillMaxSize()) {
        SurveyTopBar(
            showBack = true,
            stepText = "4 / 4",
            skipLabel = strings.skipTop,
            onBack = onBack,
            onSkip = onSkip
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(scrollState)
                .padding(bottom = 20.dp)
        ) {
            QuestionHeaderWithMascot(prompt = strings.q4Prompt)

            Spacer(modifier = Modifier.height(10.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OnboardingSurveyCatalog.priorities.forEach { priority ->
                    val isSelected = priority.id in selectedPriorities
                    SquareSurveyOptionCard(
                        text = priority.label(languageCode),
                        selected = isSelected,
                        onClick = { onTogglePriority(priority.id) }
                    )
                }
            }
        }

        StickyContinueFooter(
            label = strings.continueBtn,
            enabled = selectedPriorities.isNotEmpty(),
            onClick = onContinue
        )
    }
}

// ============================================================================
// STEP J: Push Notifications Opt-In (Exact Replica of Reference Image 6)
// ============================================================================
@Composable
private fun PushOptInStep(
    strings: OnboardingSurveyStrings,
    onBack: () -> Unit,
    onContinue: () -> Unit,
    onSkip: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SurveyTopBar(showBack = true, onBack = onBack)

        QuestionHeaderWithMascot(prompt = strings.pushPrompt)

        Spacer(modifier = Modifier.weight(0.6f))

        CampusPushNotificationScene(
            modifier = Modifier.size(width = 270.dp, height = 220.dp)
        )

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = strings.pushBody,
            fontSize = 16.5.sp,
            lineHeight = 25.sp,
            fontWeight = FontWeight.Medium,
            color = InkBlack,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp)
        )

        Spacer(modifier = Modifier.weight(1f))

        DualActionFooter(
            continueLabel = strings.continueBtn,
            skipLabel = strings.skipBtn,
            onContinue = onContinue,
            onSkip = onSkip
        )
    }
}

// ============================================================================
// STEP K: Personalized News & Recommendations Consent (Exact Replica of Reference Image 7)
// ============================================================================
@Composable
private fun PersonalizedNewsConsentStep(
    strings: OnboardingSurveyStrings,
    isSaving: Boolean,
    saveError: String?,
    onBack: () -> Unit,
    onContinue: () -> Unit,
    onDecline: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SurveyTopBar(showBack = true, onBack = onBack)

        Spacer(modifier = Modifier.weight(0.7f))

        CampusPersonalizedNewsScene(
            modifier = Modifier.size(width = 265.dp, height = 225.dp)
        )

        Spacer(modifier = Modifier.height(28.dp))

        Text(
            text = strings.personalizedTitle,
            fontSize = 23.sp,
            lineHeight = 30.sp,
            fontWeight = FontWeight.Bold,
            color = InkBlack,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 32.dp)
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = strings.personalizedBody,
            fontSize = 16.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight.Medium,
            color = InkBlack,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp)
        )

        if (!saveError.isNullOrBlank()) {
            Surface(
                color = Color(0xFFFEF2F2),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, Color(0xFFDC2626)),
                modifier = Modifier
                    .padding(horizontal = 24.dp, vertical = 12.dp)
                    .accessibleLiveRegion(assertive = true)
            ) {
                Text(
                    text = "Could not save your survey: $saveError. Select Continue to retry.",
                    color = Color(0xFF991B1B),
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }

        Spacer(modifier = Modifier.weight(1.2f))

        DualActionFooter(
            continueLabel = strings.continueBtn,
            skipLabel = strings.declinePersonalizedBtn,
            onContinue = onContinue,
            onSkip = onDecline,
            enabled = !isSaving
        )
    }
}
