package com.example.data.model

enum class UserRole(
    val gujaratiTitle: String,
    val badgeTitle: String,
    val defaultBeat: String,
    val canManageStaff: Boolean,
    val canApproveDiary: Boolean,
    val canManageAllBeats: Boolean,
    val canAccessNaka: Boolean,
    val canRecordWildlife: Boolean,
    val canViewRestrictedWildlifeGps: Boolean,
    val canManagePorOfficial: Boolean,
    val canRunPatrolTracker: Boolean,
    val canManageBackup: Boolean
) {
    OFFICER(
        gujaratiTitle = "અધિકારી (Officer / RFO / ઉપરી અધિકારી)",
        badgeTitle = "અધિકારી",
        defaultBeat = "ખોડિયાર રાઉન્ડ (તમામ બીટ)",
        canManageStaff = true,
        canApproveDiary = true,
        canManageAllBeats = true,
        canAccessNaka = true,
        canRecordWildlife = true,
        canViewRestrictedWildlifeGps = true,
        canManagePorOfficial = true,
        canRunPatrolTracker = true,
        canManageBackup = true
    ),
    FORESTER(
        gujaratiTitle = "એડમિન / વનપાલ",
        badgeTitle = "વનપાલ",
        defaultBeat = "ખોડિયાર રાઉન્ડ (તમામ બીટ)",
        canManageStaff = true,
        canApproveDiary = true,
        canManageAllBeats = true,
        canAccessNaka = true,
        canRecordWildlife = true,
        canViewRestrictedWildlifeGps = true,
        canManagePorOfficial = true,
        canRunPatrolTracker = true,
        canManageBackup = true
    ),
    BEAT_1_GUARD(
        gujaratiTitle = "દુબડી બીટ ગાર્ડ (વન રક્ષક)",
        badgeTitle = "દુબડી બીટ ગાર્ડ",
        defaultBeat = "દુબડી બીટ",
        canManageStaff = false,
        canApproveDiary = false,
        canManageAllBeats = false,
        canAccessNaka = false,
        canRecordWildlife = true,
        canViewRestrictedWildlifeGps = true,
        canManagePorOfficial = false,
        canRunPatrolTracker = true,
        canManageBackup = false
    ),
    BEAT_2_GUARD(
        gujaratiTitle = "સામુદ્રી બીટ ગાર્ડ (વન રક્ષક)",
        badgeTitle = "સામુદ્રી બીટ ગાર્ડ",
        defaultBeat = "સામુદ્રી બીટ",
        canManageStaff = false,
        canApproveDiary = false,
        canManageAllBeats = false,
        canAccessNaka = false,
        canRecordWildlife = true,
        canViewRestrictedWildlifeGps = true,
        canManagePorOfficial = false,
        canRunPatrolTracker = true,
        canManageBackup = false
    ),
    BEAT_3_GUARD(
        gujaratiTitle = "વિછૂડા બીટ ગાર્ડ (વન રક્ષક)",
        badgeTitle = "વિછૂડા બીટ ગાર્ડ",
        defaultBeat = "વિછૂડા બીટ",
        canManageStaff = false,
        canApproveDiary = false,
        canManageAllBeats = false,
        canAccessNaka = false,
        canRecordWildlife = true,
        canViewRestrictedWildlifeGps = true,
        canManagePorOfficial = false,
        canRunPatrolTracker = true,
        canManageBackup = false
    ),
    NAKA_GUARD(
        gujaratiTitle = "નાકા ગાર્ડ",
        badgeTitle = "નાકા ગાર્ડ",
        defaultBeat = "ખોડિયાર નાકા",
        canManageStaff = false,
        canApproveDiary = false,
        canManageAllBeats = false,
        canAccessNaka = true,
        canRecordWildlife = false,
        canViewRestrictedWildlifeGps = false,
        canManagePorOfficial = false,
        canRunPatrolTracker = false,
        canManageBackup = false
    ),
    TRACKER(
        gujaratiTitle = "ટ્રેકર",
        badgeTitle = "ટ્રેકર",
        defaultBeat = "દુબડી બીટ",
        canManageStaff = false,
        canApproveDiary = false,
        canManageAllBeats = false,
        canAccessNaka = false,
        canRecordWildlife = true,
        canViewRestrictedWildlifeGps = true,
        canManagePorOfficial = false,
        canRunPatrolTracker = true,
        canManageBackup = false
    ),
    LABOUR(
        gujaratiTitle = "લેબર",
        badgeTitle = "લેબર",
        defaultBeat = "ખોડિયાર રાઉન્ડ",
        canManageStaff = false,
        canApproveDiary = false,
        canManageAllBeats = false,
        canAccessNaka = false,
        canRecordWildlife = false,
        canViewRestrictedWildlifeGps = false,
        canManagePorOfficial = false,
        canRunPatrolTracker = false,
        canManageBackup = false
    );

    companion object {
        fun safeValueOf(raw: String?): UserRole =
            entries.firstOrNull { it.name == raw } ?: FORESTER
    }
}

