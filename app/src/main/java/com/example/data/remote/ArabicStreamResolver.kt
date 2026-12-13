package com.example.data.remote

import android.util.Log
import com.example.data.model.MovieItem
import com.example.data.model.StreamingServer
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class ArabicStreamResolutionResult(
    val arabicServers: List<StreamingServer>,
    val searchedQuery: String,
    val statusNote: String
)

class ArabicStreamResolver(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {
    private val cache = ConcurrentHashMap<String, ArabicStreamResolutionResult>()

    suspend fun resolveForArabicContent(
        movie: MovieItem,
        season: Int = 1,
        episode: Int = 1
    ): ArabicStreamResolutionResult = withContext(Dispatchers.IO) {
        val primaryTitle = movie.originalTitle.takeIf { it.isNotBlank() } ?: movie.title
        val secondaryTitle = movie.title.takeIf { it.isNotBlank() && it != primaryTitle }
        val year = extractYear(movie.releaseDate)
        val cacheKey = "${movie.tmdbId}_${movie.isTvShow}_${season}_${episode}_${primaryTitle}_${year.orEmpty()}"

        cache[cacheKey]?.let { return@withContext it }

        val displayQuery = buildString {
            append(primaryTitle)
            if (!year.isNullOrBlank() && !movie.isTvShow) {
                append(" (").append(year).append(")")
            }
            if (movie.isTvShow) {
                append(" • الحلقة ").append(episode)
            }
        }

        val resolvedServers = supervisorScope {
            val youtubeDeferred = async {
                runCatching {
                    searchYouTubeFiltered(
                        primaryTitle = primaryTitle,
                        secondaryTitle = secondaryTitle,
                        year = year,
                        isTvShow = movie.isTvShow,
                        season = season,
                        episode = episode
                    )
                }.getOrElse {
                    Log.w(TAG, "YouTube Arabic search error: ${it.message}")
                    emptyList()
                }
            }

            val archiveDeferred = async {
                runCatching {
                    searchArchiveOrg(
                        primaryTitle = primaryTitle,
                        secondaryTitle = secondaryTitle,
                        year = year,
                        isTvShow = movie.isTvShow,
                        episode = episode
                    )
                }.getOrElse {
                    Log.w(TAG, "Archive.org Arabic search error: ${it.message}")
                    emptyList()
                }
            }

            val dailymotionDeferred = async {
                runCatching {
                    searchDailymotion(
                        primaryTitle = primaryTitle,
                        secondaryTitle = secondaryTitle,
                        year = year,
                        isTvShow = movie.isTvShow,
                        season = season,
                        episode = episode
                    )
                }.getOrElse {
                    Log.w(TAG, "Dailymotion Arabic search error: ${it.message}")
                    emptyList()
                }
            }

            val archiveHits = archiveDeferred.await()
            val youtubeHits = youtubeDeferred.await()
            val dailymotionHits = dailymotionDeferred.await()

            buildList {
                addAll(archiveHits)
                addAll(youtubeHits)
                addAll(dailymotionHits)
            }.distinctBy { it.resolvedUrl }
        }

        val note = if (resolvedServers.isNotEmpty()) {
            "تم جلب ${resolvedServers.size} سيرفر عربي بالبحث السحابي لـ «$displayQuery»"
        } else {
            "لم يُعثر على بث مجاني مباشر لـ «$displayQuery» — يمكنك تجربة السيرفرات العالمية أدناه أو البحث في المتصفح."
        }

        val result = ArabicStreamResolutionResult(
            arabicServers = resolvedServers,
            searchedQuery = displayQuery,
            statusNote = note
        )
        if (resolvedServers.isNotEmpty()) {
            cache[cacheKey] = result
        }
        result
    }

    // ---------------------------------------------------------------------------------------------
    // 1. Internet Archive (archive.org) Advanced Search + Metadata Verification
    // ---------------------------------------------------------------------------------------------

    private fun searchArchiveOrg(
        primaryTitle: String,
        secondaryTitle: String?,
        year: String?,
        isTvShow: Boolean,
        episode: Int
    ): List<StreamingServer> {
        val queries = buildList {
            val cleanPrimary = primaryTitle.replace("\"", "").trim()
            if (isTvShow) {
                add("title:(\"$cleanPrimary\") AND ($episode OR \"الحلقة $episode\") AND mediatype:(movies)")
                add("title:(\"$cleanPrimary\") AND mediatype:(movies)")
            } else {
                if (!year.isNullOrBlank()) {
                    add("title:(\"$cleanPrimary\") AND year:$year AND mediatype:(movies)")
                }
                add("title:(\"$cleanPrimary\") AND mediatype:(movies)")
                add("(\"$cleanPrimary\") AND mediatype:(movies)")
            }
            if (!secondaryTitle.isNullOrBlank()) {
                val cleanSecondary = secondaryTitle.replace("\"", "").trim()
                if (cleanSecondary.isNotBlank() && cleanSecondary != cleanPrimary) {
                    add("title:(\"$cleanSecondary\") AND mediatype:(movies)")
                }
            }
        }

        val docs = mutableListOf<ArchiveDoc>()
        for (query in queries) {
            val jsonBody = executeGet(buildArchiveSearchUrl(query)) ?: continue
            val parsed = parseArchiveSearchResponse(jsonBody)
            if (parsed.isNotEmpty()) {
                docs.addAll(parsed)
                break
            }
        }

        if (docs.isEmpty()) return emptyList()

        val scoredDocs = docs
            .distinctBy { it.identifier }
            .map { doc ->
                val titleScore = maxOf(
                    computeTitleSimilarityScore(doc.title, primaryTitle),
                    secondaryTitle?.let { computeTitleSimilarityScore(doc.title, it) } ?: 0.0
                )
                val yearBonus = if (!year.isNullOrBlank() && doc.year == year) 0.25 else 0.0
                val episodeScore = if (isTvShow) scoreEpisodeMatch(doc.title, episode) else 0.0
                val totalScore = titleScore + yearBonus + episodeScore
                doc to totalScore
            }
            .filter { (doc, score) ->
                val minScore = if (isTvShow) 0.40 else 0.45
                score >= minScore && !containsTrailerNoise(doc.title)
            }
            .sortedByDescending { it.second }
            .take(2)

        val servers = mutableListOf<StreamingServer>()
        for ((doc, _) in scoredDocs) {
            val filesJson = executeGet("https://archive.org/metadata/${doc.identifier}/files")
            val mp4File = filesJson?.let { findBestPlayableArchiveFile(it) }
            val hasPlayable = filesJson == null || mp4File != null || hasAnyVideoFileInArchive(filesJson)
            if (!hasPlayable) continue

            servers += StreamingServer(
                name = "أرشيف الإنترنت (Archive Embed)",
                baseUrl = "https://archive.org/embed",
                isMoviePattern = "https://archive.org/embed/${doc.identifier}?autoplay=1",
                isTvPattern = "https://archive.org/embed/${doc.identifier}?autoplay=1",
                resolvedUrl = "https://archive.org/embed/${doc.identifier}?autoplay=1",
                resolvedSubtitle = doc.title.take(60),
                isArabicSource = true
            )

            if (mp4File != null) {
                val encodedPath = mp4File.split("/").joinToString("/") { segment ->
                    URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
                }
                val directUrl = "https://archive.org/download/${doc.identifier}/$encodedPath"
                servers += StreamingServer(
                    name = "أرشيف الإنترنت (مباشر MP4)",
                    baseUrl = "https://archive.org/download",
                    isMoviePattern = directUrl,
                    isTvPattern = directUrl,
                    resolvedUrl = directUrl,
                    resolvedSubtitle = doc.title.take(60),
                    isArabicSource = true
                )
            }
            if (servers.size >= 2) break
        }
        return servers
    }

    private fun buildArchiveSearchUrl(luceneQuery: String): String {
        return "https://archive.org/advancedsearch.php".toHttpUrl().newBuilder()
            .addQueryParameter("q", luceneQuery)
            .addQueryParameter("fl[]", "identifier")
            .addQueryParameter("fl[]", "title")
            .addQueryParameter("fl[]", "year")
            .addQueryParameter("fl[]", "downloads")
            .addQueryParameter("sort[]", "downloads desc")
            .addQueryParameter("rows", "8")
            .addQueryParameter("page", "1")
            .addQueryParameter("output", "json")
            .build()
            .toString()
    }

    // ---------------------------------------------------------------------------------------------
    // 2. YouTube Filtered Full-Movie / Episode Search
    // ---------------------------------------------------------------------------------------------

    private fun searchYouTubeFiltered(
        primaryTitle: String,
        secondaryTitle: String?,
        year: String?,
        isTvShow: Boolean,
        season: Int,
        episode: Int
    ): List<StreamingServer> {
        val searchAttempts = buildList {
            if (isTvShow) {
                if (season > 1) {
                    add("مسلسل $primaryTitle الموسم $season الحلقة $episode كاملة" to true)
                    add("مسلسل $primaryTitle الجزء $season الحلقة $episode كاملة" to true)
                }
                add("مسلسل $primaryTitle الحلقة $episode كاملة" to true)
                add("$primaryTitle الحلقة $episode" to true)
                add("مسلسل $primaryTitle الحلقة $episode كاملة" to false)
            } else {
                if (!year.isNullOrBlank()) {
                    add("فيلم $primaryTitle $year كامل" to true)
                }
                add("فيلم $primaryTitle كامل" to true)
                if (!secondaryTitle.isNullOrBlank() && secondaryTitle != primaryTitle) {
                    add("فيلم $secondaryTitle كامل" to true)
                }
            }
        }

        val collected = mutableListOf<Pair<YouTubeCandidate, Double>>()
        val minDurationSeconds = if (isTvShow) 420 else 1200

        for ((query, useLongFilter) in searchAttempts) {
            val urlBuilder = "https://www.youtube.com/results".toHttpUrl().newBuilder()
                .addQueryParameter("search_query", query)
            if (useLongFilter) {
                urlBuilder.addQueryParameter("sp", "EgIYAg==")
            }

            val html = executeGet(
                url = urlBuilder.build().toString(),
                headers = mapOf(
                    "User-Agent" to DESKTOP_USER_AGENT,
                    "Accept-Language" to "ar,en-US;q=0.9,en;q=0.8",
                    "Cookie" to "CONSENT=YES+cb.20210328-17-p0.en+FX+678; PREF=hl=ar&gl=EG"
                )
            ) ?: continue

            val candidates = parseYouTubeSearchHtml(html)
            val filtered = candidates.mapNotNull { candidate ->
                if (candidate.durationSeconds < minDurationSeconds) return@mapNotNull null
                if (containsTrailerNoise(candidate.title)) return@mapNotNull null

                val titleScore = maxOf(
                    computeTitleSimilarityScore(candidate.title, primaryTitle),
                    secondaryTitle?.let { computeTitleSimilarityScore(candidate.title, it) } ?: 0.0
                )
                if (titleScore < 0.42) return@mapNotNull null

                val episodeScore = if (isTvShow) {
                    val ep = scoreEpisodeMatch(candidate.title, episode)
                    if (ep < -0.5) return@mapNotNull null
                    ep
                } else {
                    0.0
                }

                val fullBonus = if (candidate.title.contains("كامل") || candidate.title.contains("كاملة")) 0.15 else 0.0
                val yearBonus = if (!year.isNullOrBlank() && candidate.title.contains(year)) 0.15 else 0.0
                val score = titleScore + episodeScore + fullBonus + yearBonus
                candidate to score
            }

            collected.addAll(filtered)
            if (collected.size >= 2) break
        }

        val bestCandidates = collected
            .distinctBy { it.first.videoId }
            .sortedByDescending { it.second }
            .take(2)

        return bestCandidates.mapIndexed { index, (candidate, _) ->
            val label = if (index == 0) {
                if (isTvShow) "يوتيوب السحابي (الحلقة كاملة)" else "يوتيوب السحابي (الفيلم كامل)"
            } else {
                "يوتيوب بديل ${index + 1} (HD)"
            }
            val embedUrl = "https://www.youtube.com/embed/${candidate.videoId}?autoplay=1&rel=0&playsinline=1"
            StreamingServer(
                name = label,
                baseUrl = "https://www.youtube.com/embed",
                isMoviePattern = embedUrl,
                isTvPattern = embedUrl,
                resolvedUrl = embedUrl,
                resolvedSubtitle = "${candidate.title.take(52)} (${candidate.durationLabel})",
                isArabicSource = true
            )
        }
    }

    // ---------------------------------------------------------------------------------------------
    // 3. Dailymotion Public Video API (Keyless & Arabic-Friendly)
    // ---------------------------------------------------------------------------------------------

    private fun searchDailymotion(
        primaryTitle: String,
        secondaryTitle: String?,
        year: String?,
        isTvShow: Boolean,
        season: Int,
        episode: Int
    ): List<StreamingServer> {
        val queries = buildList {
            if (isTvShow) {
                if (season > 1) add("مسلسل $primaryTitle الجزء $season الحلقة $episode")
                add("مسلسل $primaryTitle الحلقة $episode")
                add("$primaryTitle حلقة $episode")
            } else {
                if (!year.isNullOrBlank()) add("فيلم $primaryTitle $year")
                add("فيلم $primaryTitle كامل")
                add(primaryTitle)
                if (!secondaryTitle.isNullOrBlank() && secondaryTitle != primaryTitle) {
                    add(secondaryTitle)
                }
            }
        }

        val longerThanMinutes = if (isTvShow) "10" else "25"
        val hits = mutableListOf<Pair<DailymotionCandidate, Double>>()

        for (query in queries) {
            val url = "https://api.dailymotion.com/videos".toHttpUrl().newBuilder()
                .addQueryParameter("search", query)
                .addQueryParameter("fields", "id,title,duration,embed_url")
                .addQueryParameter("longer_than", longerThanMinutes)
                .addQueryParameter("limit", "10")
                .build()
                .toString()

            val body = executeGet(url) ?: continue
            val parsed = parseDailymotionResponse(body)
            for (item in parsed) {
                if (containsTrailerNoise(item.title)) continue
                val titleScore = maxOf(
                    computeTitleSimilarityScore(item.title, primaryTitle),
                    secondaryTitle?.let { computeTitleSimilarityScore(item.title, it) } ?: 0.0
                )
                if (titleScore < 0.42) continue
                val epScore = if (isTvShow) {
                    val s = scoreEpisodeMatch(item.title, episode)
                    if (s < -0.5) continue
                    s
                } else 0.0
                hits += item to (titleScore + epScore)
            }
            if (hits.isNotEmpty()) break
        }

        val best = hits
            .distinctBy { it.first.id }
            .sortedByDescending { it.second }
            .firstOrNull()?.first ?: return emptyList()

        val embedUrl = "https://www.dailymotion.com/embed/video/${best.id}?autoplay=1"
        return listOf(
            StreamingServer(
                name = "ديلي موشن العربي (Dailymotion)",
                baseUrl = "https://www.dailymotion.com/embed",
                isMoviePattern = embedUrl,
                isTvPattern = embedUrl,
                resolvedUrl = embedUrl,
                resolvedSubtitle = best.title.take(55),
                isArabicSource = true
            )
        )
    }

    private fun executeGet(url: String, headers: Map<String, String> = emptyMap()): String? {
        return try {
            val builder = Request.Builder().url(url).get()
            if (!headers.containsKey("User-Agent")) {
                builder.header("User-Agent", DESKTOP_USER_AGENT)
            }
            headers.forEach { (k, v) -> builder.header(k, v) }
            httpClient.newCall(builder.build()).execute().use { response ->
                if (!response.isSuccessful) return null
                response.body?.string()
            }
        } catch (e: Exception) {
            Log.w(TAG, "GET $url failed: ${e.message}")
            null
        }
    }

    companion object {
        private const val TAG = "ArabicStreamResolver"
        private const val DESKTOP_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

        private val moshi: Moshi by lazy { Moshi.Builder().build() }
        private val mapAdapter by lazy {
            moshi.adapter<Map<String, Any?>>(
                Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
            )
        }

        fun isArabicContent(movie: MovieItem): Boolean {
            return movie.originalLanguage.equals("ar", ignoreCase = true) ||
                movie.isArabic ||
                movie.category.contains("Arabic", ignoreCase = true)
        }

        fun extractYear(releaseDate: String): String? {
            val trimmed = releaseDate.trim()
            if (trimmed.length >= 4) {
                val candidate = trimmed.substring(0, 4)
                if (candidate.all(Char::isDigit)) return candidate
            }
            return null
        }

        fun normalizeArabicForSearch(input: String): String {
            val westernDigits = buildString(input.length) {
                for (ch in input) {
                    when (ch) {
                        in '٠'..'٩' -> append(('0'.code + (ch.code - '٠'.code)).toChar())
                        in '۰'..'۹' -> append(('0'.code + (ch.code - '۰'.code)).toChar())
                        else -> append(ch)
                    }
                }
            }
            return westernDigits
                .replace(Regex("[\\u064B-\\u065F\\u0670\\u0640]"), "")
                .replace('أ', 'ا')
                .replace('إ', 'ا')
                .replace('آ', 'ا')
                .replace('ٱ', 'ا')
                .replace('ة', 'ه')
                .replace('ى', 'ي')
                .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
                .lowercase(Locale.ROOT)
        }

        internal fun containsTrailerNoise(title: String): Boolean {
            val norm = normalizeArabicForSearch(title)
            val noiseTerms = listOf(
                "اعلان", "تريلر", "برومو", "تشويقي", "ملخص", "مراجعه",
                "تحليل", "كواليس", "تتر", "اغنيه", "مهرجان", "مقطع",
                "trailer", "teaser", "promo", "reaction", "review",
                "summary", "recap", "shorts", "ost", "soundtrack", "clip"
            )
            val tokens = norm.split(" ").filter { it.isNotBlank() }
            return noiseTerms.any { term ->
                tokens.any { tok -> tok == term || tok == "ال$term" } ||
                    (term.contains(" ") && norm.contains(term))
            }
        }

        internal fun computeTitleSimilarityScore(candidateTitle: String, targetTitle: String): Double {
            val normTarget = normalizeArabicForSearch(targetTitle)
            val normCandidate = normalizeArabicForSearch(candidateTitle)
            if (normTarget.isBlank() || normCandidate.isBlank()) return 0.0
            if (normCandidate.contains(normTarget)) return 1.0

            val stopWords = setOf("فيلم", "مسلسل", "ال", "من", "في", "على", "عن", "و", "the", "a", "an", "of")
            val targetTokens = normTarget.split(" ").filter { it.length >= 2 && it !in stopWords }
                .ifEmpty { normTarget.split(" ").filter { it.isNotBlank() } }
            val candidateTokens = normCandidate.split(" ").filter { it.isNotBlank() }.toSet()

            if (targetTokens.isEmpty()) return 0.0
            val matched = targetTokens.count { token ->
                candidateTokens.any { cand -> cand == token || cand.contains(token) }
            }
            return matched.toDouble() / targetTokens.size.toDouble()
        }

        internal fun scoreEpisodeMatch(candidateTitle: String, requestedEpisode: Int): Double {
            val norm = normalizeArabicForSearch(candidateTitle)
            val explicitPatterns = listOf(
                Regex("(?:الحلقه|حلقه|episode|ep)\\s*0*$requestedEpisode\\b"),
                Regex("\\bح\\s*0*$requestedEpisode\\b"),
                Regex("\\be0*$requestedEpisode\\b")
            )
            if (explicitPatterns.any { it.containsMatchIn(norm) }) {
                return 0.45
            }

            val otherEpisodeRegex = Regex("(?:الحلقه|حلقه|episode|ep|\\bح)\\s*0*(\\d{1,3})\\b")
            val otherNums = otherEpisodeRegex.findAll(norm)
                .mapNotNull { it.groupValues.getOrNull(1)?.toIntOrNull() }
                .toList()
            if (otherNums.isNotEmpty() && requestedEpisode !in otherNums) {
                return -1.0
            }

            val ordinalMap = mapOf(
                1 to listOf("الاولي", "الأولى", "اولي"),
                2 to listOf("الثانيه", "التانيه"),
                3 to listOf("الثالثه", "التالته"),
                4 to listOf("الرابعه"),
                5 to listOf("الخامسه"),
                6 to listOf("السادسه"),
                7 to listOf("السابعه"),
                8 to listOf("الثامنه"),
                9 to listOf("التاسعه"),
                10 to listOf("العاشره")
            )
            val ordinals = ordinalMap[requestedEpisode].orEmpty()
            if (ordinals.any { norm.contains(it) }) {
                return 0.35
            }

            return 0.0
        }

        internal fun parseDurationToSeconds(durationText: String): Int {
            val cleaned = buildString {
                for (ch in durationText.trim()) {
                    when (ch) {
                        in '٠'..'٩' -> append(('0'.code + (ch.code - '٠'.code)).toChar())
                        in '۰'..'۹' -> append(('0'.code + (ch.code - '۰'.code)).toChar())
                        else -> append(ch)
                    }
                }
            }
            val parts = cleaned.split(":").mapNotNull { it.trim().toIntOrNull() }
            return when (parts.size) {
                3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
                2 -> parts[0] * 60 + parts[1]
                1 -> parts[0]
                else -> 0
            }
        }

        internal data class ArchiveDoc(
            val identifier: String,
            val title: String,
            val year: String?
        )

        internal fun parseArchiveSearchResponse(jsonBody: String): List<ArchiveDoc> {
            return try {
                val root = mapAdapter.fromJson(jsonBody) ?: return emptyList()
                val response = root["response"] as? Map<*, *> ?: return emptyList()
                val docs = response["docs"] as? List<*> ?: return emptyList()
                buildList {
                    for (entry in docs) {
                        val obj = entry as? Map<*, *> ?: continue
                        val id = obj["identifier"]?.toString()?.trim().orEmpty()
                        val rawTitle = obj["title"]
                        val title = when (rawTitle) {
                            is List<*> -> rawTitle.firstOrNull()?.toString()?.trim().orEmpty()
                            else -> rawTitle?.toString()?.trim().orEmpty()
                        }
                        val yearRaw = obj["year"]?.toString()?.trim()
                        val year = yearRaw?.take(4)?.takeIf { it.length == 4 && it.all(Char::isDigit) }
                        if (id.isNotBlank() && title.isNotBlank()) {
                            add(ArchiveDoc(identifier = id, title = title, year = year))
                        }
                    }
                }
            } catch (_: Exception) {
                emptyList()
            }
        }

        internal fun findBestPlayableArchiveFile(filesMetadataJson: String): String? {
            return try {
                val root = mapAdapter.fromJson(filesMetadataJson) ?: return null
                val files = root["result"] as? List<*> ?: return null
                var mp4Candidate: String? = null
                var fallbackVideo: String? = null
                for (entry in files) {
                    val obj = entry as? Map<*, *> ?: continue
                    val name = obj["name"]?.toString()?.trim().orEmpty()
                    if (name.isBlank()) continue
                    val lower = name.lowercase(Locale.ROOT)
                    if (lower.endsWith(".mp4") && !lower.contains("sample")) {
                        if (mp4Candidate == null || lower.contains("h.264") || lower.contains("512kb")) {
                            mp4Candidate = name
                        }
                    } else if ((lower.endsWith(".webm") || lower.endsWith(".mkv")) && fallbackVideo == null) {
                        fallbackVideo = name
                    }
                }
                mp4Candidate ?: fallbackVideo
            } catch (_: Exception) {
                null
            }
        }

        private fun hasAnyVideoFileInArchive(filesMetadataJson: String): Boolean {
            return try {
                val root = mapAdapter.fromJson(filesMetadataJson) ?: return false
                val files = root["result"] as? List<*> ?: return false
                for (entry in files) {
                    val obj = entry as? Map<*, *> ?: continue
                    val name = obj["name"]?.toString()?.lowercase(Locale.ROOT).orEmpty()
                    if (name.endsWith(".mp4") || name.endsWith(".ogv") || name.endsWith(".mkv") || name.endsWith(".webm") || name.endsWith(".m3u8")) {
                        return true
                    }
                }
                false
            } catch (_: Exception) {
                false
            }
        }

        internal data class YouTubeCandidate(
            val videoId: String,
            val title: String,
            val durationSeconds: Int,
            val durationLabel: String
        )

        internal fun parseYouTubeSearchHtml(html: String): List<YouTubeCandidate> {
            val jsonStr = extractJsonObjectAfterMarker(html, "var ytInitialData = ")
                ?: extractJsonObjectAfterMarker(html, "window[\"ytInitialData\"] = ")
                ?: extractJsonObjectAfterMarker(html, "ytInitialData = ")
                ?: return emptyList()

            return try {
                val root = mapAdapter.fromJson(jsonStr) ?: return emptyList()
                val results = mutableListOf<YouTubeCandidate>()
                collectYouTubeRenderers(root, results)
                results
            } catch (_: Exception) {
                emptyList()
            }
        }

        private fun extractJsonObjectAfterMarker(source: String, marker: String): String? {
            val startMarkerIdx = source.indexOf(marker)
            val searchFrom = if (startMarkerIdx != -1) startMarkerIdx + marker.length else return null
            val braceStart = source.indexOf('{', startIndex = searchFrom)
            if (braceStart == -1) return null

            var depth = 0
            var inString = false
            var escaped = false
            for (i in braceStart until source.length) {
                val c = source[i]
                if (inString) {
                    if (escaped) {
                        escaped = false
                    } else if (c == '\\') {
                        escaped = true
                    } else if (c == '"') {
                        inString = false
                    }
                } else {
                    when (c) {
                        '"' -> inString = true
                        '{' -> depth++
                        '}' -> {
                            depth--
                            if (depth == 0) {
                                return source.substring(braceStart, i + 1)
                            }
                        }
                    }
                }
            }
            return null
        }

        private fun collectYouTubeRenderers(node: Any?, out: MutableList<YouTubeCandidate>) {
            when (node) {
                is Map<*, *> -> {
                    val renderer = node["videoRenderer"] as? Map<*, *>
                    if (renderer != null) {
                        val videoId = renderer["videoId"]?.toString()?.trim().orEmpty()
                        val titleObj = renderer["title"] as? Map<*, *>
                        val simpleTitle = titleObj?.get("simpleText")?.toString()?.takeIf { it.isNotBlank() }
                        val title = simpleTitle ?: buildString {
                            val runs = titleObj?.get("runs") as? List<*>
                            runs?.forEach { r ->
                                val runMap = r as? Map<*, *>
                                append(runMap?.get("text")?.toString().orEmpty())
                            }
                        }.trim()
                        val lengthObj = renderer["lengthText"] as? Map<*, *>
                        val lengthText = lengthObj?.get("simpleText")?.toString()?.trim().orEmpty()
                        val seconds = parseDurationToSeconds(lengthText)
                        if (videoId.isNotBlank() && title.isNotBlank() && seconds > 0) {
                            out += YouTubeCandidate(
                                videoId = videoId,
                                title = title,
                                durationSeconds = seconds,
                                durationLabel = lengthText
                            )
                        }
                    } else {
                        for (v in node.values) {
                            collectYouTubeRenderers(v, out)
                        }
                    }
                }
                is List<*> -> {
                    for (item in node) {
                        collectYouTubeRenderers(item, out)
                    }
                }
            }
        }

        internal data class DailymotionCandidate(
            val id: String,
            val title: String,
            val durationSeconds: Int
        )

        internal fun parseDailymotionResponse(jsonBody: String): List<DailymotionCandidate> {
            return try {
                val root = mapAdapter.fromJson(jsonBody) ?: return emptyList()
                val list = root["list"] as? List<*> ?: return emptyList()
                buildList {
                    for (entry in list) {
                        val obj = entry as? Map<*, *> ?: continue
                        val id = obj["id"]?.toString()?.trim().orEmpty()
                        val title = obj["title"]?.toString()?.trim().orEmpty()
                        val duration = (obj["duration"] as? Number)?.toInt() ?: 0
                        if (id.isNotBlank() && title.isNotBlank() && duration > 0) {
                            add(DailymotionCandidate(id = id, title = title, durationSeconds = duration))
                        }
                    }
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}
