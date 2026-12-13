package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.CastMember
import com.example.data.model.EpisodeItem
import com.example.ui.MovieViewModel
import com.example.ui.components.*
import com.example.ui.theme.CinemaCrimson
import com.example.ui.theme.CinemaGold
import kotlinx.coroutines.launch

@Composable
fun DetailScreen(
    viewModel: MovieViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val movie by viewModel.selectedMovie.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val selectedServer by viewModel.selectedServer.collectAsState()
    val activeServers by viewModel.activeStreamingServers.collectAsState()
    val isResolvingArabicStreams by viewModel.isResolvingArabicStreams.collectAsState()
    val arabicResolutionNote by viewModel.arabicResolutionNote.collectAsState()
    val currentSeason by viewModel.currentSeason.collectAsState()
    val currentEpisode by viewModel.currentEpisode.collectAsState()

    val tvSeasonsCount by viewModel.tvSeasonsCount.collectAsState()
    val seasonEpisodes by viewModel.seasonEpisodes.collectAsState()
    val isEpisodesLoading by viewModel.isEpisodesLoading.collectAsState()
    val similarMovies by viewModel.similarMovies.collectAsState()
    val castMembers by viewModel.castMembers.collectAsState()
    val trailerVideo by viewModel.trailerVideo.collectAsState()
    val isPlayingTrailer by viewModel.isPlayingTrailer.collectAsState()
    val autoPlayNext by viewModel.autoPlayNextEpisode.collectAsState()
    val hasNextEpisode by viewModel.hasNextEpisode.collectAsState()

    val activeMovie = movie ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    DisposableEffect(Unit) {
        onDispose {
            viewModel.stopPlaying()
        }
    }

    val triggerSmartAd = {
        val domain = viewModel.getAdsterraBannerDomain()
        val smartLink = viewModel.getAdsterraSmartLink()

        val targetLink = when {
            domain.isNotBlank() && domain != "YOUR_ADSTERRA_KEY_HERE" && domain != "embargotechniquebattle.com" -> domain
            smartLink.isNotBlank() && smartLink != "YOUR_ADSTERRA_SMART_LINK_HERE" -> smartLink
            else -> ""
        }

        if (targetLink.isNotBlank()) {
            val finalUrl = if (targetLink.startsWith("http://") || targetLink.startsWith("https://")) {
                targetLink
            } else {
                "https://$targetLink"
            }
            try {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(finalUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    val isBookmarkedFlow = remember(activeMovie) { viewModel.isBookmarked(activeMovie) }
    val isBookmarked by isBookmarkedFlow.collectAsState(initial = false)

    val videoUrl = remember(activeMovie, selectedServer, currentSeason, currentEpisode) {
        if (activeMovie.isTvShow) {
            selectedServer.getTvUrl(activeMovie.tmdbId, currentSeason, currentEpisode)
        } else {
            selectedServer.getMovieUrl(activeMovie.tmdbId)
        }
    }

    if (isPlaying) {
        val currentTrailer = trailerVideo
        if (isPlayingTrailer && currentTrailer != null) {
            VideoPlayerView(
                url = currentTrailer.youtubeEmbedUrl,
                onClose = { viewModel.stopPlaying() },
                title = "${activeMovie.title} • الإعلان التشويقي",
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val playerTitle = if (activeMovie.isTvShow) {
                "${activeMovie.title} • م $currentSeason ح $currentEpisode"
            } else {
                activeMovie.title
            }
            val waitingForArabic = isResolvingArabicStreams && !selectedServer.isArabicSource
            VideoPlayerView(
                url = videoUrl,
                onClose = { viewModel.stopPlaying() },
                title = playerTitle,
                servers = activeServers,
                selectedServer = selectedServer,
                onSelectServer = { viewModel.selectServer(it) },
                showNextEpisode = activeMovie.isTvShow && autoPlayNext && hasNextEpisode,
                onNextEpisode = { viewModel.nextEpisode() },
                isWaitingForExternalResolution = waitingForArabic,
                modifier = Modifier.fillMaxSize()
            )
        }
    } else {
        val bgColor = MaterialTheme.colorScheme.background
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(bgColor)
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
            ) {
                // 1. Parallax Backdrop Header
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(310.dp)
                ) {
                    val backdropUrl = resolveTmdbBackdropUrl(activeMovie.backdropPath, activeMovie.posterPath, "w1280")

                    AsyncImage(
                        model = backdropUrl,
                        contentDescription = activeMovie.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationY = scrollState.value * 0.35f
                            }
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = 0.45f),
                                        Color.Transparent,
                                        bgColor.copy(alpha = 0.85f),
                                        bgColor
                                    )
                                )
                            )
                    )

                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .statusBarsPadding()
                            .padding(16.dp)
                            .background(Color.Black.copy(alpha = 0.55f), shape = RoundedCornerShape(12.dp))
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = Color.White)
                    }
                }

                // 2. Overlapping Mini-Poster + Title & Metadata
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset(y = (-20).dp)
                        .padding(horizontal = 16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        AsyncImage(
                            model = resolveTmdbPosterUrl(activeMovie.posterPath, "w342"),
                            contentDescription = activeMovie.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(105.dp)
                                .aspectRatio(2f / 3f)
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                        )

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeMovie.title,
                                fontSize = 23.sp,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.onBackground,
                                lineHeight = 29.sp
                            )

                            if (activeMovie.originalTitle.isNotBlank() && activeMovie.originalTitle != activeMovie.title) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = activeMovie.originalTitle,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .background(CinemaCrimson, shape = RoundedCornerShape(5.dp))
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (activeMovie.isArabic) "عربي" else "مترجم",
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                if (activeMovie.releaseDate.isNotBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .background(MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(5.dp))
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = activeMovie.releaseDate,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                activeMovie.runtimeMinutes?.let { mins ->
                                    if (mins > 0) {
                                        Text(
                                            text = "${mins} د",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 11.sp
                                        )
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Star, contentDescription = "Rating", tint = CinemaGold, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = activeMovie.rating.toString().take(3),
                                        color = MaterialTheme.colorScheme.onBackground,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Genres Pills
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(activeMovie.genres) { genre ->
                            Box(
                                modifier = Modifier
                                    .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outline), shape = RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Text(genre, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Action Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = {
                                triggerSmartAd()
                                viewModel.startPlaying()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CinemaCrimson),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("play_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Play", tint = Color.White)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (activeMovie.isTvShow) "شاهد الحلقة $currentEpisode" else "شاهد الآن مجاناً",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Black,
                                color = Color.White
                            )
                        }

                        IconButton(
                            onClick = { viewModel.toggleWatchlist(activeMovie) },
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp))
                                .size(50.dp)
                                .testTag("favorite_button")
                        ) {
                            Icon(
                                imageVector = if (isBookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                contentDescription = "المفضلة",
                                tint = if (isBookmarked) CinemaCrimson else MaterialTheme.colorScheme.onSurface
                            )
                        }

                        IconButton(
                            onClick = {
                                val shareText = buildString {
                                    append("شاهد \"${activeMovie.title}\" على تطبيق Cinema Stream\n")
                                    append("التقييم: ★ ${activeMovie.rating.toString().take(3)}")
                                    if (activeMovie.releaseDate.isNotBlank()) {
                                        append(" • ${activeMovie.releaseDate}")
                                    }
                                    if (activeMovie.overview.isNotBlank()) {
                                        append("\n\n${activeMovie.overview.take(180)}")
                                    }
                                }
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                    type = "text/plain"
                                }
                                val chooser = Intent.createChooser(sendIntent, "مشاركة العمل").apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(chooser)
                            },
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp))
                                .size(50.dp)
                                .testTag("share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "مشاركة",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    if (trailerVideo != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { viewModel.startPlayingTrailer() },
                            border = BorderStroke(1.dp, CinemaCrimson.copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = CinemaCrimson),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .testTag("trailer_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.OndemandVideo,
                                contentDescription = null,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "مشاهدة الإعلان التشويقي الرسمي (Trailer)",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Overview
                    Text("قصة العمل", color = MaterialTheme.colorScheme.onBackground, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = activeMovie.overview,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                        textAlign = if (activeMovie.isArabic) TextAlign.Right else TextAlign.Start,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Cast Rail
                    if (castMembers.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(20.dp))
                        Text(
                            text = "طاقم التمثيل",
                            color = MaterialTheme.colorScheme.onBackground,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(castMembers, key = { it.id }) { member ->
                                CastMemberCard(member = member)
                            }
                        }
                    }

                    // Adsterra Banner Integration (collapses to 0.dp if unavailable)
                    val adKey = viewModel.getAdsterraBannerKey()
                    val adDomain = viewModel.getAdsterraBannerDomain()
                    if (adKey.isNotBlank() && adKey != "YOUR_ADSTERRA_KEY_HERE") {
                        val adWidth = viewModel.getAdsterraBannerWidth()
                        val adHeight = viewModel.getAdsterraBannerHeight()

                        key(adKey, adDomain, adWidth, adHeight) {
                            AdsterraAdBanner(
                                adKey = adKey,
                                adDomain = adDomain,
                                width = adWidth,
                                height = adHeight,
                                topPaddingWhenVisible = 16.dp,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // 3. Compact Server Selector Chips
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "خوادم وسيرفرات البث",
                            color = MaterialTheme.colorScheme.onBackground,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )

                        if (activeMovie.isArabic || activeMovie.originalLanguage == "ar") {
                            if (isResolvingArabicStreams) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    CircularProgressIndicator(
                                        color = CinemaCrimson,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "بحث سحابي...",
                                        color = CinemaCrimson,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            } else {
                                TextButton(
                                    onClick = { viewModel.retryArabicStreamResolution() },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = "إعادة البحث عن سيرفرات عربية",
                                        tint = CinemaCrimson,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "تحديث السيرفرات",
                                        color = CinemaCrimson,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    arabicResolutionNote?.let { note ->
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = note,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(activeServers, key = { "${it.name}_${it.resolvedUrl ?: it.baseUrl}" }) { server ->
                            val isSelected = server == selectedServer
                            Surface(
                                onClick = {
                                    triggerSmartAd()
                                    viewModel.selectServer(server)
                                },
                                color = if (isSelected) CinemaCrimson.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainer,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(
                                    1.dp,
                                    when {
                                        isSelected -> CinemaCrimson
                                        server.isArabicSource -> CinemaGold.copy(alpha = 0.65f)
                                        else -> MaterialTheme.colorScheme.outline
                                    }
                                )
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (server.isArabicSource) Icons.Default.CloudDone else Icons.Default.Dns,
                                        contentDescription = null,
                                        tint = when {
                                            isSelected -> CinemaCrimson
                                            server.isArabicSource -> CinemaGold
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = server.name,
                                            color = if (isSelected) CinemaCrimson else MaterialTheme.colorScheme.onSurface,
                                            fontSize = 12.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        )
                                        server.resolvedSubtitle?.let { sub ->
                                            Text(
                                                text = sub,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontSize = 10.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.widthIn(max = 180.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 4. Seasons & Rich Episode Cards
                    if (activeMovie.isTvShow) {
                        Spacer(modifier = Modifier.height(24.dp))
                        Text("مواسم وحلقات العمل", color = MaterialTheme.colorScheme.onBackground, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(10.dp))

                        if (tvSeasonsCount > 1) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items((1..tvSeasonsCount).toList()) { s ->
                                    val isSelectedSeason = s == currentSeason
                                    Surface(
                                        onClick = { viewModel.setSeason(s) },
                                        color = if (isSelectedSeason) CinemaCrimson else MaterialTheme.colorScheme.surfaceVariant,
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            text = "الموسم $s",
                                            color = if (isSelectedSeason) Color.White else MaterialTheme.colorScheme.onSurface,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                        }

                        if (isEpisodesLoading) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = CinemaCrimson, modifier = Modifier.size(28.dp))
                            }
                        } else {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                seasonEpisodes.forEach { ep ->
                                    EpisodeRowCard(
                                        episode = ep,
                                        isSelected = ep.episodeNumber == currentEpisode,
                                        fallbackPoster = activeMovie.posterPath,
                                        onClick = {
                                            triggerSmartAd()
                                            viewModel.setEpisode(ep.episodeNumber)
                                            viewModel.startPlaying()
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // 5. Similar Movies / Series Rail
                    if (similarMovies.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(26.dp))
                        Text(
                            text = "أعمال مشابهة قد تعجبك",
                            color = MaterialTheme.colorScheme.onBackground,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(similarMovies, key = { it.id }) { similar ->
                                PosterMovieCard(
                                    movie = similar,
                                    onClick = {
                                        viewModel.selectMovie(similar)
                                        scope.launch { scrollState.animateScrollTo(0) }
                                    },
                                    modifier = Modifier.width(120.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(36.dp))
                }
            }
        }
    }
}

@Composable
private fun EpisodeRowCard(
    episode: EpisodeItem,
    isSelected: Boolean,
    fallbackPoster: String,
    onClick: () -> Unit
) {
    val thumbUrl = if (episode.stillPath.startsWith("/")) {
        "https://image.tmdb.org/t/p/w300${episode.stillPath}"
    } else {
        resolveTmdbPosterUrl(fallbackPoster, "w185")
    }

    Surface(
        onClick = onClick,
        color = if (isSelected) CinemaCrimson.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(12.dp),
        border = if (isSelected) BorderStroke(1.dp, CinemaCrimson) else null,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(116.dp)
                    .height(68.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                AsyncImage(
                    model = thumbUrl,
                    contentDescription = episode.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.35f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayCircleFilled,
                        contentDescription = null,
                        tint = if (isSelected) CinemaCrimson else Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${episode.episodeNumber}. ${episode.name}",
                        color = if (isSelected) CinemaCrimson else MaterialTheme.colorScheme.onBackground,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    episode.runtime?.let { mins ->
                        if (mins > 0) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${mins}د",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = episode.overview,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 15.sp
                )
            }
        }
    }
}

@Composable
private fun CastMemberCard(member: CastMember) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(82.dp)
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (member.profilePath.startsWith("/")) {
                AsyncImage(
                    model = "https://image.tmdb.org/t/p/w185${member.profilePath}",
                    contentDescription = member.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = member.name,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = member.name,
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = member.character,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}
