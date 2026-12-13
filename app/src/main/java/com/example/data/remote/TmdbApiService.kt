package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class TmdbDiscoverResponse(
    @param:Json(name = "page") val page: Int? = null,
    @param:Json(name = "total_pages") val totalPages: Int? = null,
    @param:Json(name = "total_results") val totalResults: Int? = null,
    @param:Json(name = "results") val results: List<TmdbMovieResult>
)

@JsonClass(generateAdapter = true)
data class TmdbMovieResult(
    @param:Json(name = "id") val id: Int,
    @param:Json(name = "title") val title: String?,
    @param:Json(name = "name") val name: String?,
    @param:Json(name = "original_title") val originalTitle: String?,
    @param:Json(name = "original_name") val originalName: String?,
    @param:Json(name = "overview") val overview: String?,
    @param:Json(name = "poster_path") val posterPath: String?,
    @param:Json(name = "backdrop_path") val backdropPath: String?,
    @param:Json(name = "vote_average") val voteAverage: Double?,
    @param:Json(name = "release_date") val releaseDate: String?,
    @param:Json(name = "first_air_date") val firstAirDate: String?,
    @param:Json(name = "genre_ids") val genreIds: List<Int>?,
    @param:Json(name = "media_type") val mediaType: String? = null,
    @param:Json(name = "original_language") val originalLanguage: String? = null
)

@JsonClass(generateAdapter = true)
data class TmdbGenre(
    @param:Json(name = "id") val id: Int,
    @param:Json(name = "name") val name: String
)

@JsonClass(generateAdapter = true)
data class TmdbMovieDetailsResponse(
    @param:Json(name = "id") val id: Int,
    @param:Json(name = "title") val title: String?,
    @param:Json(name = "original_title") val originalTitle: String?,
    @param:Json(name = "overview") val overview: String?,
    @param:Json(name = "poster_path") val posterPath: String?,
    @param:Json(name = "backdrop_path") val backdropPath: String?,
    @param:Json(name = "vote_average") val voteAverage: Double?,
    @param:Json(name = "release_date") val releaseDate: String?,
    @param:Json(name = "runtime") val runtime: Int?,
    @param:Json(name = "genres") val genres: List<TmdbGenre>?,
    @param:Json(name = "original_language") val originalLanguage: String?
)

@JsonClass(generateAdapter = true)
data class TmdbTvDetailsResponse(
    @param:Json(name = "id") val id: Int?,
    @param:Json(name = "name") val name: String?,
    @param:Json(name = "original_name") val originalName: String?,
    @param:Json(name = "overview") val overview: String?,
    @param:Json(name = "poster_path") val posterPath: String?,
    @param:Json(name = "backdrop_path") val backdropPath: String?,
    @param:Json(name = "vote_average") val voteAverage: Double?,
    @param:Json(name = "first_air_date") val firstAirDate: String?,
    @param:Json(name = "number_of_seasons") val numberOfSeasons: Int?,
    @param:Json(name = "seasons") val seasons: List<TmdbSeason>?,
    @param:Json(name = "genres") val genres: List<TmdbGenre>?,
    @param:Json(name = "episode_run_time") val episodeRunTime: List<Int>?,
    @param:Json(name = "original_language") val originalLanguage: String?
)

@JsonClass(generateAdapter = true)
data class TmdbSeason(
    @param:Json(name = "season_number") val seasonNumber: Int,
    @param:Json(name = "episode_count") val episodeCount: Int
)

@JsonClass(generateAdapter = true)
data class TmdbSeasonDetailResponse(
    @param:Json(name = "season_number") val seasonNumber: Int?,
    @param:Json(name = "episodes") val episodes: List<TmdbEpisodeResult>?
)

@JsonClass(generateAdapter = true)
data class TmdbEpisodeResult(
    @param:Json(name = "episode_number") val episodeNumber: Int,
    @param:Json(name = "name") val name: String?,
    @param:Json(name = "overview") val overview: String?,
    @param:Json(name = "still_path") val stillPath: String?,
    @param:Json(name = "runtime") val runtime: Int?
)

@JsonClass(generateAdapter = true)
data class TmdbCreditsResponse(
    @param:Json(name = "cast") val cast: List<TmdbCastResult>?
)

@JsonClass(generateAdapter = true)
data class TmdbCastResult(
    @param:Json(name = "id") val id: Int,
    @param:Json(name = "name") val name: String?,
    @param:Json(name = "character") val character: String?,
    @param:Json(name = "profile_path") val profilePath: String?,
    @param:Json(name = "order") val order: Int?
)

@JsonClass(generateAdapter = true)
data class TmdbVideosResponse(
    @param:Json(name = "results") val results: List<TmdbVideoResult>?
)

@JsonClass(generateAdapter = true)
data class TmdbVideoResult(
    @param:Json(name = "key") val key: String?,
    @param:Json(name = "name") val name: String?,
    @param:Json(name = "site") val site: String?,
    @param:Json(name = "type") val type: String?,
    @param:Json(name = "official") val official: Boolean?
)

interface TmdbApiService {
    @GET("movie/popular")
    suspend fun getPopularMovies(
        @Query("api_key") apiKey: String? = null,
        @Query("language") language: String = "ar",
        @Query("page") page: Int = 1
    ): TmdbDiscoverResponse

