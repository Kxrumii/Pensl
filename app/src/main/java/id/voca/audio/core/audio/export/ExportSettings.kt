package id.voca.audio.core.audio.export

/** Format keluaran. [encoderMime] `null` = tidak lewat MediaCodec. */
enum class ExportCodec(val extension: String, val mimeType: String, val encoderMime: String?) {
    WAV("wav", "audio/wav", null),
    FLAC("flac", "audio/flac", "audio/flac"),
    AAC("m4a", "audio/mp4", "audio/mp4a-latm"),
    OPUS("ogg", "audio/ogg", "audio/opus"),
    MP3("mp3", "audio/mpeg", null),
}

enum class BitDepth { PCM16, PCM24, FLOAT32 }

/** Target loudness terintegrasi; `null` = tidak diubah. */
enum class LoudnessTarget(val lufs: Double?) {
    NONE(null),
    PODCAST(-16.0),
    STREAMING(-14.0),
    BROADCAST(-23.0),
}

/** Pilihan kanal keluaran saat ekspor atau konversi. */
enum class ChannelMode { SOURCE, STEREO, MONO }

/**
 * @property sampleRateHz 0 = sama dengan sumber
 * @property channels mode kanal keluaran ([ChannelMode.SOURCE] mempertahankan kanal sumber pada converter)
 * @property vbrQuality hanya MP3; `null` = CBR pada [bitrateKbps]
 * @property ceilingDbtp batas true peak; `null` = tanpa limiter
 */
data class ExportSettings(
    val codec: ExportCodec,
    val bitDepth: BitDepth = BitDepth.PCM16,
    val sampleRateHz: Int = 48_000,
    val channels: ChannelMode = ChannelMode.SOURCE,
    val bitrateKbps: Int = 192,
    val vbrQuality: Int? = null,
    val loudness: LoudnessTarget = LoudnessTarget.NONE,
    val ceilingDbtp: Double? = null,
) {
    val mono: Boolean get() = channels == ChannelMode.MONO
}

/** Pilihan yang sah per format. */
object ExportOptions {
    private const val OPUS_MIN_SDK = 29
    private const val DEFAULT_RATE = 48_000
    private const val DEFAULT_CEILING_DBTP = -1.0
    val vbrQualities = listOf(0, 2, 4)

    fun sampleRates(codec: ExportCodec): List<Int> = when (codec) {
        ExportCodec.WAV, ExportCodec.FLAC -> listOf(22_050, 44_100, 48_000, 96_000)
        ExportCodec.AAC, ExportCodec.MP3 -> listOf(44_100, 48_000)
        ExportCodec.OPUS -> listOf(48_000)
    }

    fun bitrates(codec: ExportCodec): List<Int> = when (codec) {
        ExportCodec.AAC -> listOf(96, 128, 192, 256, 320)
        ExportCodec.OPUS -> listOf(64, 96, 128, 192)
        ExportCodec.MP3 -> listOf(128, 192, 256, 320)
        ExportCodec.WAV, ExportCodec.FLAC -> emptyList()
    }

    fun bitDepths(codec: ExportCodec): List<BitDepth> =
        if (codec == ExportCodec.WAV) BitDepth.entries else listOf(BitDepth.PCM16)

    /** Mengganti nilai yang tidak bisa dilakukan formatnya dengan yang terdekat. */
    fun normalize(settings: ExportSettings): ExportSettings {
        val codec = settings.codec
        val rates = sampleRates(codec)
        return settings.copy(
            bitDepth = settings.bitDepth.takeIf { it in bitDepths(codec) } ?: BitDepth.PCM16,
            sampleRateHz = settings.sampleRateHz.takeIf { it == 0 || it in rates } ?: DEFAULT_RATE,
            bitrateKbps = bitrates(codec).minByOrNull { kotlin.math.abs(it - settings.bitrateKbps) }
                ?: settings.bitrateKbps,
            vbrQuality = settings.vbrQuality
                ?.takeIf { codec == ExportCodec.MP3 }
                ?.let { q -> vbrQualities.minBy { kotlin.math.abs(it - q) } },
            ceilingDbtp = settings.ceilingDbtp
                ?: DEFAULT_CEILING_DBTP.takeIf { settings.loudness != LoudnessTarget.NONE },
        )
    }

    /** Format yang bisa dipakai di perangkat ini. */
    fun codecs(sdkInt: Int, hasEncoder: (String) -> Boolean): List<ExportCodec> = ExportCodec.entries.filter { codec ->
        val mime = codec.encoderMime
        when {
            codec == ExportCodec.OPUS && sdkInt < OPUS_MIN_SDK -> false
            mime != null -> hasEncoder(mime)
            else -> true
        }
    }
}
