package com.niconn.tools.bulb

/**
 * 单条曝光记录：
 * - [timestampMs]：完成 / 停止时的本机墙上时间；
 * - [exposureMs]：曝光时长（纯计时完成为目标时长，手动停止 / 远程为实际曝光时长）；
 * - [modeRaw] / [shutterRaw]：当次相机模式 / 快门快照（未连接时为 null）；
 * - [remoteBulb]：是否由相机 B 门远程控制完成。
 */
data class BulbRecord(
    val timestampMs: Long,
    val exposureMs: Long,
    val modeRaw: Long? = null,
    val shutterRaw: Long? = null,
    val remoteBulb: Boolean = false,
)

/**
 * 纯 Kotlin 记录编解码（按行存储，字段用 `|` 分隔，全部为数字 / 空值 / 0/1，无需转义）。
 * 单行格式：`v1|timestampMs|exposureMs|modeRaw|shutterRaw|remote`。
 */
object BulbRecordCodec {
    const val MAX_RECORDS = 30
    private const val VERSION = "v1"
    private const val SEPARATOR = "|"

    fun encode(records: List<BulbRecord>): String =
        records.take(MAX_RECORDS).joinToString("\n") { encodeLine(it) }

    fun decode(raw: String?): List<BulbRecord> {
        if (raw.isNullOrBlank()) return emptyList()
        val result = ArrayList<BulbRecord>()
        for (line in raw.lineSequence()) {
            val record = decodeLine(line.trim()) ?: continue
            result += record
            if (result.size >= MAX_RECORDS) break
        }
        return result
    }

    /** 新记录放最前并截断到 [MAX_RECORDS] 条。 */
    fun add(records: List<BulbRecord>, record: BulbRecord): List<BulbRecord> =
        (listOf(record) + records).take(MAX_RECORDS)

    private fun encodeLine(record: BulbRecord): String = listOf(
        VERSION,
        record.timestampMs.toString(),
        record.exposureMs.toString(),
        record.modeRaw?.toString() ?: "",
        record.shutterRaw?.toString() ?: "",
        if (record.remoteBulb) "1" else "0",
    ).joinToString(SEPARATOR)

    private fun decodeLine(line: String): BulbRecord? {
        if (line.isEmpty()) return null
        val parts = line.split(SEPARATOR)
        if (parts.size != 6 || parts[0] != VERSION) return null
        val timestamp = parts[1].toLongOrNull() ?: return null
        val exposure = parts[2].toLongOrNull() ?: return null
        if (exposure < 0L) return null
        val mode = parts[3].toLongOrNull()
        val shutter = parts[4].toLongOrNull()
        val remote = when (parts[5]) {
            "1" -> true
            "0" -> false
            else -> return null
        }
        return BulbRecord(
            timestampMs = timestamp,
            exposureMs = exposure,
            modeRaw = mode,
            shutterRaw = shutter,
            remoteBulb = remote,
        )
    }
}
