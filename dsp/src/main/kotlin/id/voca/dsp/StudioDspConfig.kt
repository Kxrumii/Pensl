package id.voca.dsp

/**
 * Complete user-editable parameter set for the post-recording Studio DSP Chain.
 */
data class StudioDspConfig(
    val hpfEnabled: Boolean = true,
    val hpfCutoffHz: Double = HighPassFilter.DEFAULT_CUTOFF_HZ,
    val autoPreGainEnabled: Boolean = true,
    val preGainTargetLufs: Double = -20.0,
    val maxPreGainDb: Double = 24.0,
    val autoExpanderThreshold: Boolean = false,
    val expander: ExpanderConfig = ExpanderConfig(),
    val eqEnabled: Boolean = true,
    val lowBand: EqBandConfig,
    val midBand: EqBandConfig,
    val highBand: EqBandConfig,
    val deEsser: DeEsserConfig = DeEsserConfig(),
    val compressorEnabled: Boolean = true,
    val compressor: CompressorConfig,
    val targetLufs: Double = -16.0,
    val limiterCeilingDb: Double = PeakLimiter.DEFAULT_CEILING_DB,
)
