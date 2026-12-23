package dev.k3be.restv.data

import dev.k3be.restv.data.xtream.int
import dev.k3be.restv.data.xtream.str
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/** What the provider's file analysis says about a movie file (Xtream's info.video / info.audio). */
data class Probe(
    val width: Int = 0,
    val height: Int = 0,
    /** "Dolby Vision", "HDR10", "HLG"; null when the file is SDR or the provider didn't analyse it. */
    val hdr: String? = null,
    /** True when the provider described the video and it is plainly SDR. */
    val sdr: Boolean = false,
    val audioLang: String? = null,
    val audioCodec: String? = null,
    val channels: Int = 0,
    val atmos: Boolean = false,
) {
    companion object {
        fun parse(info: JsonObject): Probe? {
            val v = info["video"] as? JsonObject
            val a = info["audio"] as? JsonObject
            if (v == null && a == null) return null
            val transfer = v?.str("color_transfer")?.lowercase()
            val tag = v?.str("codec_tag_string")?.lowercase()
            val profile = v?.str("profile")?.lowercase().orEmpty()
            val sideData = (v?.get("side_data_list") as? JsonArray)?.toString()?.lowercase().orEmpty()
            val hdr = when {
                tag in listOf("dvhe", "dvh1", "dav1") || "dovi" in sideData || "dolby vision" in sideData || "dolby vision" in profile -> "Dolby Vision"
                transfer == "smpte2084" -> "HDR10"
                transfer == "arib-std-b67" -> "HLG"
                else -> null
            }
            val tags = a?.get("tags") as? JsonObject
            val aProfile = a?.str("profile")?.lowercase().orEmpty()
            return Probe(
                width = v?.int("width") ?: 0,
                height = v?.int("height") ?: 0,
                hdr = hdr,
                sdr = hdr == null && transfer != null,
                audioLang = tags?.str("language")?.lowercase(),
                audioCodec = a?.str("codec_name")?.lowercase(),
                channels = a?.int("channels") ?: 0,
                atmos = "atmos" in aProfile || "joc" in aProfile || "atmos" in (tags?.str("title")?.lowercase().orEmpty()),
            )
        }
    }
}

/**
 * The picture and sound of one version of a title, from its name (and the provider's file
 * analysis once loaded), with a [score] for ordering versions: resolution first, then HDR, but a
 * version without English sound drops below everything that has it.
 */
data class MediaSpec(
    /** 0 SD, 1 HD, 2 FHD, 3 4K. */
    val quality: Int,
    /** "Dolby Vision", "HDR10+", "HDR10", "HDR", "HLG", or null for SDR / unknown. */
    val hdr: String?,
    val atmos: Boolean,
    /** "DD+ 5.1", "TrueHD 7.1"… when known. */
    val audio: String?,
    /** true = English sound, false = another language only, null = not known (e.g. AR SUBS: original sound). */
    val english: Boolean?,
    /** The sound's language when known and not English, e.g. "German". */
    val audioLanguage: String? = null,
    val multiAudio: Boolean = false,
) {
    val score: Int get() {
        val hdrPts = when (hdr) { "Dolby Vision" -> 60; "HDR10+" -> 50; "HDR10", "HDR" -> 45; "HLG" -> 30; else -> 0 }
        val langPts = when (english) { true -> 0; null -> if (multiAudio) -10 else -30; false -> -250 }
        val surround = if (audio?.contains(Regex("""[5-7]\.1""")) == true) 10 else 0
        return quality * 100 + hdrPts + (if (atmos) 20 else 0) + surround + langPts
    }

    /** Short tags for chips and the details line: "4K", "Dolby Vision", "Atmos", "English". */
    fun tags(): List<String> = listOfNotNull(
        Naming.qualityLabel(quality) ?: "SD",
        hdr ?: "SDR",
        if (atmos) "Atmos" else null,
        audio?.takeIf { !atmos },
        when {
            english == true -> "English audio"
            multiAudio -> "Multi audio"
            english == false -> (audioLanguage ?: "No English") + " audio"
            else -> null
        },
    )
}

object MediaSpecs {
    private val dv = Regex("""(?i)(?<![A-Z])(DV|DOVI|DOLBY[\s._\-]*VISION)(?![A-Z])""")
    private val hdr10p = Regex("""(?i)HDR10\+|HDR10[\s._\-]*PLUS|(?<![A-Z])HDR\+""")
    private val hdr10 = Regex("""(?i)HDR[\s._\-]*10(?!\+)""")
    private val hdrAny = Regex("""(?i)(?<![A-Z])HDR(?![A-Z])""")
    private val hlg = Regex("""(?i)(?<![A-Z])HLG(?![A-Z])""")
    private val atmos = Regex("""(?i)ATMOS""")
    private val multi = Regex("""(?i)(?<![A-Z])(MULTI|DUAL)([\s._\-]*AUDIO)?(?![A-Z])""")
    // "ENG" on its own, or "English audio/dub"; not the word English in a title ("The English").
    private val engAudio = Regex("""(?i)(?<![A-Z])ENG(?![A-Z])|ENGLISH[\s._\-]*(AUDIO|DUB)""")
    private val codec = listOf(
        Regex("""(?i)TRUE[\s._\-]*HD""") to "TrueHD",
        Regex("""(?i)DTS[\s._\-]*(HD|X)""") to "DTS-HD",
        Regex("""(?i)(?<![A-Z])(DDP|DD\+|EAC3|E-AC-3)""") to "DD+",
        Regex("""(?i)(?<![A-Z])DTS(?![A-Z])""") to "DTS",
        Regex("""(?i)(?<![A-Z])(DD|AC3)(?![A-Z])""") to "DD",
    )
    private val channels = Regex("""(?<!\d)([257])[.\s]([01])(?!\d)""")

