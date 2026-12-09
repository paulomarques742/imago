package eu.studio742.imago.core.data

import java.security.MessageDigest

/** The start of the id of every camera read over a cable. */
const val CAMERA_SOURCE_PREFIX = "camera:"

/**
 * The id of a camera read over a cable: the same camera on every connection, and another camera of the
 * same model apart. The serial number only goes in hashed, so manifests and the history do not keep it.
 * A camera that gives no serial number is told apart by its model alone.
 */
fun cameraSourceId(vendorId: Int, productId: Int, serialNumber: String?): String {
    val model = "%04x:%04x".format(vendorId, productId)
    val serial = serialNumber?.trim().orEmpty()
    if (serial.isEmpty()) return "$CAMERA_SOURCE_PREFIX$model"
    val digest = MessageDigest.getInstance("SHA-256").digest("$model/$serial".toByteArray())
    return "$CAMERA_SOURCE_PREFIX$model:" + digest.take(8).joinToString("") { "%02x".format(it) }
}

/** The model part of a camera's id, to find the camera among the ones plugged in; null for other sources. */
fun cameraModelOf(sourceId: String): Pair<Int, Int>? {
    if (!sourceId.startsWith(CAMERA_SOURCE_PREFIX)) return null
    val parts = sourceId.removePrefix(CAMERA_SOURCE_PREFIX).split(':')
    if (parts.size < 2) return null
    val vendor = parts[0].toIntOrNull(16) ?: return null
    val product = parts[1].toIntOrNull(16) ?: return null
    return vendor to product
}

/**
 * A small preview a camera keeps for one of its files, for the import grid. Equal for the same file
 * of the same camera, so the image loader can tell two requests apart.
 */
class CameraThumbnail(val sourceId: String, val key: String, private val reader: () -> ByteArray?) {
    /** Over the cable: never on the main thread. Null when the camera has none for this file. */
    fun read(): ByteArray? = reader()

    override fun equals(other: Any?) = other is CameraThumbnail && other.sourceId == sourceId && other.key == key
    override fun hashCode() = 31 * sourceId.hashCode() + key.hashCode()
    override fun toString() = "CameraThumbnail($sourceId/$key)"
}
