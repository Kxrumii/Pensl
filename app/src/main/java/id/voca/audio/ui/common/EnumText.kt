package id.voca.audio.ui.common

import androidx.annotation.StringRes
import id.voca.audio.R
import id.voca.audio.core.data.local.ReferenceType

@StringRes
fun ReferenceType.labelRes(): Int = when (this) {
    ReferenceType.NONE -> R.string.reference_type_none
    ReferenceType.PDF -> R.string.reference_type_pdf
    ReferenceType.IMAGE -> R.string.reference_type_image
    ReferenceType.AUDIO -> R.string.reference_type_audio
    ReferenceType.VIDEO -> R.string.reference_type_video
}
