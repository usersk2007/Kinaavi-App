package com.music.kinaavi.data

import com.music.kinaavi.data.DebugLog as Log
import com.music.kinaavi.data.model.ArtistPage
import com.music.kinaavi.data.model.ArtistRef
import com.music.kinaavi.data.model.HomeShelf
import com.music.kinaavi.data.model.SearchFilter
import com.music.kinaavi.data.model.SearchResult
import com.music.kinaavi.data.model.ShelfItem
import com.music.kinaavi.data.model.Song
import com.music.kinaavi.data.model.TopPick
import com.music.kinaavi.data.model.TopPickKind
import com.music.kinaavi.data.model.TopPickMood
import com.music.kinaavi.data.model.WatchTarget
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import com.music.kinaavi.data.model.normalizedArtistName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDateTime
import java.util.Locale
import kotlin.random.Random

/**
 * Builds Home's "Top Picks for You" row out of what the account already tells
 * YouTube Music, and starts the queue behind a card when it is tapped.
 *
 * Every card comes from YouTube's own data:
 *  - the listener's top artists are ranked from their YouTube listening
 *    history (the feed Recents was just built from, so normally no request),
 *    with this app's own play counts as a second opinion;
 *  - the three top artists' landing pages (one request each, in parallel)
 *    supply the latest release, the artist photos, related artists, and the
 *    header's Mix and Shuffle queues;
 *  - My Supermix, Discover Mix and New Release Mix come off Home's Mixed for
 *    you shelf when it is already loaded, or the Mixed for you page if not;
 *  - a mood is a fixed category id, so it costs nothing until tapped.
 *
 * A card with nothing behind it is left out rather than filled with a
 * placeholder. Queues are fetched only on tap.
 */
object TopPicks {

    private const val TAG = "Kinaavi"

    /** How many artists get a page fetched — and so a card. */
    private const val ARTISTS = 5

    /**
     * How far down the listener's chart those artists are drawn from. Every
     * build draws afresh, weighted toward the top, so the row changes each
     * time it is built without leaving the listener's own taste.
     */
    private const val ARTIST_POOL = 10

    /** Below this, a filtered station would be over before it got going; keep it unfiltered. */
    private const val MIN_FILTERED_QUEUE = 12

    /**
     * What this app knows about the listener's taste without asking YouTube:
     * its own Replay chart. Second to the account's history when signed in,
     * and all there is when signed out.
     */
    data class LocalTaste(
        val artists: List<ArtistRef> = emptyList(),
        val songs: List<Song> = emptyList(),
        val genres: List<String> = emptyList(),
    )

    suspend fun build(
        homeShelves: List<HomeShelf>,
        local: LocalTaste,
        now: LocalDateTime = LocalDateTime.now(),
    ): List<TopPick> = coroutineScope {
        val historyAsync = async { YtMusicRepository.recentHistory().getOrNull().orEmpty() }
        val mixesAsync = async { findMixes(homeShelves) }

        val history = historyAsync.await()
        val ranked = weightedSample(rankArtists(history, local.artists).take(ARTIST_POOL), ARTISTS)
        val pages = ranked.map { artist ->
            async { YtMusicRepository.artistLanding(artist.browseId!!).getOrNull() }
        }.awaitAll()
        val artists = ranked.zip(pages).mapNotNull { (ref, page) ->
            page?.let { ArtistCard(it.copy(name = it.name ?: ref.name), ref.browseId!!) }
        }
            // One person can be two channels (an artist's own and a "Topic"
            // one, or a spelling of their name); two of them would be the
            // same face on two cards.
            .distinctBy { normalizedArtistName(it.name) }
        // Every artist face on the row is Apple Music's photo of them, not
        // YouTube's channel art: the artists themselves, and the people their
        // fans also play. Looked up together, a few at a time.
        val photos = applePhotos(artists)
        val mixes = mixesAsync.await()
        Log.d(TAG, "topPicks: history=${history.size} artists=${artists.map { it.name }} mixes=${mixes.keys}")

        // The first card is always the new release when there is one, as on
        // Apple Music; the rest come in a different order every build.
        val lead = latestRelease(artists)
        val rest = buildList {
            personalStation(mixes, history, local)?.let(::add)
            add(moodPick(now, local))
            artists.getOrNull(0)?.let { andSimilar(it, photos) }?.let(::add)
            artists.getOrNull(1)?.let { featured(it, photos) }?.let(::add)
            mixes[Mix.NEW_RELEASE]?.let { mix ->
                add(
                    TopPick(
                        kind = TopPickKind.NEW_RELEASE_MIX,
                        title = mix.title,
                        subtitle = mix.subtitle,
                        images = listOfNotNull(mix.thumbnailUrl),
                        watch = mix.watchTarget(),
                    ),
                )
            }
            artists.getOrNull(2)?.let { andSimilar(it, photos) }?.let(::add)
            // The remaining ranked artists add more cards to the row, so it
            // keeps going past the first few faces.
            artists.drop(3).forEachIndexed { index, artist ->
                if (index % 2 == 0) {
                    featured(artist, photos)?.let(::add)
                } else {
                    andSimilar(artist, photos)?.let(::add)
                }
            }
            discoveryStation(mixes, artists, history)?.let(::add)
        }.shuffled()
        listOfNotNull(lead) + rest
    }

