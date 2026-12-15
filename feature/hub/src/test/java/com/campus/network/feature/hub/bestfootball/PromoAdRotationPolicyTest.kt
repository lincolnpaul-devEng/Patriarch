package com.campus.network.feature.hub.bestfootball

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PromoAdRotationPolicyTest {

    @Test
    fun nextSlideIndex_wrapsAroundCleanly() {
        assertEquals(1, PromoAdRotationPolicy.nextSlideIndex(0, 4))
        assertEquals(2, PromoAdRotationPolicy.nextSlideIndex(1, 4))
        assertEquals(3, PromoAdRotationPolicy.nextSlideIndex(2, 4))
        assertEquals(0, PromoAdRotationPolicy.nextSlideIndex(3, 4))
    }

    @Test
    fun nextSlideIndex_handlesSingleOrEmptySafely() {
        assertEquals(0, PromoAdRotationPolicy.nextSlideIndex(0, 0))
        assertEquals(0, PromoAdRotationPolicy.nextSlideIndex(0, 1))
        assertEquals(0, PromoAdRotationPolicy.nextSlideIndex(5, 1))
    }

    @Test
    fun shouldAutoAdvance_enforcesActivePageOverlayReducedMotionAndPressGuards() {
        assertTrue(
            PromoAdRotationPolicy.shouldAutoAdvance(
                isActivePage = true,
                isOverlayOpen = false,
                reducedMotion = false,
                isPressed = false,
                slideCount = 4
            )
        )
        assertFalse(
            PromoAdRotationPolicy.shouldAutoAdvance(
                isActivePage = false,
                isOverlayOpen = false,
                reducedMotion = false,
                isPressed = false,
                slideCount = 4
            )
        )
        assertFalse(
            PromoAdRotationPolicy.shouldAutoAdvance(
                isActivePage = true,
                isOverlayOpen = true,
                reducedMotion = false,
                isPressed = false,
                slideCount = 4
            )
        )
        assertFalse(
            PromoAdRotationPolicy.shouldAutoAdvance(
                isActivePage = true,
                isOverlayOpen = false,
                reducedMotion = true,
                isPressed = false,
                slideCount = 4
            )
        )
        assertFalse(
            PromoAdRotationPolicy.shouldAutoAdvance(
                isActivePage = true,
                isOverlayOpen = false,
                reducedMotion = false,
                isPressed = true,
                slideCount = 4
            )
        )
        assertFalse(
            PromoAdRotationPolicy.shouldAutoAdvance(
                isActivePage = true,
                isOverlayOpen = false,
                reducedMotion = false,
                isPressed = false,
                slideCount = 1
            )
        )
    }

    @Test
    fun defaultSlides_startWithBuyOrSellAndHaveValidEditorialCopy() {
        assertEquals(HomePromoAdSlide.BuyOrSellPrimary, DefaultHomePromoAdSlides.first())
        val editorialSlides = DefaultHomePromoAdSlides.filterIsInstance<HomePromoAdSlide.EditorialInfoAd>()
        assertTrue(editorialSlides.isNotEmpty())
        editorialSlides.forEach { slide ->
            assertTrue(slide.title.isNotBlank())
            assertTrue(slide.subtitle.isNotBlank())
            assertTrue(slide.ctaLabel.isNotBlank())
            assertTrue(slide.gradientColors.size >= 2)
        }
    }
}
