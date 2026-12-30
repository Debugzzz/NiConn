package com.niconn.tools.params

import org.junit.Assert.assertEquals
import org.junit.Test

class PictureControlFormatTest {
    @Test
    fun presetItemNamesChineseAndEnglish() {
        val cases = listOf(
            1 to ("标准" to "Standard"),
            2 to ("自然" to "Neutral"),
            3 to ("鲜艳" to "Vivid"),
            4 to ("单色" to "Monochrome"),
            5 to ("人像" to "Portrait"),
            6 to ("风景" to "Landscape"),
            7 to ("平面" to "Flat"),
            8 to ("自动" to "Auto"),
            9 to ("平面单色" to "Flat Monochrome"),
            10 to ("深色调单色" to "Deep Tone Monochrome"),
            11 to ("丰盈人像" to "Rich Tone Portrait"),
        )
        for ((item, labels) in cases) {
            assertEquals("item $item zh", labels.first, PictureControlFormat.itemName(item, english = false))
            assertEquals("item $item en", labels.second, PictureControlFormat.itemName(item, english = true))
        }
    }

    @Test
    fun creativeItemNamesChineseAndEnglish() {
        val cases = listOf(
            101 to ("梦幻" to "Dream"),
            102 to ("清晨" to "Morning"),
            103 to ("流行" to "Pop"),
            104 to ("星期日" to "Sunday"),
            105 to ("忧郁" to "Somber"),
            106 to ("戏剧" to "Drama"),
            107 to ("寂静" to "Silence"),
            108 to ("漂白" to "Bleach"),
            109 to ("怀旧" to "Melancholic"),
            110 to ("纯净" to "Pure"),
            111 to ("牛仔" to "Denim"),
            112 to ("玩具" to "Toy"),
            113 to ("棕褐" to "Sepia"),
            114 to ("蓝调" to "Blue"),
            115 to ("红调" to "Red"),
            116 to ("粉调" to "Pink"),
            117 to ("炭笔" to "Charcoal"),
            118 to ("石墨" to "Graphite"),
            119 to ("黑白" to "Binary"),
            120 to ("碳素" to "Carbon"),
        )
        for ((item, labels) in cases) {
            assertEquals("item $item zh", labels.first, PictureControlFormat.itemName(item, english = false))
            assertEquals("item $item en", labels.second, PictureControlFormat.itemName(item, english = true))
        }
    }

    @Test
    fun customAndUnknownItemNames() {
        for (item in 201..209) {
            val n = item - 200
            assertEquals("自定义 $n", PictureControlFormat.itemName(item, english = false))
            assertEquals("Custom $n", PictureControlFormat.itemName(item, english = true))
        }
        assertEquals("优化校准 0", PictureControlFormat.itemName(0, english = false))
        assertEquals("Picture Control 0", PictureControlFormat.itemName(0, english = true))
        assertEquals("优化校准 121", PictureControlFormat.itemName(121, english = false))
        assertEquals("Picture Control 121", PictureControlFormat.itemName(121, english = true))
        assertEquals("优化校准 200", PictureControlFormat.itemName(200, english = false))
        assertEquals("Picture Control 200", PictureControlFormat.itemName(200, english = true))
        assertEquals("优化校准 210", PictureControlFormat.itemName(210, english = false))
        assertEquals("Picture Control 210", PictureControlFormat.itemName(210, english = true))
        assertEquals("优化校准 999", PictureControlFormat.itemName(999, english = false))
        assertEquals("Picture Control 999", PictureControlFormat.itemName(999, english = true))
        // 默认中文
        assertEquals("标准", PictureControlFormat.itemName(1))
    }

    @Test
    fun customRegistrationNameTakesPriorityAndBlankFallsBack() {
        assertEquals("MyLook", PictureControlFormat.itemName(201, english = false, customName = "MyLook"))
        assertEquals("MyLook", PictureControlFormat.itemName(201, english = true, customName = "MyLook"))
        assertEquals("MyLook", PictureControlFormat.itemName(1, english = true, customName = "  MyLook  "))
        assertEquals("自定义 1", PictureControlFormat.itemName(201, customName = "   "))
        assertEquals("Custom 1", PictureControlFormat.itemName(201, english = true, customName = ""))
        assertEquals("Custom 1", PictureControlFormat.itemName(201, english = true, customName = null))
        // 未提供/空白注册名时内置、创意、自定义、未知名称均不受影响。
        assertEquals("标准", PictureControlFormat.itemName(1, customName = " "))
        assertEquals("Vivid", PictureControlFormat.itemName(3, english = true, customName = null))
        assertEquals("Pop", PictureControlFormat.itemName(103, english = true, customName = ""))
        assertEquals("Picture Control 999", PictureControlFormat.itemName(999, english = true, customName = "  "))
    }

