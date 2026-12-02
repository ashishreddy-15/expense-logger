package dev.expenselogger.probe.parser

/**
 * What kind of sender an SMS came from.
 *
 * Indian business SMS arrive from DLT headers like `VM-HDFCBK` and, since TRAI's 2025 rule,
 * usually carry a category suffix: `-P` promotional, `-S` service, `-T` transactional,
 * `-G` government (e.g. `JX-HDFCBK-S`). Personal senders are plain phone numbers.
 */
enum class SenderKind { BUSINESS, PERSONAL_NUMBER, OTHER }

enum class HeaderCategory { PROMOTIONAL, SERVICE, TRANSACTIONAL, GOVERNMENT, NONE }

data class SenderInfo(
    val raw: String,
    val kind: SenderKind,
    /** The DLT header without operator prefix and suffix, e.g. `HDFCBK`. Empty for non-business. */
    val header: String,
    val category: HeaderCategory,
)

object Senders {
    // XY-HEADER, XY-HEADER-S, or a bare HEADER (some phones strip the operator prefix).
    private val dlt = Regex("""^(?:[A-Z]{2}-)?([A-Z0-9]{3,9})(?:-([PSTG]))?$""", RegexOption.IGNORE_CASE)
    private val phone = Regex("""^\+?\d{7,15}$""")

    fun classify(address: String?): SenderInfo {
        val raw = address?.trim().orEmpty()
        val compact = raw.replace(" ", "")
        if (phone.matches(compact)) {
            return SenderInfo(raw, SenderKind.PERSONAL_NUMBER, "", HeaderCategory.NONE)
        }
        val m = dlt.matchEntire(compact)
        // A pure-digit "header" is a short code (e.g. 56767), not a DLT header.
        if (m != null && !m.groupValues[1].all { it.isDigit() }) {
            val category = when (m.groupValues[2].uppercase()) {
                "P" -> HeaderCategory.PROMOTIONAL
                "S" -> HeaderCategory.SERVICE
                "T" -> HeaderCategory.TRANSACTIONAL
                "G" -> HeaderCategory.GOVERNMENT
                else -> HeaderCategory.NONE
            }
            return SenderInfo(raw, SenderKind.BUSINESS, m.groupValues[1].uppercase(), category)
        }
        return SenderInfo(raw, SenderKind.OTHER, "", HeaderCategory.NONE)
    }

    /**
     * Starting list of DLT headers used by Indian banks and card issuers for alerts.
     * Not exhaustive: the Senders screen in the app shows which headers on *your* phone
     * carry transaction-like messages so you can add the missing ones.
     */
    val DEFAULT_BANK_HEADERS: Set<String> = setOf(
        // HDFC
        "HDFCBK", "HDFCBN", "HDFCCC",
        // SBI
        "SBIINB", "SBIUPI", "SBIPSG", "CBSSBI", "ATMSBI", "SBICRD", "SBMSMS", "SBIBNK",
        // ICICI
        "ICICIB", "ICICIT", "ICICIO",
        // Axis
        "AXISBK", "AXISMR",
        // Kotak
        "KOTAKB", "KOTAKM",
        // Others
        "PNBSMS", "PNBBNK", "BOBTXN", "BOBSMS", "BOBCRD", "CANBNK", "UNIONB", "IDFCFB",
        "INDUSB", "YESBNK", "IDBIBK", "FEDBNK", "AUBANK", "RBLBNK", "RBLCRD", "HSBCIN",
        "CITIBK", "SCBANK", "AMEXIN", "ONECRD", "PAYTMB", "AIRBNK", "IOBBNK", "IOBCHN",
        "CENTBK", "BOIIND", "UCOBNK", "MAHABK", "INDBNK", "SIBSMS", "KVBANK", "DBSBNK",
        "JUPITR", "FIMONY", "SLCEIT",
    )
}
