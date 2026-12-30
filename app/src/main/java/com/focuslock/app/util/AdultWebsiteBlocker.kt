package com.focuslock.app.util

import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/**
 * Hardcoded, immutable 24x7 Adult Website Blocker.
 * Cannot be turned off, toggled, or deleted from the app UI.
 */
object AdultWebsiteBlocker {

    val supportedBrowsers: Set<String> = setOf(
        "com.android.chrome",
        "com.chrome.beta",
        "com.chrome.dev",
        "com.chrome.canary",
        "com.brave.browser",
        "org.mozilla.firefox",
        "org.mozilla.focus",
        "com.microsoft.emmx",
        "com.vivo.browser",
        "com.opera.browser",
        "com.opera.mini.native",
        "com.sec.android.app.sbrowser",
        "com.duckduckgo.mobile.android",
        "com.mi.globalbrowser",
        "com.UCMobile.intl",
        "com.kiwibrowser.browser",
        "org.torproject.torbrowser",
        "com.yandex.browser",
        "com.transsion.phoenix"
    )

    val urlBarViewIds: List<String> = listOf(
        "com.android.chrome:id/url_bar",
        "com.chrome.beta:id/url_bar",
        "com.chrome.dev:id/url_bar",
        "com.chrome.canary:id/url_bar",
        "com.brave.browser:id/url_bar",
        "org.mozilla.firefox:id/mozac_browser_toolbar_url_view",
        "org.mozilla.focus:id/display_url",
        "com.microsoft.emmx:id/url_bar",
        "com.vivo.browser:id/url_bar",
        "com.opera.browser:id/url_field",
        "com.opera.mini.native:id/url_field",
        "com.sec.android.app.sbrowser:id/location_bar_edit_text",
        "com.duckduckgo.mobile.android:id/omnibarTextInput",
        "com.mi.globalbrowser:id/url",
        "com.UCMobile.intl:id/url_bar",
        "com.kiwibrowser.browser:id/url_bar",
        "org.torproject.torbrowser:id/mozac_browser_toolbar_url_view",
        "com.yandex.browser:id/bro_omnibar_address_title_text",
        "com.transsion.phoenix:id/url_bar"
    )

    private val adultTlds: List<String> = listOf(
        ".xxx",
        ".porn",
        ".adult",
        ".sex",
        ".sexy",
        ".cams",
        ".webcam"
    )

    // Immutable core list of known adult domains (add more here if needed)
    private val adultDomains: Set<String> = setOf(
        "pornhub.com",
        "xvideos.com",
        "xnxx.com",
        "xhamster.com",
        "redtube.com",
        "youporn.com",
        "tube8.com",
        "spankbang.com",
        "eporner.com",
        "youjizz.com",
        "tnaflix.com",
        "brazzers.com",
        "bangbros.com",
        "naughtyamerica.com",
        "realitykings.com",
        "chaturbate.com",
        "stripchat.com",
        "bongacams.com",
        "livejasmin.com",
        "cam4.com",
        "myfreecams.com",
        "onlyfans.com",
        "fapello.com",
        "rule34.xxx",
        "nhentai.net",
        "hanime.tv",
        "hentaihaven.xxx",
        "xhamster.desi",
        "xhamster2.com",
        "xhamster3.com",
        "xvideos2.com",
        "xvideos3.com",
        "xnxx2.com",
        "xnxx3.com",
        "pornhubpremium.com",
        "hqporner.com",
        "motherless.com",
        "heavy-r.com",
        "beeg.com",
        "txxx.com",
        "vporn.com",
        "gotporn.com",
        "sunporno.com",
        "drtuber.com",
        "xtube.com",
        "thumbzilla.com",
        "empflix.com",
        "porn.com",
        "sex.com",
        "fuq.com",
        "daftsex.com",
        "sxyprn.com",
        "faphouse.com"
    )

    // Additional Hinglish / Devanagari exact phrases & patterns
    private val regionalAdultPhrases: List<String> = listOf(
        "अश्लील वीडियो",
        "सेक्स वीडियो",
        "ब्लू फिल्म",
        "गंदी फिल्म",
        "गंदी वीडियो",
        "नंगी तस्वीर",
        "नंगी फोटो",
        "देसी सेक्स",
        "भाभी सेक्स",
        "बीएफ वीडियो",
        "चोदाई",
        "चोदना",
        "लंड",
        "चूत",
        "पोर्न",
        "पोर्नहब"
    )

