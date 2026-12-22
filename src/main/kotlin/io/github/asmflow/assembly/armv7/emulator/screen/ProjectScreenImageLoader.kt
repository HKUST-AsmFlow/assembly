package io.github.asmflow.assembly.armv7.emulator.screen

import com.intellij.openapi.project.Project
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.Locale
import javax.imageio.ImageIO
import javax.imageio.ImageReader

/**
 * Loads guest-supplied image paths from inside the project directory only.
 */
class ProjectScreenImageLoader(
    private val project: Project,
    private val limits: ScreenLimits,
) : ScreenImageLoader {
    override fun load(path: String): ScreenImageLoadResult {
        if (path.isEmpty() || path.length > limits.maxPathLength) {
            return ScreenImageLoadResult.Failed("invalid image path")
        }

        val base = project.basePath?.let { Paths.get(it).toAbsolutePath().normalize() }
            ?: return ScreenImageLoadResult.Failed("project has no base directory")

        val candidate = base.resolve(path).normalize()
        if (!candidate.startsWith(base)) {
            return ScreenImageLoadResult.Failed("image path is outside the project")
        }
        if (!Files.isRegularFile(candidate)) {
            return ScreenImageLoadResult.Failed("image file does not exist: $path")
        }

        val realBase = try {
            base.toRealPath()
        } catch (e: Exception) {
            return ScreenImageLoadResult.Failed("cannot resolve project directory: ${e.message}")
        }
        val realFile = try {
            candidate.toRealPath()
        } catch (e: Exception) {
            return ScreenImageLoadResult.Failed("cannot resolve image file: ${e.message}")
        }
        if (!realFile.startsWith(realBase)) {
            return ScreenImageLoadResult.Failed("image path is outside the project")
        }

        val sourceBytes = try {
            Files.size(realFile)
        } catch (e: Exception) {
            return ScreenImageLoadResult.Failed("cannot read image file: ${e.message}")
        }
        if (sourceBytes > limits.maxSourceBytes) {
            return ScreenImageLoadResult.Failed("image file is too large ($sourceBytes bytes)")
        }

        return try {
            decode(realFile)
        } catch (e: Exception) {
            ScreenImageLoadResult.Failed("invalid image: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun decode(file: Path): ScreenImageLoadResult {
        val input = ImageIO.createImageInputStream(file.toFile())
            ?: return ScreenImageLoadResult.Failed("unsupported image")
        input.use { stream ->
            val readers = ImageIO.getImageReaders(stream)
            var selectedReader: ImageReader? = null
            while (readers.hasNext()) {
                val candidate = readers.next()
                if (candidate.formatName.lowercase(Locale.ROOT) in SUPPORTED_FORMATS) {
                    selectedReader = candidate
                    break
                }
                candidate.dispose()
            }
            val reader = selectedReader
                ?: return ScreenImageLoadResult.Failed("unsupported image format (only PNG/JPEG are supported)")
            try {
                reader.input = stream
                val width = reader.getWidth(0)
                val height = reader.getHeight(0)
                if (width <= 0 || height <= 0 || width > limits.maxImageSide || height > limits.maxImageSide) {
                    return ScreenImageLoadResult.Failed("image dimensions ${width}x$height exceed limits")
                }
                if (width.toLong() * height > limits.maxDecodedPixels) {
                    return ScreenImageLoadResult.Failed("image pixel count exceeds limits")
                }

                val decoded = reader.read(0) ?: return ScreenImageLoadResult.Failed("cannot decode image")
                val pixels = IntArray(width * height)
                decoded.getRGB(0, 0, width, height, pixels, 0, width)
                return ScreenImageLoadResult.Loaded(ScreenImage(width, height, pixels), file.toAbsolutePath().toString())
            } finally {
                reader.dispose()
            }
        }
    }

    private companion object {
        val SUPPORTED_FORMATS = setOf("png", "jpeg", "jpg")
    }
}