    /**
     * [count] of [ranked] at random, the higher an artist sits the likelier —
     * the top of the chart turns up most builds, the rest often enough to
     * keep the row moving.
     */
    private fun <T> weightedSample(ranked: List<T>, count: Int): List<T> {
        val pool = ranked.withIndex().toMutableList()
        val picked = mutableListOf<T>()
        while (picked.size < count && pool.isNotEmpty()) {
            val weights = pool.map { (ranked.size - it.index).toDouble() }
            var roll = Random.nextDouble() * weights.sum()
            val index = weights.indexOfFirst { roll -= it; roll <= 0 }.coerceAtLeast(0)
            picked += pool.removeAt(index).value
        }
        return picked
    }

    /** The queue a card starts. Never called for [TopPickKind.LATEST_RELEASE], which opens a page. */
    suspend fun queue(pick: TopPick): Result<List<Song>> {
        if (pick.kind == TopPickKind.MOOD) return moodQueue(pick)
        val target = pick.watch ?: return Result.failure(IllegalStateException("no queue behind ${pick.kind}"))
        if (pick.kind == TopPickKind.PERSONAL_STATION || pick.kind == TopPickKind.DISCOVERY_STATION) {
            return freshStation(pick, target)
        }
        return YtMusicRepository.watchQueue(target)
    }

    /**
     * A Made for You station that sounds different on every tap.
     *
     * My Supermix and Discover Mix are rebuilt by YouTube about once a day
     * and come back in the same order every time they're asked for, so
     * played as they are, the station opened on the same songs every time.
     * Here the mix is the core — a random half of it — blended with the
     * radios of a few tracks drawn at random from the listener's history, and
     * the whole thing shuffled.
     *
     * A Discovery Station leaves out everything already in that history (and
     * the seed artist, when it's built off an artist's Mix rather than
     * Discover Mix), so what it adds stays new to the listener.
     */
    private suspend fun freshStation(pick: TopPick, target: WatchTarget): Result<List<Song>> = coroutineScope {
        val mixAsync = async { YtMusicRepository.watchQueue(target) }
        val history = YtMusicRepository.recentHistory().getOrNull().orEmpty()
        val seeds = history.take(SEED_POOL).shuffled().take(SEED_RADIOS)
        val radios = seeds.map { seed ->
            async {
                YtMusicRepository.watchQueue(WatchTarget(playlistId = "RDAMVM${seed.videoId}", videoId = seed.videoId))
                    .getOrNull().orEmpty()
            }
        }
        val mix = mixAsync.await().getOrElse { failure ->
            if (seeds.isEmpty()) return@coroutineScope Result.failure(failure)
            emptyList()
        }
        val around = radios.awaitAll().flatten()

        val discovery = pick.kind == TopPickKind.DISCOVERY_STATION
        val heard = if (discovery) history.mapTo(HashSet()) { it.videoId } + pick.exclude else emptySet()
        val seedArtist = pick.artistName?.takeIf { discovery }?.lowercase(Locale.ROOT)
        fun keep(song: Song): Boolean =
            song.videoId !in heard &&
                (seedArtist == null || !song.artist.lowercase(Locale.ROOT).contains(seedArtist))
        val core = mix.filter(::keep).shuffled().take(STATION_FROM_MIX)
        val coreIds = core.mapTo(HashSet()) { it.videoId }
        val extra = around.filter { keep(it) && it.videoId !in coreIds }
            .distinctBy { it.videoId }
            .shuffled()
            .take(STATION_SIZE - core.size)
        val station = (core + extra).shuffled()
        Log.d(TAG, "station ${pick.kind}: mix=${mix.size} core=${core.size} radios=${seeds.size} extra=${extra.size}")
        when {
            station.size >= MIN_FILTERED_QUEUE -> Result.success(station)
            mix.isNotEmpty() -> Result.success(mix.shuffled())
            else -> Result.failure(IllegalStateException("${pick.kind} came back empty"))
        }
    }

