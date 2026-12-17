package com.example.data.model

enum class ColourIllustrationKind {
    CLOUDS_SUNLIGHT,
    FOREST_LEAVES,
    SUNSET_HORIZON,
    OCEAN_WAVES,
    LAVENDER_PETALS,
    ZEN_MOUNTAINS,
    ROYAL_CROWN_ORB,
    PEACH_CITRUS,
    SAGE_BOTANICAL,
    ARCTIC_ICEBERG,
    EARTH_CANYON,
    ROSE_CRYSTAL,
    STUDY_CAP,
    ATOM_ORBIT,
    MIDNIGHT_MOON,
    MONOCHROME_ARCH,
    GOLDEN_RAYS,
    NEON_GRID
}

data class ColourCollection(
    val id: String,
    val name: String,
    val subtitle: String,
    val colors: List<Long>,
    val illustration: ColourIllustrationKind
)

object CuratedColourCollections {
    /**
     * Exactly 18 professionally curated high-contrast StarNote colour collections for StyleX Chromatic Studio.
     */
    val all18: List<ColourCollection> = listOf(
        ColourCollection(
            id = "study_pro",
            name = "Study Pro",
            subtitle = "Academic Special",
            colors = listOf(0xFFF472B6L, 0xFFFACC15L, 0xFF06B6D4L, 0xFF10B981L, 0xFF8B5CF6L),
            illustration = ColourIllustrationKind.STUDY_CAP
        ),
        ColourCollection(
            id = "dreamy_skies",
            name = "Dreamy Skies",
            subtitle = "Calm & Peaceful",
            colors = listOf(0xFFFFFFFFL, 0xFFFBCFE8L, 0xFFFB7185L, 0xFF60A5FAL, 0xFFFBBF24L),
            illustration = ColourIllustrationKind.CLOUDS_SUNLIGHT
        ),
        ColourCollection(
            id = "golden_hour",
            name = "Golden Hour",
            subtitle = "Bright & Warm",
            colors = listOf(0xFFEAB308L, 0xFFF97316L, 0xFF22C55EL, 0xFF818CF8L, 0xFFC084FCL),
            illustration = ColourIllustrationKind.GOLDEN_RAYS
        ),
        ColourCollection(
            id = "arctic_frost",
            name = "Arctic Frost",
            subtitle = "Cool & Clean",
            colors = listOf(0xFF93C5FDL, 0xFFDDD6FEL, 0xFFFEF08AL, 0xFFFED7AAL, 0xFF86EFACL),
            illustration = ColourIllustrationKind.ARCTIC_ICEBERG
        ),
        ColourCollection(
            id = "neon_pulse",
            name = "Neon Pulse",
            subtitle = "Vibrant & Futuristic",
            colors = listOf(0xFFFB7185L, 0xFF22D3EEL, 0xFFFACC15L, 0xFF1D4ED8L, 0xFFC084FCL),
            illustration = ColourIllustrationKind.NEON_GRID
        ),
        ColourCollection(
            id = "monochrome",
            name = "Monochrome",
            subtitle = "Timeless & Neutral",
            colors = listOf(0xFFFFFFFFL, 0xFFE2E8F0L, 0xFFFEF3C7L, 0xFF94A3B8L, 0xFF0F172AL),
            illustration = ColourIllustrationKind.MONOCHROME_ARCH
        ),
        ColourCollection(
            id = "ocean_breeze",
            name = "Ocean Breeze",
            subtitle = "Fresh & Clear",
            colors = listOf(0xFF7DD3FCL, 0xFF99F6E4L, 0xFFFBCFE8L, 0xFFFDE68AL, 0xFFFDBA74L),
            illustration = ColourIllustrationKind.OCEAN_WAVES
        ),
        ColourCollection(
            id = "lavender_haze",
            name = "Lavender Haze",
            subtitle = "Soft & Creative",
            colors = listOf(0xFFA78BFAL, 0xFFFDE047L, 0xFFA5F3FCL, 0xFFF3E8FFL, 0xFFFEF9C3L),
            illustration = ColourIllustrationKind.LAVENDER_PETALS
        ),
        ColourCollection(
            id = "peach_sorbet",
            name = "Peach Sorbet",
            subtitle = "Warm & Gentle",
            colors = listOf(0xFFFDBA74L, 0xFFFDE047L, 0xFF6EE7B7L, 0xFF7DD3FCL, 0xFFC4B5FDL),
            illustration = ColourIllustrationKind.PEACH_CITRUS
        ),
        ColourCollection(
            id = "sage_garden",
            name = "Sage Garden",
            subtitle = "Natural & Soft",
            colors = listOf(0xFF86EFACL, 0xFFFCE7F3L, 0xFFFEF08AL, 0xFFBBF7D0L, 0xFF4ADE80L),
            illustration = ColourIllustrationKind.SAGE_BOTANICAL
        ),
        ColourCollection(
            id = "earth_clay",
            name = "Earth & Clay",
            subtitle = "Warm & Grounded",
            colors = listOf(0xFFD6B49CL, 0xFFA8A29EL, 0xFF78716CL, 0xFF57534EL, 0xFFE7E5E4L),
            illustration = ColourIllustrationKind.EARTH_CANYON
        ),
        ColourCollection(
            id = "royal_elegance",
            name = "Royal Elegance",
            subtitle = "Bold & Premium",
            colors = listOf(0xFF312E81L, 0xFF60A5FAL, 0xFFFDE68AL, 0xFFFB923CL, 0xFFDC2626L),
            illustration = ColourIllustrationKind.ROYAL_CROWN_ORB
        ),
        ColourCollection(
            id = "scientific_focus",
            name = "Scientific Focus",
            subtitle = "Research Inspired",
            colors = listOf(0xFFEF4444L, 0xFF2563EBL, 0xFFFACC15L, 0xFFFFFFFFL, 0xFF0F172AL),
            illustration = ColourIllustrationKind.ATOM_ORBIT
        ),
        ColourCollection(
            id = "midnight_ink",
            name = "Midnight Ink",
            subtitle = "Deep & Focused",
            colors = listOf(0xFF0F172AL, 0xFFB91C1CL, 0xFF1D4ED8L, 0xFF15803DL, 0xFFD97706L),
            illustration = ColourIllustrationKind.MIDNIGHT_MOON
        ),
        ColourCollection(
            id = "forest_vibes",
            name = "Forest Vibes",
            subtitle = "Nature Inspired",
            colors = listOf(0xFF14532DL, 0xFF15803DL, 0xFF22C55EL, 0xFF86EFACL, 0xFFDCFCE7L),
            illustration = ColourIllustrationKind.FOREST_LEAVES
        ),
        ColourCollection(
            id = "sunset_glow",
            name = "Sunset Glow",
            subtitle = "Warm & Cozy",
            colors = listOf(0xFFDC2626L, 0xFFEA580CL, 0xFFF59E0BL, 0xFFFBBF24L, 0xFFFDA4AFL),
            illustration = ColourIllustrationKind.SUNSET_HORIZON
        ),
        ColourCollection(
            id = "minimal_zen",
            name = "Minimal Zen",
            subtitle = "Simple & Elegant",
            colors = listOf(0xFF1E293BL, 0xFF475569L, 0xFF94A3B8L, 0xFFCBD5E1L, 0xFFF8FAFFL),
            illustration = ColourIllustrationKind.ZEN_MOUNTAINS
        ),
        ColourCollection(
            id = "rose_quartz",
            name = "Rose Quartz",
            subtitle = "Soft & Elegant",
            colors = listOf(0xFF831843L, 0xFFDB2777L, 0xFFF472B6L, 0xFFFBCFE8L, 0xFFFDF2F8L),
            illustration = ColourIllustrationKind.ROSE_CRYSTAL
        )
    )
}