    // Pattern-based mirror site catchers (catches xvideos2, xvideos19, xhamster44, xnxx3, etc.)
    private val mirrorDomainRegexes: List<Regex> = listOf(
        Regex("""^(?:[a-z0-9-]+\.)?(pornhub|xvideos|xnxx|xhamster|redtube|youporn|spankbang|eporner|youjizz|brazzers|chaturbate|stripchat|hqporner|txxx|daftsex|sxyprn)\d*\.[a-z]{2,10}$"""),
        Regex("""^(?:[a-z0-9-]+\.)?(desi|indian|hindi|bhabhi|aunty|mms)(sex|porn|xxx|nude|bf)[a-z0-9-]*\.[a-z]{2,10}$""")
    )

    // Word-boundary regexes to catch English + Hinglish adult terms in URLs/search queries
    // without false positives on study words like "classic", "pass", "analysis", "cocktail", "peacock".
    private val adultKeywordRegexes: List<Regex> = listOf(
        Regex("""\b(porn|porno|pornhub|pornography|xxx|nsfw|hentai|xrated)\b"""),
        Regex("""\b(xvideos\d*|xnxx\d*|xhamster\d*|redtube|youporn|spankbang|brazzers|chaturbate|stripchat)\b"""),
        Regex("""\b(sexvideo|sexvideos|adultvideo|nudevideo|bluefilm|bfvideo|viralmms|sexmms|leakmms)\b"""),
        Regex("""\b(desisex|indiansex|hindisex|bhabhisex|auntysex|mallusex|tamilsex|telugusex|bengalisex|bhojpurisex|punjabisex|pakistanisex)\b"""),
        Regex("""\b(desiporn|indianporn|bhabhiporn|auntyporn|desixxx|indianxxx|hindixxx|malluxxx|bhabhixxx|auntyxxx)\b"""),
        Regex("""\b(chudai|chut|lund|bhabhichudai|desichudai|nangiphoto|nangivideo|gandivideo|gandifilm)\b"""),
        Regex("""\b(blowjob|handjob|milf|creampie|gangbang|deepthroat|camgirl|webcamgirl|erotica|boobs|pussy|dick|cock|fuck|fucking)\b"""),
        Regex("""\b(nudes|onlyfans|playboy|penthouse|escort|fap)\b""")
    )

    /**
     * Returns a short reason string if the URL/search query should be permanently blocked,
     * or null if it appears safe.
     */
    fun findBlockedReason(rawUrl: String): String? {
        if (rawUrl.isBlank()) return null

        val decoded = runCatching {
            URLDecoder.decode(rawUrl, StandardCharsets.UTF_8.name())
        }.getOrDefault(rawUrl)

        val normalized = decoded
            .lowercase()
            .replace("+", " ")
            .trim()

        // Extract host portion safely (works even when Chrome hides https://)
        val withoutScheme = normalized
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .removePrefix("m.")

        val host = withoutScheme
            .substringBefore("/")
            .substringBefore("?")
            .substringBefore("#")
            .substringBefore(":")
            .trim()

        // 1. Check adult TLDs
        if (host.isNotEmpty() && adultTlds.any { host.endsWith(it) }) {
            return "Blocked Adult TLD"
        }

        // 2. Check exact domain, subdomain, or dynamic mirror domain regex
        if (host.isNotEmpty()) {
            val matchedDomain = adultDomains.firstOrNull { domain ->
                host == domain || host.endsWith(".$domain")
            }
            if (matchedDomain != null) {
                return "Blocked Site: $matchedDomain"
            }
            for (mirrorRegex in mirrorDomainRegexes) {
                if (mirrorRegex.matches(host)) {
                    return "Blocked Mirror Site"
                }
            }
        }

        // 2.5 Check Devanagari / regional exact adult phrases
        if (regionalAdultPhrases.any { normalized.contains(it) }) {
            return "Regional Adult Content Detected"
        }

        // 3. Check whole URL / search query with word-boundary regexes
        val searchable = normalized
            .replace("-", " ")
            .replace("_", " ")
            .replace(".", " ")
            .replace("/", " ")
            .replace("?", " ")
            .replace("&", " ")
            .replace("=", " ")

        for (regex in adultKeywordRegexes) {
            if (regex.containsMatchIn(searchable)) {
                return "Adult Content Detected"
            }
        }

        return null
    }
}
