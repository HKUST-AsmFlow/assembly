package io.github.asmflow.assembly.armv7.emulator.screen

/**
 * Mutable staged scene, owned and mutated only on the emulation thread. Use [present] to create
 * an immutable [ScreenFrame] for the UI.
 */
class ScreenState(
    spec: ScreenSpec = ScreenSpec(),
    private val limits: ScreenLimits = ScreenLimits(),
    private val textRenderer: ScreenTextRenderer = AwtScreenTextRenderer(),
    private val composer: ScreenComposer = ScreenComposer(spec),
) {
    private val spec = spec
    private val images = ArrayList<ScreenImage>(limits.maxImages)
    private val imageHandlesByPath = HashMap<String, Int>()
    private val sprites = ArrayList<Sprite>(limits.maxSprites)
    private val texts = arrayOfNulls<TextSlot>(limits.maxTextSlots)

    private var background: ScreenImage? = null
    private var generation = 0L
    private var totalDecodedPixels = 0L

    var lastImageError: String? = null
        private set

    fun loadImage(path: String, loader: ScreenImageLoader): Int {
        lastImageError = null
        if (path.isEmpty() || path.length > limits.maxPathLength) {
            lastImageError = "invalid image path"
            return INVALID_HANDLE
        }

        imageHandlesByPath[path]?.let { return it }

        val result = loader.load(path)
        if (result !is ScreenImageLoadResult.Loaded) {
            lastImageError = (result as? ScreenImageLoadResult.Failed)?.reason ?: "image load failed"
            return INVALID_HANDLE
        }

        imageHandlesByPath[result.cacheKey]?.let { handle ->
            imageHandlesByPath[path] = handle
            return handle
        }

        if (images.size >= limits.maxImages) {
            lastImageError = "image limit reached (${limits.maxImages})"
            return INVALID_HANDLE
        }

        val imagePixels = result.image.width.toLong() * result.image.height
        if (totalDecodedPixels + imagePixels > limits.maxTotalDecodedPixels) {
            lastImageError = "decoded image memory limit reached"
            return INVALID_HANDLE
        }

        val handle = images.size
        images.add(result.image)
        totalDecodedPixels += imagePixels
        imageHandlesByPath[result.cacheKey] = handle
        imageHandlesByPath[path] = handle
        return handle
    }

    fun setBackground(imageHandle: Int): Int {
        if (imageHandle == INVALID_HANDLE) {
            background = null
            return OK
        }

        val image = images.getOrNull(imageHandle) ?: return FAILED
        background = composer.scaleToScreen(image)
        return OK
    }

    fun createSprite(): Int {
        if (sprites.size >= limits.maxSprites) return FAILED
        sprites.add(Sprite(INVALID_HANDLE, 0, 0, Sprite.FLAG_HIDDEN))
        return sprites.lastIndex
    }

    fun moveSprite(spriteId: Int, x: Int, y: Int): Int {
        val sprite = sprites.getOrNull(spriteId) ?: return FAILED
        sprites[spriteId] = sprite.copy(x = x, y = y)
        return OK
    }

    fun setSprite(spriteId: Int, imageHandle: Int, flags: Int): Int {
        val sprite = sprites.getOrNull(spriteId) ?: return FAILED
        if (imageHandle !in images.indices) return FAILED
        sprites[spriteId] = sprite.copy(imageHandle = imageHandle, flags = flags)
        return OK
    }

    fun setText(slot: Int, x: Int, y: Int, text: String?): Int {
        if (slot !in texts.indices) return FAILED
        if (text == null || text.isEmpty()) {
            texts[slot] = null
            return OK
        }
        if (text.length > limits.maxTextLength) return FAILED

        texts[slot] = TextSlot(x, y, textRenderer.render(text))
        return OK
    }

    fun present(): ScreenFrame {
        generation++
        return composer.compose(background, sprites, texts, images, generation)
    }

    /**
     * Clears the scene and returns a blank frame with the next generation.
     */
    fun reset(): ScreenFrame {
        images.clear()
        imageHandlesByPath.clear()
        totalDecodedPixels = 0L
        sprites.clear()
        texts.fill(null)
        background = null
        textRenderer.clear()
        generation++
        return ScreenFrame.empty(spec, generation)
    }

    private companion object {
        const val INVALID_HANDLE = -1
        const val OK = 0
        const val FAILED = -1
    }
}
