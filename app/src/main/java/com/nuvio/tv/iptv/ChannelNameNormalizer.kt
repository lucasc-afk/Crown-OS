package com.nuvio.tv.iptv

/**
 * Anti-false-positive channel name normalizer for smart deduplication.
 *
 * - Ignores whitespace, letter case, and quality/mirror suffixes such as [HD], (1080p),
 *   超清, 高清, 標清, 備用, 備份, 線路1, [Geo-blocked], [Not 24/7].
 * - STRICTLY preserves all channel numbers and distinguishing symbols ('+', '-', digits),
 *   guaranteeing CCTV-1 != CCTV-10 and CCTV-5 != CCTV-5+.
 */
object ChannelNameNormalizer {

    private val BRACKET_TAG_REGEX = Regex(
        """[\[\(\【\（]\s*(?:hd|fhd|uhd|sd|4k|8k|2k|1080p?|720p?|576p?|540p?|480p?|360p?|270p?|240p?|geo-?blocked|not\s*24/7|ipv4|ipv6|h\.?265|hevc|h\.?264|aac|超清|高清|標清|标清|流暢|流畅|藍光|蓝光|備用\d*|备用\d*|備份\d*|备份\d*|線路\d*|线路\d*|主線|主线|測試|测试)\s*[\]\)\】\）]""",
        RegexOption.IGNORE_CASE
    )

    private val TRAILING_QUALITY_REGEX = Regex(
        """(?:^|[\s_\-|/])(?:fhd|uhd|hd|sd|4k|8k|1080p|720p|576p|540p|480p|360p|270p|240p|超清|高清|標清|标清|流暢|流畅|藍光|蓝光|備用\d*|备用\d*|備份\d*|备份\d*|線路\d*|线路\d*|主線|主线|測試|测试)(?=$|[\s_\-|/])""",
        RegexOption.IGNORE_CASE
    )

    private val WHITESPACE_REGEX = Regex("""\s+""")

    fun normalize(rawName: String): String {
        if (rawName.isBlank()) return ""

        // Convert full-width ASCII characters (e.g., ＋, －, ０-９, Ａ-Ｚ) to half-width
        val sb = StringBuilder(rawName.length)
        for (ch in rawName) {
            when {
                ch == '\u3000' -> sb.append(' ')
                ch in '\uFF01'..'\uFF5E' -> sb.append((ch.code - 0xFEE0).toChar())
                else -> sb.append(ch)
            }
        }

        var s = sb.toString().lowercase().trim()

        // Strip known bracketed quality/status tags iteratively
        var prev: String
        do {
            prev = s
            s = BRACKET_TAG_REGEX.replace(s, " ").trim()
        } while (s != prev)

        // Strip standalone quality/mirror tokens without touching channel numbers or '+'/'-'
        do {
            prev = s
            s = TRAILING_QUALITY_REGEX.replace(s, " ").trim()
        } while (s != prev)

        // Remove all whitespace while strictly keeping digits, '+', '-', letters, and CJK
        s = WHITESPACE_REGEX.replace(s, "")
        // Trim only stray leading/trailing dashes/underscores (NEVER strip trailing '+')
        s = s.trim('-', '_', '|', '/')
        return s.ifBlank { rawName.lowercase().replace(WHITESPACE_REGEX, "") }
    }
}
