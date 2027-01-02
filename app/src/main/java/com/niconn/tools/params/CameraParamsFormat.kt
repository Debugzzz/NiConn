package com.niconn.tools.params

import com.niconn.app.AppLanguage
import com.niconn.app.formatEvLabel
import com.niconn.app.formatShutterValue
import java.util.Locale
import kotlin.math.roundToInt

/** 参数值 → 本地化显示文本。 */
object ParamsFormat {
    fun valueLabel(
        key: ParamKey,
        rawValue: Long?,
        state: ParamsUiState? = null,
        english: Boolean = AppLanguage.isEnglish.value,
    ): String {
        if (rawValue == null) return "--"
        return when (key) {
            ParamKey.APERTURE -> formatAperture(rawValue)
            ParamKey.SHUTTER -> {
                val supportsUltraFast = state != null &&
                    ParamsRules.options(state, ParamKey.SHUTTER).contains(1L)
                formatShutterValue(rawValue, supportsUltraFast)
            }
            ParamKey.ISO -> rawValue.toString()
            ParamKey.EV -> formatEvLabel(rawValue)
            ParamKey.WB -> formatWhiteBalance(rawValue, english)
            ParamKey.METERING -> formatMetering(rawValue, english)
            ParamKey.FOCUS_MODE -> formatFocusMode(rawValue)
            ParamKey.FOCUS_AREA -> formatFocusArea(rawValue, english)
        }
    }

    /** 参数设置「拍摄选项」中展示的当前快门状态（电子快门 = 相机静音模式开启）。 */
    fun shutterStateLabel(
        electronicShutter: Boolean?,
        english: Boolean = AppLanguage.isEnglish.value,
    ): String = when (electronicShutter) {
        true -> pick(english, "当前：电子快门", "Current: Electronic shutter")
        false -> pick(english, "当前：机械快门", "Current: Mechanical shutter")
        null -> pick(english, "当前：--", "Current: --")
    }

    private fun formatAperture(raw: Long): String {
        if (raw <= 0L || raw == 0xFFFFL) return "--"
        val f = raw / 100.0
        val text = if (f == f.roundToInt().toDouble()) {
            f.roundToInt().toString()
        } else {
            String.format(Locale.US, "%.1f", f)
        }
        return "f/$text"
    }

    /** 白平衡码（规范 6.5.1.4）：0x0002 自动 / 0x0004 日光 / 0x0005 荧光灯 / 0x0006 白炽灯 / 0x0007 闪光 / 0x8010 阴天 / 0x8011 背阴 / 0x8012 色温 / 0x8013 手动预设 / 0x8016 自然光自动。 */
    private fun formatWhiteBalance(raw: Long, english: Boolean): String = when (raw) {
        0x0002L -> pick(english, "自动", "Auto")
        0x0004L -> pick(english, "日光", "Daylight")
        0x0005L -> pick(english, "荧光灯", "Fluorescent")
        0x0006L -> pick(english, "白炽灯", "Incandescent")
        0x0007L -> pick(english, "闪光", "Flash")
        0x8010L -> pick(english, "阴天", "Cloudy")
        0x8011L -> pick(english, "背阴", "Shade")
        0x8012L -> pick(english, "色温", "Choose color temp")
        0x8013L -> pick(english, "手动预设", "Preset manual")
        0x8016L -> pick(english, "自然光自动", "Natural light auto")
        else -> hex(raw)
    }

    /** 测光模式（规范 6.5.1.8）：0x0002 中央重点 / 0x0003 矩阵 / 0x0004 点测光 / 0x8010 高光重点。 */
    private fun formatMetering(raw: Long, english: Boolean): String = when (raw) {
        0x0002L -> pick(english, "中央重点", "Center-weighted")
        0x0003L -> pick(english, "矩阵测光", "Matrix")
        0x0004L -> pick(english, "点测光", "Spot")
        0x8010L -> pick(english, "高光重点", "Highlight-weighted")
        else -> hex(raw)
    }

    private fun formatFocusMode(raw: Long): String = when (raw) {
        0L -> "AF-S"
        1L -> "AF-C"
        5L -> "AF-A"
        4L -> "MF"
        else -> "--"
    }

    private fun formatFocusArea(raw: Long, english: Boolean): String = when (raw) {
        0x8010L -> pick(english, "单点 AF", "Single-point AF")
        0x8011L -> pick(english, "自动区域 AF", "Auto-area AF")
        0x0002L -> pick(english, "动态区域 AF (S)", "Dynamic AF (S)")
        0x8012L -> pick(english, "3D 跟踪", "3D-tracking")
        0x8013L -> pick(english, "动态区域 AF (M)", "Dynamic AF (M)")
        0x8014L -> pick(english, "动态区域 AF (L)", "Dynamic AF (L)")
        0x8017L -> pick(english, "针点 AF", "Pinpoint AF")
        0x8018L -> pick(english, "宽区域 AF (S)", "Wide-area AF (S)")
        0x8019L -> pick(english, "宽区域 AF (L)", "Wide-area AF (L)")
        0x801EL -> pick(english, "宽区域 AF (C1)", "Wide-area AF (C1)")
        0x801FL -> pick(english, "宽区域 AF (C2)", "Wide-area AF (C2)")
        else -> hex(raw)
    }

    private fun pick(english: Boolean, zh: String, en: String): String =
        if (english) en else zh

    private fun hex(raw: Long): String = String.format(Locale.US, "0x%04X", raw)
}
