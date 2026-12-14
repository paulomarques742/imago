package eu.studio742.imago.core.designsystem.i18n

// Written by backend/translations/review-progress.js from the translation portal: run it again
// before a build instead of editing by hand.

/** The languages that started as AI drafts, and how much of each people had reviewed for this build. */
object TranslationReview {
    /** Whole percent of the texts reviewed, by language. */
    val reviewedPercent: Map<AppLanguage, Int> = mapOf(
        AppLanguage.DANISH to 5,
        AppLanguage.GERMAN to 0,
        AppLanguage.ITALIAN to 0,
        AppLanguage.RUSSIAN to 100,
    )

    /** Where people review them. */
    const val PORTAL_URL = "https://imago.742studio.eu/translate/"

    /** The portal, open on [language]. */
    fun portalUrl(language: AppLanguage): String = "$PORTAL_URL?lang=${language.tag}"
}
