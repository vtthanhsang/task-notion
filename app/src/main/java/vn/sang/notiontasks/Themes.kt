package vn.sang.notiontasks

/** One mode of a color set, as ARGB numbers. */
data class ThemeColors(
    val ground: Long,   // the widget's own background, behind the date
    val card: Long,     // the box that holds the list
    val ink: Long,
    val soft: Long,
    val accent: Long,
    val divider: Long,
    val track: Long,    // the refresh button
)

data class WidgetTheme(val id: String, val name: String, val light: ThemeColors, val dark: ThemeColors)

/** The color sets the person can pick in the app. The first one is the default. */
object Themes {
    val all = listOf(
        WidgetTheme(
            "sky", "Xanh trời",
            ThemeColors(0xFFCFE9FB, 0xFFF5FAFE, 0xFF0B2A44, 0xFF2C4F6B, 0xFF1E5F94, 0xFFDCEAF5, 0xFF9CC8E8),
            ThemeColors(0xFF0E2233, 0xFF16304A, 0xFFE3F1FB, 0xFFA9C6DA, 0xFF8CCBF5, 0xFF24425E, 0xFF2F4F68),
        ),
        WidgetTheme(
            "mint", "Xanh lá",
            ThemeColors(0xFFCFF0DE, 0xFFF4FBF7, 0xFF0E2E1F, 0xFF2F5A45, 0xFF1F7A4D, 0xFFDDEFE5, 0xFFA3DDBE),
            ThemeColors(0xFF0D2219, 0xFF153326, 0xFFE2F5EA, 0xFFA6CDB8, 0xFF7FD6A6, 0xFF234736, 0xFF2C5442),
        ),
        WidgetTheme(
            "pink", "Hồng",
            ThemeColors(0xFFF9D9E6, 0xFFFFF6FA, 0xFF3A1626, 0xFF6B3A50, 0xFFB0386C, 0xFFF3E1E9, 0xFFEDB3CB),
            ThemeColors(0xFF2A1320, 0xFF3A1C2C, 0xFFFBE6EF, 0xFFDDB2C5, 0xFFF19BC0, 0xFF4E2A3C, 0xFF5A3247),
        ),
        WidgetTheme(
            "lavender", "Tím",
            ThemeColors(0xFFE3DDF7, 0xFFF9F7FE, 0xFF221A40, 0xFF4A4170, 0xFF5B45B0, 0xFFE9E5F6, 0xFFC6BBEE),
            ThemeColors(0xFF1A1630, 0xFF251F42, 0xFFECE8FB, 0xFFBDB4E0, 0xFFB3A4F5, 0xFF352E57, 0xFF3D3563),
        ),
        WidgetTheme(
            "beige", "Be",
            ThemeColors(0xFFEFE6D6, 0xFFFFFCF6, 0xFF33281A, 0xFF66563F, 0xFF8A5A1C, 0xFFEFE7DA, 0xFFDCCBAE),
            ThemeColors(0xFF241E16, 0xFF312920, 0xFFF5EDE0, 0xFFD2C2A8, 0xFFE0B377, 0xFF43392C, 0xFF4A3F30),
        ),
        WidgetTheme(
            "graphite", "Xám",
            ThemeColors(0xFFE4E7EB, 0xFFFAFBFC, 0xFF1B2026, 0xFF48505A, 0xFF2F3B4A, 0xFFE7EAEE, 0xFFC5CBD3),
            ThemeColors(0xFF16191D, 0xFF22262B, 0xFFE8EBEE, 0xFFB3BAC3, 0xFFC9D2DC, 0xFF33383F, 0xFF3A4048),
        ),
    )

    fun of(id: String?): WidgetTheme = all.firstOrNull { it.id == id } ?: all.first()

    /** Late tasks: a soft red that reads on every card. */
    const val LATE_LIGHT = 0xFFB3261E
    const val LATE_DARK = 0xFFF2B8B5
}
