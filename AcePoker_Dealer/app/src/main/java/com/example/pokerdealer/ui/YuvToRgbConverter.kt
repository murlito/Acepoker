package com.example.pokerdealer.ui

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

class YuvToRgbConverter(context: Context) {

    private val rs: RenderScript = RenderScript.create(context)
    private val script: ScriptIntrinsicYuvToRGB = ScriptIntrinsicYuvToRGB.create(rs, Element.U8_4(rs))

    private var yuvBuffer: ByteBuffer? = null
    private var yuvType: Type? = null
    private var yuvAllocation: Allocation? = null
    private var rgbaType: Type? = null
    private var rgbaAllocation: Allocation? = null

    @Synchronized
    fun toBitmap(image: Image): Bitmap {
        val width = image.width
        val height = image.height

        prepareBuffers(width, height)

        val yPlane = image.planes[0].buffer
        val uPlane = image.planes[1].buffer
        val vPlane = image.planes[2].buffer

        val ySize = yPlane.remaining()
        val uSize = uPlane.remaining()
        val vSize = vPlane.remaining()

        yuvBuffer!!.put(yPlane)
        yuvBuffer!!.put(vPlane)
        yuvBuffer!!.put(uPlane)

        yuvBuffer!!.rewind()
        yuvAllocation!!.copyFrom(yuvBuffer!!.array())

        script.setInput(yuvAllocation)
        script.forEach(rgbaAllocation)

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        rgbaAllocation!!.copyTo(bitmap)

        return bitmap
    }

    @Synchronized
    fun toBitmap(nv21Data: ByteBuffer, width: Int, height: Int): Bitmap {
        prepareBuffers(width, height)
        
        nv21Data.rewind()
        val dataArray = ByteArray(nv21Data.remaining())
        nv21Data.get(dataArray)
        nv21Data.rewind()
        
        yuvAllocation!!.copyFrom(dataArray)
        
        script.setInput(yuvAllocation)
        script.forEach(rgbaAllocation)
        
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        rgbaAllocation!!.copyTo(bitmap)
        
        return bitmap
    }

    private fun prepareBuffers(width: Int, height: Int) {
        if (yuvBuffer != null &&
            yuvType?.x == width &&
            yuvType?.y == height
        ) {
            return
        }

        val yuvSize = (width * height * ImageFormat.getBitsPerPixel(ImageFormat.YUV_420_888) / 8.0).toInt()

        yuvType = Type.Builder(rs, Element.U8(rs))
            .setX(yuvSize)
            .create()

        rgbaType = Type.Builder(rs, Element.RGBA_8888(rs))
            .setX(width)
            .setY(height)
            .create()

        yuvBuffer = ByteBuffer.allocateDirect(yuvSize)

        yuvAllocation = Allocation.createTyped(rs, yuvType, Allocation.USAGE_SCRIPT)
        rgbaAllocation = Allocation.createTyped(rs, rgbaType, Allocation.USAGE_SCRIPT)

        script.setInput(yuvAllocation)
    }
}
