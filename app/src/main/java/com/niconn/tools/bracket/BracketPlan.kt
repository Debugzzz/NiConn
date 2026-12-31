package com.niconn.tools.bracket

import com.niconn.app.AppLanguage
import com.niconn.tools.bulb.BulbFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

enum class BracketType(val wireValue: Int) { AE(1), WB(3), ADL(4) }

enum class BracketPhase {
    IDLE, STARTING, RUNNING, STOPPING, COMPLETED, STOPPED, ERROR;
    val isActive: Boolean get() = this == STARTING || this == RUNNING || this == STOPPING
}

data class BracketDraft(
    val type: BracketType = BracketType.AE,
    val aeCount: Int = 5, val aeStepEv: Double = 1.0, val aeOrder: Int = 1, val aeFactor: Int = 0,
    val wbCount: Int = 3, val wbStep: Int = 1,
    // ADL 拍摄张数与效果：-1=自动, 2=低, 3=标准, 4=高, 5=极高
    val adlShots: Int = 3, val adlStep: Int = -1,
    val electronicShutter: Boolean = false,
)

data class BracketAeStep(val ev: Double, val code: Int)

data class BracketSequenceItem(
    val position: Int, // 1-based
    val kind: BracketType,
    val label: String,
    val shortLabel: String,
    val evOffset: Double? = null,
    val wbOffset: Int? = null,
    val adlLevel: Int? = null,
    val isBase: Boolean = false,
)

data class BracketSnapshot(
    val enableBracketing: Long? = null,
    val bracketingType: Long? = null,
    val aePattern: Long? = null,
    val aeStep: Long? = null,
    val bracketingOrder: Long? = null,
    val selectChangeFactor: Long? = null,
    val wbPattern: Long? = null,
    val wbStep: Long? = null,
    val adlPattern: Long? = null,
    val adlStep: Long? = null,
) {
    val hasAny: Boolean
        get() = enableBracketing != null || bracketingType != null ||
            aePattern != null || aeStep != null || bracketingOrder != null ||
            selectChangeFactor != null || wbPattern != null || wbStep != null ||
            adlPattern != null || adlStep != null
}

/**
 * 自动包围（AE / WB / ADL）的纯 Kotlin 计划与格式化工具。
 */
object BracketPlan {
    private val AE_COUNTS = listOf(3, 5, 7, 9)
    private val WB_COUNTS = listOf(3, 5, 7, 9)
    private val ADL_SHOTS = listOf(2, 3, 4, 5)
    private val WB_STEPS = listOf(1, 2, 3)
    private val ADL_STEPS = listOf(-1, 2, 3, 4, 5)

    /** 按 ExposureEVStep(0xD056) 返回可选 AE 步长及枚举码。 */
    fun aeSteps(exposureEvStepRaw: Long?): List<BracketAeStep> {
        val evs = when (exposureEvStepRaw) {
            3L -> listOf(0.5, 1.0, 1.5, 2.0, 2.5, 3.0)
            6L -> listOf(1.0, 2.0, 3.0)
            else -> listOf(0.3, 0.7, 1.0, 1.3, 1.7, 2.0, 2.3, 2.7, 3.0)
        }
        return evs.map { BracketAeStep(it, aeStepCode(it)) }
    }

    /** EV 步长 → AEBracketingStep 枚举码（0.3=2 ... 3.0=18）。 */
    fun aeStepCode(ev: Double): Int {
        val cents = round(ev * 100.0).toInt()
        return when (cents) {
            30 -> 2
            50 -> 3
            70 -> 4
            100 -> 6
            130 -> 8
            150 -> 9
            170 -> 10
            200 -> 12
            230 -> 14
            250 -> 15
            270 -> 16
            300 -> 18
            else -> round(ev * 6.0).toInt()
        }
    }

    fun aeStepEvFromCode(code: Long?): Double? = when (code) {
        2L -> 0.3
        3L -> 0.5
        4L -> 0.7
        6L -> 1.0
        8L -> 1.3
        9L -> 1.5
        10L -> 1.7
        12L -> 2.0
        14L -> 2.3
        15L -> 2.5
        16L -> 2.7
        18L -> 3.0
        else -> null
    }

