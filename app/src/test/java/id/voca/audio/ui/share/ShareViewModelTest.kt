package id.voca.audio.ui.share

import org.junit.Assert.assertEquals
import org.junit.Test

class ShareViewModelTest {
    private val model = ShareViewModel()

    @Test
    fun a_share_reports_invalid_files_and_overflow_without_counting_duplicates() {
        val valid = List(101) { "content://a/$it" }
        model.offer(listOf(valid.first()))
        val result = model.offerFromIntent(
            valid + valid.first() + listOf("file:///music.wav", "content://own/private"),
            setOf("own"),
        )

        assertEquals(3, result)
        assertEquals(valid.take(100), model.state.value.asking)
    }

    @Test
    fun a_share_waits_for_the_choice() {
        model.offer(listOf("content://a/1", "content://a/2"))
        model.offer(listOf("content://a/2", "content://a/3"))
        model.offer(emptyList())

        assertEquals(listOf("content://a/1", "content://a/2", "content://a/3"), model.state.value.asking)
    }

    @Test
    fun the_choice_hands_the_files_to_one_screen() {
        model.offer(listOf("content://a/1"))
        model.toLibrary()
        model.offer(listOf("content://a/2"))
        model.toConverter()

        assertEquals(ShareState(forLibrary = listOf("content://a/1"), forConverter = listOf("content://a/2")), model.state.value)
    }

    @Test
    fun taken_files_leave_the_queue_and_later_ones_stay() {
        model.offer(listOf("content://a/1"))
        model.toConverter()
        val taken = model.state.value.forConverter
        model.offer(listOf("content://a/2"))
        model.toConverter()

        model.converterTook(taken)
        assertEquals(listOf("content://a/2"), model.state.value.forConverter)

        model.offer(listOf("content://a/3"))
        model.toLibrary()
        assertEquals(listOf("content://a/3"), model.libraryTook())
        assertEquals(emptyList<String>(), model.state.value.forLibrary)
    }

    @Test
    fun dismissing_forgets_the_offer() {
        model.offer(listOf("content://a/1"))

        model.dismiss()

        assertEquals(ShareState(), model.state.value)
    }
}
