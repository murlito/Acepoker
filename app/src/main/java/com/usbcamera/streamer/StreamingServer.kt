package com.usbcamera.streamer

import fi.iki.elonen.NanoHTTPD
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer

class StreamingServer(port: Int) : NanoHTTPD(port) {
    
    private var currentFrame: ByteArray? = null
    private val frameSync = Object()
    
    fun updateFrame(frame: ByteBuffer) {
        synchronized(frameSync) {
            val bytes = ByteArray(frame.remaining())
            frame.get(bytes)
            currentFrame = bytes
        }
    }
    
    override fun serve(session: IHTTPSession): Response {
        val uri = session.uri
        
        return when {
            uri == "/" || uri == "/index.html" -> serveWebPage()
            uri == "/stream" -> serveMJPEGStream()
            else -> newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "Not Found")
        }
    }
    
    private fun serveWebPage(): Response {
        val html = """
            <!DOCTYPE html>
            <html>
            <head>
                <meta charset="UTF-8">
                <meta name="viewport" content="width=device-width, initial-scale=1.0">
                <title>USB Camera Stream</title>
                <style>
                    body {
                        margin: 0;
                        padding: 20px;
                        background-color: #1a1a1a;
                        font-family: Arial, sans-serif;
                        display: flex;
                        flex-direction: column;
                        align-items: center;
                        justify-content: center;
                        min-height: 100vh;
                    }
                    h1 {
                        color: #fff;
                        margin-bottom: 20px;
                    }
                    #stream {
                        max-width: 90vw;
                        max-height: 70vh;
                        border: 3px solid #4CAF50;
                        border-radius: 8px;
                        box-shadow: 0 4px 6px rgba(0, 0, 0, 0.3);
                    }
                    .info {
                        color: #ccc;
                        margin-top: 20px;
                        text-align: center;
                    }
                </style>
            </head>
            <body>
                <h1>USB Camera Live Stream</h1>
                <img id="stream" src="/stream" alt="Camera Stream">
                <div class="info">
                    <p>Streaming from USB Camera on local network</p>
                </div>
            </body>
            </html>
        """.trimIndent()
        
        return newFixedLengthResponse(Response.Status.OK, "text/html", html)
    }
    
    private fun serveMJPEGStream(): Response {
        return object : Response(Response.Status.OK, "multipart/x-mixed-replace; boundary=--boundary", MJPEGInputStream()) {
            init {
                addHeader("Cache-Control", "no-cache, no-store, must-revalidate")
                addHeader("Pragma", "no-cache")
                addHeader("Expires", "0")
            }
        }
    }
    
    private inner class MJPEGInputStream : InputStream() {
        private var currentStream: ByteArrayInputStream? = null
        private val boundary = "\r\n--boundary\r\n".toByteArray()
        private val headerTemplate = "Content-Type: image/jpeg\r\nContent-Length: "
        private var boundaryIndex = 0
        private var isFirst = true
        
        override fun read(): Int {
            if (currentStream == null || currentStream!!.available() == 0) {
                prepareNextFrame()
            }
            return currentStream?.read() ?: -1
        }
        
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (currentStream == null || currentStream!!.available() == 0) {
                prepareNextFrame()
            }
            return currentStream?.read(b, off, len) ?: -1
        }
        
        private fun prepareNextFrame() {
            val frame = synchronized(frameSync) {
                currentFrame?.clone()
            }
            
            if (frame != null) {
                val outputStream = ByteArrayOutputStream()
                
                try {
                    if (!isFirst) {
                        outputStream.write(boundary)
                    } else {
                        isFirst = false
                        outputStream.write("--boundary\r\n".toByteArray())
                    }
                    
                    val header = "$headerTemplate${frame.size}\r\n\r\n"
                    outputStream.write(header.toByteArray())
                    outputStream.write(frame)
                    
                    currentStream = ByteArrayInputStream(outputStream.toByteArray())
                } catch (e: IOException) {
                    e.printStackTrace()
                }
            } else {
                Thread.sleep(33)
            }
        }
    }
}