enum class StaffType(val gujaratiLabel: String, val shortLabel: String) {
    PERMANENT("કાયમી સ્ટાફ", "કાયમી"),
    TEMPORARY("હંગામી (રોજમદાર/ટ્રેકર/લેબર)", "હંગામી");

    companion object {
        fun safeValueOf(raw: String?): StaffType =
            entries.firstOrNull { it.name == raw } ?: PERMANENT
    }
}

enum class AttendanceStatus(
    val code: String,
    val gujaratiLabel: String,
    val chipLabel: String,
    val colorHex: Long
) {
    P("P", "હાજર (P)", "હાજર (P)", 0xFF14452F),
    A("A", "ગેરહાજર (A)", "ગેરહાજર (A)", 0xFF991B1B),
    CL("CL", "CL / પરચુરણ રજા", "CL પરચુરણ", 0xFF475569),
    EL("EL", "EL / અર્જિત રજા", "EL અર્જિત", 0xFF475569),
    ML("ML", "મેડિકલ / ખાસ રજા (ML)", "ML મેડિકલ", 0xFF475569),
    WO("WO", "સાપ્તાહિક આરામ (WO)", "WO આરામ", 0xFF475569);

    companion object {
        fun safeValueOf(raw: String?): AttendanceStatus =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) } ?: P

        fun fromCodeOrLegacy(code: String?): AttendanceStatus? = when (code?.trim()?.uppercase()) {
            "P", "OD", "HD" -> P
            "A" -> A
            "CL", "L" -> CL
            "EL" -> EL
            "ML" -> ML
            "WO" -> WO
            else -> null
        }

        fun displayHistoryLabel(code: String?): String = when (code?.trim()?.uppercase()) {
            "P" -> "હાજર (P)"
            "A" -> "ગેરહાજર (A)"
            "CL" -> "CL / પરચુરણ રજા"
            "EL" -> "EL / અર્જિત રજા"
            "ML" -> "મેડિકલ / ખાસ રજા (ML)"
            "WO" -> "સાપ્તાહિક આરામ (WO)"
            "L" -> "રજા (L)"
            "OD" -> "ફરજ પર બહાર (OD)"
            "HD" -> "અડધો દિવસ (HD)"
            else -> code.orEmpty().ifBlank { "બાકી" }
        }

        fun badgeColorHex(code: String?): Long = when (code?.trim()?.uppercase()) {
            "P", "OD", "HD" -> 0xFF14452F
            "A" -> 0xFF991B1B
            "CL", "EL", "ML", "WO", "L" -> 0xFF475569
            else -> 0xFF94A3B8
        }

        fun isPresentCode(code: String?): Boolean =
            code?.trim()?.uppercase() in setOf("P", "OD", "HD")

        fun isLeaveCode(code: String?): Boolean =
            code?.trim()?.uppercase() in setOf("CL", "EL", "ML", "L")
    }
}

enum class DiaryWorkflowStatus(val gujaratiLabel: String) {
    DRAFT("ડ્રાફ્ટ"),
    SUBMITTED("સબમિટ"),
    REVIEWED("ચકાસાયેલ"),
    APPROVED("મંજૂર");

    companion object {
        fun safeValueOf(raw: String?): DiaryWorkflowStatus =
            entries.firstOrNull { it.name == raw } ?: DRAFT
    }
}

enum class WaterLevel(val gujaratiLabel: String) {
    FULL("ભરેલું"),
    HALF("અડધું ભરેલું"),
    LOW("ઓછું પાણી"),
    EMPTY("ખાલી");

    companion object {
        fun safeValueOf(raw: String?): WaterLevel =
            entries.firstOrNull { it.name == raw } ?: FULL
    }
}

