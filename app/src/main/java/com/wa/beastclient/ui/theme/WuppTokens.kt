package com.wa.beastclient.ui.theme

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Wupp's text size scale. Use these instead of picking sizes by hand so screens
 * share the same steps and headings stand apart from body text.
 */
object WuppTextSize {
    /** Badges, tiny counters. */
    val Micro = 10.sp
    /** Timestamps, helper text under rows. */
    val Caption = 11.sp
    /** Section labels, chips, secondary row text. */
    val Label = 12.sp
    /** Subtitles and dense list text. */
    val BodySmall = 13.sp
    /** Default body and row titles. */
    val Body = 14.sp
    /** Emphasised body, message text. */
    val BodyLarge = 15.sp
    /** Card and sheet titles. */
    val Title = 16.sp
    /** Top bar and dialog titles. */
    val TitleLarge = 18.sp
    /** Screen headers. */
    val Headline = 20.sp
    /** Big headers, onboarding. */
    val HeadlineLarge = 24.sp
    /** Hero numbers and names. */
    val Display = 28.sp
    /** Largest hero text. */
    val DisplayLarge = 32.sp
}

/**
 * Wupp's corner radius scale. Small parts get small radii and big surfaces get
 * big ones, instead of every container sharing one rounded rectangle.
 */
object WuppRadius {
    /** Tiny tags and progress tracks. */
    val XSmall = 4.dp
    /** Thumbnails, small chips. */
    val Small = 8.dp
    /** Buttons, inputs, list tiles. */
    val Medium = 12.dp
    /** Cards and grouped settings. */
    val Large = 16.dp
    /** Floating panels and pills. */
    val XLarge = 20.dp
    /** Large cards and media previews. */
    val XXLarge = 24.dp
    /** Bottom sheets and dialogs. */
    val Sheet = 28.dp
}

/**
 * Wupp's spacing scale. Screens pick from these steps instead of choosing a number by hand:
 * the UI currently carries 146 distinct dp values, most of them a pixel or two apart, which is
 * why padding changes from screen to screen and why rows of the same kind do not line up.
 */
object WuppSpacing {
    /** Between a label and its value, or inside a chip. */
    val Hairline = 2.dp
    /** Icon to its label, inside one row. */
    val XSmall = 4.dp
    /** Items in a tight group: chips, reaction emoji, button pairs. */
    val Small = 8.dp
    /** Inside a card or a row. */
    val Medium = 12.dp
    /** The default: row padding and the edge of every screen. */
    val Large = 16.dp
    /** Between a card and the screen edge when a card is floating. */
    val XLarge = 20.dp
    /** Between groups of cards. */
    val XXLarge = 24.dp
    /** Before a new section. */
    val Section = 32.dp

    /** The one screen-edge padding. Everything full-width uses this. */
    val ScreenEdge = Large
}

/**
 * Icon sizes. Three steps, matching the text scale: an icon beside body text is [Default], a
 * leading icon in a row is [Medium], and a trailing chevron or inline glyph is [Small].
 */
object WuppIconSize {
    /** Inline glyphs, trailing chevrons. */
    val Small = 16.dp
    /** Leading icons in list rows. */
    val Medium = 20.dp
    /** Default icon in a bar, button or composer. */
    val Default = 24.dp
    /** The one large icon on an empty state or a hero action. */
    val Large = 32.dp
}