    fun aeStepLabel(ev: Double): String = String.format(Locale.US, "±%.1f EV", ev)

    /** 张数只允许 3/5/7/9；步长 ≥2.0 时 7/9 张非法，回落到 5 张。 */
    fun normalizeAeCount(count: Int, stepEv: Double): Int {
        val snapped = when {
            count <= 3 -> 3
            count <= 5 -> 5
            count <= 7 -> 7
            else -> 9
        }
        return if (stepEv >= 2.0 && snapped > 5) 5 else snapped
    }

    /** 7/9 张在步长 ≥2.0 时不可选。 */
    fun isAeCountEnabled(count: Int, stepEv: Double): Boolean =
        !(stepEv >= 2.0 && (count == 7 || count == 9))

    fun aeCountOptions(): List<Int> = AE_COUNTS
    fun wbCountOptions(): List<Int> = WB_COUNTS
    fun adlShotsOptions(): List<Int> = ADL_SHOTS

    /** 包围顺序：0=0→-→+，1=-→0→+。 */
    fun aeOrderLabel(order: Int): String =
        if (order == 1) "- → 0 → +" else "0 → - → +"

    fun factorOptions(): List<Int> = (0..4).toList()

    fun factorLabel(factor: Int): String = when (factor) {
        0 -> AppLanguage.tr("闪光/速度", "Flash/Speed")
        1 -> AppLanguage.tr("闪光/速度/光圈", "Flash/Speed/Aperture")
        2 -> AppLanguage.tr("闪光/光圈", "Flash/Aperture")
        3 -> AppLanguage.tr("闪光", "Flash")
        4 -> AppLanguage.tr("闪光/ISO", "Flash/ISO")
        else -> factor.toString()
    }

    fun wbStepOptions(): List<Int> = WB_STEPS

    fun wbStepLabel(step: Int): String =
        AppLanguage.tr("$step 档", "$step step")

    fun adlStepOptions(): List<Int> = ADL_STEPS

    fun adlStepLabel(step: Int): String = when (step) {
        -1 -> AppLanguage.tr("自动", "Auto")
        2 -> AppLanguage.tr("低", "Low")
        3 -> AppLanguage.tr("标准", "Normal")
        4 -> AppLanguage.tr("高", "High")
        5 -> AppLanguage.tr("极高", "Extra High")
        else -> "--"
    }

    fun adlStepWire(step: Int): Int = if (step == -1) 0xFFFF else step

    fun adlStepFromWire(raw: Long?): Int {
        if (raw == 0xFFFFL) return -1
        if (raw != null && raw in 2L..5L) return raw.toInt()
        return -1
    }

    fun adlLevelLabel(level: Int): String = when (level) {
        0 -> AppLanguage.tr("关闭", "Off")
        1 -> AppLanguage.tr("低", "Low")
        2 -> AppLanguage.tr("标准", "Normal")
        3 -> AppLanguage.tr("高", "High")
        4 -> AppLanguage.tr("极高", "Extra High")
        5 -> AppLanguage.tr("用户设定", "Custom")
        else -> "--"
    }

    /** AE 张数 → AEBracketingPattern（0x0400 | count）。 */
    fun patternForAeCount(count: Int): Int = 0x0400 or count

    /** WB 张数 → WBBracketingPattern（0x0400 | count）。 */
    fun patternForWbCount(count: Int): Int = 0x0400 or count

    fun aeCountFromPattern(raw: Long?): Int? {
        if (raw == null) return null
        // 高端校验：仅接受 0x0403/0x0405/0x0407/0x0409 形式的图案值。
        if ((raw and 0xFF00L) != 0x0400L) return null
        val low = (raw and 0xFFL).toInt()
        return low.takeIf { it in AE_COUNTS }
    }

    fun wbCountFromPattern(raw: Long?): Int? {
        if (raw == null) return null
        if ((raw and 0xFF00L) != 0x0400L) return null
        val low = (raw and 0xFFL).toInt()
        return low.takeIf { it in WB_COUNTS }
    }