enum class SosStatus(val gujaratiLabel: String) {
    CREATED("બનાવેલ (Created)"),
    PENDING("બાકી (Pending)"),
    ACKNOWLEDGED("સ્વીકારેલ (Acknowledged)"),
    ACTION_TAKEN("કાર્યવાહી ચાલુ (Action Taken)"),
    RESOLVED("ઉકેલાયેલ (Resolved)");

    companion object {
        fun safeValueOf(raw: String?): SosStatus =
            entries.firstOrNull { it.name == raw } ?: CREATED
    }
}

enum class SyncState(val gujaratiLabel: String) {
    ONLINE("ઓનલાઇન"),
    OFFLINE("ઓફલાઇન"),
    LOCAL_MODE("લોકલ મોડ"),
    SYNC_PENDING("સિંક બાકી"),
    SYNC_COMPLETED("સિંક પૂર્ણ"),
    SYNC_FAILED("સિંક નિષ્ફળ")
}

object ForestCatalogs {
    const val ALL_DUTIES_LABEL = "તમામ કામગીરી (All Duties)"
    const val OTHER_DUTY_LABEL = "અન્ય કામગીરી"

    val designations = listOf(
        "વનપાલ",
        "વનરક્ષક",
        "ટ્રેકર",
        "શ્રમ યોગી",
        "મજૂર"
    )

    fun normalizeDesignation(raw: String): String = when {
        raw in designations -> raw
        raw.contains("વનપાલ") || raw.contains("Forester", ignoreCase = true) -> "વનપાલ"
        raw.contains("વનરક્ષક") || raw.contains("વન રક્ષક") ||
            raw.contains("બીટ ગાર્ડ") || raw.contains("નાકા ગાર્ડ") ||
            raw.contains("Beat Guard", ignoreCase = true) -> "વનરક્ષક"
        raw.contains("ટ્રેકર") || raw.contains("Tracker", ignoreCase = true) -> "ટ્રેકર"
        raw.contains("શ્રમ યોગી") -> "શ્રમ યોગી"
        raw.contains("મજૂર") || raw.contains("રોજમદાર") ||
            raw.contains("લેબર") || raw.contains("Labour", ignoreCase = true) -> "મજૂર"
        else -> designations.first()
    }

    val assignedBeats = listOf(
        "ખોડિયાર રાઉન્ડ",
        "દુબડી બીટ",
        "સામુદ્રી બીટ",
        "વિછૂડા બીટ",
        "નાકા પોસ્ટ"
    )

    val bloodGroups = listOf(
        "A+", "A-", "B+", "B-", "O+", "O-", "AB+", "AB-", "અજ્ઞાત"
    )

    val beats = listOf(
        "દુબડી બીટ",
        "સામુદ્રી બીટ",
        "વિછૂડા બીટ",
        "ખોડિયાર નાકા",
        "ખોડિયાર રાઉન્ડ"
    )

    val posts = listOf(
        "અધિકારી (Officer / RFO)",
        "વનપાલ (Forester)",
        "દુબડી બીટ ગાર્ડ (વન રક્ષક)",
        "સામુદ્રી બીટ ગાર્ડ (વન રક્ષક)",
        "વિછૂડા બીટ ગાર્ડ (વન રક્ષક)",
        "નાકા ગાર્ડ",
        "ટ્રેકર",
        "લેબર"
    )

    fun normalizeBeatName(raw: String): String = when {
        raw.contains("દુબડી") || raw.contains("બીટ-1") -> "દુબડી બીટ"
        raw.contains("સામુદ્રી") || raw.contains("બીટ-2") -> "સામુદ્રી બીટ"
        raw.contains("વિછૂડા") || raw.contains("બીટ-3") -> "વિછૂડા બીટ"
        else -> raw
    }

    val dutyAllocations = listOf(
        "વન સંરક્ષણ (પેટ્રોલિંગ અને બીટ તપાસ)",
        "વન્યજીવ સંરક્ષણ (સિંહ, દીપડા અને અન્ય પ્રાણીઓ)",
        "અગ્નિ વ્યવસ્થાપન (ફાયર લાઈન અને આગ)",
        "વૃક્ષારોપણ (નર્સરી અને રોપા)",
        "પાણી વ્યવસ્થા (કુંડા અને ચેકડેમ)",
        "વન ગુના (ગેરકાયદેસર પ્રવૃત્તિઓ)",
        "GIS અને GPS (સર્વે અને મેપિંગ)",
        "રેસ્ક્યૂ કામગીરી (વન્યજીવ બચાવ)",
        "સર્વે અને સંશોધન (ગણતરી અને મોનિટરિંગ)",
        "સ્ટાફ મેનેજમેન્ટ (હાજરી અને ફરજ)",
        "દૈનિક કામગીરી (ડાયરી અને રિપોર્ટ)",
        "રિપોર્ટ મેનેજમેન્ટ (દૈનિક અને માસિક અહેવાલ)"
    )

