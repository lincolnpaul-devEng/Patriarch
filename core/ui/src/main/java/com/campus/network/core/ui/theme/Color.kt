package com.campus.network.core.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Patriarch Design System - Color Palette
 * Derived directly from Auth, Splash, and Onboarding screens.
 * Constant across the entire application.
 */

// Signature Patriarch Blues
val BrandBluePrimary = Color(0xFF014784)    // Splash background, Onboarding gradient top, Primary Brand
val BrandBlueMid = Color(0xFF2561A1)        // Onboarding gradient mid, Accent Blue
val BrandBlueAuth = Color(0xFF164783)       // Auth background
val BrandBlueAction = Color(0xFF2658B7)     // Onboarding Next button, interactive CTA
val BrandBlueInteractive = Color(0xFF0369A1)// High-contrast link & active badge blue (>= 5.9:1 on white)
val BrandBlueLight = Color(0xFFE0EDFA)      // Light active tab/pill highlight

// Patriarch Heritage Golds & Accents
val BrandGold = Color(0xFFEAB308)           // Decorative accent strip (never small text on light bg)
val BrandGoldDark = Color(0xFF92400E)         // Accessible amber-gold ink >= 5.7:1 on white
val BrandGoldSoft = Color(0xFFFEF08A)       // Soft yellow pill background ("See new people in 18 hours")
val BrandGoldText = Color(0xFF713F12)       // Dark amber-brown pill text (>= 8.5:1 on white / yellow)

// Verification & Success
val BrandGreen = Color(0xFF047857)          // Accessible emerald green (>= 5.4:1 with white text / on white)
val BrandGreenSoft = Color(0xFFF0FDF4)      // Soft green background

// Urgent / Alert
val AlertRed = Color(0xFFC81E1E)            // Accessible crimson alert (>= 4.8:1 on all light surfaces & with white text)
val AlertRedSoft = Color(0xFFFEE2E2)        // Soft red background

// Neutrals & Slate Hierarchy
val TextPrimary = Color(0xFF0B0612)         // Deep ink (High-contrast on purple & white surfaces)
val TextSecondary = Color(0xFF334155)       // Slate 700 (Readable secondary labels & subtitles)
val TextMuted = Color(0xFF475569)           // Slate 600 (Readable placeholders & captions)
val TextOnPurplePrimary = Color(0xFF0B0612) // High-contrast primary ink on HomescreenPurple
val TextOnPurpleSecondary = Color(0xFF1F1233) // High-contrast secondary ink on HomescreenPurple
val TextWhite = Color(0xFFFFFFFF)           // Pure white text on brand dark backgrounds

// Surfaces & Backgrounds
val SurfaceWhite = Color(0xFFFFFFFF)        // Card & screen white surface
val SurfaceSubtle = Color(0xFFF8FAFC)       // Slate 50 subtle background
val SurfaceElevated = Color(0xFFF1F5F9)     // Slate 100 pill & search surfaces
val SurfaceSheet = Color(0xF4F0F5FA)        // Onboarding Frosted Bottom Sheet background
val BorderSubtle = Color(0xFFCBD5E1)        // Decorative divider border
val BorderStrong = Color(0xFF64748B)        // Interactive control/input border (>= 4.7:1 on white)
val FocusRingLight = Color(0xFF014784)      // High-contrast keyboard focus ring on light surfaces
val FocusRingDark = Color(0xFFFDE047)       // High-contrast keyboard focus ring on dark surfaces

// Compatibility Aliases
val CampusPrimary = BrandBluePrimary
val CampusPrimaryDark = Color(0xFF0A335C)
val CampusSecondary = BrandBlueMid
val CampusAccentGold = BrandGold
val CampusAlertRed = AlertRed

val DarkBackground = Color(0xFFA969FE)
val DarkSurface = Color(0xFF111D30)
val DarkSurfaceElevated = Color(0xFF192B45)
val DarkTextPrimary = Color(0xFFF8FAFC)
val DarkTextSecondary = Color(0xFFCBD5E1)

val LightBackground = Color(0xFFA969FE)
val LightSurface = SurfaceWhite
val LightSurfaceElevated = SurfaceElevated
val LightTextPrimary = TextPrimary
val LightTextSecondary = TextSecondary