    /** History tracks a station's extra radios are seeded from: the recent end of it. */
    private const val SEED_POOL = 40
    private const val SEED_RADIOS = 3
    private const val STATION_FROM_MIX = 30
    private const val STATION_SIZE = 60

    // ---- Cards --------------------------------------------------------------

    private class ArtistCard(val page: ArtistPage, val browseId: String) {
        val name: String get() = page.name.orEmpty()

        /**
         * The page's "Fans might also like", by name, without the artist
         * themselves — YouTube can list a second channel of the same person
         * there — and without repeats. A few more than a card shows, so an
         * artist Apple has no photo of can be passed over.
         */
        val relatedNames: List<String> get() = related.keys.toList()

        /** [relatedNames] → each one's channel, which their Apple photo is checked against. */
        val related: Map<String, String> by lazy {
            val own = normalizedArtistName(name)
            page.sections
                .firstOrNull { shelf -> shelf.items.isNotEmpty() && shelf.items.all { it.browseId?.startsWith("UC") == true } }
                ?.items.orEmpty()
                .filter { it.browseId != browseId }
                .filter { normalizedArtistName(it.title).let { key -> key.isNotEmpty() && key != own } }
                .distinctBy { normalizedArtistName(it.title) }
                .take(RELATED_CANDIDATES)
                .associate { it.title to it.browseId!! }
        }
    }

    private const val RELATED_CANDIDATES = 4
    private const val PHOTO_LOOKUPS_AT_ONCE = 4

    /**
     * Apple Music photos for [artists] and the people their fans also play, by
     * name; an artist Apple has none of (or none provably theirs) is left out.
     * A card's own artist is checked against the page already in hand; a
     * related one's page is fetched only if their photo isn't known yet.
     */
    private suspend fun applePhotos(artists: List<ArtistCard>): Map<String, String> = coroutineScope {
        val catalogues = LinkedHashMap<String, suspend () -> Collection<String>>()
        artists.forEach { artist -> catalogues.putIfAbsent(artist.name) { AppleCatalogue.titlesOf(artist.page) } }
        artists.forEach { artist ->
            artist.related.forEach { (name, channel) ->
                catalogues.putIfAbsent(name) {
                    YtMusicRepository.artistLanding(channel).getOrNull()?.let(AppleCatalogue::titlesOf).orEmpty()
                }
            }
        }
        val limiter = Semaphore(PHOTO_LOOKUPS_AT_ONCE)
        catalogues.map { (name, catalogue) ->
            async { limiter.withPermit { AppleArtistPhotos.photoFor(name, catalogue)?.let { name to it } } }
        }.awaitAll().filterNotNull().toMap()
    }

    private fun latestRelease(artists: List<ArtistCard>): TopPick? {
        data class Candidate(val rank: Int, val artist: ArtistCard, val item: ShelfItem, val year: Int, val single: Boolean)
        val candidates = artists.flatMapIndexed { rank, artist ->
            // The release shelves are the ones of albums (MPRE… pages). Each is
            // newest first, so only its lead card is a candidate.
            artist.page.sections
                .mapNotNull { shelf -> shelf.items.firstOrNull()?.takeIf { it.browseId?.startsWith("MPRE") == true } }
                .map { item ->
                    Candidate(rank, artist, item, yearOf(item.subtitle), SINGLE.containsMatchIn(item.subtitle))
                }
        }
        // Newest year first. Within a year a single wins: a bare-year "album"
        // on a big artist's page is as often one of YouTube's auto-made
        // compilations as a real record, and a single never is.
        val best = candidates.maxWithOrNull(
            compareBy<Candidate> { it.year }.thenBy { it.single }.thenByDescending { it.rank },
        ) ?: return null
        return TopPick(
            kind = TopPickKind.LATEST_RELEASE,
            title = best.item.title,
            subtitle = best.item.subtitle,
            artistName = best.artist.name,
            images = listOfNotNull(best.item.thumbnailUrl),
            browseId = best.item.browseId,
        )
    }

