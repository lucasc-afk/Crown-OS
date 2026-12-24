package com.nuvio.tv.iptv

import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader

/**
 * Streaming line-by-line M3U / M3U8 parser designed for low-RAM Android TV devices.
 * Parses #EXTINF attributes (tvg-id, tvg-name, tvg-logo, group-title), #EXTGRP,
 * #EXTVLCOPT:http-user-agent, and #EXTVLCOPT:http-referrer without loading the full file into memory.
 */
object M3uParser {

    private val ATTR_REGEX = Regex("""([a-zA-Z0-9_-]+)\s*=\s*"([^"]*)"""")

    private data class PendingMeta(
        var name: String = "",
        var logo: String = "",
        var group: String = "",
        var tvgId: String = "",
        var userAgent: String = "",
        var referrer: String = ""
    )

    fun parse(
        inputStream: InputStream,
        playlistId: String,
        forcedGroup: String? = null
    ): List<IptvChannel> {
        val channels = ArrayList<IptvChannel>(128)
        BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8), 16 * 1024).use { reader ->
            var pending: PendingMeta? = null
            var extGrpFallback = ""
            var orderIndex = 0

            while (true) {
                val rawLine = reader.readLine() ?: break
                val line = rawLine.trim()
                if (line.isEmpty()) continue

                when {
                    line.startsWith("#EXTINF:", ignoreCase = true) -> {
                        val attrs = HashMap<String, String>(6)
                        for (match in ATTR_REGEX.findAll(line)) {
                            attrs[match.groupValues[1].lowercase()] = match.groupValues[2].trim()
                        }
                        val commaIdx = line.lastIndexOf(',')
                        val displayName = if (commaIdx >= 0) line.substring(commaIdx + 1).trim() else ""
                        val existingUa = pending?.userAgent.orEmpty()
                        val existingRef = pending?.referrer.orEmpty()
                        pending = PendingMeta(
                            name = displayName.ifBlank { attrs["tvg-name"].orEmpty() },
                            logo = attrs["tvg-logo"].orEmpty(),
                            group = attrs["group-title"].orEmpty().ifBlank { extGrpFallback },
                            tvgId = attrs["tvg-id"].orEmpty(),
                            userAgent = existingUa,
                            referrer = existingRef
                        )
                    }

                    line.startsWith("#EXTGRP:", ignoreCase = true) -> {
                        val grp = line.substring(8).trim()
                        if (grp.isNotEmpty()) {
                            extGrpFallback = grp
                            val current = pending
                            if (current != null && current.group.isBlank()) {
                                current.group = grp
                            }
                        }
                    }

                    line.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
                        val opt = line.substring(11).trim()
                        val current = pending ?: PendingMeta().also { pending = it }
                        when {
                            opt.startsWith("http-user-agent=", ignoreCase = true) -> {
                                current.userAgent = opt.substring(16).trim()
                            }
                            opt.startsWith("http-referrer=", ignoreCase = true) -> {
                                current.referrer = opt.substring(14).trim()
                            }
                        }
                    }

                    line.startsWith("#") -> {
                        // Ignore other M3U comment/directive tags
                    }

                    isStreamUrl(line) -> {
                        val streamUrl = if (line.startsWith("//")) "https:$line" else line
                        val meta = pending ?: PendingMeta()
                        orderIndex++
                        val resolvedName = meta.name.ifBlank { "頻道 $orderIndex" }
                        val resolvedGroup = forcedGroup?.takeIf { it.isNotBlank() }
                            ?: meta.group.ifBlank { extGrpFallback.ifBlank { "未分類" } }
                        val stableKey = fnv1aHash(streamUrl)

                        channels.add(
                            IptvChannel(
                                id = "${playlistId}_${orderIndex}_$stableKey",
                                stableKey = stableKey,
                                playlistId = playlistId,
                                orderIndex = orderIndex,
                                name = resolvedName,
                                logoUrl = meta.logo,
                                groupName = resolvedGroup,
                                tvgId = meta.tvgId,
                                streamUrl = streamUrl,
                                userAgent = meta.userAgent,
                                referrer = meta.referrer
                            )
                        )
                        pending = null
                        extGrpFallback = ""
                    }
                }
            }
        }
        return channels
    }

    private fun isStreamUrl(line: String): Boolean {
        return line.startsWith("http://", ignoreCase = true) ||
            line.startsWith("https://", ignoreCase = true) ||
            line.startsWith("rtsp://", ignoreCase = true) ||
            line.startsWith("rtmp://", ignoreCase = true) ||
            line.startsWith("mms://", ignoreCase = true) ||
            line.startsWith("//")
    }

    fun fnv1aHash(input: String): String {
        var h = 0x811c9dc5.toInt()
        for (i in input.indices) {
            h = h xor input[i].code
            h *= 0x01000193
        }
        return (h.toLong() and 0xffffffffL).toString(36)
    }
}