    private val languages = mapOf(
        "AR" to "Arabic", "ARA" to "Arabic", "FR" to "French", "DE" to "German", "GER" to "German", "GR" to "Greek",
        "GRE" to "Greek", "TR" to "Turkish", "ES" to "Spanish", "SP" to "Spanish", "IT" to "Italian", "IN" to "Hindi",
        "HI" to "Hindi", "KU" to "Kurdish", "KRD" to "Kurdish", "FA" to "Persian", "IR" to "Persian", "NL" to "Dutch",
        "PT" to "Portuguese", "RU" to "Russian", "PL" to "Polish", "SE" to "Swedish", "NO" to "Norwegian", "DK" to "Danish",
    )

    /** From the version's name and its category, e.g. "DE - Dune [4K HDR DDP5.1 MULTI]". */
    fun fromName(raw: String, categoryName: String?, quality: Int): MediaSpec {
        val text = Naming.normalize(raw + " " + (categoryName ?: ""))
        val hdr = when {
            dv.containsMatchIn(text) -> "Dolby Vision"
            hdr10p.containsMatchIn(text) -> "HDR10+"
            hdr10.containsMatchIn(text) -> "HDR10"
            hlg.containsMatchIn(text) -> "HLG"
            hdrAny.containsMatchIn(text) -> "HDR"
            else -> null
        }
        val c = codec.firstOrNull { it.first.containsMatchIn(text) }?.second
        val ch = channels.find(text)?.let { "${it.groupValues[1]}.${it.groupValues[2]}" }?.takeIf { it != "2.0" }
        val source = VodNaming.source(raw, categoryName)
        val lang = source?.substringBefore(' ')?.uppercase()
        val subs = source?.contains("SUB") == true
        val isMulti = multi.containsMatchIn(text) || source?.contains("MULTI") == true
        // "EN" as the source means English sound; so does an "ENG" tag in the name.
        val engTag = engAudio.containsMatchIn(text)
        val english = when {
            lang in listOf("EN", "ENG") && !subs -> true
            engTag -> true
            subs || lang == null || isMulti -> null
            else -> false
        }
        return MediaSpec(
            quality = quality,
            hdr = hdr,
            atmos = atmos.containsMatchIn(text),
            audio = listOfNotNull(c, ch).joinToString(" ").ifBlank { null },
            english = english,
            audioLanguage = if (english == false) languages[lang] ?: lang else null,
            multiAudio = isMulti,
        )
    }

    /** The provider's analysis wins where it says something the name doesn't. */
    fun merge(name: MediaSpec, p: Probe?): MediaSpec {
        p ?: return name
        val q = when {
            p.width >= 3200 || p.height >= 2000 -> 3
            p.height >= 1000 || p.width >= 1900 -> 2
            p.height >= 700 || p.width >= 1260 -> 1
            p.width > 0 -> 0
            else -> name.quality
        }
        val codec = when (p.audioCodec) { "eac3" -> "DD+"; "ac3" -> "DD"; "truehd" -> "TrueHD"; "dts" -> "DTS"; "aac" -> "AAC"; else -> null }
        val ch = when (p.channels) { 6 -> "5.1"; 8 -> "7.1"; else -> null }
        val lang = p.audioLang?.takeIf { it.isNotBlank() && it != "und" }
        val english = when {
            lang == null -> name.english
            lang.startsWith("en") -> true
            // Only the first sound track is described: a multi-audio copy may still have English.
            name.multiAudio || name.english == true -> name.english
            else -> false
        }
        return name.copy(
            quality = maxOf(q, if (p.width == 0) name.quality else 0),
            hdr = p.hdr ?: name.hdr.takeUnless { p.sdr },
            atmos = name.atmos || p.atmos,
            audio = listOfNotNull(codec, ch).joinToString(" ").ifBlank { null } ?: name.audio,
            english = english,
            audioLanguage = if (english == false) lang?.let { java.util.Locale.forLanguageTag(it).getDisplayLanguage(java.util.Locale.ENGLISH).ifBlank { null } } ?: name.audioLanguage else null,
        )
    }
}
