package ovh.battistella.sillon.data.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

object ReleaseFiles {
    private const val BUFFER_SIZE = 64 * 1024
    private val sum = Regex("[0-9a-f]{64}")

    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    suspend fun checksum(client: OkHttpClient, release: Release, name: String): String = withContext(Dispatchers.IO) {
        val url = release.checksumUrl ?: throw IOException("No checksum")
        client.newCall(request(url)).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val line = response.body?.string().orEmpty().lines().firstOrNull { it.trim().endsWith(name) }
            line?.trim()?.substringBefore(' ')?.lowercase()?.takeIf(sum::matches)
                ?: throw IOException("No checksum for the installer")
        }
    }

    suspend fun download(client: OkHttpClient, release: Release, target: File, onProgress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        val url = release.installerUrl ?: throw IOException("No installer")
        target.parentFile?.mkdirs()
        val part = File(target.parentFile, target.name + ".part")
        client.newCall(request(url)).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val body = response.body ?: throw IOException("Empty body")
            val total = body.contentLength().takeIf { it > 0 } ?: release.installerSize
            var written = 0L
            body.byteStream().use { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (true) {
                        coroutineContext.ensureActive()
                        onProgress(if (total > 0) (written.toFloat() / total).coerceIn(0f, 1f) else 0f)
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        written += read
                    }
                }
            }
        }
        target.delete()
        if (!part.renameTo(target)) throw IOException("Could not move ${part.name}")
    }

    private fun request(url: String) = Request.Builder().url(url).header("User-Agent", "Sillon").build()
}
