package id.voca.audio.core.audio.export

import android.content.Intent
import android.content.pm.ServiceInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class ForegroundTypeTest {
    @Test
    fun below_api_29_has_no_type() {
        assertEquals(0, foregroundTypeFor(26))
        assertEquals(0, foregroundTypeFor(28))
    }

    @Test
    fun api_29_to_34_is_data_sync_only() {
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC, foregroundTypeFor(29))
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC, foregroundTypeFor(34))
    }

    @Test
    fun api_35_and_up_adds_media_processing() {
        val expected = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING or ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        assertEquals(0x2001, expected)
        assertEquals(expected, foregroundTypeFor(35))
        assertEquals(expected, foregroundTypeFor(36))
    }

    @Test
    fun a_folder_grant_also_covers_the_files_inside_it() {
        val read = Intent.FLAG_GRANT_READ_URI_PERMISSION
        val write = read or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        assertEquals(read, grantFlags(write = false, folder = false))
        assertEquals(write, grantFlags(write = true, folder = false))
        assertEquals(write or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION, grantFlags(write = true, folder = true))
    }
}