    @GET("movie/top_rated")
    suspend fun getTopRatedMovies(
        @Query("api_key") apiKey: String? = null,
        @Query("language") language: String = "ar",
        @Query("page") page: Int = 1
    ): TmdbDiscoverResponse

    @GET("tv/popular")
    suspend fun getPopularTv(
        @Query("api_key") apiKey: String? = null,
        @Query("language") language: String = "ar",
        @Query("page") page: Int = 1
    ): TmdbDiscoverResponse

    @GET("trending/all/day")
    suspend fun getTrendingAll(
        @Query("api_key") apiKey: String? = null,
        @Query("language") language: String = "ar",
        @Query("page") page: Int = 1
    ): TmdbDiscoverResponse

    @GET("discover/movie")
    suspend fun discoverMovies(
        @Query("api_key") apiKey: String? = null,
        @Query("with_original_language") originalLanguage: String? = null,
        @Query("with_genres") withGenres: String? = null,
        @Query("sort_by") sortBy: String = "popularity.desc",
        @Query("primary_release_year") year: Int? = null,
        @Query("vote_average.gte") minRating: Double? = null,
        @Query("language") language: String = "ar",
        @Query("page") page: Int = 1
    ): TmdbDiscoverResponse

    @GET("discover/tv")
    suspend fun discoverTvShows(
        @Query("api_key") apiKey: String? = null,
        @Query("with_original_language") originalLanguage: String? = null,
        @Query("with_genres") withGenres: String? = null,
        @Query("sort_by") sortBy: String = "popularity.desc",
        @Query("first_air_date_year") year: Int? = null,
        @Query("vote_average.gte") minRating: Double? = null,
        @Query("language") language: String = "ar",
        @Query("page") page: Int = 1
    ): TmdbDiscoverResponse

    @GET("search/multi")
    suspend fun searchMulti(
        @Query("api_key") apiKey: String? = null,
        @Query("query") query: String,
        @Query("language") language: String = "ar",
        @Query("page") page: Int = 1
    ): TmdbDiscoverResponse

    @GET("movie/{id}")
    suspend fun getMovieDetails(
        @Path("id") id: Int,
        @Query("api_key") apiKey: String? = null,
        @Query("language") language: String = "ar"
    ): TmdbMovieDetailsResponse

    @GET("tv/{id}")
    suspend fun getTvDetails(
        @Path("id") id: Int,
        @Query("api_key") apiKey: String? = null,
        @Query("language") language: String = "ar"
    ): TmdbTvDetailsResponse

    @GET("tv/{id}/season/{season_number}")
    suspend fun getTvSeasonDetails(
        @Path("id") id: Int,
        @Path("season_number") seasonNumber: Int,
        @Query("api_key") apiKey: String? = null,
        @Query("language") language: String = "ar"
    ): TmdbSeasonDetailResponse

    @GET("movie/{id}/similar")
    suspend fun getSimilarMovies(
        @Path("id") id: Int,
        @Query("api_key") apiKey: String? = null,
        @Query("language") language: String = "ar",
        @Query("page") page: Int = 1
    ): TmdbDiscoverResponse

    @GET("tv/{id}/similar")
    suspend fun getSimilarTv(
        @Path("id") id: Int,
        @Query("api_key") apiKey: String? = null,
        @Query("language") language: String = "ar",
        @Query("page") page: Int = 1
    ): TmdbDiscoverResponse

    @GET("movie/{id}/credits")
    suspend fun getMovieCredits(
        @Path("id") id: Int,
        @Query("api_key") apiKey: String? = null,
        @Query("language") language: String = "ar"
    ): TmdbCreditsResponse

    @GET("tv/{id}/credits")
    suspend fun getTvCredits(
        @Path("id") id: Int,
        @Query("api_key") apiKey: String? = null,
        @Query("language") language: String = "ar"
    ): TmdbCreditsResponse

    @GET("movie/{id}/videos")
    suspend fun getMovieVideos(
        @Path("id") id: Int,
        @Query("api_key") apiKey: String? = null
    ): TmdbVideosResponse

    @GET("tv/{id}/videos")
    suspend fun getTvVideos(
        @Path("id") id: Int,
        @Query("api_key") apiKey: String? = null
    ): TmdbVideosResponse

    companion object {
        const val DEFAULT_BASE_URL = "https://cinestream-tmdb.tantanporte.workers.dev/3/"

        fun normalizeBaseUrl(rawUrl: String?): String {
            val trimmed = rawUrl?.trim().orEmpty()
            if (trimmed.isBlank()) return DEFAULT_BASE_URL
            val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                trimmed
            } else {
                "https://$trimmed"
            }
            val threeIdx = withScheme.indexOf("/3/")
            if (threeIdx != -1) {
                return withScheme.substring(0, threeIdx + 3)
            }
            return if (withScheme.endsWith("/3")) {
                "$withScheme/"
            } else {
                val base = withScheme.trimEnd('/')
                "$base/3/"
            }
        }

        fun create(baseUrl: String = DEFAULT_BASE_URL): TmdbApiService {
            val client = OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .build()
            return Retrofit.Builder()
                .baseUrl(normalizeBaseUrl(baseUrl))
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create())
                .build()
                .create(TmdbApiService::class.java)
        }
    }
}
