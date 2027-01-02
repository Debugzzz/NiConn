package com.niconn.service

import com.niconn.protocol.ConnectionMode
import com.niconn.protocol.MockCameraServer
import com.niconn.protocol.MockObject
import com.niconn.protocol.PtpIpSession
import com.niconn.protocol.generateClientUuid
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraInfoControllerTest {
    @Test
    fun `reads battery storage and lens from property commands`() = withServer { session ->
        val controller = CameraInfoController(session)
        assertEquals(100, controller.readBatteryPercent())

        val cards = controller.readStorageCards()
        assertEquals(1, cards?.size)
        val card = cards!!.first()
        assertEquals(0x00010001, card.storageId)
        assertEquals("NIKON Z50II", card.volumeLabel)
        assertEquals(256L * 1024 * 1024 * 1024, card.maxCapacityBytes)
        assertEquals(128L * 1024 * 1024 * 1024, card.freeSpaceBytes)
        assertEquals(1428L, card.photoCount)
        assertEquals(128L * 1024 * 1024 * 1024, card.usedBytes)
        assertEquals(false, card.locked)

        val lens = controller.readLens()
        assertEquals(true, lens.mounted)
        assertEquals(11, lens.lensId)
        assertEquals("NIKKOR Z DX 16-50mm f/3.5-6.3 VR", lens.model)
    }

    @Test
    fun `falls back to counting image handles when GetNumObjects unsupported`() = withServer(
        MockCameraServer(allowGetNumObjects = false),
    ) { session ->
        // 默认 3 个对象：JPEG、NEF、JPEG，按格式过滤去重后应为 3 张
        val card = CameraInfoController(session).readStorageCards()!!.first()
        assertEquals(3L, card.photoCount)
    }

    @Test
    fun `handles low battery and empty storage slots`() = withServer(
        MockCameraServer(batteryPercent = 35, storageIds = emptyList()),
    ) { session ->
        val controller = CameraInfoController(session)
        // 35 是规范里相机 3/4 格的档位值，显示应换算为 75%
        assertEquals(75, controller.readBatteryPercent())
        assertEquals(emptyList<StorageCardInfo>(), controller.readStorageCards())
    }

    @Test
    fun `maps quantized battery levels to four bar percentages`() {
        assertEquals(100, batteryPercentFromRaw(100))
        assertEquals(75, batteryPercentFromRaw(35))
        assertEquals(50, batteryPercentFromRaw(20))
        assertEquals(25, batteryPercentFromRaw(5))
        assertEquals(0, batteryPercentFromRaw(1))
        assertNull(batteryPercentFromRaw(-1))
        assertNull(batteryPercentFromRaw(101))
    }

    @Test
    fun `falls back to standard storage ids when vendor query unsupported`() = withServer(
        MockCameraServer(allowVendorStorageIds = false),
    ) { session ->
        val cards = CameraInfoController(session).readStorageCards()
        assertEquals(1, cards?.size)
        assertEquals(0x00010001, cards?.first()?.storageId)
    }

    @Test
    fun `ignores placeholder storage id when card is absent`() = withServer(
        MockCameraServer(storageIds = listOf(0x00010000)),
    ) { session ->
        val controller = CameraInfoController(session)
        assertEquals(emptyList<StorageCardInfo>(), controller.readStorageCards())
    }

    @Test
    fun `reports lens not mounted`() = withServer(
        MockCameraServer(lensSort = 0, lensId = 0),
    ) { session ->
        val lens = CameraInfoController(session).readLens()
        assertEquals(false, lens.mounted)
        assertNull(lens.model)
        assertNull(lens.lensId)
    }

    @Test
    fun `maps viltrox 35mm lens id to brand and model name`() = withServer(
        MockCameraServer(
            lensId = 2826,
            lensFocalMin = 3500,
            lensFocalMax = 3500,
            lensApertureMin = 170,
            lensApertureMax = 170,
        ),
    ) { session ->
        val lens = CameraInfoController(session).readLens()
        assertEquals(true, lens.mounted)
        assertEquals(2826, lens.lensId)
        assertEquals("Viltrox AF 35mm F1.7 Z", lens.model)
        assertNull(lens.fallbackLabel)
    }

    @Test
    fun `unknown lens id falls back to focal and aperture spec`() = withServer(
        MockCameraServer(
            lensId = 9999,
            lensFocalMin = 2500,
            lensFocalMax = 2500,
            lensApertureMin = 170,
            lensApertureMax = 170,
        ),
    ) { session ->
        val lens = CameraInfoController(session).readLens()
        assertEquals(true, lens.mounted)
        assertEquals(9999, lens.lensId)
        assertNull(lens.model)
        assertEquals("25mm f/1.7", lens.fallbackLabel)
    }

    @Test
    fun `formats zoom lens spec fallback`() {
        assertEquals("16-50mm f/3.5-6.3", LensSpecFormat.format(1600, 5000, 350, 630))
        assertEquals("70-200mm f/2.8", LensSpecFormat.format(7000, 20000, 280, 280))
        assertEquals("40mm f/2", LensSpecFormat.format(4000, 4000, 200, 200))
        assertEquals("50mm", LensSpecFormat.format(5000, 5000, null, null))
        assertEquals("f/1.8", LensSpecFormat.format(null, null, 180, 180))
        assertNull(LensSpecFormat.format(0, 0, 0, 0))
        assertNull(LensSpecFormat.format(null, null, null, null))
    }

    @Test
    fun `reads shutter count and lens from latest photo exif`() = withServer(
        MockCameraServer(
            objects = listOf(MockObject(7, 0x3801)),
            objectBytes = mapOf(
                7 to NikonExifFixtures.buildJpeg(
                    lensModel = "NIKKOR Z 50mm f/1.8 S",
                    shutter = 54321,
                ),
            ),
        ),
    ) { session ->
        val parsed = CameraInfoController(session).readLatestImageExif()
        assertEquals(54321L, parsed?.shutterCount)
        assertEquals("NIKKOR Z 50mm f/1.8 S", parsed?.lensModel)
    }

    @Test
    fun `latest photo exif is null when camera has no photos`() = withServer(
        MockCameraServer(objects = emptyList()),
    ) { session ->
        assertNull(CameraInfoController(session).readLatestImageExif())
    }

    @Test
    fun `falls back to legacy partial object read when extended read unsupported`() = withServer(
        MockCameraServer(
            objects = listOf(MockObject(3, 0x3000)),
            objectBytes = mapOf(
                3 to NikonExifFixtures.buildTiff(
                    lensModel = "NIKKOR Z 24-70mm f/4 S",
                    shutter = 8888,
                ),
            ),
            allowPartialObjectEx = false,
        ),
    ) { session ->
        val parsed = CameraInfoController(session).readLatestImageExif()
        assertTrue(parsed != null)
        assertEquals(8888L, parsed?.shutterCount)
        assertEquals("NIKKOR Z 24-70mm f/4 S", parsed?.lensModel)
    }

    private fun withServer(
        server: MockCameraServer = MockCameraServer(),
        block: suspend (PtpIpSession) -> Unit,
    ) = runBlocking {
        server.use { s ->
            val session = PtpIpSession()
            try {
                val info = session.connect(
                    host = "127.0.0.1",
                    port = s.port,
                    uuid = generateClientUuid(ConnectionMode.COMPUTER),
                    clientName = "Test",
                    mode = ConnectionMode.COMPUTER,
                    pairingPhase = false,
                )
                session.attachSession(info.sessionId)
                block(session)
            } finally {
                session.close()
            }
        }
    }
}
