package com.music.kinaavi.data.plugins

enum class PluginKind {
    STREAMING,
    SERVER_CONNECTOR,
    RADIO,
    IPTV_EPG,
    LYRICS,
    METADATA,
    PODCAST,
}

enum class PluginHealth {
    HEALTHY,
    DEGRADED,
    DEAD,
    UNCHECKED,
}

data class RegisteredPlugin(
    val id: String,
    val displayName: String,
    val kind: PluginKind,
    val endpoint: String,
    val licenseNote: String,
)

data class PluginAuditEntry(
    val plugin: RegisteredPlugin,
    val health: PluginHealth,
    val detail: String = "",
)

object PluginRegistry {

    val embedded: List<RegisteredPlugin> = listOf(
        RegisteredPlugin("innertubex", "InnerTubeX", PluginKind.STREAMING, "InnerTubeX client catalog", "GPLv3-compatible vendored resolver"),
        RegisteredPlugin("newpipe", "NewPipe Extractor", PluginKind.STREAMING, "YouTube cipher/throttling resolver", "GPLv3 stripped jar"),
        RegisteredPlugin("radio-browser", "Radio Browser", PluginKind.RADIO, "https://de1.api.radio-browser.info", "Community radio directory"),
        RegisteredPlugin("iptv-org", "IPTV + XMLTV EPG", PluginKind.IPTV_EPG, "https://iptv-org.github.io/iptv/index.m3u", "Public DRM-free channels"),
        RegisteredPlugin("lrclib", "LRCLIB lyrics", PluginKind.LYRICS, "https://lrclib.net/api", "Open lyrics API"),
        RegisteredPlugin("musicbrainz", "MusicBrainz", PluginKind.METADATA, "https://musicbrainz.org/ws/2", "Open Music License"),
        RegisteredPlugin("podcast-index", "Podcast Index", PluginKind.PODCAST, "https://api.podcastindex.org/api/1.0", "Podcast directory"),
        RegisteredPlugin("webdav", "WebDAV servers", PluginKind.SERVER_CONNECTOR, "User configured", "User's own server"),
        RegisteredPlugin("subsonic", "Subsonic / Navidrome", PluginKind.SERVER_CONNECTOR, "User configured", "User's own server"),
        RegisteredPlugin("jellyfin", "Jellyfin", PluginKind.SERVER_CONNECTOR, "User configured", "User's own server"),
    )

    fun audit(probe: (RegisteredPlugin) -> PluginHealth): List<PluginAuditEntry> =
        embedded.map { plugin -> PluginAuditEntry(plugin = plugin, health = probe(plugin)) }

    fun liveOnes(entries: List<PluginAuditEntry>): List<RegisteredPlugin> =
        entries.filter { it.health == PluginHealth.HEALTHY || it.health == PluginHealth.DEGRADED }.map { it.plugin }

    fun deadOnes(entries: List<PluginAuditEntry>): List<RegisteredPlugin> =
        entries.filter { it.health == PluginHealth.DEAD }.map { it.plugin }
}
