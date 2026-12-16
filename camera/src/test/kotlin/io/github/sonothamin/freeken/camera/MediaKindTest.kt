package io.github.sonothamin.freeken.camera

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MediaKindTest {
    @Test
    fun `classifies by extension, case-insensitively`() {
        assertEquals(MediaKind.PHOTO, MediaKind.fromName("A.JPG"))
        assertEquals(MediaKind.VIDEO, MediaKind.fromName("clip.Mp4"))
    }

    @Test
    fun `ignores other files`() {
        assertNull(MediaKind.fromName("readme.txt"))
        assertNull(MediaKind.fromName("noextension"))
    }
}
