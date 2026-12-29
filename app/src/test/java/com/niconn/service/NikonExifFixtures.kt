package com.niconn.service

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** 测试用最小 Nikon EXIF 构造器：JPEG APP1 与 NEF/TIFF 两种容器。 */
internal object NikonExifFixtures {
    fun buildJpeg(lensModel: String?, shutter: Long?, mechanical: Long? = null): ByteArray {
        val tiff = buildTiff(lensModel, shutter, mechanical)
        val app0Payload = byteArrayOf(0x4A, 0x46, 0x49, 0x46, 0, 1, 1, 0, 0, 1, 0, 1, 0, 0)
        val app0Len = 2 + app0Payload.size
        val exifPayload = "Exif\u0000\u0000".toByteArray(Charsets.US_ASCII) + tiff
        val app1Len = 2 + exifPayload.size
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0xFF.toByte(), 0xD8.toByte()))
        out.write(byteArrayOf(0xFF.toByte(), 0xE0.toByte(), (app0Len shr 8).toByte(), app0Len.toByte()))
        out.write(app0Payload)
        out.write(byteArrayOf(0xFF.toByte(), 0xE1.toByte(), (app1Len shr 8).toByte(), app1Len.toByte()))
        out.write(exifPayload)
        out.write(byteArrayOf(0xFF.toByte(), 0xD9.toByte()))
        return out.toByteArray()
    }

    fun buildTiff(lensModel: String?, shutter: Long?, mechanical: Long? = null): ByteArray {
        val maker = buildMakerNote(shutter, mechanical)
        val lensBytes = lensModel?.toByteArray(Charsets.US_ASCII)?.plus(0)
        val exifCount = 1 + if (lensBytes != null) 1 else 0
        val makerOffset = 26 + 2 + exifCount * 12 + 4
        val lensOffset = makerOffset + maker.size
        val total = lensOffset + (lensBytes?.size ?: 0)
        val out = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN)
        out.put(0x49).put(0x49).putShort(42).putInt(8)
        // IFD0 @ 8：ExifIFD 指针
        out.putShort(1)
        out.putShort(0x8769.toShort()).putShort(4).putInt(1).putInt(26)
        out.putInt(0)
        // Exif IFD @ 26：MakerNote + LensModel
        out.putShort(exifCount.toShort())
        out.putShort(0x927C.toShort()).putShort(7).putInt(maker.size).putInt(makerOffset)
        if (lensBytes != null) {
            out.putShort(0xA434.toShort()).putShort(2).putInt(lensBytes.size).putInt(lensOffset)
        }
        out.putInt(0)
        out.put(maker)
        if (lensBytes != null) out.put(lensBytes)
        return out.array()
    }

    /**
     * 带完整拍摄参数的 NEF/TIFF 头：IFD0(Make/Model/ExifIFD 指针) + ExifIFD
     * (MakerNote/LensModel/ISO/曝光/光圈/焦距/拍摄时间)。
     */
    fun buildTiffWithPhotoFields(
        make: String = "NIKON CORPORATION",
        model: String = "NIKON Z50_2",
        lensModel: String = "NIKKOR Z DX 16-50mm f/3.5-6.3 VR",
        shutter: Long = 123456,
        iso: Int = 400,
        exposureTime: Pair<Int, Int> = 1 to 250,
        fNumber: Pair<Int, Int> = 28 to 10,
        focalLength: Pair<Int, Int> = 50 to 1,
        dateTimeOriginal: String = "2026:12:29 10:20:30",
    ): ByteArray {
        val maker = buildMakerNote(shutter, null)
        val ifd0Draft = listOfNotNull(
            asciiEntry(0x010F, make),
            asciiEntry(0x0110, model),
        )
        val ifd0Count = 1 + ifd0Draft.size
        val ifd0Offset = 8
        val exifOffset = ifd0Offset + 2 + ifd0Count * 12 + 4

        val isoInline = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
            .putShort(iso.toShort()).array()
        val exifEntries = listOf(
            Entry(0x927C, 7, maker.size, payload = maker),
            asciiEntry(0x9003, dateTimeOriginal)!!,
            asciiEntry(0xA434, lensModel)!!,
            rationalEntry(0x829A, exposureTime),
            rationalEntry(0x829D, fNumber),
            rationalEntry(0x920A, focalLength),
            Entry(0x8827, 3, 1, inline = isoInline),
        )
        var cursor = exifOffset + 2 + exifEntries.size * 12 + 4
        for (e in ifd0Draft + exifEntries) {
            if (e.payload != null) {
                e.offset = cursor
                cursor += e.payload.size
            }
        }
        val exifPointer = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(exifOffset).array()
        val ifd0Entries = listOf(Entry(0x8769, 4, 1, inline = exifPointer)) + ifd0Draft

        val out = ByteBuffer.allocate(cursor).order(ByteOrder.LITTLE_ENDIAN)
        out.put(0x49).put(0x49).putShort(42).putInt(ifd0Offset)
        writeIfd(out, ifd0Entries)
        writeIfd(out, exifEntries)
        (ifd0Draft + exifEntries).forEach { e ->
            e.payload?.let {
                out.position(e.offset)
                out.put(it)
            }
        }
        return out.array()
    }

    private class Entry(
        val tag: Int,
        val type: Int,
        val count: Int,
        val inline: ByteArray? = null,
        val payload: ByteArray? = null,
        var offset: Int = 0,
    )

    private fun asciiEntry(tag: Int, value: String?): Entry? {
        if (value == null) return null
        val bytes = value.toByteArray(Charsets.US_ASCII) + 0
        return if (bytes.size <= 4) {
            Entry(tag, 2, bytes.size, inline = bytes.copyOf(4))
        } else {
            Entry(tag, 2, bytes.size, payload = bytes)
        }
    }

    private fun rationalEntry(tag: Int, value: Pair<Int, Int>): Entry {
        val payload = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(value.first).putInt(value.second).array()
        return Entry(tag, 5, 1, payload = payload)
    }

    private fun writeIfd(out: ByteBuffer, entries: List<Entry>) {
        out.putShort(entries.size.toShort())
        for (e in entries) {
            out.putShort(e.tag.toShort())
            out.putShort(e.type.toShort())
            out.putInt(e.count)
            if (e.inline != null) {
                out.put(e.inline.copyOf(4))
            } else {
                out.putInt(e.offset)
            }
        }
        out.putInt(0)
    }

    private fun buildMakerNote(shutter: Long?, mechanical: Long?): ByteArray {
        val entries = listOfNotNull(
            shutter?.let { 0x00A7 to it },
            mechanical?.let { 0x0037 to it },
        )
        val innerSize = 8 + 2 + entries.size * 12 + 4
        val out = ByteBuffer.allocate(10 + innerSize).order(ByteOrder.LITTLE_ENDIAN)
        out.put("Nikon".toByteArray(Charsets.US_ASCII))
        out.put(0)
        out.put(byteArrayOf(0x02, 0x10, 0x00, 0x00))
        // 内嵌 TIFF 头（相对自身起点寻址）
        out.put(0x49).put(0x49).putShort(42).putInt(8)
        out.putShort(entries.size.toShort())
        entries.forEach { (tag, value) ->
            out.putShort(tag.toShort()).putShort(4).putInt(1).putInt(value.toInt())
        }
        out.putInt(0)
        return out.array()
    }
}
