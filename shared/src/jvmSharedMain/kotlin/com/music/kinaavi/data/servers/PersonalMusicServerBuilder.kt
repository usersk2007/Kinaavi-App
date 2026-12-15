package com.music.kinaavi.data.servers

import com.music.kinaavi.data.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

enum class PersonalServerKind {
    WEBDAV,
    SUBSONIC,
    NAVIDROME,
    JELLYFIN,
    SMB,
}

@Serializable
data class PersonalServerConfig(
    val kind: PersonalServerKind,
    val baseUrl: String,
    val username: String = "",
    val label: String = "",
)

data class ServerTestResult(
    val ok: Boolean,
    val detail: String,
)

object PersonalMusicServerBuilder {

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    fun normalizedBaseUrl(raw: String): String = raw.trim().trimEnd('/')

    fun pingUrl(config: PersonalServerConfig): String? {
        val base = normalizedBaseUrl(config.baseUrl)
        if (base.isEmpty()) return null
        return when (config.kind) {
            PersonalServerKind.WEBDAV -> base
            PersonalServerKind.SUBSONIC, PersonalServerKind.NAVIDROME -> "$base/rest/ping.view?f=json&v=1.16.1&c=Kinaavi"
            PersonalServerKind.JELLYFIN -> "$base/System/Info/Public"
            PersonalServerKind.SMB -> null
        }
    }

    fun kinaaviServerJson(config: PersonalServerConfig): String =
        json.encodeToString(config.copy(baseUrl = normalizedBaseUrl(config.baseUrl)))

    fun setupSnippet(config: PersonalServerConfig): String {
        val base = normalizedBaseUrl(config.baseUrl)
        val user = config.username.ifBlank { "kinaavi" }
        return when (config.kind) {
            PersonalServerKind.WEBDAV -> """
                # Kinaavi WebDAV — Apache (mod_dav)
                # Host your music folder read-only, then add this URL in Kinaavi:
                #   Server URL: $base
                #   Username:   $user
                <VirtualHost *:443>
                  ServerName ${base.substringAfter("://").substringBefore("/")}
                  DocumentRoot /srv/kinaavi-music
                  <Directory /srv/kinaavi-music>
                    DAV On
                    AuthType Basic
                    AuthName "Kinaavi Music"
                    AuthUserFile /etc/apache2/.htpasswd-kinaavi
                    Require valid-user
                  </Directory>
                </VirtualHost>
                """.trimIndent()

            PersonalServerKind.NAVIDROME -> """
                # Kinaavi personal music server — Navidrome (Docker)
                # 1) Save as docker-compose.yml and run: docker compose up -d
                # 2) Open $base, create the first admin account.
                # 3) Put your music in ./music, then add this server in Kinaavi.
                services:
                  navidrome:
                    image: deluan/navidrome:latest
                    container_name: navidrome
                    ports:
                      - "4533:4533"
                    environment:
                      ND_SCANSCHEDULE: "1h"
                    volumes:
                      - ./music:/music
                      - ./data:/data
                """.trimIndent()

            PersonalServerKind.SUBSONIC -> """
                # Kinaavi personal music server — Subsonic compatible (Docker)
                # Run any Subsonic-API server (Navidrome, Gonic, Airsonic),
                # point it at your music folder, then connect in Kinaavi:
                #   Server URL: $base
                #   Username:   $user
                """.trimIndent()

            PersonalServerKind.JELLYFIN -> """
                # Kinaavi personal music server — Jellyfin (Docker)
                # 1) Save as docker-compose.yml and run: docker compose up -d
                # 2) Finish setup at $base, add a Music library.
                # 3) Connect the same URL in Kinaavi.
                services:
                  jellyfin:
                    image: jellyfin/jellyfin:latest
                    container_name: jellyfin
                    ports:
                      - "8096:8096"
                    volumes:
                      - ./jellyfin-config:/config
                      - ./music:/media/music:ro
                """.trimIndent()

            PersonalServerKind.SMB -> """
                # Kinaavi LAN share — SMB (Samba)
                # Share your music folder on your home network, then in Kinaavi use:
                #   Server: ${base.substringAfter("://").substringBefore("/")}
                #   Share path: /Music
                #   Username: $user
                [Music]
                  path = /srv/kinaavi-music
                  read only = yes
                  browseable = yes
                """.trimIndent()
        }
    }

    suspend fun testConnection(
        config: PersonalServerConfig,
        client: OkHttpClient = Http.client,
    ): ServerTestResult = withContext(Dispatchers.IO) {
        val url = pingUrl(config)
            ?: return@withContext ServerTestResult(false, "SMB shares are tested from the phone itself; check the share path and credentials.")
        val probeClient = client.newBuilder()
            .callTimeout(8, TimeUnit.SECONDS)
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
        val requestBuilder = Request.Builder().url(url)
        val request = if (config.kind == PersonalServerKind.WEBDAV) {
            requestBuilder.method("PROPFIND", null).header("Depth", "0").build()
        } else {
            requestBuilder.build()
        }
        runCatching {
            probeClient.newCall(request).execute().use { res ->
                ServerTestResult(
                    ok = res.isSuccessful || res.code == 401 || res.code == 207,
                    detail = if (res.isSuccessful || res.code == 207 || res.code == 401) {
                        "Server reachable (HTTP ${res.code})"
                    } else {
                        "Server answered HTTP ${res.code}"
                    },
                )
            }
        }.getOrElse {
            ServerTestResult(false, it.message ?: "Connection failed")
        }
    }
}