    @Test
    fun fieldLabelsChineseAndEnglish() {
        val cases = listOf(
            PictureControlField.APPLY_LEVEL to ("效果级别" to "Effect level"),
            PictureControlField.QUICK_SHARP_FLAG to ("快速锐化" to "Quick sharpening"),
            PictureControlField.QUICK_SHARP to ("快速锐化等级" to "Quick sharp level"),
            PictureControlField.SHARPENING to ("锐化" to "Sharpening"),
            PictureControlField.MIDDLE_RANGE_SHARPENING to ("中等范围锐化" to "Mid-range sharpening"),
            PictureControlField.CLARITY to ("清晰度" to "Clarity"),
            PictureControlField.CONTRAST to ("对比度" to "Contrast"),
            PictureControlField.BRIGHTNESS to ("亮度" to "Brightness"),
            PictureControlField.SATURATION to ("饱和度" to "Saturation"),
            PictureControlField.HUE to ("色相" to "Hue"),
            PictureControlField.FILTER_EFFECTS to ("滤镜效果" to "Filter effects"),
            PictureControlField.TONING to ("色调" to "Toning"),
            PictureControlField.TONING_DENSITY to ("色调浓度" to "Toning density"),
        )
        assertEquals(PictureControlField.entries.toSet(), cases.map { it.first }.toSet())
        for ((field, labels) in cases) {
            assertEquals("$field zh", labels.first, PictureControlFormat.fieldLabel(field, english = false))
            assertEquals("$field en", labels.second, PictureControlFormat.fieldLabel(field, english = true))
        }
        assertEquals("效果级别", PictureControlFormat.fieldLabel(PictureControlField.APPLY_LEVEL))
    }

    @Test
    fun applyLevelAndQuickSharpFlagFormatting() {
        assertEquals("自动", PictureControlFormat.valueLabel(PictureControlField.APPLY_LEVEL, -128, english = false))
        assertEquals("Auto", PictureControlFormat.valueLabel(PictureControlField.APPLY_LEVEL, -128, english = true))
        assertEquals("0", PictureControlFormat.valueLabel(PictureControlField.APPLY_LEVEL, 0, english = false))
        assertEquals("50", PictureControlFormat.valueLabel(PictureControlField.APPLY_LEVEL, 50, english = false))
        assertEquals("100", PictureControlFormat.valueLabel(PictureControlField.APPLY_LEVEL, 100, english = true))
        // 不支持的负值仍按数字显示，不抛异常
        assertEquals("-5", PictureControlFormat.valueLabel(PictureControlField.APPLY_LEVEL, -5, english = false))

        assertEquals("关闭", PictureControlFormat.valueLabel(PictureControlField.QUICK_SHARP_FLAG, 0, english = false))
        assertEquals("Off", PictureControlFormat.valueLabel(PictureControlField.QUICK_SHARP_FLAG, 0, english = true))
        assertEquals("开启", PictureControlFormat.valueLabel(PictureControlField.QUICK_SHARP_FLAG, 1, english = false))
        assertEquals("On", PictureControlFormat.valueLabel(PictureControlField.QUICK_SHARP_FLAG, 1, english = true))
        assertEquals("2", PictureControlFormat.valueLabel(PictureControlField.QUICK_SHARP_FLAG, 2, english = false))
    }

    @Test
    fun quickSharpFormatting() {
        assertEquals("自动", PictureControlFormat.valueLabel(PictureControlField.QUICK_SHARP, -128, english = false))
        assertEquals("Auto", PictureControlFormat.valueLabel(PictureControlField.QUICK_SHARP, -128, english = true))
        assertEquals("+2", PictureControlFormat.valueLabel(PictureControlField.QUICK_SHARP, 2, english = false))
        assertEquals("+1", PictureControlFormat.valueLabel(PictureControlField.QUICK_SHARP, 1, english = false))
        assertEquals("0", PictureControlFormat.valueLabel(PictureControlField.QUICK_SHARP, 0, english = false))
        assertEquals("-1", PictureControlFormat.valueLabel(PictureControlField.QUICK_SHARP, -1, english = false))
        assertEquals("-2", PictureControlFormat.valueLabel(PictureControlField.QUICK_SHARP, -2, english = true))
    }

