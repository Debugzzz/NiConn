package com.niconn.tools.params

import org.junit.Assert.assertEquals
import org.junit.Test

class ParamsFormatTest {
    @Test
    fun nullValueAlwaysDashes() {
        for (key in ParamKey.entries) {
            assertEquals("--", ParamsFormat.valueLabel(key, null, english = false))
            assertEquals("--", ParamsFormat.valueLabel(key, null, english = true))
        }
    }

    @Test
    fun apertureFormatting() {
        assertEquals("f/2.8", ParamsFormat.valueLabel(ParamKey.APERTURE, 280L))
        assertEquals("f/2", ParamsFormat.valueLabel(ParamKey.APERTURE, 200L))
        assertEquals("f/1.7", ParamsFormat.valueLabel(ParamKey.APERTURE, 170L))
        assertEquals("f/16", ParamsFormat.valueLabel(ParamKey.APERTURE, 1600L))
        assertEquals("--", ParamsFormat.valueLabel(ParamKey.APERTURE, 0xFFFFL))
    }

    @Test
    fun shutterFormattingUsesSharedHelpersAndUltraFastOption() {
        assertEquals("Bulb", ParamsFormat.valueLabel(ParamKey.SHUTTER, 0xFFFFFFFFL))
        assertEquals("Time", ParamsFormat.valueLabel(ParamKey.SHUTTER, 0xFFFFFFFDL))
        // ExposureTime 单位 1/10000 秒：40 -> 1/250s
        assertEquals("1/250s", ParamsFormat.valueLabel(ParamKey.SHUTTER, 40L))
        assertEquals("30s", ParamsFormat.valueLabel(ParamKey.SHUTTER, 300000L))
        assertEquals("--", ParamsFormat.valueLabel(ParamKey.SHUTTER, null))

        val noOption = ParamsUiState(
            connected = true,
            items = mapOf(ParamKey.SHUTTER to ParamItemState(rawValue = 2L)),
        )
        assertEquals("1/4000s", ParamsFormat.valueLabel(ParamKey.SHUTTER, 2L, noOption))
        val ultraFast = ParamsUiState(
            connected = true,
            items = mapOf(ParamKey.SHUTTER to ParamItemState(rawValue = 2L, options = listOf(1L, 2L))),
        )
        assertEquals("1/5000s", ParamsFormat.valueLabel(ParamKey.SHUTTER, 2L, ultraFast))
    }

    @Test
    fun shutterStateHintLabelsChineseAndEnglish() {
        assertEquals("当前：电子快门", ParamsFormat.shutterStateLabel(true, english = false))
        assertEquals("当前：机械快门", ParamsFormat.shutterStateLabel(false, english = false))
        assertEquals("当前：--", ParamsFormat.shutterStateLabel(null, english = false))
        assertEquals("Current: Electronic shutter", ParamsFormat.shutterStateLabel(true, english = true))
        assertEquals("Current: Mechanical shutter", ParamsFormat.shutterStateLabel(false, english = true))
        assertEquals("Current: --", ParamsFormat.shutterStateLabel(null, english = true))
    }

    @Test
    fun isoAndEvFormatting() {
        assertEquals("400", ParamsFormat.valueLabel(ParamKey.ISO, 400L))
        assertEquals("51200", ParamsFormat.valueLabel(ParamKey.ISO, 51200L))
        assertEquals("+0.3", ParamsFormat.valueLabel(ParamKey.EV, 333L))
        assertEquals("0.0", ParamsFormat.valueLabel(ParamKey.EV, 0L))
        assertEquals("-0.7", ParamsFormat.valueLabel(ParamKey.EV, -666L))
    }

