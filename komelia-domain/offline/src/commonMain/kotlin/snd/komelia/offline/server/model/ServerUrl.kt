package snd.komelia.offline.server.model

/**
 * Comparison key of a server address. The same server can be saved as "https://host/", "https://host"
 * or "https://HOST:443": letter case of scheme and host, trailing slashes, default ports and the scheme
 * itself are ignored, the path is kept.
 */
fun serverUrlKey(url: String): String {
    val value = url.trim()
    val schemeEnd = value.indexOf("://")
    val rest = if (schemeEnd >= 0) value.substring(schemeEnd + 3) else value
    val pathStart = rest.indexOf('/').let { if (it < 0) rest.length else it }
    val authority = rest.substring(0, pathStart).lowercase().removeSuffix(":443").removeSuffix(":80")
    val path = rest.substring(pathStart).trimEnd('/')
    return authority + path
}

fun sameServerUrl(first: String, second: String) = serverUrlKey(first) == serverUrlKey(second)