    @Test
    fun quarterStepFieldsFormatting() {
        val quarterFields = listOf(
            PictureControlField.SHARPENING,
            PictureControlField.MIDDLE_RANGE_SHARPENING,
            PictureControlField.CLARITY,
            PictureControlField.CONTRAST,
            PictureControlField.BRIGHTNESS,
            PictureControlField.SATURATION,
            PictureControlField.HUE,
        )
        val cases = listOf(
            4 to "+1.0",
            1 to "+0.25",
            -2 to "-0.5",
            0 to "0.0",
            3 to "+0.75",
            -1 to "-0.25",
            -5 to "-1.25",
            2 to "+0.5",
            36 to "+9.0",
            -12 to "-3.0",
            33 to "+8.25",
        )
        for (field in quarterFields) {
            for ((value, expected) in cases) {
                assertEquals("$field $value", expected, PictureControlFormat.valueLabel(field, value, english = false))
                assertEquals("$field $value en", expected, PictureControlFormat.valueLabel(field, value, english = true))
            }
            assertEquals("$field auto zh", "自动", PictureControlFormat.valueLabel(field, -128, english = false))
            assertEquals("$field auto en", "Auto", PictureControlFormat.valueLabel(field, -128, english = true))
        }
    }

    @Test
    fun toningDensityFormatting() {
        assertEquals("0", PictureControlFormat.valueLabel(PictureControlField.TONING_DENSITY, 0, english = false))
        assertEquals("14", PictureControlFormat.valueLabel(PictureControlField.TONING_DENSITY, 14, english = false))
        assertEquals("28", PictureControlFormat.valueLabel(PictureControlField.TONING_DENSITY, 28, english = true))
        assertEquals("自动", PictureControlFormat.valueLabel(PictureControlField.TONING_DENSITY, -128, english = false))
        assertEquals("Auto", PictureControlFormat.valueLabel(PictureControlField.TONING_DENSITY, -128, english = true))
    }

    @Test
    fun filterEffectsFormatting() {
        val cases = listOf(
            0 to ("关闭" to "Off"),
            1 to ("黄" to "Yellow"),
            2 to ("橙" to "Orange"),
            3 to ("红" to "Red"),
            4 to ("绿" to "Green"),
        )
        for ((value, labels) in cases) {
            assertEquals(labels.first, PictureControlFormat.valueLabel(PictureControlField.FILTER_EFFECTS, value, english = false))
            assertEquals(labels.second, PictureControlFormat.valueLabel(PictureControlField.FILTER_EFFECTS, value, english = true))
        }
        assertEquals("5", PictureControlFormat.valueLabel(PictureControlField.FILTER_EFFECTS, 5, english = false))
        assertEquals("-1", PictureControlFormat.valueLabel(PictureControlField.FILTER_EFFECTS, -1, english = true))
    }

    @Test
    fun toningFormatting() {
        val cases = listOf(
            0 to ("黑白" to "B&W"),
            1 to ("棕褐" to "Sepia"),
            2 to ("蓝晒" to "Cyanotype"),
            3 to ("红" to "Red"),
            4 to ("黄" to "Yellow"),
            5 to ("绿" to "Green"),
            6 to ("蓝绿" to "Blue Green"),
            7 to ("蓝" to "Blue"),
            8 to ("蓝紫" to "Purple Blue"),
            9 to ("红紫" to "Red Purple"),
        )
        for ((value, labels) in cases) {
            assertEquals(labels.first, PictureControlFormat.valueLabel(PictureControlField.TONING, value, english = false))
            assertEquals(labels.second, PictureControlFormat.valueLabel(PictureControlField.TONING, value, english = true))
        }
        assertEquals("10", PictureControlFormat.valueLabel(PictureControlField.TONING, 10, english = false))
        assertEquals("-3", PictureControlFormat.valueLabel(PictureControlField.TONING, -3, english = true))
    }
}