    fun parseDuties(raw: String): List<String> =
        raw.split("|", "\n")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()

    fun encodeDuties(duties: Collection<String>): String =
        duties.map { it.trim() }.filter { it.isNotBlank() }.distinct().joinToString(" | ")

    val wildlifeSpecies = listOf(
        "એશિયાટિક સિંહ",
        "દીપડો",
        "સાબર",
        "ચિત્તલ",
        "નીલગાય",
        "જંગલી ભૂંડ",
        "શિયાળ",
        "ઝરખ",
        "અન્ય પ્રાણીઓ"
    )

    val sosCategories = listOf(
        "જંગલમાં આગ",
        "વન્યજીવ ઈજા/રેસ્ક્યુ",
        "ગેરકાયદેસર પ્રવેશ/શિકાર",
        "વનસ્પતિ/લાકડું કટિંગ",
        "માનવ-વન્યજીવ સંઘર્ષ",
        "અકસ્માત/મેડિકલ",
        "વાહન/ટેકનિકલ ખામી",
        "અન્ય (જાતે લખો)"
    )

    val vehicleTypes = listOf(
        "મોટરસાઇકલ",
        "કાર / જીપ",
        "ઓટો રિક્ષા",
        "ટ્રેક્ટર",
        "ટેમ્પો / ટ્રક",
        "સરકારી વાહન",
        "પગપાળા મુલાકાતી",
        "અન્ય"
    )

    val incidentTypes = listOf(
        "ગેરકાયદેસર લાકડા કપાઈ",
        "ગેરકાયદેસર પ્રવેશ",
        "શિકારની શંકા",
        "જંગલમાં આગની ઘટના",
        "વન્યજીવ અકસ્માત / ઇજા",
        "માનવ-વન્યજીવ સંઘર્ષ",
        "ગેરકાયદેસર ચરાઈ / અતિક્રમણ",
        "અન્ય વન ગુનો / ઘટના"
    )

    val taskCategories = listOf(
        "ફાયર મેનેજમેન્ટ",
        "ફાયર લાઇન",
        "પેટ્રોલિંગ",
        "વોટર પોઈન્ટ",
        "લાયન ટ્રેકિંગ",
        "નાકા કામગીરી",
        "અન્ય કામગીરી"
    )

    val documentCategories = listOf(
        "પરિપત્ર / ઓર્ડર / ઠરાવ / GR",
        "ફાયર મેનેજમેન્ટ યોજના / આગ રજીસ્ટર",
        "નકશો / GIS / KML / બીટ બાઉન્ડ્રી",
        "POR / વન ગુના / કાયદાકીય દસ્તાવેજ / જપ્તી",
        "વન્યજીવ / સિંહ / દીપડા અવલોકન અને રેસ્ક્યૂ રજીસ્ટર",
        "માસિક / ત્રૈમાસિક / વાર્ષિક રિપોર્ટ અને પ્રગતિ અહેવાલ",
        "સ્ટાફ / બદલી / બઢતી / રજા ઓર્ડર અને સર્વિસ બુક",
        "બાંધકામ / વોટર પોઈન્ટ / ચેકડેમ / નર્સરી અને વૃક્ષારોપણ",
        "વાહન લોગબુક / સાધન / બિલ અને વાઉચર / ઓડિટ",
        "વસ્તી ગણતરી (સિંહ / પક્ષી / વન્યજીવ) અને સર્વે",
        "જમીન / વન અધિકાર અધિનિયમ (FRA) / દબાણ હટાવ",
        "વર્કિંગ પ્લાન / મેનેજમેન્ટ પ્લાન / સંશોધન",
        "ઇકો-ટુરિઝમ / પ્રકૃતિ શિક્ષણ શિબિર / લોકજાગૃતિ",
        "તાલીમ / વર્કશોપ / સત્તાવાર મુલાકાત / VIP બંદોબસ્ત",
        "નાકા પોસ્ટ / ચેકપોસ્ટ અને રોજિંદી પેટ્રોલિંગ ડાયરી",
        "અન્ય (મારી રીતે લખો)"
    )
}