    private fun personalStation(mixes: Map<Mix, ShelfItem>, history: List<Song>, local: LocalTaste): TopPick? {
        val watch = mixes[Mix.SUPERMIX]?.watchTarget()
            // No Supermix (signed out, or a feed without one): a radio off the
            // track the listener plays most, which is the same idea built by hand.
            ?: (local.songs.firstOrNull() ?: history.firstOrNull())?.let { song ->
                WatchTarget(playlistId = "RDAMVM${song.videoId}", videoId = song.videoId)
            }
            ?: return null
        return TopPick(kind = TopPickKind.PERSONAL_STATION, watch = watch)
    }

    private fun moodPick(now: LocalDateTime, local: LocalTaste): TopPick =
        TopPick(
            kind = TopPickKind.MOOD,
            mood = moodFor(now),
            hints = (local.genres.map { it.lowercase(Locale.ROOT) } + regionHints()).distinct(),
        )

    private fun andSimilar(artist: ArtistCard, photos: Map<String, String>): TopPick? {
        val radio = artist.page.radio ?: return null
        // No Apple photo of the artist, no card: the big circle is the card.
        val face = photos[artist.name] ?: return null
        val related = artist.relatedNames
            .mapNotNull { photos[it] }
            // Two names can share one photo; one face per circle.
            .filter { it != face }
            .distinct()
            .take(2)
        return TopPick(
            kind = TopPickKind.ARTIST_AND_SIMILAR,
            title = artist.name,
            artistName = artist.name,
            artistBrowseId = artist.browseId,
            images = listOf(face) + related,
            watch = radio,
        )
    }

    private fun featured(artist: ArtistCard, photos: Map<String, String>): TopPick? {
        val shuffle = artist.page.shuffle ?: artist.page.radio ?: return null
        val face = photos[artist.name] ?: return null
        return TopPick(
            kind = TopPickKind.FEATURED_ARTIST,
            title = artist.name,
            subtitle = artist.page.monthlyListenerCount ?: artist.page.subscriberCountText.orEmpty(),
            artistName = artist.name,
            artistBrowseId = artist.browseId,
            images = listOf(face),
            watch = shuffle,
        )
    }

    private fun discoveryStation(
        mixes: Map<Mix, ShelfItem>,
        artists: List<ArtistCard>,
        history: List<Song>,
    ): TopPick? {
        mixes[Mix.DISCOVER]?.watchTarget()?.let { watch ->
            return TopPick(kind = TopPickKind.DISCOVERY_STATION, watch = watch)
        }
        // No Discover Mix: the top artist's Mix with everything already heard
        // filtered out at play time — see [queue].
        val seed = artists.firstOrNull() ?: return null
        val radio = seed.page.radio ?: return null
        return TopPick(
            kind = TopPickKind.DISCOVERY_STATION,
            artistName = seed.name,
            watch = radio,
            exclude = history.take(200).map { it.videoId },
        )
    }

    // ---- Artists ------------------------------------------------------------

    /**
     * The listener's artists, best first. Each history row counts once, with
     * a little extra the more recent it is; the app's own chart adds a smaller
     * share by position. Only artists with a channel id take part — a card
     * needs the page, and a bare name would need a search to find one.
     */
    private fun rankArtists(history: List<Song>, local: List<ArtistRef>): List<ArtistRef> {
        val scores = LinkedHashMap<String, Pair<String, Double>>()
        fun credit(id: String?, name: String, weight: Double) {
            if (id == null || !id.startsWith("UC") || name.isBlank()) return
            if (name.equals("Various Artists", ignoreCase = true)) return
            val (_, score) = scores[id] ?: (name to 0.0)
            scores[id] = name to score + weight
        }
        history.forEachIndexed { index, song ->
            val recency = 1.0 - index.toDouble() / history.size.coerceAtLeast(1)
            val lead = song.artists.firstOrNull { it.browseId != null }
            if (lead != null) credit(lead.browseId, lead.name, 1.0 + recency * 0.5)
            else credit(song.artistId, song.artist, 1.0 + recency * 0.5)
        }
        local.forEachIndexed { index, artist ->
            credit(artist.browseId, artist.name, (local.size - index).toDouble() * 0.5)
        }
        return scores.entries
            .sortedByDescending { it.value.second }
            .map { ArtistRef(name = it.value.first, browseId = it.key) }
    }

