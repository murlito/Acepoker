package com.usbcamera.streamer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.util.AttributeSet
import android.view.View

class CardOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {
    
    private val paint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f
        isAntiAlias = true
    }
    
    private val textPaint = Paint().apply {
        color = Color.WHITE
        textSize = 32f
        isAntiAlias = true2025-11-06 03:33:37.596  1311-1510  WifiStaIfaceHidlImpl    system_server                        D  getCachedScanData is not implemented by HIDL
        --------- beginning of main
        2025-11-06 03:29:11.599  5149-5149  USBCameraStreamer       com.usbcamera.streamer               D  MainActivity created
        2025-11-06 03:29:11.715  5149-5149  USBCameraStreamer       com.usbcamera.streamer               D  OpenCV loaded successfully
        2025-11-06 03:29:11.727  5149-5149  USBCameraStreamer       com.usbcamera.streamer               D  Initializing camera
        2025-11-06 03:29:11.867  5149-5149  USBCameraStreamer       com.usbcamera.streamer               D  SurfaceTexture available: 533x399
        2025-11-06 03:29:12.238  5149-5149  USBCameraStreamer       com.usbcamera.streamer               D  USB Monitor registered
        2025-11-06 03:29:13.247  5149-5185  USBCameraStreamer       com.usbcamera.streamer               D  USB device attached: /dev/bus/usb/001/002
        2025-11-06 03:29:13.988  5149-5185  USBCameraStreamer       com.usbcamera.streamer               D  USB device connected, permission granted
        2025-11-06 03:29:13.988  5149-5185  USBCameraStreamer       com.usbcamera.streamer               D  Surface ready, opening camera immediately
        2025-11-06 03:29:13.989  5149-5209  USBCameraStreamer       com.usbcamera.streamer               D  Opening UVCCamera...
        2025-11-06 03:29:14.014  5149-5209  USBCameraStreamer       com.usbcamera.streamer               D  Camera opened, setting preview size...
        2025-11-06 03:29:14.014  5149-5209  USBCameraStreamer       com.usbcamera.streamer               D  Trying 640x480 MJPEG
        2025-11-06 03:29:14.046  5149-5209  USBCameraStreamer       com.usbcamera.streamer               D  Preview size set: 640x480 MJPEG
        2025-11-06 03:29:14.046  5149-5149  USBCameraStreamer       com.usbcamera.streamer               D  SurfaceTexture available, starting preview
        2025-11-06 03:29:14.047  5149-5149  USBCameraStreamer       com.usbcamera.streamer               D  Preview started successfully!

        style = Paint.Style.FILL
        setShadowLayer(4f, 2f, 2f, Color.BLACK)
    }
    
    private var detectedCards: List<CardDetector.DetectedCard> = emptyList()
    private var scaleX = 1f
    private var scaleY = 1f
    
    fun updateCards(cards: List<CardDetector.DetectedCard>, videoWidth: Int, videoHeight: Int) {
        detectedCards = cards
        
        scaleX = width.toFloat() / videoWidth.toFloat()
        scaleY = height.toFloat() / videoHeight.toFloat()
        
        invalidate()
    }
    
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        
        for (card in detectedCards) {
            val scaledRect = Rect(
                (card.bounds.left * scaleX).toInt(),
                (card.bounds.top * scaleY).toInt(),
                (card.bounds.right * scaleX).toInt(),
                (card.bounds.bottom * scaleY).toInt()
            )
            
            val color = when {
                card.confidence > 0.8f -> Color.GREEN
                card.confidence > 0.5f -> Color.YELLOW
                else -> Color.RED
            }
            paint.color = color
            
            canvas.drawRect(scaledRect, paint)
            
            val cornerRadius = 12f
            canvas.drawCircle(scaledRect.left.toFloat(), scaledRect.top.toFloat(), cornerRadius, paint)
            canvas.drawCircle(scaledRect.right.toFloat(), scaledRect.top.toFloat(), cornerRadius, paint)
            canvas.drawCircle(scaledRect.left.toFloat(), scaledRect.bottom.toFloat(), cornerRadius, paint)
            canvas.drawCircle(scaledRect.right.toFloat(), scaledRect.bottom.toFloat(), cornerRadius, paint)
            
            val confidenceText = "${(card.confidence * 100).toInt()}%"
            canvas.drawText(
                confidenceText,
                scaledRect.left.toFloat() + 10f,
                scaledRect.top.toFloat() - 10f,
                textPaint
            )
        }
    }
}