    @Test
    fun whiteBalanceLabelsChineseAndEnglish() {
        val cases = listOf(
            0x0002L to ("自动" to "Auto"),
            0x0004L to ("日光" to "Daylight"),
            0x0005L to ("荧光灯" to "Fluorescent"),
            0x0006L to ("白炽灯" to "Incandescent"),
            0x0007L to ("闪光" to "Flash"),
            0x8010L to ("阴天" to "Cloudy"),
            0x8011L to ("背阴" to "Shade"),
            0x8012L to ("色温" to "Choose color temp"),
            0x8013L to ("手动预设" to "Preset manual"),
            0x8016L to ("自然光自动" to "Natural light auto"),
        )
        for ((raw, labels) in cases) {
            assertEquals(labels.first, ParamsFormat.valueLabel(ParamKey.WB, raw, english = false))
            assertEquals(labels.second, ParamsFormat.valueLabel(ParamKey.WB, raw, english = true))
        }
        assertEquals("0x9999", ParamsFormat.valueLabel(ParamKey.WB, 0x9999L, english = false))
    }

    @Test
    fun meteringLabelsChineseAndEnglish() {
        assertEquals("中央重点", ParamsFormat.valueLabel(ParamKey.METERING, 0x0002L, english = false))
        assertEquals("Center-weighted", ParamsFormat.valueLabel(ParamKey.METERING, 0x0002L, english = true))
        assertEquals("矩阵测光", ParamsFormat.valueLabel(ParamKey.METERING, 0x0003L, english = false))
        assertEquals("Matrix", ParamsFormat.valueLabel(ParamKey.METERING, 0x0003L, english = true))
        assertEquals("点测光", ParamsFormat.valueLabel(ParamKey.METERING, 0x0004L, english = false))
        assertEquals("Spot", ParamsFormat.valueLabel(ParamKey.METERING, 0x0004L, english = true))
        assertEquals("高光重点", ParamsFormat.valueLabel(ParamKey.METERING, 0x8010L, english = false))
        assertEquals("Highlight-weighted", ParamsFormat.valueLabel(ParamKey.METERING, 0x8010L, english = true))
    }

    @Test
    fun focusModeLabels() {
        assertEquals("AF-S", ParamsFormat.valueLabel(ParamKey.FOCUS_MODE, 0L))
        assertEquals("AF-C", ParamsFormat.valueLabel(ParamKey.FOCUS_MODE, 1L))
        assertEquals("AF-A", ParamsFormat.valueLabel(ParamKey.FOCUS_MODE, 5L))
        assertEquals("MF", ParamsFormat.valueLabel(ParamKey.FOCUS_MODE, 4L))
        assertEquals("--", ParamsFormat.valueLabel(ParamKey.FOCUS_MODE, 9L))
    }

    @Test
    fun focusAreaLabelsChineseAndEnglish() {
        val cases = listOf(
            0x8010L to ("单点 AF" to "Single-point AF"),
            0x8011L to ("自动区域 AF" to "Auto-area AF"),
            0x0002L to ("动态区域 AF (S)" to "Dynamic AF (S)"),
            0x8012L to ("3D 跟踪" to "3D-tracking"),
            0x8013L to ("动态区域 AF (M)" to "Dynamic AF (M)"),
            0x8014L to ("动态区域 AF (L)" to "Dynamic AF (L)"),
            0x8017L to ("针点 AF" to "Pinpoint AF"),
            0x8018L to ("宽区域 AF (S)" to "Wide-area AF (S)"),
            0x8019L to ("宽区域 AF (L)" to "Wide-area AF (L)"),
            0x801EL to ("宽区域 AF (C1)" to "Wide-area AF (C1)"),
            0x801FL to ("宽区域 AF (C2)" to "Wide-area AF (C2)"),
        )
        for ((raw, labels) in cases) {
            assertEquals(labels.first, ParamsFormat.valueLabel(ParamKey.FOCUS_AREA, raw, english = false))
            assertEquals(labels.second, ParamsFormat.valueLabel(ParamKey.FOCUS_AREA, raw, english = true))
        }
        assertEquals("0x8000", ParamsFormat.valueLabel(ParamKey.FOCUS_AREA, 0x8000L, english = false))
    }
}