    // ---- Mixes --------------------------------------------------------------

    private enum class Mix { SUPERMIX, DISCOVER, NEW_RELEASE }

    /**
     * The account's mixes. All of them are `RDTMAK…` playlists, so the id says
     * "a mix" but not which; the title does, in English. In another interface
     * language only the Supermix is placed, as the lead mix, which is where
     * YouTube puts it.
     */
    private suspend fun findMixes(homeShelves: List<HomeShelf>): Map<Mix, ShelfItem> {
        val onHome = homeShelves.flatMap { it.items }.filter { it.isMix() }
        val mixes = onHome.takeIf { it.isNotEmpty() }
            ?: YtMusicRepository.mixedForYou().getOrNull().orEmpty().filter { it.isMix() }
        if (mixes.isEmpty()) return emptyMap()
        val found = mutableMapOf<Mix, ShelfItem>()
        mixes.forEach { item ->
            val title = item.title.lowercase(Locale.ROOT)
            val kind = when {
                "supermix" in title -> Mix.SUPERMIX
                "discover" in title -> Mix.DISCOVER
                "new release" in title -> Mix.NEW_RELEASE
                else -> null
            }
            if (kind != null) found.putIfAbsent(kind, item)
        }
        if (found.isEmpty()) found[Mix.SUPERMIX] = mixes.first()
        return found
    }

    private fun ShelfItem.isMix(): Boolean =
        browseId?.removePrefix("VL")?.startsWith("RDTMAK") == true

    private fun ShelfItem.watchTarget(): WatchTarget? =
        browseId?.removePrefix("VL")?.let { WatchTarget(playlistId = it) }

    // ---- Moods --------------------------------------------------------------

    /**
     * A mood at random, leaning on the hour: most of the time one that suits
     * it (Focus mid-morning, Love late in the evening), sometimes any of
     * them. Only Apple's seven Find Your Mood moods, as on Apple Music's own
     * Top Picks — the activities live in Find Your Mood's Show all.
     */
    fun moodFor(now: LocalDateTime): TopPickMood {
        val suited = when (now.hour) {
            in 5..8 -> listOf(TopPickMood.ENERGY, TopPickMood.FEEL_GOOD, TopPickMood.FOCUS)
            in 9..11 -> listOf(TopPickMood.FOCUS, TopPickMood.FEEL_GOOD, TopPickMood.ENERGY)
            in 12..16 -> listOf(TopPickMood.FEEL_GOOD, TopPickMood.FOCUS, TopPickMood.ENERGY, TopPickMood.RELAX)
            in 17..19 -> listOf(TopPickMood.ENERGY, TopPickMood.FEEL_GOOD, TopPickMood.RELAX)
            in 20..22 -> listOf(TopPickMood.LOVE, TopPickMood.RELAX, TopPickMood.HEARTBREAK, TopPickMood.FEEL_GOOD)
            else -> listOf(TopPickMood.RELAX, TopPickMood.FEELING_BLUE, TopPickMood.HEARTBREAK, TopPickMood.LOVE)
        }
        return if (Random.nextFloat() < 0.7f) suited.random()
        else TopPickMood.entries.filter { it.isCoreMood }.random()
    }

