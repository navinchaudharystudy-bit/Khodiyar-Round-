package com.example.ui.sarthi

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.graphics.vector.ImageVector
import java.util.UUID

/**
 * Supported languages for Sarthi AI conversations, voice input, and TTS playback.
 */
enum class SarthiLanguage(
    val code: String,
    val labelNative: String,
    val labelGu: String,
    val speechLocale: String,
    val ttsLocaleTag: String,
    val systemLanguageDirective: String
) {
    GUJARATI(
        code = "gu",
        labelNative = "ગુજરાતી",
        labelGu = "ગુજરાતી",
        speechLocale = "gu-IN",
        ttsLocaleTag = "gu-IN",
        systemLanguageDirective = "તમારો જવાબ સ્પષ્ટ, સચોટ, શુદ્ધ અને વાંચવામાં સરળ ગુજરાતીમાં આપો."
    ),
    HINDI(
        code = "hi",
        labelNative = "हिन्दी",
        labelGu = "હિન્દી",
        speechLocale = "hi-IN",
        ttsLocaleTag = "hi-IN",
        systemLanguageDirective = "अपना उत्तर स्पष्ट, सटीक, सरल और औपचारिक हिन्दी में दें।"
    ),
    ENGLISH(
        code = "en",
        labelNative = "English",
        labelGu = "અંગ્રેજી",
        speechLocale = "en-IN",
        ttsLocaleTag = "en-IN",
        systemLanguageDirective = "Respond in clear, structured, accurate, and professional English."
    );

    companion object {
        fun fromCode(code: String?): SarthiLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: GUJARATI
    }
}

/**
 * Active model options for Sarthi AI (Google Gemini only).
 * Legacy stored IDs safely default to AUTO.
 */
enum class SarthiProvider(
    val id: String,
    val displayName: String,
    val subtitleGu: String
) {
    AUTO(
        id = "auto",
        displayName = "Auto Mode (Gemini)",
        subtitleGu = "Google Gemini આપમેળે શ્રેષ્ઠ રીતે પસંદ થાય"
    ),
    GEMINI(
        id = "gemini",
        displayName = "Google Gemini",
        subtitleGu = "મલ્ટી-મોડલ, ગુજરાતી અને લાઈવ સર્ચ સહાયક"
    );

    companion object {
        fun fromId(id: String?): SarthiProvider =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: AUTO
    }
}

enum class SarthiProviderStatus(val badgeGu: String, val isReady: Boolean) {
    CONFIGURED("Connected (સક્રિય)", true)
}

data class SarthiProviderState(
    val provider: SarthiProvider,
    val status: SarthiProviderStatus,
    val detailGu: String
)

enum class SarthiAttachmentKind(val wireValue: String, val labelGu: String) {
    IMAGE("IMAGE", "ફોટો"),
    PDF("PDF", "PDF"),
    DOCX("DOCX", "Word (.docx)"),
    XLSX("XLSX", "Excel (.xlsx)"),
    TEXT("TEXT", "ટેક્સ્ટ"),
    LOCATION("LOCATION", "GPS લોકેશન");

    companion object {
        fun fromWire(value: String?): SarthiAttachmentKind =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: TEXT
    }
}

data class SarthiAttachment(
    val id: String = UUID.randomUUID().toString(),
    val displayName: String,
    val mimeType: String,
    val kind: SarthiAttachmentKind,
    val sizeBytes: Long = 0L,
    /** Transient in-memory base64 payload for image/PDF inline upload (not persisted to Firestore). */
    val inlineBase64: String? = null,
    /** Extracted plain text for .docx, .xlsx, .csv, .txt, or formatted GPS coordinates. */
    val extractedText: String? = null,
    /** Local URI string for thumbnail preview in current session. */
    val previewUri: String = ""
)

data class SarthiSourceLink(
    val title: String,
    val url: String
)

