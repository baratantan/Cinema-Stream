package com.example.data.model

data class MovieItem(
    val id: String,
    val tmdbId: Int,
    val title: String,
    val originalTitle: String,
    val overview: String,
    val posterPath: String,
    val backdropPath: String,
    val category: String, // "Arabic Movies", "Foreign Movies", "Arabic Series", "Foreign Series", "Anime"
    val genres: List<String>,
    val rating: Double,
    val releaseDate: String,
    val isTvShow: Boolean,
    val isArabic: Boolean,
    val totalSeasons: Int = 1,
    val episodesPerSeason: List<Int> = listOf(10),
    val runtimeMinutes: Int? = null,
    val originalLanguage: String = if (isArabic) "ar" else "en"
)

data class EpisodeItem(
    val episodeNumber: Int,
    val name: String,
    val overview: String,
    val stillPath: String,
    val runtime: Int? = null
)

data class CastMember(
    val id: Int,
    val name: String,
    val character: String,
    val profilePath: String
)

data class TrailerVideo(
    val key: String,
    val name: String,
    val site: String,
    val type: String
) {
    val youtubeEmbedUrl: String
        get() = "https://www.youtube-nocookie.com/embed/$key?autoplay=1&rel=0&playsinline=1&enablejsapi=1"

    val youtubeWatchUrl: String
        get() = "https://www.youtube.com/watch?v=$key"
}

data class StreamingServer(
    val name: String,
    val baseUrl: String,
    val isMoviePattern: String, // e.g. "{baseUrl}/movie/{id}"
    val isTvPattern: String, // e.g. "{baseUrl}/tv/{id}/{season}/{episode}"
    val resolvedUrl: String? = null,
    val resolvedSubtitle: String? = null,
    val isArabicSource: Boolean = false
) {
    fun getMovieUrl(tmdbId: Int): String {
        if (!resolvedUrl.isNullOrBlank()) return resolvedUrl
        val sanitizedBase = sanitizeBaseUrl(baseUrl)
        return isMoviePattern
            .replace("{baseUrl}", sanitizedBase)
            .replace("{id}", tmdbId.toString())
    }

    fun getTvUrl(tmdbId: Int, season: Int, episode: Int): String {
        if (!resolvedUrl.isNullOrBlank()) return resolvedUrl
        val sanitizedBase = sanitizeBaseUrl(baseUrl)
        return isTvPattern
            .replace("{baseUrl}", sanitizedBase)
            .replace("{id}", tmdbId.toString())
            .replace("{season}", season.toString())
            .replace("{episode}", episode.toString())
    }

    private fun sanitizeBaseUrl(url: String): String {
        return if (url.contains("0.0.1.44") || url.contains("localhost") || url.contains("127.0.0.1") || url.contains("10.0.2.2") || url.contains("0.0.0.0")) {
            "https://vidsrc.to/embed"
        } else {
            url
        }
    }
}