    /**
     * A mood's queue: the mood's own playlists, played as they are and
     * shuffled together. Not a playlist *radio* — a radio wanders off to
     * whatever sounds like the seed, and a Love station drifted into plain
     * feel-good pop within a few tracks.
     *
     * The category is shelves of playlists by scene ("Romantic Bollywood &
     * Indian", "Pop romance", …). A shelf naming the listener's own scene
     * wins; two of its playlists are drawn at random and mixed.
     */
    private suspend fun moodQueue(pick: TopPick): Result<List<Song>> = coroutineScope {
        val mood = pick.mood ?: return@coroutineScope Result.failure(IllegalStateException("mood card without a mood"))
        val selectedLang = pick.languageCode?.takeIf { it.isNotBlank() && it != "all" }
        if (selectedLang != null) {
            return@coroutineScope regionalMoodQueue(mood, pick.hints, selectedLang)
        }
        val shelves = YtMusicRepository.moodGenreShelves(TopPickMood.CATEGORY_BROWSE_ID, mood.params)
            .getOrElse { return@coroutineScope Result.failure(it) }
        val playlists = { shelf: HomeShelf -> shelf.items.filter { it.browseId?.startsWith("VL") == true } }
        val candidates = shelves.filter { playlists(it).isNotEmpty() }
        val best = candidates.maxOfOrNull { scoreMoodShelf(it.title, mood, pick.hints, null) }
            ?: return@coroutineScope Result.failure(IllegalStateException("no playlists for $mood"))
        // With no scene in common, any shelf of the mood will do.
        val shelf = candidates.filter { scoreMoodShelf(it.title, mood, pick.hints, null) == best }.random()
        val chosen = playlists(shelf).take(6).shuffled().take(MOOD_PLAYLISTS)
        val songs = chosen.map { item ->
            async {
                val playlistId = item.browseId!!.removePrefix("VL")
                // As a watch queue, so YouTube hands over each official video's
                // song version directly; the playlist page only lists videos.
                YtMusicRepository.playlistAsAudio(playlistId).getOrNull()?.takeIf { it.isNotEmpty() }
                    ?: YtMusicRepository.browseSongs(item.browseId!!).getOrNull()?.songs.orEmpty()
            }
        }.awaitAll().flatten()
            // A row YouTube couldn't pair stays the video, and plays as one;
            // the player menu's version switch turns it into the song.
            .distinctBy { it.videoId }
            .shuffled()
            .take(MOOD_QUEUE)
        if (songs.isEmpty()) Result.failure(IllegalStateException("$mood playlists were empty"))
        else Result.success(songs)
    }

    private suspend fun regionalMoodQueue(
        mood: TopPickMood,
        hints: List<String>,
        languageCode: String,
    ): Result<List<Song>> = coroutineScope {
        val queries = moodSearchQueries(mood, languageCode)
        val langHints = languageHintsFor(languageCode)

        val directSongSearches = queries.map { query ->
            async {
                YtMusicRepository.search("$query hits", SearchFilter.SONGS)
                    .getOrNull()
                    .orEmpty()
                    .mapNotNull { row ->
                        when (row) {
                            is SearchResult.TopTrack -> row.song
                            is SearchResult.Track -> row.song
                            is SearchResult.Browse -> null
                        }
                    }
            }
        }
        val playlistSearches = queries.map { query ->
            async {
                YtMusicRepository.search("$query top playlist", SearchFilter.PLAYLISTS)
                    .getOrNull()
                    .orEmpty()
                    .mapNotNull { (it as? SearchResult.Browse)?.item?.browseId }
                    .filter { browseId ->
                        val lower = browseId.lowercase(Locale.ROOT)
                        browseId.startsWith("VL") || lower.startsWith("pl") || lower.startsWith("rd")
                    }
                    .take(2)
            }
        }
        val matchingShelfPlaylists = async {
            val shelves = YtMusicRepository.moodGenreShelves(TopPickMood.CATEGORY_BROWSE_ID, mood.params)
                .getOrNull().orEmpty()
            val scored = shelves.mapNotNull { shelf ->
                val playlists = shelf.items.filter { it.browseId?.startsWith("VL") == true }
                if (playlists.isEmpty()) return@mapNotNull null
                val titleLower = shelf.title.lowercase(Locale.ROOT)
                val hasLangMatch = langHints.any { it.isNotBlank() && it in titleLower }
                if (!hasLangMatch) return@mapNotNull null
                scoreMoodShelf(shelf.title, mood, hints + langHints, languageCode) to playlists
            }.sortedByDescending { it.first }
            scored.flatMap { it.second }.mapNotNull { it.browseId }.take(2)
        }

        val directSongs = directSongSearches.awaitAll().flatten()
        val playlistIds = (playlistSearches.awaitAll().flatten() + matchingShelfPlaylists.await())
            .distinct()
            .take(MOOD_PLAYLISTS)

        val playlistSongs = playlistIds.map { rawId ->
            async {
                val watchId = rawId.removePrefix("VL")
                YtMusicRepository.playlistAsAudio(watchId).getOrNull()?.takeIf { it.isNotEmpty() }
                    ?: YtMusicRepository.browseSongs(rawId).getOrNull()?.songs.orEmpty()
            }
        }.awaitAll().flatten()

        val merged = (directSongs + playlistSongs).distinctBy { it.videoId }
        if (merged.isEmpty()) {
            return@coroutineScope Result.failure(IllegalStateException("no songs found for $mood ($languageCode)"))
        }
        val langFiltered = filterMoodSongsForLanguage(merged, languageCode)
        val filtered = filterSongsMatchingMood(langFiltered, mood)
        // Preserve top-rated search hits near the front while giving gentle variety inside buckets.
        val head = filtered.take(15)
        val tail = filtered.drop(15).shuffled()
        Result.success((head + tail).take(MOOD_QUEUE))
    }