    fun adlShotsFromPattern(raw: Long?): Int? =
        raw?.takeIf { it in 2L..5L }?.toInt()

    /** EV 偏移文本："-1.0" / "0.0" / "+1.0"。 */
    fun evLabel(ev: Double): String {
        val rounded = roundEv(ev)
        return when {
            rounded > 0.0 -> String.format(Locale.US, "+%.1f", rounded)
            rounded < 0.0 -> String.format(Locale.US, "%.1f", rounded)
            else -> "0.0"
        }
    }

    /** 升序偏移：-k*s .. 0 .. +k*s。 */
    fun aePreviewOffsets(count: Int, stepEv: Double): List<Double> {
        val n = normalizeAeCount(count, stepEv)
        val half = (n - 1) / 2
        return (-half..half).map { roundEv(it * stepEv) }
    }

    /** 拍摄顺序：order=0 为 0,-s,+s,-2s,+2s...；order=1 为升序。 */
    fun aeShootOrder(count: Int, stepEv: Double, order: Int): List<Double> {
        val n = normalizeAeCount(count, stepEv)
        if (order == 1) return aePreviewOffsets(n, stepEv)
        val half = (n - 1) / 2
        val result = ArrayList<Double>(n)
        result += 0.0
        for (i in 1..half) {
            result += roundEv(-i * stepEv)
            result += roundEv(i * stepEv)
        }
        return result
    }

    fun previewSequence(draft: BracketDraft): List<BracketSequenceItem> =
        when (draft.type) {
            BracketType.AE -> aePreviewOffsets(draft.aeCount, draft.aeStepEv)
                .mapIndexed { index, ev -> aeItem(index + 1, ev) }
            BracketType.WB -> wbPreviewOffsets(draft.wbCount, draft.wbStep)
                .mapIndexed { index, offset -> wbItem(index + 1, offset) }
            BracketType.ADL -> adlLevels(draft.adlShots)
                .mapIndexed { index, level -> adlItem(index + 1, level, draft.adlStep) }
        }

    fun shootSequence(draft: BracketDraft): List<BracketSequenceItem> =
        when (draft.type) {
            BracketType.AE -> aeShootOrder(draft.aeCount, draft.aeStepEv, draft.aeOrder)
                .mapIndexed { index, ev -> aeItem(index + 1, ev) }
            BracketType.WB -> wbShootOffsets(draft.wbCount, draft.wbStep)
                .mapIndexed { index, offset -> wbItem(index + 1, offset) }
            BracketType.ADL -> adlLevels(draft.adlShots)
                .mapIndexed { index, level -> adlItem(index + 1, level, draft.adlStep) }
        }

    fun activeCount(draft: BracketDraft): Int = when (draft.type) {
        BracketType.AE -> normalizeAeCount(draft.aeCount, draft.aeStepEv)
        BracketType.WB -> normalizeOddCount(draft.wbCount)
        BracketType.ADL -> draft.adlShots.coerceIn(2, 5)
    }

    fun estimateSeconds(count: Int): Int = maxOf(2, count * 2)

    /** 将 ExposureMode 与 UserMode(0xD0FC) 解析为实际拍摄模式；非 U 模式原样返回 raw。 */
    fun resolveEffectiveMode(raw: Long?, userModeRaw: Long?): Long? {
        if (!isUserModeRaw(raw)) return raw
        val userMode = userModeRaw ?: return null
        return when (userMode) {
            in 0L..18L -> BulbFormat.MODE_SCENE
            19L -> BulbFormat.MODE_P
            20L -> BulbFormat.MODE_S
            21L -> BulbFormat.MODE_A
            22L -> BulbFormat.MODE_M
            23L -> BulbFormat.MODE_AUTO
            else -> null
        }
    }

    /** 解析后的有效曝光模式是否属于 P/A/S/M。 */
    fun isPsamMode(raw: Long?, userModeRaw: Long? = null): Boolean =
        when (resolveEffectiveMode(raw, userModeRaw)) {
            BulbFormat.MODE_M, BulbFormat.MODE_P, BulbFormat.MODE_A, BulbFormat.MODE_S -> true
            else -> false
        }

