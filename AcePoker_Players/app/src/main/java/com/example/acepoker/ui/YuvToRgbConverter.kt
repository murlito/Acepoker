package com.example.acepoker.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.media.Image
import android.renderscript.Allocation
import android.renderscript.Element
import android.renderscript.RenderScript
import android.renderscript.ScriptIntrinsicYuvToRGB
import android.renderscript.Type
import java.nio.ByteBuffer

/**
 * Вспомогательный класс для преобразования объекта Image (в формате YUV)
 * в Bitmap (в формате RGB).
 */
class YuvToRgbConverter(context: Context) {

    private val rs: RenderScript = RenderScript.create(context)
    private val script: ScriptIntrinsicYuvToRGB = ScriptIntrinsicYuvToRGB.create(rs, Element.U8_4(rs))

    // Буферы для данных изображения
    private var yuvBuffer: ByteBuffer? = null
    private var yuvType: Type? = null
    private var yuvAllocation: Allocation? = null
    private var rgbaType: Type? = null
    private var rgbaAllocation: Allocation? = null

    /**
     * Преобразует Image (YUV_420_888) в Bitmap (ARGB_8888).
     */
    @Synchronized
    fun toBitmap(image: Image): Bitmap {
        val width = image.width
        val height = image.height

        // 1. Подготовка буферов и Allocations (если нужно)
        prepareBuffers(width, height)

        // 2. Копирование данных YUV из Image в yuvAllocation
        val yPlane = image.planes[0].buffer
        val uPlane = image.planes[1].buffer
        val vPlane = image.planes[2].buffer

        val ySize = yPlane.remaining()
        val uSize = uPlane.remaining()
        val vSize = vPlane.remaining()

        yuvBuffer!!.put(yPlane)
        yuvBuffer!!.put(vPlane) // ВАЖНО: VU-порядок для NV21
        yuvBuffer!!.put(uPlane)

        yuvBuffer!!.rewind()
        yuvAllocation!!.copyFrom(yuvBuffer!!.array())

        // 3. Выполнение скрипта конвертации
        script.setInput(yuvAllocation)
        script.forEach(rgbaAllocation)

        // 4. Создание Bitmap и копирование в него данных из rgbaAllocation
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        rgbaAllocation!!.copyTo(bitmap)

        return bitmap
    }

    /**
     * Создает или переиспользует буферы нужного размера
     */
    private fun prepareBuffers(width: Int, height: Int) {
        if (yuvBuffer != null &&
            yuvType?.x == width &&
            yuvType?.y == height
        ) {
            // Буферы уже нужного размера, ничего не делаем
            return
        }

        // Формат NV21 (YUV 4:2:0) требует (ширина * высота * 1.5) байт
        val yuvSize = (width * height * ImageFormat.getBitsPerPixel(ImageFormat.YUV_420_888) / 8.0).toInt()

        // Создаем типы данных для RenderScript
        yuvType = Type.Builder(rs, Element.U8(rs))
            .setX(yuvSize)
            .create()

        rgbaType = Type.Builder(rs, Element.RGBA_8888(rs))
            .setX(width)
            .setY(height)
            .create()

        // Создаем буфер в памяти
        yuvBuffer = ByteBuffer.allocateDirect(yuvSize)

        // Создаем Allocations (память, с которой работает RenderScript)
        yuvAllocation = Allocation.createTyped(rs, yuvType, Allocation.USAGE_SCRIPT)
        rgbaAllocation = Allocation.createTyped(rs, rgbaType, Allocation.USAGE_SCRIPT)

        // Привязываем Allocation к скрипту
        script.setInput(yuvAllocation)
    }
}
    /**
     * Преобразует ByteBuffer (NV21) в Bitmap (ARGB_8888).
     * Используется для UVC камер. Более эффективно чем JPEG compression.
     */
    @Synchronized
    fun toBitmap(nv21Data: ByteBuffer, width: Int, height: Int): Bitmap {
        // 1. Подготовка буферов и Allocations (если нужно)
        prepareBuffers(width, height)
        
        // 2. Копирование NV21 данных в yuvAllocation
        nv21Data.rewind()
        val dataArray = ByteArray(nv21Data.remaining())
        nv21Data.get(dataArray)
        nv21Data.rewind()
        
        yuvAllocation!!.copyFrom(dataArray)
        
        // 3. Выполнение скрипта конвертации
        script.setInput(yuvAllocation)
        script.forEach(rgbaAllocation)
        
        // 4. Создание Bitmap и копирование в него данных из rgbaAllocation
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        rgbaAllocation!!.copyTo(bitmap)
        
        return bitmap
    }