    internal fun filterSongsMatchingMood(songs: List<Song>, mood: TopPickMood): List<Song> {
        if (songs.isEmpty()) return songs
        val negativeWords = negativeMoodWords(mood)
        if (negativeWords.isEmpty()) return songs
        val matched = songs.filterNot { song ->
            val meta = "${song.title} ${song.albumName.orEmpty()}".lowercase(Locale.ROOT)
            negativeWords.any { word -> word in meta }
        }
        return matched.ifEmpty { songs }
    }

    private fun negativeMoodWords(mood: TopPickMood): List<String> = when (mood) {
        TopPickMood.ENERGY,
        TopPickMood.FEEL_GOOD,
        TopPickMood.FITNESS,
        TopPickMood.PARTY,
        TopPickMood.GAMING,
        TopPickMood.MOTIVATION -> listOf(
            "sad", "heartbreak", "breakup", "crying", "tears", "pain",
            "lonely", "pathos", "sogam", "melancholy", "broken heart",
        )
        TopPickMood.RELAX,
        TopPickMood.SLEEP,
        TopPickMood.FOCUS,
        TopPickMood.CHILL,
        TopPickMood.ALONE_TIME -> listOf(
            "dj remix", "bass boosted", "kuthu", "item song", "club mix",
            "mass beat", "hardstyle", "party mix", "mashup",
        )
        TopPickMood.FEELING_BLUE,
        TopPickMood.HEARTBREAK -> listOf(
            "party mix", "workout", "gym", "kuthu", "dj remix", "club mix",
        )
        else -> emptyList()
    }

    internal fun targetLanguagesFor(languageCode: String?): List<String> = when (languageCode?.lowercase(Locale.ROOT)) {
        null, "", "all" -> emptyList()
        "ta-en" -> listOf("ta", "en")
        else -> listOf(languageCode.lowercase(Locale.ROOT))
    }

    internal fun moodKeywordForSearch(mood: TopPickMood): String = when (mood) {
        TopPickMood.ENERGY -> "energetic party workout"
        TopPickMood.RELAX -> "relaxing chill"
        TopPickMood.FEELING_BLUE -> "sad melody"
        TopPickMood.FEEL_GOOD -> "feel good happy"
        TopPickMood.FOCUS -> "focus instrumental study"
        TopPickMood.HEARTBREAK -> "heartbreak breakup sad"
        TopPickMood.LOVE -> "romantic love"
        TopPickMood.GAMING -> "gaming hype phonk"
        TopPickMood.HOME -> "chill acoustic home"
        TopPickMood.AFTER_HOURS -> "late night chill"
        TopPickMood.ALONE_TIME -> "acoustic mellow"
        TopPickMood.EATING_COOKING -> "coffee lounge chill"
        else -> mood.name.lowercase(Locale.ROOT).replace('_', ' ')
    }

    internal fun moodSearchQueries(mood: TopPickMood, languageCode: String): List<String> {
        val keyword = moodKeywordForSearch(mood)
        val targets = targetLanguagesFor(languageCode)
        if (targets.isEmpty()) return listOf(keyword)
        return targets.map { lang ->
            val langName = RegionalLanguageFilter.languageSearchName(lang)
                .ifBlank { if (lang == "en") "English" else lang }
            "$langName $keyword"
        }
    }

    internal fun scoreMoodShelf(
        shelfTitle: String,
        mood: TopPickMood,
        hints: List<String>,
        languageCode: String? = null,
    ): Int {
        val title = shelfTitle.lowercase(Locale.ROOT)
        val langHints = languageHintsFor(languageCode)
        return 2 * mood.shelfWords.count { it in title } +
            hints.count { it.isNotBlank() && it in title } +
            4 * langHints.count { it.isNotBlank() && it in title }
    }

