package com.niconn.tools.params

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PictureControlRulesTest {
    private fun state(
        connected: Boolean = true,
        mode: ShootMode? = ShootMode.M,
        data: PictureControlData? = PictureControlData(base = 1),
        capability: PictureControlCapability? = null,
        item: Int? = 1,
        readOnly: Boolean = false,
        unsupported: Boolean = false,
        loaded: Boolean = data != null,
    ): ParamsUiState = ParamsUiState(
        connected = connected,
        loaded = connected,
        effectiveMode = mode,
        pictureControl = PictureControlState(
            loaded = loaded,
            item = item,
            data = data,
            capability = capability,
            readOnly = readOnly,
            unsupported = unsupported,
        ),
    )

    private fun spec(
        specs: List<PictureControlFieldSpec>,
        field: PictureControlField,
    ): PictureControlFieldSpec = specs.first { it.field == field }

    @Test
    fun lockReasonPriorityAndLoadingNotNull() {
        // 未连接最高优先级，即便同时 unsupported/SCENE/readOnly
        assertEquals(
            PictureControlLock.DISCONNECTED,
            PictureControlRules.lockReason(
                state(connected = false, mode = ShootMode.SCENE, readOnly = true, unsupported = true),
            ),
        )
        // 不支持优先于 SCENE 与只读
        assertEquals(
            PictureControlLock.UNSUPPORTED,
            PictureControlRules.lockReason(
                state(mode = ShootMode.SCENE, readOnly = true, unsupported = true),
            ),
        )
        // SCENE 优先于只读
        assertEquals(
            PictureControlLock.SCENE_MODE,
            PictureControlRules.lockReason(state(mode = ShootMode.SCENE, readOnly = true)),
        )
        assertEquals(
            PictureControlLock.SCENE_MODE,
            PictureControlRules.lockReason(state(mode = ShootMode.SCENE)),
        )
        assertEquals(
            PictureControlLock.CAMERA_READ_ONLY,
            PictureControlRules.lockReason(state(mode = ShootMode.M, readOnly = true)),
        )
        // 非 SCENE 模式可调
        for (mode in listOf(null, ShootMode.M, ShootMode.P, ShootMode.A, ShootMode.S, ShootMode.AUTO)) {
            assertNull("mode=$mode", PictureControlRules.lockReason(state(mode = mode)))
        }
        // loaded=false 且未 unsupported 属于加载中，不算锁定
        val loading = state(loaded = false, data = null)
        assertNull(PictureControlRules.lockReason(loading))
        assertFalse(PictureControlRules.isLocked(loading))

        assertTrue(PictureControlRules.isLocked(state(connected = false)))
        assertTrue(PictureControlRules.isLocked(state(mode = ShootMode.SCENE)))
        assertTrue(PictureControlRules.isLocked(state(readOnly = true)))
        assertTrue(PictureControlRules.isLocked(state(unsupported = true)))
    }

    @Test
    fun fieldValueAndWithFieldCoverAllFieldsAndPreserveOthers() {
        val curve = listOf<Byte>(1, 2, 3, 4)
        val original = PictureControlData(
            base = 2,
            registrationName = "CUSTOM",
            applyLevel = 10,
            quickSharpFlag = 1,
            quickSharp = 2,
            sharpening = 3,
            middleRangeSharpening = 4,
            clarity = 5,
            contrast = 6,
            brightness = 7,
            saturation = 8,
            hue = 9,
            filterEffects = 10,
            toning = 11,
            toningDensity = 12,
            customCurveFlag = 1,
            customCurveData = curve,
        )
        val newValues = mapOf(
            PictureControlField.APPLY_LEVEL to 70,
            PictureControlField.QUICK_SHARP_FLAG to 0,
            PictureControlField.QUICK_SHARP to -2,
            PictureControlField.SHARPENING to -12,
            PictureControlField.MIDDLE_RANGE_SHARPENING to -20,
            PictureControlField.CLARITY to 20,
            PictureControlField.CONTRAST to -12,
            PictureControlField.BRIGHTNESS to 6,
            PictureControlField.SATURATION to -6,
            PictureControlField.HUE to 12,
            PictureControlField.FILTER_EFFECTS to 4,
            PictureControlField.TONING to 9,
            PictureControlField.TONING_DENSITY to 28,
        )
        assertEquals(PictureControlField.entries.toSet(), newValues.keys)

        for ((field, value) in newValues) {
            assertEquals(value, PictureControlRules.fieldValue(PictureControlRules.withField(original, field, value), field))
        }

        for (field in PictureControlField.entries) {
            val newValue = newValues.getValue(field) + 1
            val updated = PictureControlRules.withField(original, field, newValue)
            assertEquals(newValue, PictureControlRules.fieldValue(updated, field))
            for (other in PictureControlField.entries) {
                if (other == field) continue
                assertEquals(
                    "changing $field modified $other",
                    PictureControlRules.fieldValue(original, other),
                    PictureControlRules.fieldValue(updated, other),
                )
            }
            assertEquals(original.base, updated.base)
            assertEquals(original.registrationName, updated.registrationName)
            assertEquals(original.customCurveFlag, updated.customCurveFlag)
            assertEquals(original.customCurveData, updated.customCurveData)
        }

        // 从零值数据逐项写入也能正确读回
        val empty = PictureControlData(base = 1)
        for (field in PictureControlField.entries) {
            val updated = PictureControlRules.withField(empty, field, 42)
            assertEquals(42, PictureControlRules.fieldValue(updated, field))
        }
    }

    @Test
    fun fieldSpecsEmptyWithoutData() {
        val capability = PictureControlCapability(flags = mapOf(PictureControlField.APPLY_LEVEL to 0x80))
        assertTrue(PictureControlRules.fieldSpecs(state(data = null)).isEmpty())
        assertTrue(PictureControlRules.fieldSpecs(state(data = null, capability = capability)).isEmpty())
        assertTrue(PictureControlRules.fieldSpecs(ParamsUiState()).isEmpty())
    }

    @Test
    fun flexibleColorBaseZeroHasNoAdjustableFields() {
        val flexibleData = PictureControlData(
            base = 0,
            registrationName = "Anime_1CHEN",
            sharpening = 5,
            middleRangeSharpening = 4,
            clarity = -9,
        )
        val allZeroCapability = PictureControlCapability(
            flags = PictureControlField.entries.associateWith { 0 },
        )

        // base=0 + 相机返回全 0 capability：无可用微调字段
        val withZeroCap = state(
            data = flexibleData,
            capability = allZeroCapability,
            item = 201,
        )
        assertTrue(PictureControlRules.isFlexibleColor(flexibleData))
        assertTrue(PictureControlRules.fieldSpecs(withZeroCap).isEmpty())
        assertFalse(PictureControlRules.hasAdjustableFields(withZeroCap))

        // base=0 + capability 缺失：也不回退静态字段
        val withNullCap = state(data = flexibleData, capability = null, item = 202)
        assertTrue(PictureControlRules.fieldSpecs(withNullCap).isEmpty())
        assertFalse(PictureControlRules.hasAdjustableFields(withNullCap))

        // base=0 但 capability 明确给出支持字段时仍按 capability 输出
        val supportedCap = PictureControlCapability(
            flags = mapOf(PictureControlField.SHARPENING to 0x80),
        )
        val supported = state(
            data = flexibleData,
            capability = supportedCap,
            item = 203,
        )
        assertEquals(
            listOf(PictureControlField.SHARPENING),
            PictureControlRules.fieldSpecs(supported).map { it.field },
        )
        assertTrue(PictureControlRules.hasAdjustableFields(supported))

        // 非 base=0：capability 全 0 时不可调；capability 缺失仍走静态回退
        val normalZeroCap = state(
            data = PictureControlData(base = 1),
            capability = allZeroCapability,
        )
        assertFalse(PictureControlRules.isFlexibleColor(PictureControlData(base = 1)))
        assertTrue(PictureControlRules.fieldSpecs(normalZeroCap).isEmpty())
        assertFalse(PictureControlRules.hasAdjustableFields(normalZeroCap))

        val normalFallback = state(data = PictureControlData(base = 1), capability = null)
        assertTrue(PictureControlRules.fieldSpecs(normalFallback).isNotEmpty())
        assertTrue(PictureControlRules.hasAdjustableFields(normalFallback))

        // 非零 base（含创意/自定义编号）都不是灵活颜色
        for (base in listOf(1, 4, 101, 120, 201)) {
            assertFalse("base $base", PictureControlRules.isFlexibleColor(PictureControlData(base = base)))
        }
    }

    @Test
    fun fieldSpecsFallbackColorStyleRangesAndOrder() {
        val specs = PictureControlRules.fieldSpecs(state(data = PictureControlData(base = 1)))
        assertEquals(
            listOf(
                PictureControlField.APPLY_LEVEL,
                PictureControlField.QUICK_SHARP_FLAG,
                PictureControlField.QUICK_SHARP,
                PictureControlField.SHARPENING,
                PictureControlField.MIDDLE_RANGE_SHARPENING,
                PictureControlField.CLARITY,
                PictureControlField.CONTRAST,
                PictureControlField.BRIGHTNESS,
                PictureControlField.SATURATION,
                PictureControlField.HUE,
            ),
            specs.map { it.field },
        )
        val apply = spec(specs, PictureControlField.APPLY_LEVEL)
        assertEquals(0, apply.min)
        assertEquals(100, apply.max)
        assertEquals(10, apply.step)
        assertFalse(apply.autoAllowed)
        assertFalse(apply.ignored)
        assertTrue(apply.enabled)

        val flag = spec(specs, PictureControlField.QUICK_SHARP_FLAG)
        assertEquals(0, flag.min)
        assertEquals(1, flag.max)
        assertEquals(1, flag.step)
        assertEquals(listOf(0, 1), flag.enumValues)
        assertFalse(flag.autoAllowed)

        val quick = spec(specs, PictureControlField.QUICK_SHARP)
        assertEquals(-2, quick.min)
        assertEquals(2, quick.max)
        assertEquals(1, quick.step)
        assertTrue(quick.enabled)
        assertFalse(quick.ignored)

        val expectedRanges = mapOf(
            PictureControlField.SHARPENING to (-12..36),
            PictureControlField.MIDDLE_RANGE_SHARPENING to (-20..20),
            PictureControlField.CLARITY to (-20..20),
            PictureControlField.CONTRAST to (-12..12),
            PictureControlField.BRIGHTNESS to (-6..6),
            PictureControlField.SATURATION to (-12..12),
            PictureControlField.HUE to (-12..12),
        )
        for ((field, range) in expectedRanges) {
            val s = spec(specs, field)
            assertEquals(field.name, range.first, s.min)
            assertEquals(field.name, range.last, s.max)
            assertEquals(1, s.step)
            assertFalse(s.autoAllowed)
            assertTrue(s.enabled)
            assertFalse(s.ignored)
        }
    }

    @Test
    fun fieldSpecsFallbackMonochromeIncludesFilterAndToning() {
        for (base in listOf(4, 9, 10)) {
            val specs = PictureControlRules.fieldSpecs(state(data = PictureControlData(base = base, toning = 1)))
            assertTrue("base $base", specs.any { it.field == PictureControlField.FILTER_EFFECTS })
            assertTrue("base $base", specs.any { it.field == PictureControlField.TONING })
            assertTrue("base $base", specs.any { it.field == PictureControlField.TONING_DENSITY })

            val filter = spec(specs, PictureControlField.FILTER_EFFECTS)
            assertEquals(0, filter.min)
            assertEquals(4, filter.max)
            assertEquals(1, filter.step)
            assertEquals(listOf(0, 1, 2, 3, 4), filter.enumValues)
            assertEquals(listOf(0, 1, 2, 3, 4).first(), filter.min)
            assertEquals(listOf(0, 1, 2, 3, 4).last(), filter.max)
            assertTrue(filter.enabled)
            assertFalse(filter.ignored)

            val toning = spec(specs, PictureControlField.TONING)
            assertEquals(0, toning.min)
            assertEquals(9, toning.max)
            assertEquals(1, toning.step)
            assertEquals((0..9).toList(), toning.enumValues)

            val density = spec(specs, PictureControlField.TONING_DENSITY)
            assertEquals(0, density.min)
            assertEquals(28, density.max)
            assertEquals(1, density.step)
            assertTrue("toning=1 density enabled", density.enabled)
            assertFalse("toning=1 density not ignored", density.ignored)

            // 单色系亮度/饱和度/色相固定为 0
            for (field in listOf(
                PictureControlField.BRIGHTNESS,
                PictureControlField.SATURATION,
                PictureControlField.HUE,
            )) {
                val s = spec(specs, field)
                assertEquals("base $base $field min", 0, s.min)
                assertEquals("base $base $field max", 0, s.max)
            }
        }
        assertTrue(PictureControlRules.isMonochromeBase(4))
        assertTrue(PictureControlRules.isMonochromeBase(9))
        assertTrue(PictureControlRules.isMonochromeBase(10))
        for (base in listOf(0, 1, 2, 3, 5, 6, 7, 8, 11, 101, 113, 120, 201)) {
            assertFalse("base $base", PictureControlRules.isMonochromeBase(base))
        }
    }

    @Test
    fun fieldSpecsCapabilityFiltersFieldsAndSetsAutoAllowed() {
        val capability = PictureControlCapability(
            flags = mapOf(
                PictureControlField.APPLY_LEVEL to 0x80,
                PictureControlField.QUICK_SHARP to 0x81,
                PictureControlField.SHARPENING to 0x80,
                PictureControlField.CONTRAST to 0x01, // 未置 0x80：不可选
                PictureControlField.TONING to 0x81,
                PictureControlField.FILTER_EFFECTS to 0x80,
                PictureControlField.TONING_DENSITY to 0x01,
            ),
        )
        val specs = PictureControlRules.fieldSpecs(
            state(
                data = PictureControlData(base = 1, quickSharpFlag = 1),
                capability = capability,
            ),
        )
        // capability 支持 QUICK_SHARP 时保留 QUICK_SHARP_FLAG；其余仅输出 supports=true 的字段，按固定顺序
        assertEquals(
            listOf(
                PictureControlField.APPLY_LEVEL,
                PictureControlField.QUICK_SHARP_FLAG,
                PictureControlField.QUICK_SHARP,
                PictureControlField.SHARPENING,
                PictureControlField.FILTER_EFFECTS,
                PictureControlField.TONING,
            ),
            specs.map { it.field },
        )
        assertFalse(spec(specs, PictureControlField.APPLY_LEVEL).autoAllowed)
        assertFalse(spec(specs, PictureControlField.QUICK_SHARP_FLAG).autoAllowed)
        assertTrue(spec(specs, PictureControlField.QUICK_SHARP).autoAllowed)
        assertFalse(spec(specs, PictureControlField.SHARPENING).autoAllowed)
        assertFalse(spec(specs, PictureControlField.FILTER_EFFECTS).autoAllowed)
        assertTrue(spec(specs, PictureControlField.TONING).autoAllowed)
        assertNull(specs.firstOrNull { it.field == PictureControlField.CONTRAST })
        assertNull(specs.firstOrNull { it.field == PictureControlField.TONING_DENSITY })
        assertNull(specs.firstOrNull { it.field == PictureControlField.SATURATION })

        // 能力不支持 QuickSharp 时，QUICK_SHARP_FLAG 也不展示
        val emptyCapSpecs = PictureControlRules.fieldSpecs(
            state(
                data = PictureControlData(base = 4),
                capability = PictureControlCapability(),
            ),
        )
        assertEquals(emptyList<PictureControlField>(), emptyCapSpecs.map { it.field })

        // capability 支持时，颜色基也能出现滤镜/色调（如创意风格）
        val creativeCap = PictureControlCapability(
            flags = mapOf(
                PictureControlField.FILTER_EFFECTS to 0x80,
                PictureControlField.TONING to 0x80,
                PictureControlField.TONING_DENSITY to 0x81,
            ),
        )
        val creativeSpecs = PictureControlRules.fieldSpecs(
            state(data = PictureControlData(base = 117), capability = creativeCap),
        )
        assertEquals(
            listOf(
                PictureControlField.FILTER_EFFECTS,
                PictureControlField.TONING,
                PictureControlField.TONING_DENSITY,
            ),
            creativeSpecs.map { it.field },
        )
        assertTrue(spec(creativeSpecs, PictureControlField.TONING_DENSITY).autoAllowed)

        // 能力支持 QuickSharp Auto，但 QuickSharpFlag=0 时仍不允许 Auto（规范 9.9.5）
        val flagOff = PictureControlRules.fieldSpecs(
            state(
                data = PictureControlData(base = 1, quickSharpFlag = 0),
                capability = capability,
            ),
        )
        assertFalse(spec(flagOff, PictureControlField.QUICK_SHARP).autoAllowed)

        // QuickSharpFlag 关闭时把 QuickSharp=Auto 归一为 0；Flag=0 时写 QuickSharp=Auto 也被归一
        val normalized = PictureControlRules.withField(
            PictureControlData(base = 1, quickSharpFlag = 1, quickSharp = PictureControlSpecs.AUTO_VALUE),
            PictureControlField.QUICK_SHARP_FLAG,
            0,
        )
        assertEquals(0, normalized.quickSharpFlag)
        assertEquals(0, normalized.quickSharp)
        val normalized2 = PictureControlRules.withField(
            PictureControlData(base = 1, quickSharpFlag = 0, quickSharp = 2),
            PictureControlField.QUICK_SHARP,
            PictureControlSpecs.AUTO_VALUE,
        )
        assertEquals(0, normalized2.quickSharp)

        // HLG 色调下锁定
        val hlgLock = PictureControlRules.lockReason(
            ParamsUiState(
                connected = true,
                loaded = true,
                effectiveMode = ShootMode.M,
                pictureControl = PictureControlState(loaded = true, hlgTone = true),
            ),
        )
        assertEquals(PictureControlLock.HLG_TONE, hlgLock)
    }

    @Test
    fun quickSharpFlagIgnoresThreeSharpeningFields() {
        val data = PictureControlData(
            base = 1,
            quickSharpFlag = 1,
            sharpening = 4,
            middleRangeSharpening = 4,
            clarity = 4,
        )
        val specs = PictureControlRules.fieldSpecs(state(data = data))
        for (field in listOf(
            PictureControlField.SHARPENING,
            PictureControlField.MIDDLE_RANGE_SHARPENING,
            PictureControlField.CLARITY,
        )) {
            val s = spec(specs, field)
            assertFalse("$field enabled", s.enabled)
            assertTrue("$field ignored", s.ignored)
        }
        val quick = spec(specs, PictureControlField.QUICK_SHARP)
        assertTrue(quick.enabled)
        assertFalse(quick.ignored)
        assertTrue("flag on allows auto in fallback", quick.autoAllowed)
        // 其它字段不受影响
        assertTrue(spec(specs, PictureControlField.CONTRAST).enabled)
        assertFalse(spec(specs, PictureControlField.CONTRAST).ignored)

        // flag=0 时三项均可用，且 fallback 下快速锐化不允许 Auto
        val offSpecs = PictureControlRules.fieldSpecs(
            state(data = data.copy(quickSharpFlag = 0)),
        )
        for (field in listOf(
            PictureControlField.SHARPENING,
            PictureControlField.MIDDLE_RANGE_SHARPENING,
            PictureControlField.CLARITY,
        )) {
            val s = spec(offSpecs, field)
            assertTrue(s.enabled)
            assertFalse(s.ignored)
        }
        assertFalse(spec(offSpecs, PictureControlField.QUICK_SHARP).autoAllowed)
    }

    @Test
    fun toningBwIgnoresToningDensityAndOthersEnableIt() {
        val bw = PictureControlRules.fieldSpecs(
            state(data = PictureControlData(base = 4, toning = 0)),
        )
        val bwDensity = spec(bw, PictureControlField.TONING_DENSITY)
        assertFalse(bwDensity.enabled)
        assertTrue(bwDensity.ignored)
        assertTrue(spec(bw, PictureControlField.TONING).enabled)
        assertFalse(spec(bw, PictureControlField.TONING).ignored)
        assertTrue(spec(bw, PictureControlField.FILTER_EFFECTS).enabled)

        for (toning in listOf(1, 2, 5, 9)) {
            val specs = PictureControlRules.fieldSpecs(
                state(data = PictureControlData(base = 4, toning = toning)),
            )
            val density = spec(specs, PictureControlField.TONING_DENSITY)
            assertTrue("toning=$toning enabled", density.enabled)
            assertFalse("toning=$toning ignored", density.ignored)
        }

        // capability 模式同样应用忽略规则
        val capability = PictureControlCapability(
            flags = mapOf(
                PictureControlField.TONING to 0x80,
                PictureControlField.TONING_DENSITY to 0x80,
            ),
        )
        val capBw = PictureControlRules.fieldSpecs(
            state(data = PictureControlData(base = 4, toning = 0), capability = capability),
        )
        val capDensity = spec(capBw, PictureControlField.TONING_DENSITY)
        assertFalse(capDensity.enabled)
        assertTrue(capDensity.ignored)
    }

    @Test
    fun cloudUnsupportedHintOnlyForZ50IIWithoutCloudBand() {
        assertTrue(
            PictureControlRules.shouldShowCloudUnsupportedHint(
                listOf(1, 8, 101, 201, 202, 203),
                "Nikon Z50II",
            ),
        )
        assertTrue(
            PictureControlRules.shouldShowCloudUnsupportedHint(
                listOf(1, 201),
                "Z50_2",
            ),
        )
        assertFalse(
            PictureControlRules.shouldShowCloudUnsupportedHint(
                listOf(1, 8, 101, 201),
                "Nikon Zf",
            ),
        )
        assertFalse(
            PictureControlRules.shouldShowCloudUnsupportedHint(
                listOf(1, 8, 101, 301, 302),
                "Nikon Z50II",
            ),
        )
        assertFalse(
            PictureControlRules.shouldShowCloudUnsupportedHint(
                emptyList(),
                "Nikon Z50II",
            ),
        )
        assertFalse(
            PictureControlRules.shouldShowCloudUnsupportedHint(
                listOf(1, 8, 201),
                null,
            ),
        )
    }

    @Test
    fun autoValueDoesNotDisableControls() {
        val data = PictureControlData(
            base = 1,
            quickSharpFlag = 0,
            sharpening = PictureControlSpecs.AUTO_VALUE,
            middleRangeSharpening = PictureControlSpecs.AUTO_VALUE,
            clarity = PictureControlSpecs.AUTO_VALUE,
            contrast = PictureControlSpecs.AUTO_VALUE,
            brightness = PictureControlSpecs.AUTO_VALUE,
            saturation = PictureControlSpecs.AUTO_VALUE,
            hue = PictureControlSpecs.AUTO_VALUE,
            toning = 1,
            toningDensity = PictureControlSpecs.AUTO_VALUE,
            quickSharp = PictureControlSpecs.AUTO_VALUE,
        )
        val capability = PictureControlCapability(
            flags = PictureControlField.entries.associateWith { 0x81 },
        )
        val specs = PictureControlRules.fieldSpecs(state(data = data, capability = capability))
        for (s in specs) {
            assertTrue("${s.field} enabled", s.enabled)
            assertFalse("${s.field} ignored", s.ignored)
        }
        for (field in PictureControlField.entries) {
            if (field == PictureControlField.QUICK_SHARP_FLAG) continue
            if (field == PictureControlField.QUICK_SHARP) {
                // QuickSharpFlag=0 时快速锐化不允许 Auto（规范 9.9.5）
                assertFalse("QUICK_SHARP auto when flag off", spec(specs, field).autoAllowed)
                continue
            }
            assertTrue("${field} auto", spec(specs, field).autoAllowed)
        }
    }
}
