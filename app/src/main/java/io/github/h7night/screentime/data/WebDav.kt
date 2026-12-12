package io.github.h7night.screentime.data

import kotlinx.coroutines.delay
import okhttp3.Credentials
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.security.KeyStore
import java.security.cert.CertificateFactory
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

internal fun webDavBatchPath(manifest: JSONObject): String {
    val device = manifest.getString("device_id")
    val batch = manifest.getString("batch_id")
    val id = Regex("[A-Za-z0-9][A-Za-z0-9_.-]{0,127}")
    require(manifest.getString("platform") == "android" && id.matches(device) && id.matches(batch))
    val zone = ZoneId.of(manifest.getString("timezone"))
    val day = Instant.parse(manifest.getString("capture_started")).atZone(zone).toLocalDate()
    return "/raw/android/$device/${day.format(DateTimeFormatter.ofPattern("uuuu/MM/dd"))}/$batch"
}

internal class WebDav(endpoint: String, username: String, password: String, ca: InputStream?) {
    private val base = endpoint.trim().toHttpUrl().also {
        require(it.isHttps && it.username.isEmpty() && it.password.isEmpty() && it.query == null && it.fragment == null) {
            "A clean HTTPS WebDAV URL is required"
        }
    }.toString().trimEnd('/')
    private val auth = Credentials.basic(username, password)
    private val client = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .callTimeout(60, TimeUnit.SECONDS)
        .apply {
            if (ca != null) {
                val certificate = CertificateFactory.getInstance("X.509").generateCertificate(ca)
                val store = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
                    load(null, null)
                    setCertificateEntry("nas", certificate)
                }
                val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(store) }
                val trust = factory.trustManagers.filterIsInstance<X509TrustManager>().single()
                val context = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trust), null) }
                sslSocketFactory(context.socketFactory, trust)
            }
        }.build()

    private fun call(method: String, path: String, body: RequestBody? = null) =
        client.newCall(Request.Builder().url(base + path).header("Authorization", auth).method(method, body).build())

    private fun put(path: String, file: File, digest: String) {
        call("PUT", path, file.asRequestBody()).execute().use {
            if (it.code in 200..299) return
            check(it.code == 403) { "WebDAV upload returned HTTP ${it.code}" }
        }
        call("GET", path).execute().use {
            val remote = it.body
            check(it.isSuccessful && remote != null && remote.source().sha256Matches(digest)) {
                "WebDAV refused upload and no matching file exists"
            }
        }
    }

    private fun okio.BufferedSource.sha256Matches(expected: String): Boolean {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        inputStream().use { input ->
            val buffer = ByteArray(65536)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }.equals(expected, ignoreCase = true)
    }

    suspend fun upload(directory: File) {
        val manifest = Archive.verify(directory)
        val path = webDavBatchPath(manifest)
        val manifestFile = directory.resolve("manifest.json")
        val expected = Archive.sha256(manifestFile)
        val receipt = path.replaceFirst("/raw/", "/receipts/") + ".json"

        fun archived(): Boolean = call("GET", receipt).execute().use {
            if (it.code == 404) return@use false
            check(it.isSuccessful) { "WebDAV receipt returned HTTP ${it.code}" }
            val result = JSONObject(checkNotNull(it.body).string())
            check(result.optString("status") == "archived" && result.optString("manifest_sha256") == expected) {
                "The NAS receipt does not match the local batch"
            }
            true
        }
        if (archived()) return
        val parts = path.split('/')
        for (count in 5..parts.size) {
            call("MKCOL", parts.take(count).joinToString("/")).execute().use {
                check(it.code == 201 || it.code == 405) { "WebDAV directory creation returned HTTP ${it.code}" }
            }
        }
        val files = manifest.getJSONArray("files")
        for (index in 0 until files.length()) {
            val entry = files.getJSONObject(index)
            val file = directory.resolve(entry.getString("path"))
            put("$path/${file.name}", file, entry.getString("sha256"))
        }
        put("$path/manifest.json", manifestFile, expected)
        repeat(40) {
            if (archived()) return
            delay(2000)
        }
        error("The NAS archive receipt has not arrived yet")
    }
}