data class SarthiMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val timestampMillis: Long = System.currentTimeMillis(),
    val modelLabel: String = "",
    val attachmentSummary: String = "",
    val webSearchUsed: Boolean = false,
    val sources: List<SarthiSourceLink> = emptyList(),
    val isStreaming: Boolean = false,
    val isError: Boolean = false
)

data class SarthiChatSession(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "નવી વાતચીત",
    val categoryId: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val messages: List<SarthiMessage> = emptyList()
)

data class SarthiSettings(
    val selectedProvider: SarthiProvider = SarthiProvider.AUTO,
    val language: SarthiLanguage = SarthiLanguage.GUJARATI,
    val webSearchDefault: Boolean = false,
    val autoSpeakReplies: Boolean = false,
    val darkMode: Boolean = false
)

data class SarthiQuickCard(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val starterPrompt: String,
    val systemSpecialization: String,
    val accentIsGold: Boolean = false
)

/**
 * 8 Core Official Modules displayed in ONE horizontal scrollable row.
 */
val SARTHI_QUICK_CARDS: List<SarthiQuickCard> = listOf(
    SarthiQuickCard(
        id = "forest_laws",
        title = "વન કાયદા અને નિયમો",
        subtitle = "WPA 1972 • IFA 1927",
        icon = Icons.Outlined.Gavel,
        starterPrompt = "વન્યજીવ (સંરક્ષણ) અધિનિયમ 1972 અને ભારતીય વન અધિનિયમ 1927 ની મુખ્ય કલમો અને વન ગુનાની કાર્યવાહી સરળ ગુજરાતીમાં સમજાવો.",
        systemSpecialization = "Focus strictly on Indian & Gujarat Forest Acts (WPA 1972 with 2022 amendments, IFA 1927, Gujarat Forest Manual), clearly distinguishing statutory facts from field verification needs.",
        accentIsGold = true
    ),
    SarthiQuickCard(
        id = "govt_reports",
        title = "સરકારી રિપોર્ટ અને પત્રો",
        subtitle = "પત્ર • નોંધ • અહેવાલ",
        icon = Icons.Outlined.Description,
        starterPrompt = "ગુજરાત વન વિભાગ માટે સત્તાવાર દૈનિક કામગીરી અને રેન્જ અધિકારીને મોકલવા યોગ્ય ઔપચારિક પત્રનો નમૂનો બનાવી આપો.",
        systemSpecialization = "Draft crisp, formal Gujarat Forest Department letters, official memos, monthly summaries, and inspection reports with proper subject, reference, and signature blocks.",
        accentIsGold = false
    ),
    SarthiQuickCard(
        id = "gis_maps",
        title = "GIS અને નકશા",
        subtitle = "KML • GPX • કોઓર્ડિનેટ્સ",
        icon = Icons.Outlined.Map,
        starterPrompt = "KML, GeoJSON અને GPX ફાઈલો વડે વન બીટ બોર્ડર, પિલર અને પેટ્રોલિંગ રૂટનું GIS મેપિંગ કેવી રીતે કરવું તે માર્ગદર્શન આપો.",
        systemSpecialization = "Provide practical GIS guidance for forestry: KML/KMZ/GeoJSON/GPX workflows, WGS84 coordinates, CRS conversion, QGIS tips, boundary pillar checks, and geofencing.",
        accentIsGold = true
    ),
    SarthiQuickCard(
        id = "wildlife_info",
        title = "વન્યજીવ માહિતી",
        subtitle = "સિંહ • દીપડો • રહેઠાણ",
        icon = Icons.Outlined.Pets,
        starterPrompt = "ગિરનાર અભયારણ્યના મુખ્ય વન્યજીવો (એશિયાટિક સિંહ, દીપડો, હરણ, મોર) ના રહેઠાણ, આદતો અને સુરક્ષિત મોનિટરિંગની માહિતી આપો.",
        systemSpecialization = "Provide accurate scientific wildlife information focused on Girnar & Saurashtra habitats, safe conflict mitigation, tracking signs, and conservation practices.",
        accentIsGold = false
    ),
    SarthiQuickCard(
        id = "biodiversity",
        title = "જૈવ વિવિધતા",
        subtitle = "વનસ્પતિ • PBR • પક્ષીઓ",
        icon = Icons.Outlined.Eco,
        starterPrompt = "ગુજરાતના જંગલોમાં જોવા મળતી મહત્વપૂર્ણ વનસ્પતિઓ અને People's Biodiversity Register (PBR) તૈયાર કરવાની રીત સમજાવો.",
        systemSpecialization = "Assist with flora/fauna taxonomy, Latin binomials, medicinal/ecological importance, phenology, and PBR documentation protocols.",
        accentIsGold = true
    ),
    SarthiQuickCard(
        id = "daily_ops",
        title = "દૈનિક કામગીરી",
        subtitle = "પેટ્રોલિંગ • નાકા • પાણી",
        icon = Icons.Outlined.Checklist,
        starterPrompt = "વન બીટની દૈનિક કામગીરી (પેટ્રોલિંગ, વોટર પોઈન્ટ તપાસ, નાકા નોંધ અને સ્ટાફ હાજરી) માટે વ્યવસ્થિત ચેકલિસ્ટ બનાવી આપો.",
        systemSpecialization = "Create actionable daily forestry operations checklists, patrol plans, water point inspection plans, fire-watch routines, and beat management schedules.",
        accentIsGold = false
    ),
    SarthiQuickCard(
        id = "data_analysis",
        title = "ડેટા વિશ્લેષણ",
        subtitle = "Excel • CSV • આંકડા",
        icon = Icons.Outlined.Analytics,
        starterPrompt = "આપેલા હાજરી, પેટ્રોલિંગ અંતર અથવા વન્યજીવ અવલોકન ડેટામાંથી મુખ્ય તારણો અને માસિક સારાંશ કેવી રીતે કાઢવો?",
        systemSpecialization = "Analyze tabular CSV/Excel/JSON data carefully, summarize counts, trends, anomalies, and suggest clear metrics and Excel formulas without fabricating numbers.",
        accentIsGold = true
    ),
    SarthiQuickCard(
        id = "research_web",
        title = "સંશોધન અને વેબ સર્ચ",
        subtitle = "અદ્યતન માહિતી • સ્ત્રોતો",
        icon = Icons.Outlined.TravelExplore,
        starterPrompt = "ગુજરાત વન સંરક્ષણ અને આધુનિક ટેકનોલોજી (ડ્રોન, કેમેરા ટ્રેપ, GIS) અંગે ઉપયોગી સંશોધન માહિતી આપો.",
        systemSpecialization = "Synthesize research concisely with clear structure. When live web search results are unavailable, clearly remind the user to verify time-sensitive facts.",
        accentIsGold = false
    )
)

data class SarthiQuickPromptRow(
    val id: String,
    val promptText: String,
    val categoryId: String
)

/**
 * 3 Quick Official Prompts displayed below the horizontal core modules strip.
 */
val SARTHI_QUICK_PROMPTS: List<SarthiQuickPromptRow> = listOf(
    SarthiQuickPromptRow(
        id = "prompt_panchnama",
        promptText = "WPA 1972 મુજબ પંચનામાનો નમૂનો તૈયાર કરો",
        categoryId = "forest_laws"
    ),
    SarthiQuickPromptRow(
        id = "prompt_lion_patrol",
        promptText = "સિંહ અવલોકન અને દૈનિક પેટ્રોલિંગ રિપોર્ટ લખો",
        categoryId = "govt_reports"
    ),
    SarthiQuickPromptRow(
        id = "prompt_gpx_kml",
        promptText = "GPX/KML ફાઇલમાંથી અંતર અને વિસ્તાર કેવી રીતે કાઢવો?",
        categoryId = "gis_maps"
    )
)
