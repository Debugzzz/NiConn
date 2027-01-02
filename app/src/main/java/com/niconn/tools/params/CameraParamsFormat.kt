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
            ParamKey.ISO_AUTO -> formatOnOff(rawValue, english)
            ParamKey.ISO_AUTO_HIGH_LIMIT -> rawValue.toString()
            ParamKey.ISO_AUTO_MIN_SHUTTER -> formatAutoIsoMinShutter(rawValue, english)
            ParamKey.SHUTTER_TYPE -> formatShutterType(rawValue, english)
            ParamKey.WB -> formatWhiteBalance(rawValue, english)
            ParamKey.METERING -> formatMetering(rawValue, english)
            ParamKey.ACTIVE_D_LIGHTING -> formatActiveDLighting(rawValue, english)
            ParamKey.COLOR_SPACE -> formatColorSpace(rawValue, english)
            ParamKey.TONE_MODE -> formatToneMode(rawValue)
            ParamKey.HDR_MODE -> formatHdrMode(rawValue, english)
            ParamKey.HDR_STRENGTH -> formatHdrStrength(rawValue, english)
            ParamKey.FOCUS_MODE -> formatFocusMode(rawValue)
            ParamKey.FOCUS_AREA -> formatFocusArea(rawValue, english)
            ParamKey.IMAGE_SIZE ->
                state?.items[ParamKey.IMAGE_SIZE]?.optionLabels?.get(rawValue) ?: "--"
            ParamKey.COMPRESSION -> formatCompression(rawValue, english)
            ParamKey.RAW_COMPRESSION -> formatRawCompression(rawValue, english)
            ParamKey.NOISE_REDUCTION -> formatOnOff(rawValue, english)
            ParamKey.NOISE_REDUCTION_HI_ISO -> formatLevelOffLowNormalHigh(rawValue, english)
            ParamKey.VIGNETTE_CONTROL -> formatLevelOffLowNormalHigh(rawValue, english)
            ParamKey.AUTO_DISTORTION -> formatOnOff(rawValue, english)
            ParamKey.DIFFRACTION_COMPENSATION -> formatOnOff(rawValue, english)
            ParamKey.VIBRATION_REDUCTION -> formatVibrationReduction(rawValue, english)
            ParamKey.EXPOSURE_EV_STEP -> formatExposureEvStep(rawValue, english)
            ParamKey.ISO_STEP -> formatIsoStep(rawValue, english)
            ParamKey.EXPOSURE_DELAY -> formatExposureDelay(rawValue, english)
            ParamKey.FLICKER_REDUCTION -> formatOnOff(rawValue, english)
            ParamKey.FLICKER_FREQUENCY -> formatFlickerFrequency(rawValue, english)
            ParamKey.AF_SUBJECT_DETECTION -> formatAfSubjectDetection(rawValue, english)
            ParamKey.AF_C_PRIORITY -> formatAfCPriority(rawValue, english)
            ParamKey.AF_S_PRIORITY -> formatAfSPriority(rawValue, english)
            ParamKey.AF_LOCK_ON -> formatAfLockOn(rawValue, english)
            ParamKey.WIDE_AREA_AF_C1, ParamKey.WIDE_AREA_AF_C2 ->
                "${(rawValue ushr 8) and 0xFF} × ${rawValue and 0xFF}"
            ParamKey.INTERNAL_FLASH_MODE -> formatInternalFlashMode(rawValue, english)
            ParamKey.FLASH_COMPENSATION -> formatFlashCompensation(rawValue)
            ParamKey.FLASH_SYNC_SPEED -> formatFlashSyncSpeed(rawValue, english)
            ParamKey.FLASH_SLOW_SPEED_LIMIT -> formatRationalShutter(rawValue) ?: hex(rawValue)
        }
    }

    private fun formatOnOff(raw: Long, english: Boolean): String = when (raw) {
        0L -> pick(english, "关闭", "Off")
        1L -> pick(english, "开启", "On")
        else -> hex(raw)
    }

    /** ISOAutoShutterTime 0xD164：高 16 位分子 / 低 16 位分母，0xFFFFFFFF=自动。 */
    private fun formatAutoIsoMinShutter(raw: Long, english: Boolean): String {
        if (raw == 0xFFFFFFFFL) return pick(english, "自动", "Auto")
        return formatRationalShutter(raw) ?: hex(raw)
    }

    /** 快门有理数：高 16 位分子 / 低 16 位分母；非法返回 null。 */
    private fun formatRationalShutter(raw: Long): String? {
        val numerator = (raw ushr 16) and 0xFFFFL
        val denominator = raw and 0xFFFFL
        if (numerator == 0L || denominator == 0L) return null
        val value = numerator.toDouble() / denominator.toDouble()
        return if (value >= 1.0) {
            val text = if (value == value.toLong().toDouble()) {
                value.toLong().toString()
            } else {
                String.format(Locale.US, "%.1f", value).trimEnd('0').trimEnd('.')
            }
            "${text}s"
        } else {
            val denom = denominator.toDouble() / numerator.toDouble()
            val text = if (denom == denom.toLong().toDouble()) {
                denom.toLong().toString()
            } else {
                String.format(Locale.US, "%.1f", denom).trimEnd('0').trimEnd('.')
            }
            "1/${text}s"
        }
    }

    private fun formatCompression(raw: Long, english: Boolean): String = when (raw) {
        0L -> pick(english, "JPEG 基本", "JPEG Basic")
        2L -> pick(english, "JPEG 标准", "JPEG Normal")
        4L -> pick(english, "JPEG 精细", "JPEG Fine")
        7L -> "RAW"
        8L -> pick(english, "RAW+JPEG 基本", "RAW+JPEG Basic")
        10L -> pick(english, "RAW+JPEG 标准", "RAW+JPEG Normal")
        12L -> pick(english, "RAW+JPEG 精细", "RAW+JPEG Fine")
        else -> hex(raw)
    }

    private fun formatRawCompression(raw: Long, english: Boolean): String = when (raw) {
        0L -> pick(english, "无损压缩", "Lossless compressed")
        3L -> pick(english, "高效率★", "High efficiency★")
        4L -> pick(english, "高效率", "High efficiency")
        else -> hex(raw)
    }

    private fun formatLevelOffLowNormalHigh(raw: Long, english: Boolean): String = when (raw) {
        0L -> pick(english, "关闭", "Off")
        2L -> pick(english, "低", "Low")
        3L -> pick(english, "标准", "Normal")
        4L -> pick(english, "高", "High")
        else -> hex(raw)
    }

    private fun formatVibrationReduction(raw: Long, english: Boolean): String = when (raw) {
        0L -> pick(english, "关闭", "Off")
        1L -> pick(english, "标准", "Normal")
        2L -> pick(english, "运动", "Sports")
        else -> hex(raw)
    }

    private fun formatExposureEvStep(raw: Long, english: Boolean): String = when (raw) {
        2L -> pick(english, "1/3 档", "1/3 EV")
        3L -> pick(english, "1/2 档", "1/2 EV")
        6L -> pick(english, "1 档", "1 EV")
        else -> hex(raw)
    }

    private fun formatIsoStep(raw: Long, english: Boolean): String = when (raw) {
        2L -> pick(english, "1/3 档", "1/3 EV")
        6L -> pick(english, "1 档", "1 EV")
        else -> hex(raw)
    }

    private fun formatExposureDelay(raw: Long, english: Boolean): String = when (raw) {
        0L -> pick(english, "关闭", "Off")
        2L -> pick(english, "0.2 秒", "0.2 s")
        5L -> pick(english, "0.5 秒", "0.5 s")
        10L -> pick(english, "1 秒", "1 s")
        20L -> pick(english, "2 秒", "2 s")
        30L -> pick(english, "3 秒", "3 s")
        else -> hex(raw)
    }

    private fun formatFlickerFrequency(raw: Long, english: Boolean): String = when (raw) {
        0L -> "50 Hz"
        1L -> "60 Hz"
        0xFFL -> pick(english, "自动", "Auto")
        else -> hex(raw)
    }

    private fun formatAfSubjectDetection(raw: Long, english: Boolean): String = when (raw) {
        0L -> pick(english, "关闭", "Off")
        1L -> pick(english, "自动", "Auto")
        2L -> pick(english, "人物", "People")
        3L -> pick(english, "动物", "Animal")
        4L -> pick(english, "车辆", "Vehicle")
        5L -> pick(english, "鸟类", "Birds")
        6L -> pick(english, "飞机", "Airplanes")
        else -> hex(raw)
    }

    private fun formatAfCPriority(raw: Long, english: Boolean): String = when (raw) {
        0L -> pick(english, "释放", "Release")
        2L -> pick(english, "对焦+释放", "Focus + release")
        3L -> pick(english, "对焦", "Focus")
        else -> hex(raw)
    }

    private fun formatAfSPriority(raw: Long, english: Boolean): String = when (raw) {
        0L -> pick(english, "释放", "Release")
        3L -> pick(english, "对焦", "Focus")
        else -> hex(raw)
    }

    private fun formatAfLockOn(raw: Long, english: Boolean): String = when (raw) {
        1L -> pick(english, "高灵敏度", "High")
        2L -> pick(english, "较高", "Slightly high")
        3L -> pick(english, "标准", "Normal")
        4L -> pick(english, "较低", "Slightly low")
        5L -> pick(english, "低灵敏度", "Low")
        else -> hex(raw)
    }

    private fun formatInternalFlashMode(raw: Long, english: Boolean): String = when (raw) {
        0L -> pick(english, "TTL 闪光", "TTL flash")
        1L -> pick(english, "手动闪光", "Manual flash")
        else -> hex(raw)
    }

    /** 闪光补偿：1/6 EV 有符号值。 */
    private fun formatFlashCompensation(raw: Long): String {
        if (raw == 0L) return "0.0 EV"
        return String.format(Locale.US, "%+.1f EV", raw / 6.0)
    }

    /** 闪光同步速度：bit31 表示自动 FP，其余为高 16 位分子 / 低 16 位分母的快门值。 */
    private fun formatFlashSyncSpeed(raw: Long, english: Boolean): String {
        val autoFp = (raw and 0x80000000L) != 0L
        val base = raw and 0x7FFFFFFFL
        val shutter = formatRationalShutter(base) ?: return hex(raw)
        return if (autoFp) {
            pick(english, "${shutter}（自动FP）", "$shutter (auto FP)")
        } else {
            shutter
        }
    }

    private fun formatActiveDLighting(raw: Long, english: Boolean): String = when (raw) {
        0x0000L -> pick(english, "关闭", "Off")
        0x0002L -> pick(english, "低", "Low")
        0x0003L -> pick(english, "标准", "Normal")
        0x0004L -> pick(english, "高", "High")
        0x0005L -> pick(english, "极高", "Extra high")
        0xFFFFL -> pick(english, "自动", "Auto")
        else -> hex(raw)
    }

    private fun formatHdrMode(raw: Long, english: Boolean): String = when (raw) {
        0x0000L -> pick(english, "关闭", "Off")
        0x0001L -> pick(english, "开启（单张）", "On (single photo)")
        0x0101L -> pick(english, "开启（连续）", "On (continuous)")
        else -> hex(raw)
    }

    private fun formatHdrStrength(raw: Long, english: Boolean): String = when (raw) {
        0x0002L -> pick(english, "低", "Low")
        0x0003L -> pick(english, "标准", "Normal")
        0x0004L -> pick(english, "高", "High")
        0x0005L -> pick(english, "极高", "Extra high")
        0xFFFFL -> pick(english, "自动", "Auto")
        else -> hex(raw)
    }

    private fun formatShutterType(raw: Long, english: Boolean): String = when (raw) {
        0L -> pick(english, "机械快门", "Mechanical")
        1L -> pick(english, "电子前帘", "Front-curtain")
        2L -> pick(english, "自动", "Auto")
        else -> hex(raw)
    }

    private fun formatColorSpace(raw: Long, english: Boolean): String = when (raw) {
        0L -> "sRGB"
        1L -> "Adobe RGB"
        100L -> "BT.2100"
        else -> hex(raw)
    }

    private fun formatToneMode(raw: Long): String = when (raw) {
        0L -> "SDR"
        2L -> "HLG"
        else -> hex(raw)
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
