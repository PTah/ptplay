package ru.ptplay.app.webdav

import android.net.Uri
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import ru.ptplay.app.smb.isAudioName
import java.io.IOException
import java.util.concurrent.TimeUnit

data class WebDavEntry(
    val name: String,
    val url: String,
    val directory: Boolean,
    val size: Long,
)

data class WebDavAccount(
    val baseUrl: String,
    val user: String,
    val password: String,
)

class WebDavClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun list(account: WebDavAccount, folderUrl: String): List<WebDavEntry> {
        val target = folderUrl.ifBlank { account.baseUrl }.trimEnd('/') + "/"
        val body = """
            <?xml version="1.0" encoding="utf-8"?>
            <d:propfind xmlns:d="DAV:">
              <d:prop>
                <d:displayname/>
                <d:resourcetype/>
                <d:getcontentlength/>
              </d:prop>
            </d:propfind>
        """.trimIndent().toRequestBody("application/xml; charset=utf-8".toMediaType())
        val request = Request.Builder()
            .url(target)
            .method("PROPFIND", body)
            .header("Depth", "1")
            .applyAuth(account)
            .build()
        http.newCall(request).execute().use { response ->
            if (response.code == 401 || response.code == 403) {
                throw IOException("WebDAV отказал в доступе. Проверьте логин и пароль.")
            }
            if (!response.isSuccessful && response.code != 207) {
                throw IOException("WebDAV ответил ${response.code}")
            }
            val xml = response.body?.string().orEmpty()
            return parse(xml, target)
        }
    }

    fun collectAudio(account: WebDavAccount, folderUrl: String, recursive: Boolean, limit: Int = 4000): List<WebDavEntry> {
        val out = ArrayList<WebDavEntry>()
        fun walk(folder: String) {
            if (out.size >= limit) return
            val entries = list(account, folder)
            for (entry in entries) {
                if (out.size >= limit) return
                if (isWebDavAudio(entry)) out += entry
            }
            if (!recursive) return
            for (entry in entries) {
                if (out.size >= limit) return
                if (!entry.directory) continue
                if (entry.name.startsWith(".") || entry.name.startsWith("#")) continue
                walk(entry.url)
            }
        }
        walk(folderUrl)
        return out
    }

    fun request(account: WebDavAccount, url: String, position: Long): okhttp3.Response {
        val builder = Request.Builder().url(url).get().applyAuth(account)
        if (position > 0) builder.header("Range", "bytes=$position-")
        val response = http.newCall(builder.build()).execute()
        if (!response.isSuccessful) {
            val code = response.code
            response.close()
            throw IOException("WebDAV не отдал файл: $code")
        }
        return response
    }

    private fun Request.Builder.applyAuth(account: WebDavAccount): Request.Builder {
        if (account.user.isNotBlank()) {
            header("Authorization", Credentials.basic(account.user, account.password))
        }
        return this
    }

    private fun parse(xml: String, folderUrl: String): List<WebDavEntry> {
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(xml.reader())
        val entries = mutableListOf<WebDavEntry>()
        var href = ""
        var name = ""
        var directory = false
        var size = 0L
        var inResponse = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            val tag = parser.name?.substringAfter(':').orEmpty()
            when (event) {
                XmlPullParser.START_TAG -> when (tag) {
                    "response" -> {
                        inResponse = true
                        href = ""
                        name = ""
                        directory = false
                        size = 0L
                    }
                    "href" -> if (inResponse) href = parser.nextText().trim()
                    "displayname" -> if (inResponse) name = parser.nextText().trim()
                    "collection" -> if (inResponse) directory = true
                    "getcontentlength" -> if (inResponse) size = parser.nextText().trim().toLongOrNull() ?: 0L
                }
                XmlPullParser.END_TAG -> if (tag == "response" && inResponse) {
                    inResponse = false
                    val absolute = absoluteUrl(folderUrl, href)
                    if (absolute.trimEnd('/') != folderUrl.trimEnd('/')) {
                        val label = name.ifBlank { absolute.trimEnd('/').substringAfterLast('/') }
                        if (label.isNotBlank() && label != "." && label != "..") {
                            entries += WebDavEntry(
                                name = Uri.decode(label),
                                url = absolute,
                                directory = directory,
                                size = size,
                            )
                        }
                    }
                }
            }
            event = parser.next()
        }
        return entries.sortedWith(compareByDescending<WebDavEntry> { it.directory }.thenBy { it.name.lowercase() })
    }

    private fun absoluteUrl(folderUrl: String, href: String): String {
        if (href.startsWith("http://") || href.startsWith("https://")) return href
        val base = Uri.parse(folderUrl)
        val path = if (href.startsWith("/")) href else folderUrl.trimEnd('/') + "/" + href.trimStart('/')
        return if (href.startsWith("/")) {
            "${base.scheme}://${base.host}${if (base.port != -1) ":${base.port}" else ""}$path"
        } else {
            path
        }
    }
}

fun normalizeWebDav(raw: String): String {
    var value = raw.trim()
    if (value.isEmpty()) return ""
    if (!value.startsWith("http://") && !value.startsWith("https://")) value = "https://$value"
    return value.trimEnd('/')
}

fun isWebDavAudio(entry: WebDavEntry): Boolean = !entry.directory && isAudioName(entry.name)