enum class BiodiversityCategory(
    val code: String,
    val gujaratiTitle: String,
    val shortLabel: String,
    val isFlora: Boolean
) {
    ANIMALS("ANIMALS", "પ્રાણીઓ", "પ્રાણીઓ", false),
    BIRDS("BIRDS", "પક્ષીઓ", "પક્ષીઓ", false),
    REPTILES("REPTILES", "સરીસૃપ", "સરીસૃપ", false),
    TREES("TREES", "વૃક્ષો", "વૃક્ષો", true),
    SHRUBS_HERBS("SHRUBS_HERBS", "છોડ/વનસ્પતિ", "છોડ / વનસ્પતિ", true),
    CLIMBERS("CLIMBERS", "વેલા", "વેલા", true),
    GRASS("GRASS", "ઘાસ", "ઘાસ", true),
    INSECTS("INSECTS", "જીવજંતુ", "જીવજંતુ", false);

    val isFauna: Boolean get() = !isFlora

    companion object {
        fun safeFromCode(raw: String?): BiodiversityCategory =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: ANIMALS

        fun isFaunaCode(raw: String?): Boolean = safeFromCode(raw).isFauna
    }
}

enum class PbrSafetyBadge(
    val code: String,
    val gujaratiLabel: String
) {
    RARE("RARE", "દુર્લભ"),
    VENOMOUS("VENOMOUS", "ઝેરી"),
    MEDICINAL("MEDICINAL", "ઔષધીય"),
    COMMON("COMMON", "સામાન્ય");

    companion object {
        fun safeFromCode(raw: String?): PbrSafetyBadge =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) } ?: COMMON
    }
}

data class SpeciesCatalogEntry(
    val gujaratiName: String,
    val scientificName: String
)

object BiodiversityCatalogs {
    val gujaratiMonths = listOf(
        "જાન્યુઆરી", "ફેબ્રુઆરી", "માર્ચ", "એપ્રિલ", "મે", "જૂન",
        "જુલાઈ", "ઓગસ્ટ", "સપ્ટેમ્બર", "ઓક્ટોબર", "નવેમ્બર", "ડિસેમ્બર"
    )

    val pbrSeasons = listOf(
        "ચોમાસું",
        "શિયાળો",
        "ઉનાળો"
    )

    val conservationStatuses = listOf(
        "સામાન્ય",
        "દુર્લભ",
        "સંકટગ્રસ્ત",
        "અતિ સંકટગ્રસ્ત",
        "સ્થાનિક (Endemic)"
    )

    val faunaPhysicalConditions = listOf(
        "તંદુરસ્ત",
        "ઘાયલ",
        "બીમાર",
        "અશક્ત",
        "અન્ય"
    )

    val faunaEstimatedAges = listOf(
        "પુખ્ત (Adult)",
        "યુવાન (Sub-adult)",
        "બચ્ચું (Juvenile/Cub)",
        "વૃદ્ધ",
        "મિશ્ર જૂથ"
    )

    val faunaIndirectSigns = listOf(
        "પગલાં (Pugmarks)",
        "વિષ્ટા (Scat)",
        "અવાજ (Call)",
        "કાંચળી (Shed Skin)",
        "માળો / દર",
        "શિકારના અવશેષ",
        "નખના નિશાન"
    )

    private val animalEntries = listOf(
        SpeciesCatalogEntry("એશિયાટિક સિંહ", "Panthera leo persica"),
        SpeciesCatalogEntry("દીપડો", "Panthera pardus fusca"),
        SpeciesCatalogEntry("સાબર", "Rusa unicolor"),
        SpeciesCatalogEntry("ચિત્તલ", "Axis axis"),
        SpeciesCatalogEntry("નીલગાય", "Boselaphus tragocamelus"),
        SpeciesCatalogEntry("જંગલી ભૂંડ", "Sus scrofa"),
        SpeciesCatalogEntry("શિયાળ", "Canis aureus"),
        SpeciesCatalogEntry("ઝરખ (Hyena)", "Hyaena hyaena"),
        SpeciesCatalogEntry("ચોશિંગા", "Tetracerus quadricornis"),
        SpeciesCatalogEntry("વાંદરો (લંગૂર)", "Semnopithecus entellus"),
        SpeciesCatalogEntry("શાહુડી", "Hystrix indica"),
        SpeciesCatalogEntry("અન્ય પ્રાણી", "")
    )