    /** 解析后的有效曝光模式是否为 M 档。 */
    fun isMMode(raw: Long?, userModeRaw: Long? = null): Boolean =
        resolveEffectiveMode(raw, userModeRaw) == BulbFormat.MODE_M

    fun modeBadge(raw: Long?): String = when (raw) {
        BulbFormat.MODE_M -> "M"
        BulbFormat.MODE_P -> "P"
        BulbFormat.MODE_A -> "A"
        BulbFormat.MODE_S -> "S"
        BulbFormat.MODE_AUTO -> "AUTO"
        BulbFormat.MODE_SCENE -> "SCN"
        BulbFormat.MODE_U1 -> "U1"
        BulbFormat.MODE_U2 -> "U2"
        BulbFormat.MODE_U3 -> "U3"
        else -> "--"
    }

    fun modeName(raw: Long?, userModeRaw: Long? = null): String {
        if (isUserModeRaw(raw)) {
            val badge = modeBadge(raw)
            val effective = resolveEffectiveMode(raw, userModeRaw)
                ?: return AppLanguage.tr("用户模式 $badge", "User Mode $badge")
            val effectiveName = modeName(effective)
            return AppLanguage.tr(
                "用户模式 $badge · $effectiveName",
                "User Mode $badge · $effectiveName",
            )
        }
        return when (raw) {
            BulbFormat.MODE_M -> AppLanguage.tr("手动 M", "Manual M")
            BulbFormat.MODE_P -> AppLanguage.tr("程序自动 P", "Program Auto P")
            BulbFormat.MODE_A -> AppLanguage.tr("光圈优先 A", "Aperture Priority A")
            BulbFormat.MODE_S -> AppLanguage.tr("快门优先 S", "Shutter Priority S")
            BulbFormat.MODE_AUTO -> AppLanguage.tr("自动 AUTO", "Auto AUTO")
            BulbFormat.MODE_SCENE -> AppLanguage.tr("场景 SCN", "Scene SCN")
            else -> "--"
        }
    }

    fun modeDesc(raw: Long?, userModeRaw: Long? = null): String {
        if (isUserModeRaw(raw)) {
            val effective = resolveEffectiveMode(raw, userModeRaw)
                ?: return AppLanguage.tr(
                    "无法读取用户模式设置",
                    "Could not read the user mode setting",
                )
            return modeDesc(effective)
        }
        return when (raw) {
            BulbFormat.MODE_M -> AppLanguage.tr(
                "光圈与快门均由你决定",
                "You set both aperture and shutter",
            )
            BulbFormat.MODE_P -> AppLanguage.tr(
                "相机自动决定光圈与快门",
                "Camera sets aperture and shutter automatically",
            )
            BulbFormat.MODE_A -> AppLanguage.tr(
                "你决定光圈，相机匹配快门",
                "You set aperture; camera matches shutter",
            )
            BulbFormat.MODE_S -> AppLanguage.tr(
                "你决定快门，相机匹配光圈",
                "You set shutter; camera matches aperture",
            )
            BulbFormat.MODE_AUTO -> AppLanguage.tr(
                "自动模式不支持自动包围",
                "Auto mode does not support auto bracketing",
            )
            BulbFormat.MODE_SCENE -> AppLanguage.tr(
                "场景模式不支持自动包围",
                "Scene mode does not support auto bracketing",
            )
            else -> "--"
        }
    }

    private fun isUserModeRaw(raw: Long?): Boolean =
        raw == BulbFormat.MODE_U1 || raw == BulbFormat.MODE_U2 || raw == BulbFormat.MODE_U3

    /** 曝光 EV 步长标签。 */
    fun evStepLabel(raw: Long?): String = when (raw) {
        3L -> AppLanguage.tr("1/2 档", "1/2 EV")
        6L -> AppLanguage.tr("1 档", "1 EV")
        else -> AppLanguage.tr("1/3 档", "1/3 EV")
    }

