package com.niconn.tools.bulb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BulbRecordCodecTest {
    @Test
    fun `encode and decode roundtrip with nulls and remote flag`() {
        val records = listOf(
            BulbRecord(
                timestampMs = 1_700_000_000_000L,
                exposureMs = 30_000L,
                modeRaw = BulbFormat.MODE_M,
                shutterRaw = BulbFormat.BULB_RAW,
                remoteBulb = true,
            ),
            BulbRecord(
                timestampMs = 1_699_999_999_000L,
                exposureMs = 12_500L,
                modeRaw = null,
                shutterRaw = null,
                remoteBulb = false,
            ),
        )
        val encoded = BulbRecordCodec.encode(records)
        assertEquals(
            "v1|1700000000000|30000|1|4294967295|1\n" +
                "v1|1699999999000|12500|||0",
            encoded,
        )
        assertEquals(records, BulbRecordCodec.decode(encoded))
    }

    @Test
    fun `decode ignores blank and malformed lines`() {
        val raw = listOf(
            "",
            "garbage",
            "v1|not-a-number|1000|||0",
            "v1|1000|-1|||0",
            "v1|1000|2000|1|10000|2",
            "v2|1000|2000|1|10000|1",
            "v1|1000|2000|||0",
            "v1|1000|3000|3||1|extra",
            "v1|1000|4000|3|40000|1",
        ).joinToString("\n")
        val decoded = BulbRecordCodec.decode(raw)
        assertEquals(
            listOf(
                BulbRecord(
                    timestampMs = 1000L,
                    exposureMs = 2000L,
                    modeRaw = null,
                    shutterRaw = null,
                    remoteBulb = false,
                ),
                BulbRecord(
                    timestampMs = 1000L,
                    exposureMs = 4000L,
                    modeRaw = 3L,
                    shutterRaw = 40_000L,
                    remoteBulb = true,
                ),
            ),
            decoded,
        )
    }

    @Test
    fun `decode handles null blank and caps at thirty records`() {
        assertTrue(BulbRecordCodec.decode(null).isEmpty())
        assertTrue(BulbRecordCodec.decode("").isEmpty())
        assertTrue(BulbRecordCodec.decode("   \n  ").isEmpty())

        val raw = (0 until 35).joinToString("\n") { index ->
            "v1|${1000 + index}|${2000 + index}|||0"
        }
        val decoded = BulbRecordCodec.decode(raw)
        assertEquals(30, decoded.size)
        assertEquals(1000L, decoded.first().timestampMs)
        assertEquals(1029L, decoded.last().timestampMs)
    }

    @Test
    fun `add prepends newest and caps at thirty`() {
        var records = emptyList<BulbRecord>()
        repeat(35) { index ->
            records = BulbRecordCodec.add(
                records,
                BulbRecord(timestampMs = index.toLong(), exposureMs = 1000L + index),
            )
        }
        assertEquals(BulbRecordCodec.MAX_RECORDS, records.size)
        assertEquals(34L, records.first().timestampMs)
        assertEquals(5L, records.last().timestampMs)
    }
}