    private val birdEntries = listOf(
        SpeciesCatalogEntry("ભારતીય મોર", "Pavo cristatus"),
        SpeciesCatalogEntry("સફેદ પીઠ ગીધ", "Gyps bengalensis"),
        SpeciesCatalogEntry("રાજગીધ / ગિરનારી ગીધ", "Gyps indicus"),
        SpeciesCatalogEntry("દુધરાજ (Paradise Flycatcher)", "Terpsiphone paradisi"),
        SpeciesCatalogEntry("જંગલી ચીબરી / ઘુવડ", "Athene brama"),
        SpeciesCatalogEntry("કલકલિયો (Kingfisher)", "Halcyon smyrnensis"),
        SpeciesCatalogEntry("શિકરો / બાજ", "Accipiter badius"),
        SpeciesCatalogEntry("તેતર", "Francolinus pondicerianus"),
        SpeciesCatalogEntry("લક્કડખોદ", "Dinopium benghalense"),
        SpeciesCatalogEntry("કોયલ", "Eudynamys scolopaceus"),
        SpeciesCatalogEntry("અન્ય પક્ષી", "")
    )

    private val reptileEntries = listOf(
        SpeciesCatalogEntry("ભારતીય નાગ (કોબ્રા)", "Naja naja"),
        SpeciesCatalogEntry("અજગર (Indian Rock Python)", "Python molurus"),
        SpeciesCatalogEntry("ખડચીતળો (Russell's Viper)", "Daboia russelii"),
        SpeciesCatalogEntry("કાળોતરો (કરેત)", "Bungarus caeruleus"),
        SpeciesCatalogEntry("ધામણ", "Ptyas mucosa"),
        SpeciesCatalogEntry("મગર", "Crocodylus palustris"),
        SpeciesCatalogEntry("પાટલા ઘો (Monitor Lizard)", "Varanus bengalensis"),
        SpeciesCatalogEntry("કાચિંડો", "Calotes versicolor"),
        SpeciesCatalogEntry("તાર કાચબો", "Geochelone elegans"),
        SpeciesCatalogEntry("અન્ય સરિસૃપ", "")
    )

    private val treeEntries = listOf(
        SpeciesCatalogEntry("સાગ", "Tectona grandis"),
        SpeciesCatalogEntry("ગરમાળો", "Cassia fistula"),
        SpeciesCatalogEntry("ખાખરો (કેસૂડો)", "Butea monosperma"),
        SpeciesCatalogEntry("અર્જુન સાદડ", "Terminalia arjuna"),
        SpeciesCatalogEntry("હરડે", "Terminalia chebula"),
        SpeciesCatalogEntry("બહેડા", "Terminalia bellirica"),
        SpeciesCatalogEntry("આમળા", "Phyllanthus emblica"),
        SpeciesCatalogEntry("દેશી આંબો", "Mangifera indica"),
        SpeciesCatalogEntry("જાંબુ", "Syzygium cumini"),
        SpeciesCatalogEntry("ખેર", "Acacia catechu"),
        SpeciesCatalogEntry("બીલી", "Aegle marmelos"),
        SpeciesCatalogEntry("વડ", "Ficus benghalensis"),
        SpeciesCatalogEntry("પીપળો", "Ficus religiosa"),
        SpeciesCatalogEntry("લીમડો", "Azadirachta indica"),
        SpeciesCatalogEntry("મહુડો", "Madhuca longifolia"),
        SpeciesCatalogEntry("કદમ / હળદરવો", "Haldina cordifolia"),
        SpeciesCatalogEntry("અન્ય વૃક્ષ", "")
    )

    private val shrubEntries = listOf(
        SpeciesCatalogEntry("અરડૂસી", "Justicia adhatoda"),
        SpeciesCatalogEntry("કરમદા", "Carissa carandas"),
        SpeciesCatalogEntry("અશ્વગંધા", "Withania somnifera"),
        SpeciesCatalogEntry("શતાવરી", "Asparagus racemosus"),
        SpeciesCatalogEntry("કાળી મુસળી", "Curculigo orchioides"),
        SpeciesCatalogEntry("આંકડો", "Calotropis gigantea"),
        SpeciesCatalogEntry("તુલસી (વન તુલસી)", "Ocimum tenuiflorum"),
        SpeciesCatalogEntry("બોરડી", "Ziziphus mauritiana"),
        SpeciesCatalogEntry("નીલગીરી ક્ષુપ / ઘાસ", "Cymbopogon citratus"),
        SpeciesCatalogEntry("અન્ય છોડ / ક્ષુપ", "")
    )

