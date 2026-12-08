package com.campus.network

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.espresso.accessibility.AccessibilityChecks
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.campus.network.core.ui.components.CampusOfflineTopBanner
import com.campus.network.core.ui.components.CampusSuccessSnackBanner
import com.campus.network.core.ui.components.ScreenNavIndicatorDots
import com.campus.network.core.ui.theme.CampusNetworkTheme
import org.junit.Assert.assertEquals
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented UI and accessibility regression tests covering shared components,
 * semantic roles, selection states, and >= 48dp minimum touch targets.
 */
@RunWith(AndroidJUnit4::class)
class ComposeAccessibilityChecksTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    companion object {
        @BeforeClass
        @JvmStatic
        fun enableAccessibilityChecks() {
            AccessibilityChecks.enable().setRunChecksFromRootView(true)
        }
    }

    @Test
    fun successSnackBannerExposesSemanticLabelAnd48dpDismissTarget() {
        var dismissed = false
        composeTestRule.setContent {
            CampusNetworkTheme {
                CampusSuccessSnackBanner(
                    message = "Profile saved",
                    onDismiss = { dismissed = true }
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("Success: Profile saved").assertIsDisplayed()
        val dismissButton = composeTestRule.onNodeWithContentDescription("Dismiss notification")
        dismissButton.assertWidthIsAtLeast(48.dp)
        dismissButton.assertHeightIsAtLeast(48.dp)
        dismissButton.performClick()
        assertEquals(true, dismissed)
    }

    @Test
    fun offlineTopBannerExposesRetryActionWith48dpTarget() {
        var retried = false
        composeTestRule.setContent {
            CampusNetworkTheme {
                CampusOfflineTopBanner(
                    isOnline = false,
                    onRetryClick = { retried = true }
                )
            }
        }

        composeTestRule.onNodeWithText("Oops, something went wrong").assertIsDisplayed()
        val retryNode = composeTestRule.onNodeWithContentDescription("Retry network connection")
        retryNode.assertIsDisplayed()
        retryNode.assertWidthIsAtLeast(48.dp)
        retryNode.assertHeightIsAtLeast(48.dp)
        retryNode.performClick()
        assertEquals(true, retried)
    }

    @Test
    fun screenNavIndicatorDotsExposeTabRolesSelectionAnd48dpTargets() {
        var selected = -1
        composeTestRule.setContent {
            CampusNetworkTheme {
                ScreenNavIndicatorDots(
                    selectedPage = 2,
                    onSelectPage = { selected = it }
                )
            }
        }

        val currentTab = composeTestRule.onNodeWithContentDescription("Map tab, 3 of 5")
        currentTab.assertIsSelected()
        currentTab.assertWidthIsAtLeast(48.dp)
        currentTab.assertHeightIsAtLeast(48.dp)

        val messagesTab = composeTestRule.onNodeWithContentDescription("Messages tab, 4 of 5")
        messagesTab.performClick()
        assertEquals(3, selected)
    }
}
