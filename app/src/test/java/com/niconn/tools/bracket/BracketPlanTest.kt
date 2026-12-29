package com.niconn.tools.bracket

import com.niconn.app.AppLanguage
import com.niconn.protocol.PtpDataCodec
import com.niconn.tools.bulb.BulbFormat
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BracketPlanTest {
    private var previousEnglish = false

    @Before
    fun setUp() {
        previousEnglish = AppLanguage.isEnglish.value
        AppLanguage.isEnglish.value = false
    }

    @After
    fun tearDown() {
        AppLanguage.isEnglish.value = previousEnglish
    }

    @Test
    fun `ae steps follow exposure ev step`() {
        val third = BracketPlan.aeSteps(null)
        assertEquals(
            listOf(0.3, 0.7, 1.0, 1.3, 1.7, 2.0, 2.3, 2.7, 3.0),
            third.map { it.ev },
        )
        assertEquals(
            listOf(2, 4, 6, 8, 10, 12, 14, 16, 18),
            third.map { it.code },
        )
        assertEquals(third, BracketPlan.aeSteps(2L))

        val half = BracketPlan.aeSteps(3L)
        assertEquals(
            listOf(0.5, 1.0, 1.5, 2.0, 2.5, 3.0),
            half.map { it.ev },
        )
        assertEquals(listOf(3, 6, 9, 12, 15, 18), half.map { it.code })

        val full = BracketPlan.aeSteps(6L)
        assertEquals(listOf(1.0, 2.0, 3.0), full.map { it.ev })
        assertEquals(listOf(6, 12, 18), full.map { it.code })

        assertEquals(6, BracketPlan.aeStepCode(1.0))
        assertEquals(10, BracketPlan.aeStepCode(1.7))
        assertEquals(18, BracketPlan.aeStepCode(3.0))
        assertEquals(1.0, BracketPlan.aeStepEvFromCode(6L) ?: 0.0, 0.0)
        assertEquals(2.7, BracketPlan.aeStepEvFromCode(16L) ?: 0.0, 0.0)
        assertNull(BracketPlan.aeStepEvFromCode(99L))
        assertNull(BracketPlan.aeStepEvFromCode(null))
        assertEquals("±1.0 EV", BracketPlan.aeStepLabel(1.0))
    }

    @Test
    fun `normalizes ae count for large step`() {
        assertEquals(5, BracketPlan.normalizeAeCount(7, 2.0))
        assertEquals(5, BracketPlan.normalizeAeCount(9, 3.0))
        assertEquals(5, BracketPlan.normalizeAeCount(9, 2.7))
        assertEquals(5, BracketPlan.normalizeAeCount(5, 2.0))
        assertEquals(7, BracketPlan.normalizeAeCount(7, 1.7))
        assertEquals(9, BracketPlan.normalizeAeCount(9, 1.7))
        assertEquals(3, BracketPlan.normalizeAeCount(3, 2.0))
        assertTrue(BracketPlan.normalizeAeCount(4, 1.0) in listOf(3, 5, 7, 9))
        assertTrue(BracketPlan.normalizeAeCount(-1, 1.0) in listOf(3, 5, 7, 9))

        assertFalse(BracketPlan.isAeCountEnabled(7, 2.0))
        assertFalse(BracketPlan.isAeCountEnabled(9, 2.0))
        assertTrue(BracketPlan.isAeCountEnabled(5, 2.0))
        assertTrue(BracketPlan.isAeCountEnabled(7, 1.7))
        assertTrue(BracketPlan.isAeCountEnabled(9, 1.7))

        assertEquals(listOf(3, 5, 7, 9), BracketPlan.aeCountOptions())
        assertEquals(listOf(3, 5, 7, 9), BracketPlan.wbCountOptions())
        assertEquals(listOf(2, 3, 4, 5), BracketPlan.adlShotsOptions())
        assertEquals(listOf(1, 2, 3), BracketPlan.wbStepOptions())
        assertEquals(listOf(-1, 2, 3, 4, 5), BracketPlan.adlStepOptions())
        assertEquals(listOf(0, 1, 2, 3, 4), BracketPlan.factorOptions())
    }

    @Test
    fun `ae preview and shoot sequences respect order`() {
        val draft = BracketDraft(type = BracketType.AE, aeCount = 5, aeStepEv = 1.0)
        val preview = BracketPlan.previewSequence(draft)
        assertEquals(listOf(-2.0, -1.0, 0.0, 1.0, 2.0), preview.map { it.evOffset })
        assertEquals(
            listOf("-2.0 EV", "-1.0 EV", "0.0 EV", "+1.0 EV", "+2.0 EV"),
            preview.map { it.label },
        )
        assertEquals(
            listOf("-2.0", "-1.0", "0.0", "+1.0", "+2.0"),
            preview.map { it.shortLabel },
        )
        assertEquals(listOf(1, 2, 3, 4, 5), preview.map { it.position })
        assertEquals(listOf(false, false, true, false, false), preview.map { it.isBase })

        val shoot0 = BracketPlan.shootSequence(draft.copy(aeOrder = 0))
        assertEquals(listOf(0.0, -1.0, 1.0, -2.0, 2.0), shoot0.map { it.evOffset })
        assertEquals(listOf("0.0 EV", "-1.0 EV", "+1.0 EV", "-2.0 EV", "+2.0 EV"), shoot0.map { it.label })

        val shoot1 = BracketPlan.shootSequence(draft.copy(aeOrder = 1))
        assertEquals(listOf(-2.0, -1.0, 0.0, 1.0, 2.0), shoot1.map { it.evOffset })

        assertEquals(
            listOf(0.0, -0.5, 0.5),
            BracketPlan.aeShootOrder(3, 0.5, 0),
        )
        assertEquals(
            listOf(-0.5, 0.0, 0.5),
            BracketPlan.aeShootOrder(3, 0.5, 1),
        )
        assertEquals(
            listOf(-2.0, -1.0, 0.0, 1.0, 2.0),
            BracketPlan.aePreviewOffsets(5, 1.0),
        )
        // 7 张在步长 2.0 时归一为 5 张
        assertEquals(5, BracketPlan.previewSequence(BracketDraft(aeCount = 7, aeStepEv = 2.0)).size)

        assertEquals("0 → - → +", BracketPlan.aeOrderLabel(0))
        assertEquals("- → 0 → +", BracketPlan.aeOrderLabel(1))
    }

    @Test
    fun `wb sequences and adl sequences`() {
        val wb = BracketDraft(type = BracketType.WB, wbCount = 5, wbStep = 1)
        val wbPreview = BracketPlan.previewSequence(wb)
        assertEquals(listOf(-2, -1, 0, 1, 2), wbPreview.map { it.wbOffset })
        assertEquals(
            listOf("-2 档", "-1 档", "0 档", "+1 档", "+2 档"),
            wbPreview.map { it.label },
        )
        assertEquals(listOf("-2", "-1", "0", "+1", "+2"), wbPreview.map { it.shortLabel })
        assertEquals(listOf(false, false, true, false, false), wbPreview.map { it.isBase })

        val wbShoot = BracketPlan.shootSequence(wb)
        assertEquals(listOf(0, -1, 1, -2, 2), wbShoot.map { it.wbOffset })
        assertEquals(listOf("0 档", "-1 档", "+1 档", "-2 档", "+2 档"), wbShoot.map { it.label })

        val wbStep2 = BracketPlan.previewSequence(BracketDraft(type = BracketType.WB, wbCount = 3, wbStep = 2))
        assertEquals(listOf(-2, 0, 2), wbStep2.map { it.wbOffset })
        assertEquals(listOf("-2 档", "0 档", "+2 档"), wbStep2.map { it.label })

        val adl3 = BracketDraft(type = BracketType.ADL, adlShots = 3, adlStep = -1)
        val adlPreview = BracketPlan.previewSequence(adl3)
        assertEquals(listOf(0, 1, 2), adlPreview.map { it.adlLevel })
        assertEquals(listOf("关闭", "低", "标准"), adlPreview.map { it.label })
        assertEquals(listOf("关闭", "低", "标准"), adlPreview.map { it.shortLabel })
        assertEquals(listOf(true, false, false), adlPreview.map { it.isBase })
        assertEquals(adlPreview.map { it.label }, BracketPlan.shootSequence(adl3).map { it.label })
        assertEquals(adlPreview.map { it.adlLevel }, BracketPlan.shootSequence(adl3).map { it.adlLevel })

        val adl2 = BracketPlan.previewSequence(BracketDraft(type = BracketType.ADL, adlShots = 2, adlStep = 5))
        assertEquals(listOf(0, 5), adl2.map { it.adlLevel })
        assertEquals(listOf("关闭", "极高"), adl2.map { it.label })
        assertEquals(listOf("关闭", "极高"), adl2.map { it.shortLabel })

        val adl5 = BracketPlan.previewSequence(BracketDraft(type = BracketType.ADL, adlShots = 5, adlStep = -1))
        assertEquals(listOf("关闭", "低", "标准", "高", "极高"), adl5.map { it.label })

        assertEquals("极高", BracketPlan.adlItemLabel(5, 5))
        assertEquals("自动", BracketPlan.adlItemLabel(5, -1))
        assertNull(BracketPlan.adlItemLabel(4, 5))
    }

    @Test
    fun `pattern and adl wire codecs`() {
        assertEquals(0x0403, BracketPlan.patternForAeCount(3))
        assertEquals(0x0405, BracketPlan.patternForAeCount(5))
        assertEquals(0x0407, BracketPlan.patternForAeCount(7))
        assertEquals(0x0409, BracketPlan.patternForAeCount(9))
        assertEquals(3, BracketPlan.aeCountFromPattern(0x0403L))
        assertEquals(5, BracketPlan.aeCountFromPattern(0x0405L))
        assertEquals(7, BracketPlan.aeCountFromPattern(0x0407L))
        assertEquals(9, BracketPlan.aeCountFromPattern(0x0409L))
        assertNull(BracketPlan.aeCountFromPattern(0x0404L))
        assertNull(BracketPlan.aeCountFromPattern(0x0003L))
        assertNull(BracketPlan.aeCountFromPattern(0x0503L))
        assertNull(BracketPlan.aeCountFromPattern(0x1403L))
        assertNull(BracketPlan.aeCountFromPattern(null))

        assertEquals(0x0403, BracketPlan.patternForWbCount(3))
        assertEquals(0x0409, BracketPlan.patternForWbCount(9))
        assertEquals(5, BracketPlan.wbCountFromPattern(0x0405L))
        assertNull(BracketPlan.wbCountFromPattern(0x0006L))
        assertNull(BracketPlan.wbCountFromPattern(0x0005L))
        assertNull(BracketPlan.wbCountFromPattern(0x0505L))

        assertEquals(2, BracketPlan.adlShotsFromPattern(2L))
        assertEquals(3, BracketPlan.adlShotsFromPattern(3L))
        assertEquals(4, BracketPlan.adlShotsFromPattern(4L))
        assertEquals(5, BracketPlan.adlShotsFromPattern(5L))
        assertNull(BracketPlan.adlShotsFromPattern(1L))
        assertNull(BracketPlan.adlShotsFromPattern(6L))
        assertNull(BracketPlan.adlShotsFromPattern(null))

        assertEquals(0xFFFF, BracketPlan.adlStepWire(-1))
        assertEquals(2, BracketPlan.adlStepWire(2))
        assertEquals(5, BracketPlan.adlStepWire(5))
        assertEquals(-1, BracketPlan.adlStepFromWire(0xFFFFL))
        assertEquals(2, BracketPlan.adlStepFromWire(2L))
        assertEquals(3, BracketPlan.adlStepFromWire(3L))
        assertEquals(4, BracketPlan.adlStepFromWire(4L))
        assertEquals(5, BracketPlan.adlStepFromWire(5L))
        assertEquals(-1, BracketPlan.adlStepFromWire(0L))
        assertEquals(-1, BracketPlan.adlStepFromWire(6L))
        assertEquals(-1, BracketPlan.adlStepFromWire(null))

        assertEquals("自动", BracketPlan.adlStepLabel(-1))
        assertEquals("低", BracketPlan.adlStepLabel(2))
        assertEquals("标准", BracketPlan.adlStepLabel(3))
        assertEquals("高", BracketPlan.adlStepLabel(4))
        assertEquals("极高", BracketPlan.adlStepLabel(5))
        assertEquals("关闭", BracketPlan.adlLevelLabel(0))
        assertEquals("用户设定", BracketPlan.adlLevelLabel(5))
        assertEquals("1 档", BracketPlan.wbStepLabel(1))
        assertEquals("2 档", BracketPlan.wbStepLabel(2))
    }

    @Test
    fun `summary labels and mode helpers`() {
        assertEquals(
            "5 张 · 步长 ±1.0 EV",
            BracketPlan.summaryText(BracketDraft(type = BracketType.AE, aeCount = 5, aeStepEv = 1.0)),
        )
        assertEquals(
            "3 张 · 步长 1 档",
            BracketPlan.summaryText(BracketDraft(type = BracketType.WB, wbCount = 3, wbStep = 1)),
        )
        assertEquals(
            "2 张 · 自动",
            BracketPlan.summaryText(BracketDraft(type = BracketType.ADL, adlShots = 2)),
        )
        assertEquals(
            "2 张 · 极高",
            BracketPlan.summaryText(BracketDraft(type = BracketType.ADL, adlShots = 2, adlStep = 5)),
        )
        assertEquals(
            "2 张 · 低",
            BracketPlan.summaryText(BracketDraft(type = BracketType.ADL, adlShots = 2, adlStep = 2)),
        )
        assertEquals(
            "3 张 · 固定序列",
            BracketPlan.summaryText(BracketDraft(type = BracketType.ADL, adlShots = 3)),
        )

        assertEquals("+1.0", BracketPlan.evLabel(1.0))
        assertEquals("-1.0", BracketPlan.evLabel(-1.0))
        assertEquals("0.0", BracketPlan.evLabel(0.0))
        assertEquals("4", BracketPlan.estimateSeconds(2).toString())
        assertEquals("2", BracketPlan.estimateSeconds(0).toString())
        assertEquals("6", BracketPlan.estimateSeconds(3).toString())

        assertEquals("开启", BracketPlan.onOffLabel(true))
        assertEquals("关闭", BracketPlan.onOffLabel(false))

        assertEquals("曝光", BracketPlan.typeLabel(BracketType.AE))
        assertEquals("白平衡", BracketPlan.typeLabel(BracketType.WB))
        assertEquals("动态 D-Lighting", BracketPlan.typeLabel(BracketType.ADL))
        assertEquals("AE ONLY", BracketPlan.typeToken(BracketType.AE))
        assertEquals("WB", BracketPlan.typeToken(BracketType.WB))
        assertEquals("ADL", BracketPlan.typeToken(BracketType.ADL))

        assertEquals("闪光/速度", BracketPlan.factorLabel(0))
        assertEquals("闪光/速度/光圈", BracketPlan.factorLabel(1))
        assertEquals("闪光/光圈", BracketPlan.factorLabel(2))
        assertEquals("闪光", BracketPlan.factorLabel(3))
        assertEquals("闪光/ISO", BracketPlan.factorLabel(4))

        assertEquals("1/3 档", BracketPlan.evStepLabel(2L))
        assertEquals("1/3 档", BracketPlan.evStepLabel(null))
        assertEquals("1/2 档", BracketPlan.evStepLabel(3L))
        assertEquals("1 档", BracketPlan.evStepLabel(6L))

        assertEquals("M", BracketPlan.modeBadge(BulbFormat.MODE_M))
        assertEquals("P", BracketPlan.modeBadge(BulbFormat.MODE_P))
        assertEquals("A", BracketPlan.modeBadge(BulbFormat.MODE_A))
        assertEquals("S", BracketPlan.modeBadge(BulbFormat.MODE_S))
        assertEquals("AUTO", BracketPlan.modeBadge(BulbFormat.MODE_AUTO))
        assertEquals("SCN", BracketPlan.modeBadge(BulbFormat.MODE_SCENE))
        assertEquals("U1", BracketPlan.modeBadge(BulbFormat.MODE_U1))
        assertEquals("U2", BracketPlan.modeBadge(BulbFormat.MODE_U2))
        assertEquals("U3", BracketPlan.modeBadge(BulbFormat.MODE_U3))
        assertEquals("--", BracketPlan.modeBadge(0L))
        assertEquals("--", BracketPlan.modeBadge(null))

        assertEquals("手动 M", BracketPlan.modeName(BulbFormat.MODE_M))
        assertEquals("程序自动 P", BracketPlan.modeName(BulbFormat.MODE_P))
        assertEquals("光圈优先 A", BracketPlan.modeName(BulbFormat.MODE_A))
        assertEquals("快门优先 S", BracketPlan.modeName(BulbFormat.MODE_S))
        assertEquals("自动 AUTO", BracketPlan.modeName(BulbFormat.MODE_AUTO))
        assertEquals("场景 SCN", BracketPlan.modeName(BulbFormat.MODE_SCENE))
        assertEquals("用户模式 U1", BracketPlan.modeName(BulbFormat.MODE_U1))
        assertEquals("--", BracketPlan.modeName(null))

        assertTrue(BracketPlan.modeDesc(BulbFormat.MODE_M).contains("光圈与快门"))
        assertTrue(BracketPlan.modeDesc(BulbFormat.MODE_AUTO).contains("不支持自动包围"))
        assertTrue(BracketPlan.modeDesc(BulbFormat.MODE_SCENE).contains("不支持自动包围"))
        assertEquals("--", BracketPlan.modeDesc(null))

        assertTrue(BracketPlan.isPsamMode(BulbFormat.MODE_M))
        assertTrue(BracketPlan.isPsamMode(BulbFormat.MODE_P))
        assertTrue(BracketPlan.isPsamMode(BulbFormat.MODE_A))
        assertTrue(BracketPlan.isPsamMode(BulbFormat.MODE_S))
        assertFalse(BracketPlan.isPsamMode(BulbFormat.MODE_AUTO))
        assertFalse(BracketPlan.isPsamMode(BulbFormat.MODE_SCENE))
        assertFalse(BracketPlan.isPsamMode(BulbFormat.MODE_U1))
        assertFalse(BracketPlan.isPsamMode(null))
    }

    @Test
    fun `u modes resolve via user mode setting`() {
        // 非 U 模式原样返回 raw，忽略 userModeRaw
        assertEquals(BulbFormat.MODE_M, BracketPlan.resolveEffectiveMode(BulbFormat.MODE_M, 22L))
        assertEquals(BulbFormat.MODE_AUTO, BracketPlan.resolveEffectiveMode(BulbFormat.MODE_AUTO, 22L))
        assertNull(BracketPlan.resolveEffectiveMode(null, 22L))

        assertEquals(BulbFormat.MODE_SCENE, BracketPlan.resolveEffectiveMode(BulbFormat.MODE_U1, 0L))
        assertEquals(BulbFormat.MODE_SCENE, BracketPlan.resolveEffectiveMode(BulbFormat.MODE_U1, 18L))
        assertEquals(BulbFormat.MODE_P, BracketPlan.resolveEffectiveMode(BulbFormat.MODE_U1, 19L))
        assertEquals(BulbFormat.MODE_S, BracketPlan.resolveEffectiveMode(BulbFormat.MODE_U1, 20L))
        assertEquals(BulbFormat.MODE_A, BracketPlan.resolveEffectiveMode(BulbFormat.MODE_U1, 21L))
        assertEquals(BulbFormat.MODE_M, BracketPlan.resolveEffectiveMode(BulbFormat.MODE_U1, 22L))
        assertEquals(BulbFormat.MODE_AUTO, BracketPlan.resolveEffectiveMode(BulbFormat.MODE_U1, 23L))
        assertEquals(BulbFormat.MODE_A, BracketPlan.resolveEffectiveMode(BulbFormat.MODE_U2, 21L))
        assertEquals(BulbFormat.MODE_M, BracketPlan.resolveEffectiveMode(BulbFormat.MODE_U3, 22L))
        assertNull(BracketPlan.resolveEffectiveMode(BulbFormat.MODE_U1, 24L))
        assertNull(BracketPlan.resolveEffectiveMode(BulbFormat.MODE_U1, -1L))
        assertNull(BracketPlan.resolveEffectiveMode(BulbFormat.MODE_U1, null))

        assertTrue(BracketPlan.isPsamMode(BulbFormat.MODE_U1, 21L))
        assertTrue(BracketPlan.isPsamMode(BulbFormat.MODE_U1, 19L))
        assertTrue(BracketPlan.isPsamMode(BulbFormat.MODE_U1, 20L))
        assertTrue(BracketPlan.isPsamMode(BulbFormat.MODE_U1, 22L))
        assertFalse(BracketPlan.isPsamMode(BulbFormat.MODE_U1, null))
        assertFalse(BracketPlan.isPsamMode(BulbFormat.MODE_U1))
        assertFalse(BracketPlan.isPsamMode(BulbFormat.MODE_U1, 23L))
        assertFalse(BracketPlan.isPsamMode(BulbFormat.MODE_U1, 0L))

        assertTrue(BracketPlan.isMMode(BulbFormat.MODE_U1, 22L))
        assertTrue(BracketPlan.isMMode(BulbFormat.MODE_U3, 22L))
        assertTrue(BracketPlan.isMMode(BulbFormat.MODE_M))
        assertFalse(BracketPlan.isMMode(BulbFormat.MODE_U1, 21L))
        assertFalse(BracketPlan.isMMode(BulbFormat.MODE_U1, null))
        assertFalse(BracketPlan.isMMode(BulbFormat.MODE_A))

        assertEquals("用户模式 U1 · 光圈优先 A", BracketPlan.modeName(BulbFormat.MODE_U1, 21L))
        assertEquals("用户模式 U2 · 程序自动 P", BracketPlan.modeName(BulbFormat.MODE_U2, 19L))
        assertEquals("用户模式 U3 · 手动 M", BracketPlan.modeName(BulbFormat.MODE_U3, 22L))
        assertEquals("用户模式 U1 · 场景 SCN", BracketPlan.modeName(BulbFormat.MODE_U1, 5L))
        assertEquals("用户模式 U1 · 自动 AUTO", BracketPlan.modeName(BulbFormat.MODE_U1, 23L))
        assertEquals("用户模式 U1", BracketPlan.modeName(BulbFormat.MODE_U1, null))
        assertEquals("用户模式 U1", BracketPlan.modeName(BulbFormat.MODE_U1, 24L))
        assertEquals("手动 M", BracketPlan.modeName(BulbFormat.MODE_M, 22L))

        assertEquals("你决定光圈，相机匹配快门", BracketPlan.modeDesc(BulbFormat.MODE_U1, 21L))
        assertEquals("光圈与快门均由你决定", BracketPlan.modeDesc(BulbFormat.MODE_U1, 22L))
        assertEquals("场景模式不支持自动包围", BracketPlan.modeDesc(BulbFormat.MODE_U1, 0L))
        assertEquals("无法读取用户模式设置", BracketPlan.modeDesc(BulbFormat.MODE_U1, null))
        assertEquals("无法读取用户模式设置", BracketPlan.modeDesc(BulbFormat.MODE_U1, 24L))
        assertEquals("光圈与快门均由你决定", BracketPlan.modeDesc(BulbFormat.MODE_M, 21L))
    }

    @Test
    fun `prop desc supports uint8 int8 and range forms`() {
        // UINT8 枚举：0xD0C0 EnableBracketing，default 0 / current 1 / 枚举 [0, 1]
        val uint8 = byteArrayOf(
            0xC0.toByte(), 0xD0.toByte(), // prop code 0xD0C0
            0x02, 0x00, // UINT8
            0x01, // get/set
            0x00, // default 0
            0x01, // current 1
            0x02, // enumeration
            0x02, 0x00, // count 2
            0x00, // 0
            0x01, // 1
        )
        val uint8Desc = PtpDataCodec.parsePropDesc(uint8)!!
        assertEquals(0xD0C0, uint8Desc.code)
        assertEquals(0x0002, uint8Desc.dataType)
        assertTrue(uint8Desc.getSet)
        assertEquals(0L, uint8Desc.defaultValue)
        assertEquals(1L, uint8Desc.currentValue)
        assertEquals(listOf(0L, 1L), uint8Desc.values)

        // INT8 Range：default 0 / current -128 / min -128 / max 127 / step 1
        val int8Range = byteArrayOf(
            0x10, 0x50, // prop code 0x5010
            0x01, 0x00, // INT8
            0x01, // get/set
            0x00, // default 0
            0x80.toByte(), // current -128
            0x01, // range
            0x80.toByte(), // min -128
            0x7F, // max 127
            0x01, // step 1
        )
        val int8Desc = PtpDataCodec.parsePropDesc(int8Range)!!
        assertEquals(0x0001, int8Desc.dataType)
        assertEquals(0L, int8Desc.defaultValue)
        assertEquals(-128L, int8Desc.currentValue)
        assertTrue(int8Desc.values.isEmpty())

        // UINT16 Range（即使只填到一半也不能返回 null）
        val uint16Range = byteArrayOf(
            0x00, 0xD0.toByte(),
            0x04, 0x00, // UINT16
            0x01,
            0x00, 0x00, // default 0
            0x03, 0x00, // current 3
            0x01, // range
            0x00, 0x00, // min 0
            0x09, 0x00, // max 9
            0x01, 0x00, // step 1
        )
        val rangeDesc = PtpDataCodec.parsePropDesc(uint16Range)!!
        assertEquals(0xD000, rangeDesc.code)
        assertEquals(3L, rangeDesc.currentValue)
        assertTrue(rangeDesc.values.isEmpty())

        val truncatedRange = uint16Range.copyOfRange(0, uint16Range.size - 2)
        val truncatedDesc = PtpDataCodec.parsePropDesc(truncatedRange)!!
        assertEquals(3L, truncatedDesc.currentValue)
        assertTrue(truncatedDesc.values.isEmpty())
    }

    @Test
    fun `english labels switch with app language`() {
        AppLanguage.isEnglish.value = true
        assertEquals("Flash/Speed", BracketPlan.factorLabel(0))
        assertEquals("Exposure", BracketPlan.typeLabel(BracketType.AE))
        assertEquals("Auto", BracketPlan.adlStepLabel(-1))
        assertEquals("5 shots · Step ±1.0 EV", BracketPlan.summaryText(BracketDraft(aeCount = 5, aeStepEv = 1.0)))
        assertEquals("User Mode U1 · Aperture Priority A", BracketPlan.modeName(BulbFormat.MODE_U1, 21L))
        assertEquals("User Mode U1", BracketPlan.modeName(BulbFormat.MODE_U1, null))
        assertEquals("Could not read the user mode setting", BracketPlan.modeDesc(BulbFormat.MODE_U1, null))
        assertEquals("You set both aperture and shutter", BracketPlan.modeDesc(BulbFormat.MODE_U1, 22L))
    }
}
