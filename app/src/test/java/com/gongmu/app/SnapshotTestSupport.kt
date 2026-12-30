package com.gongmu.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import app.cash.paparazzi.Snapshot
import app.cash.paparazzi.SnapshotHandler
import java.io.File
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy

/**
 * Writes full-resolution PNGs into artwork/screenshots for visual review.
 *
 * The Android unit-test compile classpath does not expose the JDK's AWT types, so
 * ImageIO is called reflectively. The proxy still implements Paparazzi's
 * SnapshotHandler.FrameHandler and receives the real BufferedImage at test runtime.
 */
class FileSnapshotHandler(private val outputDir: File) : SnapshotHandler {
    override fun newFrameHandler(
        snapshot: Snapshot,
        frameCount: Int,
        fps: Int,
    ): SnapshotHandler.FrameHandler {
        val requestedName = snapshot.name?.takeIf { it.isNotBlank() }
            ?: snapshot.testName?.methodName
            ?: "snapshot"
        val safeName = requestedName.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val file = File(outputDir, "$safeName.png")
        outputDir.mkdirs()
        val handler = InvocationHandler { proxy, method, args ->
            when (method.name) {
                "handle" -> {
                    val image = args?.firstOrNull()
                    if (image != null) {
                        val imageIO = Class.forName("javax.imageio.ImageIO")
                        val renderedImage = Class.forName("java.awt.image.RenderedImage")
                        val write = imageIO.getMethod(
                            "write",
                            renderedImage,
                            String::class.java,
                            File::class.java,
                        )
                        write.invoke(null, image, "png", file)
                        println("Saved screenshot: ${file.absolutePath}")
                    }
                    null
                }
                "close" -> null
                "toString" -> "FileSnapshotHandler.FrameHandler"
                "hashCode" -> System.identityHashCode(proxy)
                "equals" -> proxy === args?.firstOrNull()
                else -> null
            }
        }
        return Proxy.newProxyInstance(
            javaClass.classLoader,
            arrayOf(SnapshotHandler.FrameHandler::class.java),
            handler,
        ) as SnapshotHandler.FrameHandler
    }

    override fun close() = Unit
}

fun screenshotDir(): File =
    File(System.getProperty("gongmu.screenshot.dir") ?: "artwork/screenshots")

fun screenshotPaparazzi(
    deviceConfig: DeviceConfig = DeviceConfig.PIXEL_5.copy(softButtons = false),
): Paparazzi = Paparazzi(
    deviceConfig = deviceConfig,
    theme = "android:Theme.Material.Light.NoActionBar",
    snapshotHandler = FileSnapshotHandler(screenshotDir()),
)
