package com.example

import com.example.data.model.MovieItem
import com.example.data.model.StreamingServer
import com.example.data.remote.ArabicStreamResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArabicStreamResolverTest {

    @Test
    fun `arabic detection triggers on originalLanguage ar and skips foreign titles`() {
        val arabicMovie = MovieItem(
            id = "100",
            tmdbId = 100,
            title = "الفيل الأزرق",
            originalTitle = "الفيل الأزرق",
            overview = "",
            posterPath = "",
            backdropPath = "",
            category = "Popular Movies", // even if found under Popular or Trending!
            genres = listOf("Drama"),
            rating = 8.2,
            releaseDate = "2014",
            isTvShow = false,
            isArabic = false,
            originalLanguage = "ar"
        )
        val foreignMovie = arabicMovie.copy(
            id = "200",
            tmdbId = 200,
            title = "Inception",
            originalTitle = "Inception",
            category = "Foreign Movies",
            isArabic = false,
            originalLanguage = "en"
        )

        assertTrue(ArabicStreamResolver.isArabicContent(arabicMovie))
        assertFalse(ArabicStreamResolver.isArabicContent(foreignMovie))
    }

    @Test
    fun `arabic normalization strips diacritics normalizes alef and converts arabic digits`() {
        val normalized = ArabicStreamResolver.normalizeArabicForSearch("فيلم الفِيلُ الأَزْرَقُ - الحلقة ١٢")
        assertEquals("فيلم الفيل الازرق الحلقه 12", normalized)
    }

    @Test
    fun `trailer noise detection filters promos and lets full films pass`() {
        assertTrue(ArabicStreamResolver.containsTrailerNoise("الإعلان التشويقي الرسمي لفيلم الفيل الأزرق"))
        assertTrue(ArabicStreamResolver.containsTrailerNoise("Official Trailer - Inception"))
        assertFalse(ArabicStreamResolver.containsTrailerNoise("فيلم الكيف كامل 1985 محمود عبد العزيز HD"))
    }

    @Test
    fun `episode matcher rewards exact episode and rejects conflicting episode numbers`() {
        val exactScore = ArabicStreamResolver.scoreEpisodeMatch("مسلسل الاختيار الحلقة 5 كاملة", 5)
        val arabicDigitScore = ArabicStreamResolver.scoreEpisodeMatch("مسلسل الاختيار الحلقة ٥", 5)
        val mismatchScore = ArabicStreamResolver.scoreEpisodeMatch("مسلسل الاختيار الحلقة 12 كاملة", 5)

        assertTrue(exactScore > 0.3)
        assertTrue(arabicDigitScore > 0.3)
        assertTrue(mismatchScore < -0.5)
    }

    @Test
    fun `parses archive org search and prefers mp4 playable file`() {
        val searchJson = """
            {
              "response": {
                "docs": [
                  {
                    "identifier": "al_keef_1985",
                    "title": "فيلم الكيف 1985",
                    "year": "1985"
                  }
                ]
              }
            }
        """.trimIndent()
        val filesJson = """
            {
              "result": [
                {"name": "thumb.jpg"},
                {"name": "al_keef.ogv"},
                {"name": "al_keef_hd.mp4"}
              ]
            }
        """.trimIndent()

        val docs = ArabicStreamResolver.parseArchiveSearchResponse(searchJson)
        assertEquals(1, docs.size)
        assertEquals("al_keef_1985", docs[0].identifier)
        assertEquals("al_keef_hd.mp4", ArabicStreamResolver.findBestPlayableArchiveFile(filesJson))
    }

    @Test
    fun `extracts youtube ytInitialData candidates with duration parsing`() {
        val fakeHtml = """
            <html><head><script>
            var ytInitialData = {"contents":{"twoColumnSearchResultsRenderer":{"primaryContents":{"sectionListRenderer":{"contents":[{"itemSectionRenderer":{"contents":[{"videoRenderer":{"videoId":"abc123XYZ01","title":{"runs":[{"text":"فيلم الناصر صلاح الدين 1963 كامل HD"}]},"lengthText":{"simpleText":"2:56:10"}}}]}}]}}}}};
            </script></head><body></body></html>
        """.trimIndent()

        val candidates = ArabicStreamResolver.parseYouTubeSearchHtml(fakeHtml)
        assertEquals(1, candidates.size)
        assertEquals("abc123XYZ01", candidates[0].videoId)
        assertEquals(2 * 3600 + 56 * 60 + 10, candidates[0].durationSeconds)
    }

    @Test
    fun `streaming server preserves foreign tmdb url and uses resolvedUrl when arabic`() {
        val foreignServer = StreamingServer(
            name = "VidSrc TO",
            baseUrl = "https://vidsrc.to/embed",
            isMoviePattern = "{baseUrl}/movie/{id}",
            isTvPattern = "{baseUrl}/tv/{id}/{season}/{episode}"
        )
        assertEquals("https://vidsrc.to/embed/movie/550", foreignServer.getMovieUrl(550))
        assertEquals("https://vidsrc.to/embed/tv/1399/2/4", foreignServer.getTvUrl(1399, 2, 4))

        val arabicServer = StreamingServer(
            name = "Archive",
            baseUrl = "https://archive.org/embed",
            isMoviePattern = "",
            isTvPattern = "",
            resolvedUrl = "https://archive.org/embed/al_keef_1985?autoplay=1",
            isArabicSource = true
        )
        assertEquals("https://archive.org/embed/al_keef_1985?autoplay=1", arabicServer.getMovieUrl(99999))
    }

    @Test
    fun `trailer embed uses youtube nocookie domain and parser handles 5 distinct videos`() {
        val trailer = com.example.data.model.TrailerVideo(
            key = "dQw4w9WgXcQ",
            name = "Trailer",
            site = "YouTube",
            type = "Trailer"
        )
        assertTrue(trailer.youtubeEmbedUrl.startsWith("https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ"))

        val fakeHtml = """
            <script>
            var ytInitialData = {"contents":[
                {"videoRenderer":{"videoId":"vid00000001","title":{"runs":[{"text":"فيلم 1 كامل"}]},"lengthText":{"simpleText":"1:40:00"}}},
                {"videoRenderer":{"videoId":"vid00000002","title":{"runs":[{"text":"فيلم 2 كامل"}]},"lengthText":{"simpleText":"1:42:00"}}},
                {"videoRenderer":{"videoId":"vid00000003","title":{"runs":[{"text":"فيلم 3 كامل"}]},"lengthText":{"simpleText":"1:45:00"}}},
                {"videoRenderer":{"videoId":"vid00000004","title":{"runs":[{"text":"فيلم 4 كامل"}]},"lengthText":{"simpleText":"1:38:00"}}},
                {"videoRenderer":{"videoId":"vid00000005","title":{"runs":[{"text":"فيلم 5 كامل"}]},"lengthText":{"simpleText":"1:50:00"}}}
            ]};
            </script>
        """.trimIndent()
        val parsed = ArabicStreamResolver.parseYouTubeSearchHtml(fakeHtml)
        assertEquals(5, parsed.size)
        assertEquals("vid00000005", parsed[4].videoId)
    }
}