    fun typeLabel(type: BracketType): String = when (type) {
        BracketType.AE -> AppLanguage.tr("曝光", "Exposure")
        BracketType.WB -> AppLanguage.tr("白平衡", "White Balance")
        BracketType.ADL -> AppLanguage.tr("动态 D-Lighting", "Active D-Lighting")
    }

    fun typeToken(type: BracketType): String = when (type) {
        BracketType.AE -> "AE ONLY"
        BracketType.WB -> "WB"
        BracketType.ADL -> "ADL"
    }

    fun summaryText(draft: BracketDraft): String {
        val count = activeCount(draft)
        return when (draft.type) {
            BracketType.AE -> AppLanguage.tr(
                "$count 张 · 步长 ${aeStepLabel(draft.aeStepEv)}",
                "$count shots · Step ${aeStepLabel(draft.aeStepEv)}",
            )
            BracketType.WB -> AppLanguage.tr(
                "$count 张 · 步长 ${wbStepLabel(draft.wbStep)}",
                "$count shots · Step ${wbStepLabel(draft.wbStep)}",
            )
            BracketType.ADL -> if (count == 2) {
                val stepText = adlStepLabel(draft.adlStep)
                AppLanguage.tr("$count 张 · $stepText", "$count shots · $stepText")
            } else {
                AppLanguage.tr("$count 张 · 固定序列", "$count shots · Fixed sequence")
            }
        }
    }

    fun onOffLabel(on: Boolean): String =
        if (on) AppLanguage.tr("开启", "On") else AppLanguage.tr("关闭", "Off")

    /** ADL 第 level 档的文案：level=5（用户设定）显示 ADLBracketingStep 对应效果。 */
    fun adlItemLabel(level: Int, step: Int): String? =
        if (level == 5) adlStepLabel(step) else null

    private fun aeItem(position: Int, ev: Double): BracketSequenceItem {
        val text = evLabel(ev)
        return BracketSequenceItem(
            position = position,
            kind = BracketType.AE,
            label = "$text EV",
            shortLabel = text,
            evOffset = ev,
            isBase = ev == 0.0,
        )
    }

    private fun wbItem(position: Int, offset: Int): BracketSequenceItem {
        val signed = if (offset > 0) "+$offset" else offset.toString()
        return BracketSequenceItem(
            position = position,
            kind = BracketType.WB,
            label = AppLanguage.tr("$signed 档", "$signed step"),
            shortLabel = signed,
            wbOffset = offset,
            isBase = offset == 0,
        )
    }

    private fun adlItem(position: Int, level: Int, step: Int): BracketSequenceItem {
        val text = adlItemLabel(level, step) ?: adlLevelLabel(level)
        return BracketSequenceItem(
            position = position,
            kind = BracketType.ADL,
            label = text,
            shortLabel = text,
            adlLevel = level,
            isBase = level == 0,
        )
    }

    private fun wbPreviewOffsets(count: Int, step: Int): List<Int> {
        val n = normalizeOddCount(count)
        val half = (n - 1) / 2
        val safeStep = step.coerceIn(1, 3)
        return (-half..half).map { it * safeStep }
    }

    private fun wbShootOffsets(count: Int, step: Int): List<Int> {
        val n = normalizeOddCount(count)
        val half = (n - 1) / 2
        val safeStep = step.coerceIn(1, 3)
        val result = ArrayList<Int>(n)
        result += 0
        for (i in 1..half) {
            result += -i * safeStep
            result += i * safeStep
        }
        return result
    }

    private fun adlLevels(shots: Int): List<Int> {
        val n = shots.coerceIn(2, 5)
        return if (n == 2) listOf(0, 5) else (0 until n).toList()
    }

    private fun normalizeOddCount(count: Int): Int = when {
        count <= 3 -> 3
        count <= 5 -> 5
        count <= 7 -> 7
        else -> 9
    }

    private fun roundEv(value: Double): Double {
        val rounded = round(value * 10.0) / 10.0
        return if (abs(rounded) < 1e-9) 0.0 else rounded
    }
}
