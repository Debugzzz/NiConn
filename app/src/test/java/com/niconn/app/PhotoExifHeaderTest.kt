package com.niconn.app

import com.niconn.service.NikonExifFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhotoExifHeaderTest {
    @Test
    fun `maps full nef tiff header to photo exif`() {
        val exif = parseExifHeader(NikonExifFixtures.buildTiffWithPhotoFields())

        assertEquals("400", exif?.iso)
        assertEquals("1/250", exif?.exposure)
        assertEquals("28/10", exif?.fNumber)
        assertEquals("50/1", exif?.focal)
        assertEquals("NIKON CORPORATION", exif?.make)
        assertEquals("NIKON Z50_2", exif?.model)
        assertEquals("NIKKOR Z DX 16-50mm f/3.5-6.3 VR", exif?.lens)
        assertEquals("2026:12:29 10:20:30", exif?.dateTime)
    }

    @Test
    fun `returns null when header has no exif`() {
        assertNull(parseExifHeader(ByteArray(64)))
        assertNull(parseExifHeader(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte())))
    }
}
