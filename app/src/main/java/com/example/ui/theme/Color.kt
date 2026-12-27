package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// =============================================================================
// LOGO-DRIVEN ACCENT TOKENS
// Swap these hex values anytime to re-skin the entire Kryptic Dysmantle palette.
// Primary (#FDA811) was sampled directly from the center of the provided logo.
// =============================================================================
val BrandPrimaryAccent = Color(0xFFFDA811)      // Vivid Amber-Gold sigil core
val BrandPrimaryContainer = Color(0xFF472C00)   // Deep roasted amber container
val BrandOnPrimary = Color(0xFF221400)          // High-contrast espresso on amber
val BrandOnPrimaryContainer = Color(0xFFFFDDA0) // Soft sunlit gold text

val BrandSecondaryAccent = Color(0xFFE39E47)    // Warm copper/ochre from diagonal shadows
val BrandSecondaryContainer = Color(0xFF392710) // Dark bronze container
val BrandOnSecondary = Color(0xFF281904)
val BrandOnSecondaryContainer = Color(0xFFF7DAB0)

val BrandTertiaryAccent = Color(0xFF56D4C2)     // Forensic teal for "Verified Clean" status
val BrandTertiaryContainer = Color(0xFF0D3D37)
val BrandOnTertiary = Color(0xFF002B26)
val BrandOnTertiaryContainer = Color(0xFFADF5EA)

// Semantic threat/warning highlights for AIGC / C2PA / Kling provenance tags
val BrandAlertRed = Color(0xFFFF6B57)
val BrandAlertRedContainer = Color(0xFF4A1812)
val BrandOnAlertRed = Color(0xFF3B0905)
val BrandOnAlertRedContainer = Color(0xFFFFDAD4)

// Deep Obsidian Surfaces (derived from the pure black logo canvas)
val ObsidianBackground = Color(0xFF080809)
val ObsidianSurface = Color(0xFF0C0C0E)
val ObsidianContainerLowest = Color(0xFF050506)
val ObsidianContainerLow = Color(0xFF121216)
val ObsidianContainer = Color(0xFF18181D)
val ObsidianContainerHigh = Color(0xFF212128)
val ObsidianContainerHighest = Color(0xFF2B2B34)

val ObsidianOnSurface = Color(0xFFF5F1EB)
val ObsidianOnSurfaceVariant = Color(0xFFBDB5A8)
val ObsidianOutline = Color(0xFF575046)
val ObsidianOutlineVariant = Color(0xFF2E2A24)

// Pure black token strictly for framing the logo canvas seamlessly
val LogoCanvasBlack = Color(0xFF000000)

// Optional light tokens for theme completeness (app defaults to Dark)
val LightBackground = Color(0xFFFFFBF6)
val LightSurface = Color(0xFFFFF8EE)
val LightOnSurface = Color(0xFF1E1A14)
val LightOnSurfaceVariant = Color(0xFF544B3E)
val LightOutline = Color(0xFF837868)
val LightOutlineVariant = Color(0xFFD7CCC0)