    private val climberEntries = listOf(
        SpeciesCatalogEntry("ગળો (ગિલોય)", "Tinospora cordifolia"),
        SpeciesCatalogEntry("ચણોઠી", "Abrus precatorius"),
        SpeciesCatalogEntry("કૌંચા (કવચ)", "Mucuna pruriens"),
        SpeciesCatalogEntry("ડોડી (જીવંતી)", "Leptadenia reticulata"),
        SpeciesCatalogEntry("માલકાંગણી", "Celastrus paniculatus"),
        SpeciesCatalogEntry("શંખપુષ્પી", "Convolvulus prostratus"),
        SpeciesCatalogEntry("વજ્રદંતી / વેલ", "Cissus quadrangularis"),
        SpeciesCatalogEntry("અન્ય વેલો", "")
    )

    private val grassEntries = listOf(
        SpeciesCatalogEntry("ઝીંઝવો ઘાસ", "Dichanthium annulatum"),
        SpeciesCatalogEntry("શણિયાર ઘાસ", "Themeda triandra"),
        SpeciesCatalogEntry("ધરો (દૂર્વા)", "Cynodon dactylon"),
        SpeciesCatalogEntry("રોશા / લેમન ઘાસ", "Cymbopogon martinii"),
        SpeciesCatalogEntry("લાપડું ઘાસ", "Aristida adscensionis"),
        SpeciesCatalogEntry("વાંસ", "Dendrocalamus strictus"),
        SpeciesCatalogEntry("કાંસ / દાભ", "Imperata cylindrica"),
        SpeciesCatalogEntry("અન્ય ઘાસ", "")
    )

    private val insectEntries = listOf(
        SpeciesCatalogEntry("પતંગિયું (Common Lime)", "Papilio demoleus"),
        SpeciesCatalogEntry("બ્લુ મોર્મન પતંગિયું", "Papilio polymnestor"),
        SpeciesCatalogEntry("મધમાખી", "Apis dorsata"),
        SpeciesCatalogEntry("ડ્રેગનફ્લાય (વાણિયો)", "Pantala flavescens"),
        SpeciesCatalogEntry("ગોકળગાય / વીંછી", "Heterometrus swammerdami"),
        SpeciesCatalogEntry("તીડ (Grasshopper)", "Schistocerca gregaria"),
        SpeciesCatalogEntry("પ્રાર્થના કીટ (Praying Mantis)", "Mantis religiosa"),
        SpeciesCatalogEntry("ભમરો / ગોબર કીટ", "Scarabaeus sacer"),
        SpeciesCatalogEntry("અન્ય જીવજંતુ", "")
    )

    fun entriesFor(category: BiodiversityCategory): List<SpeciesCatalogEntry> = when (category) {
        BiodiversityCategory.ANIMALS -> animalEntries
        BiodiversityCategory.BIRDS -> birdEntries
        BiodiversityCategory.REPTILES -> reptileEntries
        BiodiversityCategory.TREES -> treeEntries
        BiodiversityCategory.SHRUBS_HERBS -> shrubEntries
        BiodiversityCategory.CLIMBERS -> climberEntries
        BiodiversityCategory.GRASS -> grassEntries
        BiodiversityCategory.INSECTS -> insectEntries
    }

    fun scientificNameFor(category: BiodiversityCategory, gujaratiName: String): String {
        return entriesFor(category)
            .firstOrNull { it.gujaratiName.equals(gujaratiName.trim(), ignoreCase = true) }
            ?.scientificName
            .orEmpty()
    }

    fun monthNumberForGujarati(monthName: String): String? {
        val idx = gujaratiMonths.indexOf(monthName)
        return if (idx >= 0) (idx + 1).toString().padStart(2, '0') else null
    }

    fun currentGujaratiMonth(calendarMonthZeroBased: Int): String =
        gujaratiMonths[calendarMonthZeroBased.coerceIn(0, 11)]
}

