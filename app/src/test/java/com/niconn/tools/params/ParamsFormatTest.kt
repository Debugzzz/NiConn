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

    @Test
    fun isoAutoAndHighLimitLabelsChineseAndEnglish() {
        assertEquals("关闭", ParamsFormat.valueLabel(ParamKey.ISO_AUTO, 0L, english = false))
        assertEquals("Off", ParamsFormat.valueLabel(ParamKey.ISO_AUTO, 0L, english = true))
        assertEquals("开启", ParamsFormat.valueLabel(ParamKey.ISO_AUTO, 1L, english = false))
        assertEquals("On", ParamsFormat.valueLabel(ParamKey.ISO_AUTO, 1L, english = true))
        assertEquals("0x0002", ParamsFormat.valueLabel(ParamKey.ISO_AUTO, 2L, english = false))
        assertEquals("0x0002", ParamsFormat.valueLabel(ParamKey.ISO_AUTO, 2L, english = true))

        assertEquals("51200", ParamsFormat.valueLabel(ParamKey.ISO_AUTO_HIGH_LIMIT, 51200L, english = false))
        assertEquals("51200", ParamsFormat.valueLabel(ParamKey.ISO_AUTO_HIGH_LIMIT, 51200L, english = true))
        assertEquals("100", ParamsFormat.valueLabel(ParamKey.ISO_AUTO_HIGH_LIMIT, 100L, english = false))
        assertEquals("204800", ParamsFormat.valueLabel(ParamKey.ISO_AUTO_HIGH_LIMIT, 204800L, english = true))
    }

    @Test
    fun isoAutoMinShutterFormattingEdgeCases() {
        assertEquals("自动", ParamsFormat.valueLabel(ParamKey.ISO_AUTO_MIN_SHUTTER, 0xFFFFFFFFL, english = false))
        assertEquals("Auto", ParamsFormat.valueLabel(ParamKey.ISO_AUTO_MIN_SHUTTER, 0xFFFFFFFFL, english = true))
        val cases = listOf(
            0x000107D0L to "1/2000s",
            0x00010001L to "1s",
            0x00020001L to "2s",
            0x001E0001L to "30s",
            0x000A0019L to "1/2.5s",
            0x000A0010L to "1/1.6s",
            0x000A000DL to "1/1.3s",
        )
        for ((raw, label) in cases) {
            assertEquals(label, ParamsFormat.valueLabel(ParamKey.ISO_AUTO_MIN_SHUTTER, raw, english = false))
            assertEquals(label, ParamsFormat.valueLabel(ParamKey.ISO_AUTO_MIN_SHUTTER, raw, english = true))
        }
        // 分子或分母为 0 时回退十六进制
        assertEquals("0x0010", ParamsFormat.valueLabel(ParamKey.ISO_AUTO_MIN_SHUTTER, 0x00000010L, english = false))
        assertEquals("0x10000", ParamsFormat.valueLabel(ParamKey.ISO_AUTO_MIN_SHUTTER, 0x00010000L, english = true))
    }

    @Test
    fun shutterTypeAndColorSpaceLabelsChineseAndEnglish() {
        val shutterCases = listOf(
            0L to ("机械快门" to "Mechanical"),
            1L to ("电子前帘" to "Front-curtain"),
            2L to ("自动" to "Auto"),
        )
        for ((raw, labels) in shutterCases) {
            assertEquals(labels.first, ParamsFormat.valueLabel(ParamKey.SHUTTER_TYPE, raw, english = false))
            assertEquals(labels.second, ParamsFormat.valueLabel(ParamKey.SHUTTER_TYPE, raw, english = true))
        }
        assertEquals("0x0003", ParamsFormat.valueLabel(ParamKey.SHUTTER_TYPE, 3L, english = false))

        val colorCases = listOf(
            0L to "sRGB",
            1L to "Adobe RGB",
            100L to "BT.2100",
        )
        for ((raw, label) in colorCases) {
            assertEquals(label, ParamsFormat.valueLabel(ParamKey.COLOR_SPACE, raw, english = false))
            assertEquals(label, ParamsFormat.valueLabel(ParamKey.COLOR_SPACE, raw, english = true))
        }
        assertEquals("0x0002", ParamsFormat.valueLabel(ParamKey.COLOR_SPACE, 2L, english = false))

        assertEquals("SDR", ParamsFormat.valueLabel(ParamKey.TONE_MODE, 0L, english = false))
        assertEquals("SDR", ParamsFormat.valueLabel(ParamKey.TONE_MODE, 0L, english = true))
        assertEquals("HLG", ParamsFormat.valueLabel(ParamKey.TONE_MODE, 2L, english = false))
        assertEquals("HLG", ParamsFormat.valueLabel(ParamKey.TONE_MODE, 2L, english = true))
        assertEquals("0x0001", ParamsFormat.valueLabel(ParamKey.TONE_MODE, 1L, english = false))
    }

    @Test
    fun activeDLightingAndHdrLabelsChineseAndEnglish() {
        val adlCases = listOf(
            0L to ("关闭" to "Off"),
            2L to ("低" to "Low"),
            3L to ("标准" to "Normal"),
            4L to ("高" to "High"),
            5L to ("极高" to "Extra high"),
            0xFFFFL to ("自动" to "Auto"),
        )
        for ((raw, labels) in adlCases) {
            assertEquals(labels.first, ParamsFormat.valueLabel(ParamKey.ACTIVE_D_LIGHTING, raw, english = false))
            assertEquals(labels.second, ParamsFormat.valueLabel(ParamKey.ACTIVE_D_LIGHTING, raw, english = true))
        }
        assertEquals("0x0001", ParamsFormat.valueLabel(ParamKey.ACTIVE_D_LIGHTING, 1L, english = false))

        val hdrModeCases = listOf(
            0L to ("关闭" to "Off"),
            1L to ("开启（单张）" to "On (single photo)"),
            0x101L to ("开启（连续）" to "On (continuous)"),
        )
        for ((raw, labels) in hdrModeCases) {
            assertEquals(labels.first, ParamsFormat.valueLabel(ParamKey.HDR_MODE, raw, english = false))
            assertEquals(labels.second, ParamsFormat.valueLabel(ParamKey.HDR_MODE, raw, english = true))
        }
        assertEquals("0x0002", ParamsFormat.valueLabel(ParamKey.HDR_MODE, 2L, english = false))
        assertEquals("0x0002", ParamsFormat.valueLabel(ParamKey.HDR_MODE, 2L, english = true))

        val hdrStrengthCases = listOf(
            2L to ("低" to "Low"),
            3L to ("标准" to "Normal"),
            4L to ("高" to "High"),
            5L to ("极高" to "Extra high"),
            0xFFFFL to ("自动" to "Auto"),
        )
        for ((raw, labels) in hdrStrengthCases) {
            assertEquals(labels.first, ParamsFormat.valueLabel(ParamKey.HDR_STRENGTH, raw, english = false))
            assertEquals(labels.second, ParamsFormat.valueLabel(ParamKey.HDR_STRENGTH, raw, english = true))
        }
        assertEquals("0x0001", ParamsFormat.valueLabel(ParamKey.HDR_STRENGTH, 1L, english = false))
    }

    @Test
    fun imageSizeLabelsUseStateOptionLabels() {
        val state = ParamsUiState(
            connected = true,
            items = mapOf(
                ParamKey.IMAGE_SIZE to ParamItemState(
                    rawValue = 0L,
                    optionLabels = mapOf(
                        0L to "L (5568×3712)",
                        1L to "M (4176×2784)",
                        2L to "S (2784×1856)",
                    ),
                ),
            ),
        )
        assertEquals("L (5568×3712)", ParamsFormat.valueLabel(ParamKey.IMAGE_SIZE, 0L, state, english = false))
        assertEquals("L (5568×3712)", ParamsFormat.valueLabel(ParamKey.IMAGE_SIZE, 0L, state, english = true))
        assertEquals("M (4176×2784)", ParamsFormat.valueLabel(ParamKey.IMAGE_SIZE, 1L, state, english = false))
        assertEquals("S (2784×1856)", ParamsFormat.valueLabel(ParamKey.IMAGE_SIZE, 2L, state, english = true))
        assertEquals("--", ParamsFormat.valueLabel(ParamKey.IMAGE_SIZE, 3L, state, english = false))
        assertEquals("--", ParamsFormat.valueLabel(ParamKey.IMAGE_SIZE, 0L, ParamsUiState(), english = true))
        assertEquals("--", ParamsFormat.valueLabel(ParamKey.IMAGE_SIZE, 0L, state = null, english = false))
    }

    @Test
    fun compressionLabelsChineseAndEnglish() {
        val compressionCases = listOf(
            0L to ("JPEG 基本" to "JPEG Basic"),
            2L to ("JPEG 标准" to "JPEG Normal"),
            4L to ("JPEG 精细" to "JPEG Fine"),
            7L to ("RAW" to "RAW"),
            8L to ("RAW+JPEG 基本" to "RAW+JPEG Basic"),
            10L to ("RAW+JPEG 标准" to "RAW+JPEG Normal"),
            12L to ("RAW+JPEG 精细" to "RAW+JPEG Fine"),
        )
        for ((raw, labels) in compressionCases) {
            assertEquals(labels.first, ParamsFormat.valueLabel(ParamKey.COMPRESSION, raw, english = false))
            assertEquals(labels.second, ParamsFormat.valueLabel(ParamKey.COMPRESSION, raw, english = true))
        }
        assertEquals("0x0003", ParamsFormat.valueLabel(ParamKey.COMPRESSION, 3L, english = false))
        assertEquals("0x0003", ParamsFormat.valueLabel(ParamKey.COMPRESSION, 3L, english = true))

        val rawCompressionCases = listOf(
            0L to ("无损压缩" to "Lossless compressed"),
            3L to ("高效率★" to "High efficiency★"),
            4L to ("高效率" to "High efficiency"),
        )
        for ((raw, labels) in rawCompressionCases) {
            assertEquals(labels.first, ParamsFormat.valueLabel(ParamKey.RAW_COMPRESSION, raw, english = false))
            assertEquals(labels.second, ParamsFormat.valueLabel(ParamKey.RAW_COMPRESSION, raw, english = true))
        }
        assertEquals("0x0001", ParamsFormat.valueLabel(ParamKey.RAW_COMPRESSION, 1L, english = false))
        assertEquals("0x0001", ParamsFormat.valueLabel(ParamKey.RAW_COMPRESSION, 1L, english = true))
    }

    @Test
    fun noiseReductionAndLensLabelsChineseAndEnglish() {
        val noiseReductionCases = listOf(
            0L to ("关闭" to "Off"),
            1L to ("开启" to "On"),
        )
        for ((raw, labels) in noiseReductionCases) {
            assertEquals(labels.first, ParamsFormat.valueLabel(ParamKey.NOISE_REDUCTION, raw, english = false))
            assertEquals(labels.second, ParamsFormat.valueLabel(ParamKey.NOISE_REDUCTION, raw, english = true))
        }
        assertEquals("0x0002", ParamsFormat.valueLabel(ParamKey.NOISE_REDUCTION, 2L, english = false))

        val levelsCases = listOf(
            0L to ("关闭" to "Off"),
            2L to ("低" to "Low"),
            3L to ("标准" to "Normal"),
            4L to ("高" to "High"),
        )
        for ((raw, labels) in levelsCases) {
            assertEquals(labels.first, ParamsFormat.valueLabel(ParamKey.NOISE_REDUCTION_HI_ISO, raw, english = false))
            assertEquals(labels.second, ParamsFormat.valueLabel(ParamKey.NOISE_REDUCTION_HI_ISO, raw, english = true))
            assertEquals(labels.first, ParamsFormat.valueLabel(ParamKey.VIGNETTE_CONTROL, raw, english = false))
            assertEquals(labels.second, ParamsFormat.valueLabel(ParamKey.VIGNETTE_CONTROL, raw, english = true))
        }
        assertEquals("0x0001", ParamsFormat.valueLabel(ParamKey.NOISE_REDUCTION_HI_ISO, 1L, english = false))
        assertEquals("0x0001", ParamsFormat.valueLabel(ParamKey.VIGNETTE_CONTROL, 1L, english = true))

        val onOffCases = listOf(
            0L to ("关闭" to "Off"),
            1L to ("开启" to "On"),
        )
        for ((raw, labels) in onOffCases) {
            assertEquals(labels.first, ParamsFormat.valueLabel(ParamKey.AUTO_DISTORTION, raw, english = false))
            assertEquals(labels.second, ParamsFormat.valueLabel(ParamKey.AUTO_DISTORTION, raw, english = true))
            assertEquals(labels.first, ParamsFormat.valueLabel(ParamKey.DIFFRACTION_COMPENSATION, raw, english = false))
            assertEquals(labels.second, ParamsFormat.valueLabel(ParamKey.DIFFRACTION_COMPENSATION, raw, english = true))
        }
        assertHexLabel(ParamKey.AUTO_DISTORTION, 2L, "0x0002")
        assertHexLabel(ParamKey.DIFFRACTION_COMPENSATION, 2L, "0x0002")

        val vibrationCases = listOf(
            0L to ("关闭" to "Off"),
            1L to ("标准" to "Normal"),
            2L to ("运动" to "Sports"),
        )
        for ((raw, labels) in vibrationCases) {
            assertEquals(labels.first, ParamsFormat.valueLabel(ParamKey.VIBRATION_REDUCTION, raw, english = false))
            assertEquals(labels.second, ParamsFormat.valueLabel(ParamKey.VIBRATION_REDUCTION, raw, english = true))
        }
        assertEquals("0x0003", ParamsFormat.valueLabel(ParamKey.VIBRATION_REDUCTION, 3L, english = false))
    }

    private fun assertHexLabel(key: ParamKey, raw: Long, expected: String) {
        assertEquals(expected, ParamsFormat.valueLabel(key, raw, english = false))
        assertEquals(expected, ParamsFormat.valueLabel(key, raw, english = true))
    }

    @Test
    fun exposureAidLabelsChineseAndEnglish() {
        val evStepCases = listOf(
            2L to ("1/3 档" to "1/3 EV"),
            3L to ("1/2 档" to "1/2 EV"),
            6L to ("1 档" to "1 EV"),
        )
        for ((raw, labels) in evStepCases) {
            assertEquals(labels.first, ParamsFormat.valueLabel(ParamKey.EXPOSURE_EV_STEP, raw, english = false))
            assertEquals(labels.second, ParamsFormat.valueLabel(ParamKey.EXPOSURE_EV_STEP, raw, english = true))
        }
        assertHexLabel(ParamKey.EXPOSURE_EV_STEP, 1L, "0x0001")

        val isoStepCases = listOf(
            2L to ("1/3 档" to "1/3 EV"),
            6L to ("1 档" to "1 EV"),
        )
        for ((raw, labels) in isoStepCases) {
            assertEquals(labels.first, ParamsFormat.valueLabel(ParamKey.ISO_STEP, raw, english = false))
            assertEquals(labels.second, ParamsFormat.valueLabel(ParamKey.ISO_STEP, raw, english = true))
        }
        assertHexLabel(ParamKey.ISO_STEP, 3L, "0x0003")

        val delayCases = listOf(
            0L to ("关闭" to "Off"),
            2L to ("0.2 秒" to "0.2 s"),
            5L to ("0.5 秒" to "0.5 s"),
            10L to ("1 秒" to "1 s"),
            20L to ("2 秒" to "2 s"),
            30L to ("3 秒" to "3 s"),
        )
        for ((raw, labels) in delayCases) {
            assertEquals(labels.first, ParamsFormat.valueLabel(ParamKey.EXPOSURE_DELAY, raw, english = false))
            assertEquals(labels.second, ParamsFormat.valueLabel(ParamKey.EXPOSURE_DELAY, raw, english = true))
        }
        assertHexLabel(ParamKey.EXPOSURE_DELAY, 1L, "0x0001")

        val flickerReductionCases = listOf(
            0L to ("关闭" to "Off"),
            1L to ("开启" to "On"),
        )
        for ((raw, labels) in flickerReductionCases) {
            assertEquals(labels.first, ParamsFormat.valueLabel(ParamKey.FLICKER_REDUCTION, raw, english = false))
            assertEquals(labels.second, ParamsFormat.valueLabel(ParamKey.FLICKER_REDUCTION, raw, english = true))
        }
        assertHexLabel(ParamKey.FLICKER_REDUCTION, 2L, "0x0002")

        val flickerFrequencyCases = listOf(
            0L to ("50 Hz" to "50 Hz"),
            1L to ("60 Hz" to "60 Hz"),
            0xFFL to ("自动" to "Auto"),
        )
        for ((raw, labels) in flickerFrequencyCases) {
            assertEquals(labels.first, ParamsFormat.valueLabel(ParamKey.FLICKER_FREQUENCY, raw, english = false))
            assertEquals(labels.second, ParamsFormat.valueLabel(ParamKey.FLICKER_FREQUENCY, raw, english = true))
        }
        assertHexLabel(ParamKey.FLICKER_FREQUENCY, 2L, "0x0002")
    }

    @Test
    fun focusLabelsChineseAndEnglish() {
        val subjectDetectionCases = listOf(
            0L to ("关闭" to "Off"),
            1L to ("自动" to "Auto"),
            2L to ("人物" to "People"),
            3L to ("动物" to "Animal"),
            4L to ("车辆" to "Vehicle"),
            5L to ("鸟类" to "Birds"),
            6L to ("飞机" to "Airplanes"),
        )
        for ((raw, labels) in subjectDetectionCases) {
            assertEquals(labels.first, ParamsFormat.valueLabel(ParamKey.AF_SUBJECT_DETECTION, raw, english = false))
            assertEquals(labels.second, ParamsFormat.valueLabel(ParamKey.AF_SUBJECT_DETECTION, raw, english = true))
        }
        assertHexLabel(ParamKey.AF_SUBJECT_DETECTION, 7L, "0x0007")

        val afCPriorityCases = listOf(
            0L to ("释放" to "Release"),
            2L to ("对焦+释放" to "Focus + release"),
            3L to ("对焦" to "Focus"),
        )
        for ((raw, labels) in afCPriorityCases) {
            assertEquals(labels.first, ParamsFormat.valueLabel(ParamKey.AF_C_PRIORITY, raw, english = false))
            assertEquals(labels.second, ParamsFormat.valueLabel(ParamKey.AF_C_PRIORITY, raw, english = true))
        }
        assertHexLabel(ParamKey.AF_C_PRIORITY, 1L, "0x0001")

        val afSPriorityCases = listOf(
            0L to ("释放" to "Release"),
            3L to ("对焦" to "Focus"),
        )
        for ((raw, labels) in afSPriorityCases) {
            assertEquals(labels.first, ParamsFormat.valueLabel(ParamKey.AF_S_PRIORITY, raw, english = false))
            assertEquals(labels.second, ParamsFormat.valueLabel(ParamKey.AF_S_PRIORITY, raw, english = true))
        }
        assertHexLabel(ParamKey.AF_S_PRIORITY, 1L, "0x0001")

        val lockOnCases = listOf(
            1L to ("高灵敏度" to "High"),
            2L to ("较高" to "Slightly high"),
            3L to ("标准" to "Normal"),
            4L to ("较低" to "Slightly low"),
            5L to ("低灵敏度" to "Low"),
        )
        for ((raw, labels) in lockOnCases) {
            assertEquals(labels.first, ParamsFormat.valueLabel(ParamKey.AF_LOCK_ON, raw, english = false))
            assertEquals(labels.second, ParamsFormat.valueLabel(ParamKey.AF_LOCK_ON, raw, english = true))
        }
        assertHexLabel(ParamKey.AF_LOCK_ON, 0L, "0x0000")

        for (key in listOf(ParamKey.WIDE_AREA_AF_C1, ParamKey.WIDE_AREA_AF_C2)) {
            assertEquals("15 × 3", ParamsFormat.valueLabel(key, 3843L, english = false))
            assertEquals("15 × 3", ParamsFormat.valueLabel(key, 3843L, english = true))
            assertEquals("3 × 7", ParamsFormat.valueLabel(key, 775L, english = false))
            assertEquals("3 × 7", ParamsFormat.valueLabel(key, 775L, english = true))
            assertEquals("1 × 1", ParamsFormat.valueLabel(key, 257L, english = false))
            assertEquals("5 × 11", ParamsFormat.valueLabel(key, 0x050BL, english = true))
        }
    }

    @Test
    fun flashLabelsChineseAndEnglish() {
        val flashModeCases = listOf(
            0L to ("TTL 闪光" to "TTL flash"),
            1L to ("手动闪光" to "Manual flash"),
        )
        for ((raw, labels) in flashModeCases) {
            assertEquals(labels.first, ParamsFormat.valueLabel(ParamKey.INTERNAL_FLASH_MODE, raw, english = false))
            assertEquals(labels.second, ParamsFormat.valueLabel(ParamKey.INTERNAL_FLASH_MODE, raw, english = true))
        }
        assertHexLabel(ParamKey.INTERNAL_FLASH_MODE, 2L, "0x0002")

        val flashCompensationCases = listOf(
            0L to "0.0 EV",
            -6L to "-1.0 EV",
            6L to "+1.0 EV",
            -3L to "-0.5 EV",
            3L to "+0.5 EV",
            -18L to "-3.0 EV",
            18L to "+3.0 EV",
        )
        for ((raw, label) in flashCompensationCases) {
            assertEquals(label, ParamsFormat.valueLabel(ParamKey.FLASH_COMPENSATION, raw, english = false))
            assertEquals(label, ParamsFormat.valueLabel(ParamKey.FLASH_COMPENSATION, raw, english = true))
        }

        val syncSpeedCases = listOf(
            0x800100FAL to ("1/250s（自动FP）" to "1/250s (auto FP)"),
            0x800100C8L to ("1/200s（自动FP）" to "1/200s (auto FP)"),
            0x000100C8L to ("1/200s" to "1/200s"),
            0x0001003CL to ("1/60s" to "1/60s"),
        )
        for ((raw, labels) in syncSpeedCases) {
            assertEquals(labels.first, ParamsFormat.valueLabel(ParamKey.FLASH_SYNC_SPEED, raw, english = false))
            assertEquals(labels.second, ParamsFormat.valueLabel(ParamKey.FLASH_SYNC_SPEED, raw, english = true))
        }

        val slowSpeedCases = listOf(
            0x0001003CL to "1/60s",
            0x00010001L to "1s",
            0x001E0001L to "30s",
            0x00020001L to "2s",
            0x0001000FL to "1/15s",
        )
        for ((raw, label) in slowSpeedCases) {
            assertEquals(label, ParamsFormat.valueLabel(ParamKey.FLASH_SLOW_SPEED_LIMIT, raw, english = false))
            assertEquals(label, ParamsFormat.valueLabel(ParamKey.FLASH_SLOW_SPEED_LIMIT, raw, english = true))
        }
    }

    @Test
    fun unknownNewParamValuesFallBackToHex() {
        val cases = listOf(
            ParamKey.COMPRESSION to (3L to "0x0003"),
            ParamKey.RAW_COMPRESSION to (1L to "0x0001"),
            ParamKey.NOISE_REDUCTION to (2L to "0x0002"),
            ParamKey.NOISE_REDUCTION_HI_ISO to (1L to "0x0001"),
            ParamKey.VIGNETTE_CONTROL to (1L to "0x0001"),
            ParamKey.AUTO_DISTORTION to (2L to "0x0002"),
            ParamKey.DIFFRACTION_COMPENSATION to (2L to "0x0002"),
            ParamKey.VIBRATION_REDUCTION to (3L to "0x0003"),
            ParamKey.EXPOSURE_EV_STEP to (1L to "0x0001"),
            ParamKey.ISO_STEP to (3L to "0x0003"),
            ParamKey.EXPOSURE_DELAY to (1L to "0x0001"),
            ParamKey.FLICKER_REDUCTION to (2L to "0x0002"),
            ParamKey.FLICKER_FREQUENCY to (2L to "0x0002"),
            ParamKey.AF_SUBJECT_DETECTION to (7L to "0x0007"),
            ParamKey.AF_C_PRIORITY to (1L to "0x0001"),
            ParamKey.AF_S_PRIORITY to (1L to "0x0001"),
            ParamKey.AF_LOCK_ON to (0L to "0x0000"),
            ParamKey.INTERNAL_FLASH_MODE to (2L to "0x0002"),
            ParamKey.FLASH_SYNC_SPEED to (0x0000003CL to "0x003C"),
            ParamKey.FLASH_SLOW_SPEED_LIMIT to (0x0000003CL to "0x003C"),
        )
        for ((key, case) in cases) {
            val (raw, expected) = case
            assertEquals("$key zh", expected, ParamsFormat.valueLabel(key, raw, english = false))
            assertEquals("$key en", expected, ParamsFormat.valueLabel(key, raw, english = true))
        }
    }
}
