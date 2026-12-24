package id.voca.audio.ui.components

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import id.voca.audio.R
import id.voca.audio.ui.theme.VocaTokens

/** Pose kontekstual maskot stickman tanpa wajah Pensl. */
enum class StickmanPose {
    /** Duduk di garis margin kanan bawah sambil menggambar gelombang suara. */
    SITTING_DRAWING,

    /** Duduk santai beristirahat mendengarkan musik tanpa gelombang berlebih. */
    RESTING,

    /** Bersandar santai pada garis margin kanan sambil memegang pensil atau kapur. */
    LEANING,

    /** Duduk santai di samping tumpukan sketsa/folder untuk halaman Penyimpanan. */
    STORAGE,
}

/**
 * Maskot Pensl tanpa wajah (export Figma): proporsi dan pose identik antara tema terang
 * (Kertas & Pensil) dan gelap (Papan Tulis & Kapur), dengan tekstur halus 1,1.
 */
@Composable
fun PenslStickman(
    pose: StickmanPose,
    modifier: Modifier = Modifier,
) {
    val dark = VocaTokens.extras.dark
    val resId = when (pose) {
        StickmanPose.SITTING_DRAWING -> if (dark) R.drawable.mascot_about_chalk else R.drawable.mascot_about_pencil
        StickmanPose.RESTING -> if (dark) R.drawable.mascot_empty_chalk else R.drawable.mascot_empty_pencil
        StickmanPose.LEANING -> if (dark) R.drawable.mascot_appearance_chalk else R.drawable.mascot_appearance_pencil
        StickmanPose.STORAGE -> if (dark) R.drawable.mascot_storage_chalk else R.drawable.mascot_storage_pencil
    }
    Image(
        painter = painterResource(resId),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = modifier.clearAndSetSemantics {},
    )
}