    internal fun filterMoodSongsForLanguage(songs: List<Song>, languageCode: String?): List<Song> {
        val targets = targetLanguagesFor(languageCode)
        if (targets.isEmpty() || songs.isEmpty()) return songs
        val targetSet = targets.toSet()
        val compatible = songs.filterNot { song ->
            val combinedMeta = "${song.artist} ${song.albumName.orEmpty()}".trim()
            val combined = "${song.title} $combinedMeta"
            val extracted = RegionalLanguageFilter.extractLanguages(combined)
            val explicitConflict = extracted.any { it !in targetSet }
            val singleConflict = targets.all { target ->
                RegionalLanguageFilter.hasConflictingLanguage(song.title, combinedMeta, target)
            }
            explicitConflict || singleConflict
        }
        val pool = compatible.ifEmpty { songs }
        val confirmed = pool.filter { song ->
            val combinedMeta = "${song.artist} ${song.albumName.orEmpty()}".trim()
            val detected = RegionalLanguageFilter.detectLanguage(song.title, combinedMeta)
            detected != null && detected in targetSet
        }
        val neutral = pool.filterNot { song ->
            val combinedMeta = "${song.artist} ${song.albumName.orEmpty()}".trim()
            val detected = RegionalLanguageFilter.detectLanguage(song.title, combinedMeta)
            detected != null && detected in targetSet
        }
        return confirmed + neutral
    }

    fun languageHintsFor(languageCode: String?): List<String> = when (languageCode?.lowercase(Locale.ROOT)) {
        "ta" -> listOf("tamil", "kollywood", "tamizh", "chennai")
        "ta-en" -> listOf("tamil", "kollywood", "english", "indie", "pop")
        "hi" -> listOf("hindi", "bollywood", "desi", "indian")
        "te" -> listOf("telugu", "tollywood", "hyderabad")
        "ml" -> listOf("malayalam", "mollywood", "kerala")
        "kn" -> listOf("kannada", "sandalwood", "bengaluru")
        "pa" -> listOf("punjabi", "bhangra", "pollywood")
        "en" -> listOf("english", "pop", "global", "billboard")
        else -> emptyList()
    }

    private const val MOOD_PLAYLISTS = 3
    private const val MOOD_QUEUE = 60

    /**
     * A mood station for a Find Your Mood tile — the same queue the Mood for
     * You card plays, steered toward the listener's scene by [hints] and an
     * optional chosen [languageCode].
     */
    fun moodStation(
        mood: TopPickMood,
        hints: List<String> = regionHints(),
        languageCode: String? = null,
    ): TopPick {
        val cleanLang = languageCode?.takeIf { it.isNotBlank() && it != "all" }
        val combinedHints = (languageHintsFor(cleanLang) + hints).distinct()
        return TopPick(
            kind = TopPickKind.MOOD,
            mood = mood,
            hints = combinedHints,
            languageCode = cleanLang,
        )
    }

    fun regionHints(): List<String> = when (Locale.getDefault().country) {
        "IN" -> listOf("bollywood", "indian", "hindi", "punjabi", "desi")
        "PK" -> listOf("pakistani", "urdu", "punjabi")
        "KR" -> listOf("k-pop", "korean")
        "JP" -> listOf("j-pop", "japanese")
        "BR" -> listOf("brazil", "sertanejo", "funk")
        "MX", "ES", "AR", "CO", "CL", "PE" -> listOf("latin", "latino", "reggaeton")
        else -> emptyList()
    }

    private val YEAR = Regex("""\b(19|20)\d{2}\b""")
    private val SINGLE = Regex("""\b(Single|EP)\b""")

    private fun yearOf(subtitle: String): Int =
        YEAR.findAll(subtitle).lastOrNull()?.value?.toIntOrNull() ?: 0

    // ---- Storage ------------------------------------------------------------

    /** A day's row as stored on disk, so Home can paint it before any request. */
    @Serializable
    data class Stored(
        val listener: String?,
        /** The hour it was built in, e.g. `2026-10-21T15`. */
        val day: String,
        val picks: List<TopPick>,
        /** [AppleArtistPhotos]' answers, misses included, so the next build doesn't ask again. */
        val photos: Map<String, String> = emptyMap(),
    )

    private val json = Json { ignoreUnknownKeys = true }

    fun encode(stored: Stored): String = json.encodeToString(Stored.serializer(), stored)

    fun decode(text: String): Stored? = runCatching { json.decodeFromString(Stored.serializer(), text) }.getOrNull()
}
