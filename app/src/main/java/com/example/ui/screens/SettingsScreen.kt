package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.ui.MovieViewModel
import com.example.ui.UpdateInfo
import com.example.ui.theme.CinemaCrimson

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: MovieViewModel,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDarkTheme by viewModel.isDarkTheme.collectAsState()
    val isNotificationsEnabled by viewModel.isNotificationsEnabled.collectAsState()
    val autoPlayNextEpisode by viewModel.autoPlayNextEpisode.collectAsState()
    val contentLanguage by viewModel.contentLanguage.collectAsState()
    val isCheckingForUpdates by viewModel.isCheckingForUpdates.collectAsState()
    val updateState by viewModel.updateState.collectAsState()
    val updateCheckMessage by viewModel.updateCheckMessage.collectAsState()
    val isDeveloperMode by viewModel.isDeveloperMode.collectAsState()
    val selectedServer by viewModel.selectedServer.collectAsState()

    var defaultServerIndex by remember { mutableIntStateOf(viewModel.getDefaultServerIndex()) }
    var showServerMenu by remember { mutableStateOf(false) }

    val overrideTmdbBaseUrl by viewModel.overrideTmdbBaseUrl.collectAsState()
    val overrideTmdbKey by viewModel.overrideTmdbApiKey.collectAsState()
    val overrideBannerKey by viewModel.overrideAdsterraBannerKey.collectAsState()
    val overrideBannerDomain by viewModel.overrideAdsterraBannerDomain.collectAsState()
    val overrideSmartLink by viewModel.overrideAdsterraSmartLink.collectAsState()
    val overrideBannerWidth by viewModel.overrideAdsterraBannerWidth.collectAsState()
    val overrideBannerHeight by viewModel.overrideAdsterraBannerHeight.collectAsState()
    val overrideUpdateUrl by viewModel.overrideUpdateManifestUrl.collectAsState()

    var inputTmdbBaseUrl by remember(overrideTmdbBaseUrl) { mutableStateOf(overrideTmdbBaseUrl) }
    var inputTmdbKey by remember(overrideTmdbKey) { mutableStateOf(overrideTmdbKey) }
    var inputBannerKey by remember(overrideBannerKey) { mutableStateOf(overrideBannerKey) }
    var inputBannerDomain by remember(overrideBannerDomain) { mutableStateOf(overrideBannerDomain) }
    var inputSmartLink by remember(overrideSmartLink) { mutableStateOf(overrideSmartLink) }
    var inputBannerWidth by remember(overrideBannerWidth) { mutableStateOf(overrideBannerWidth) }
    var inputBannerHeight by remember(overrideBannerHeight) { mutableStateOf(overrideBannerHeight) }
    var inputUpdateUrl by remember(overrideUpdateUrl) { mutableStateOf(overrideUpdateUrl) }

    val isProxyConfigured = !inputTmdbBaseUrl.contains("api.themoviedb.org", ignoreCase = true) &&
            (inputTmdbBaseUrl.isNotBlank() || viewModel.isTmdbProxyActive())

    val isTmdbActive = isProxyConfigured || inputTmdbKey.isNotBlank() || (BuildConfig.TMDB_API_KEY.isNotBlank() &&
            !BuildConfig.TMDB_API_KEY.contains("YOUR_TMDB_API_KEY") &&
            !BuildConfig.TMDB_API_KEY.contains("TMDB"))

    val isBannerKeyActive = inputBannerKey.isNotBlank() || (BuildConfig.ADSTERRA_BANNER_KEY.isNotBlank() &&
            !BuildConfig.ADSTERRA_BANNER_KEY.contains("YOUR_ADSTERRA_KEY_HERE"))

    val isBannerDomainActive = inputBannerDomain.isNotBlank() || (BuildConfig.ADSTERRA_BANNER_DOMAIN.isNotBlank() &&
            !BuildConfig.ADSTERRA_BANNER_DOMAIN.contains("embargotechniquebattle.com") &&
            !BuildConfig.ADSTERRA_BANNER_DOMAIN.contains("YOUR_ADSTERRA_KEY_HERE"))

    val isSmartLinkActive = inputSmartLink.isNotBlank() || (BuildConfig.ADSTERRA_SMART_LINK.isNotBlank() &&
            !BuildConfig.ADSTERRA_SMART_LINK.contains("YOUR_ADSTERRA_SMART_LINK_HERE"))

    var cacheSize by remember { mutableStateOf("جاري الحساب...") }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var versionTapCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        cacheSize = viewModel.getCacheSize()
        defaultServerIndex = viewModel.getDefaultServerIndex()
    }

    LaunchedEffect(updateCheckMessage) {
        val msg = updateCheckMessage
        if (!msg.isNullOrBlank()) {
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            viewModel.clearUpdateCheckMessage()
        }
    }

    Scaffold(
        topBar = {
            if (onBack != null) {
                TopAppBar(
                    title = {
                        Text(
                            text = "الإعدادات",
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("settings_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "رجوع",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .then(if (onBack == null) Modifier.statusBarsPadding() else Modifier)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (onBack == null) {
                Text(
                    text = "الإعدادات",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }

            // Section: Appearance
            SettingsSectionHeader(title = "المظهر والتصميم")

            SettingsToggleCard(
                title = "الوضع الداكن (Dark Mode)",
                subtitle = "تبديل مظهر التطبيق بين الوضع السينمائي الداكن والوضع الفاتح",
                icon = if (isDarkTheme) Icons.Default.DarkMode else Icons.Default.LightMode,
                checked = isDarkTheme,
                onCheckedChange = { viewModel.setDarkTheme(it) },
                testTag = "dark_mode_switch"
            )

            // Section: Streaming Preferences
            SettingsSectionHeader(title = "تفضيلات البث والمشغل")

            SettingsToggleCard(
                title = "التشغيل التلقائي للحلقة التالية",
                subtitle = "تفعيل زر الانتقال السريع للحلقة التالية داخل مشغل المسلسلات",
                icon = Icons.Default.SkipNext,
                checked = autoPlayNextEpisode,
                onCheckedChange = { viewModel.setAutoPlayNextEpisode(it) },
                testTag = "auto_play_next_switch"
            )

            // Default Server Selector
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                ),
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showServerMenu = true }
                        .padding(16.dp)
                        .testTag("default_server_selector"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box {
                        AssistChip(
                            onClick = { showServerMenu = true },
                            label = {
                                Text(
                                    text = viewModel.streamingServers.getOrNull(defaultServerIndex)?.name
                                        ?: selectedServer.name,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Default.ArrowDropDown,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = CinemaCrimson.copy(alpha = 0.14f),
                                labelColor = CinemaCrimson,
                                trailingIconContentColor = CinemaCrimson
                            ),
                            border = BorderStroke(1.dp, CinemaCrimson.copy(alpha = 0.35f))
                        )

                        DropdownMenu(
                            expanded = showServerMenu,
                            onDismissRequest = { showServerMenu = false }
                        ) {
                            viewModel.streamingServers.forEachIndexed { index, server ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = server.name,
                                            fontWeight = if (index == defaultServerIndex) FontWeight.Bold else FontWeight.Normal,
                                            color = if (index == defaultServerIndex) CinemaCrimson else MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    leadingIcon = {
                                        if (index == defaultServerIndex) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = null,
                                                tint = CinemaCrimson
                                            )
                                        }
                                    },
                                    onClick = {
                                        defaultServerIndex = index
                                        viewModel.setDefaultServerIndex(index)
                                        showServerMenu = false
                                        Toast.makeText(
                                            context,
                                            "تم تعيين ${server.name} كسيرفر افتراضي",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 10.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Column(
                            horizontalAlignment = Alignment.End,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp)
                        ) {
                            Text(
                                text = "سيرفر البث الافتراضي",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Right
                            )
                            Text(
                                text = "اختر خادم المشاهدة المفضل عند بدء تشغيل أي عمل",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Right,
                                lineHeight = 15.sp
                            )
                        }

                        SettingsIconBadge(icon = Icons.Default.Dns)
                    }
                }
            }

            // Content Language Selector (TMDB Arabic vs English metadata)
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                ),
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .testTag("content_language_selector"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = contentLanguage == "ar",
                            onClick = { viewModel.setContentLanguage("ar") },
                            label = { Text("العربية", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CinemaCrimson,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.testTag("lang_ar_chip")
                        )
                        FilterChip(
                            selected = contentLanguage == "en",
                            onClick = { viewModel.setContentLanguage("en") },
                            label = { Text("English", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CinemaCrimson,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.testTag("lang_en_chip")
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 10.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Column(
                            horizontalAlignment = Alignment.End,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp)
                        ) {
                            Text(
                                text = "لغة تفاصيل المحتوى",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Right
                            )
                            Text(
                                text = "لغة العناوين وقصص الأفلام والحلقات",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Right,
                                lineHeight = 15.sp
                            )
                        }

                        SettingsIconBadge(icon = Icons.Default.Translate)
                    }
                }
            }

            // Section: System & Notifications
            SettingsSectionHeader(title = "النظام والتنبيهات")

            SettingsToggleCard(
                title = "تفعيل الإشعارات",
                subtitle = "استقبال تنبيهات بآخر الأفلام والحلقات المضافة حديثاً",
                icon = Icons.Default.NotificationsActive,
                checked = isNotificationsEnabled,
                onCheckedChange = { viewModel.setNotificationsEnabled(it) },
                testTag = "notifications_switch"
            )

            // Section: Storage
            SettingsSectionHeader(title = "التخزين والأداء")

            SettingsActionCard(
                title = "مسح التخزين المؤقت (Clear Cache)",
                subtitle = "حجم الملفات المؤقتة الحالي: $cacheSize",
                icon = Icons.Default.DeleteSweep,
                actionLabel = "مسح الآن",
                onClick = {
                    val cleared = viewModel.clearCache()
                    if (cleared) {
                        cacheSize = viewModel.getCacheSize()
                        Toast.makeText(context, "تم مسح التخزين المؤقت بنجاح!", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "فشل مسح التخزين المؤقت.", Toast.LENGTH_SHORT).show()
                    }
                },
                testTag = "clear_cache_button"
            )

            // Section: Support & Info
            SettingsSectionHeader(title = "عن التطبيق والدعم")

            SettingsClickableRow(
                title = "تقييم التطبيق على المتجر",
                subtitle = "ادعمنا بتقييم خمس نجوم للمساعدة في تطوير التطبيق",
                icon = Icons.Default.Star,
                onClick = {
                    try {
                        val playStoreIntent = Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse("market://details?id=${context.packageName}")
                        ).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(playStoreIntent)
                    } catch (e: Exception) {
                        val webIntent = Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse("https://play.google.com/store/apps/details?id=${context.packageName}")
                        ).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(webIntent)
                    }
                },
                testTag = "rate_app_button"
            )

            SettingsClickableRow(
                title = "الانضمام لقناة تليجرام",
                subtitle = "تابع آخر التحديثات والأخبار وتواصل مع الدعم الفني",
                icon = Icons.AutoMirrored.Filled.Send,
                onClick = {
                    val telegramUrl = "https://t.me/CinemaStreamOfficial"
                    try {
                        val intent = Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse(telegramUrl)
                        ).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                    } catch (e: Exception) {
                        Toast.makeText(context, "تعذر فتح الرابط، يرجى التحقق من توفر تليجرام.", Toast.LENGTH_SHORT).show()
                    }
                },
                testTag = "telegram_button"
            )

            SettingsClickableRow(
                title = if (isCheckingForUpdates) "جاري التحقق من التحديثات..." else "التحقق من وجود تحديثات",
                subtitle = "تأكد من استخدامك لأحدث إصدار للحصول على أفضل استقرار",
                icon = Icons.Default.SystemUpdate,
                onClick = {
                    if (!isCheckingForUpdates) {
                        viewModel.checkForUpdates(manual = true)
                    }
                },
                testTag = "check_updates_button"
            )

            SettingsClickableRow(
                title = "سياسة الخصوصية",
                subtitle = "عرض وثيقة سياسة الخصوصية الخاصة بالتطبيق والأمان والامتثال",
                icon = Icons.Default.PrivacyTip,
                onClick = {
                    showPrivacyDialog = true
                },
                testTag = "privacy_policy_button"
            )

            // Security & Anti-Tamper Shield Status Card
            val securityReport = remember { viewModel.getSecurityReport() }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("security_shield_card"),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                ),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, CinemaCrimson.copy(alpha = 0.25f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "درع الحماية وتشفير التطبيق",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = CinemaCrimson,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Text(
                        text = buildString {
                            append(if (securityReport.isKeystoreVaultActive) "• تشفير المفاتيح (AES-256 Keystore): مفعّل\n" else "• تشفير المفاتيح (AES-256): مهيّأ\n")
                            append("• تشفير الاتصال (HTTPS ومنع التنصت): مفعّل\n")
                            append(if (securityReport.isReleaseHardened) "• تعمية الأكواد (R8 Full Mode) ومنع التفكيك: مفعّل\n" else "• تعمية الأكواد (R8 Full Mode): مفعّلة في نسخة Release\n")
                            append("• بصمة التوقيع: ${securityReport.signingFingerprintShort}")
                        },
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Right,
                        lineHeight = 17.sp
                    )
                }
            }

            // Hidden Developer Mode Section (Unlocked via 5 taps on version footer)
            AnimatedVisibility(
                visible = isDeveloperMode,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.testTag("developer_mode_section")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        OutlinedButton(
                            onClick = {
                                viewModel.lockDeveloperMode()
                                Toast.makeText(context, "تم قفل وضع المطور", Toast.LENGTH_SHORT).show()
                            },
                            border = BorderStroke(1.dp, CinemaCrimson.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = CinemaCrimson),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier
                                .heightIn(min = 36.dp)
                                .testTag("lock_developer_mode_button")
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("قفل وضع المطور", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        Text(
                            text = "وضع المطور: مفاتيح الخدمات والإعلانات",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = CinemaCrimson
                        )
                    }

                    // Help & Info Card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = CinemaCrimson.copy(alpha = 0.08f)
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.End
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.End,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "كيف تعمل لوحة المفاتيح؟",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = CinemaCrimson,
                                    textAlign = TextAlign.Right
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = null,
                                    tint = CinemaCrimson,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "هنا يمكنك وضع مفاتيح الخدمات والإعلانات الخاصة بك واختبارها فوراً في التطبيق. للحفاظ على هذه الإعدادات بشكل دائم دون فقدانها عند تحديث التطبيق، ننصح بوضعها في لوحة الأسرار (Secrets) الخاصة بمشروعك بالأسماء المكتوبة أسفل كل حقل.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Right,
                                lineHeight = 16.sp
                            )
                        }
                    }

                    // 1. TMDB Custom Base URL (Worker Proxy)
                    SettingsKeyInputCard(
                        title = "رابط خادم TMDB المخصص (TMDB_BASE_URL)",
                        subtitle = "الرابط الافتراضي متصل بخادمك الخاص لجلب جميع الأقسام والصفحات مباشرة.",
                        placeholder = viewModel.getEffectiveTmdbBaseUrl(),
                        value = inputTmdbBaseUrl,
                        onValueChange = { inputTmdbBaseUrl = it },
                        icon = Icons.Default.CloudDone,
                        statusActive = isProxyConfigured,
                        statusText = if (isProxyConfigured) "متصل بالخادم" else "افتراضي"
                    )

                    // 1b. TMDB Key
                    SettingsKeyInputCard(
                        title = "مفتاح TMDB الإضافي (TMDB_API_KEY)",
                        subtitle = "اختياري عند استخدام رابط الـ Worker الخاص بك؛ مطلوب فقط عند الاتصال المباشر بـ TMDB.",
                        placeholder = "أدخل مفتاح API (اختياري)",
                        value = inputTmdbKey,
                        onValueChange = { inputTmdbKey = it },
                        icon = Icons.Default.Key,
                        statusActive = isTmdbActive,
                        statusText = if (isProxyConfigured && inputTmdbKey.isBlank()) "يعمل عبر Proxy" else if (isTmdbActive) "نشط ومفعّل" else "غير مفعّل"
                    )

                    // 2. Adsterra Banner Key
                    SettingsKeyInputCard(
                        title = "مفتاح إعلان Adsterra (ADSTERRA_BANNER_KEY)",
                        subtitle = "المعرف المكون من 32 رمزاً للبانر الإعلاني الخاص بك من حساب Adsterra.",
                        placeholder = "أدخل مفتاح البانر (مثال: 24c50089c680...)",
                        value = inputBannerKey,
                        onValueChange = { inputBannerKey = it },
                        icon = Icons.Default.Campaign,
                        statusActive = isBannerKeyActive,
                        statusText = if (isBannerKeyActive) "نشط ومفعّل" else "غير مفعّل"
                    )

                    // 3. Adsterra Banner Domain
                    SettingsKeyInputCard(
                        title = "نطاق إعلان Adsterra (ADSTERRA_BANNER_DOMAIN)",
                        subtitle = "النطاق الخاص بسكريبت البانر الإعلاني من Adsterra.",
                        placeholder = "أدخل النطاق (مثال: embargotechniquebattle.com)",
                        value = inputBannerDomain,
                        onValueChange = { inputBannerDomain = it },
                        icon = Icons.Default.Language,
                        statusActive = isBannerDomainActive,
                        statusText = if (isBannerDomainActive) "نشط ومفعّل" else "غير مفعّل"
                    )

                    // 4. Adsterra Smart Link
                    SettingsKeyInputCard(
                        title = "الرابط الذكي (ADSTERRA_SMART_LINK)",
                        subtitle = "الرابط الذكي الذي يفتح عند نقر زر التشغيل أو تبديل السيرفرات لزيادة الأرباح.",
                        placeholder = "أدخل رابط Smart Link",
                        value = inputSmartLink,
                        onValueChange = { inputSmartLink = it },
                        icon = Icons.Default.Link,
                        statusActive = isSmartLinkActive,
                        statusText = if (isSmartLinkActive) "نشط ومفعّل" else "غير مفعّل"
                    )

                    // Dynamic size options for Banner ad
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                text = "مقاسات إعلان البانر (بالبكسل)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Right,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                OutlinedTextField(
                                    value = inputBannerHeight,
                                    onValueChange = { inputBannerHeight = it },
                                    label = { Text("الارتفاع", fontSize = 11.sp) },
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = CinemaCrimson,
                                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = inputBannerWidth,
                                    onValueChange = { inputBannerWidth = it },
                                    label = { Text("العرض", fontSize = 11.sp) },
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = CinemaCrimson,
                                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // 5. Remote Update JSON URL
                    SettingsKeyInputCard(
                        title = "رابط ملف التحديثات (UPDATE_JSON_URL)",
                        subtitle = "رابط JSON خارجي للتحقق التلقائي من توفر إصدار جديد للتطبيق.",
                        placeholder = "https://example.com/update.json",
                        value = inputUpdateUrl,
                        onValueChange = { inputUpdateUrl = it },
                        icon = Icons.Default.SystemUpdateAlt,
                        statusActive = inputUpdateUrl.startsWith("http"),
                        statusText = if (inputUpdateUrl.startsWith("http")) "مضبوط" else "افتراضي"
                    )

                    // Save & Clear actions row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = {
                                viewModel.saveKeysOverrides(
                                    tmdbKey = inputTmdbKey,
                                    bannerKey = inputBannerKey,
                                    bannerDomain = inputBannerDomain,
                                    smartLink = inputSmartLink,
                                    bannerWidth = inputBannerWidth,
                                    bannerHeight = inputBannerHeight,
                                    tmdbBaseUrl = inputTmdbBaseUrl
                                )
                                viewModel.saveUpdateManifestUrl(inputUpdateUrl)
                                Toast.makeText(
                                    context,
                                    "تم حفظ وتفعيل مفاتيحك الإعلانية والخدمية بنجاح!",
                                    Toast.LENGTH_LONG
                                ).show()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CinemaCrimson,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1.5f)
                                .height(48.dp)
                                .testTag("save_keys_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text("حفظ التعديلات", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                viewModel.clearKeysOverrides()
                                viewModel.saveUpdateManifestUrl("")
                                Toast.makeText(
                                    context,
                                    "تم استعادة الإعدادات الافتراضية بنجاح!",
                                    Toast.LENGTH_LONG
                                ).show()
                            },
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("clear_keys_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text("افتراضي", fontSize = 13.sp)
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            // App Brand & Version info footer (Tap 5 times to unlock Developer Mode)
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                                CinemaCrimson.copy(alpha = 0.08f)
                            )
                        )
                    )
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(18.dp)
                    )
                    .clickable {
                        if (!isDeveloperMode) {
                            versionTapCount += 1
                            if (versionTapCount >= 5) {
                                versionTapCount = 0
                                viewModel.unlockDeveloperMode()
                                Toast.makeText(
                                    context,
                                    "تم تفعيل وضع المطور بنجاح!",
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else if (versionTapCount >= 2) {
                                val remaining = 5 - versionTapCount
                                Toast.makeText(
                                    context,
                                    "باقي $remaining نقرات لتفعيل وضع المطور",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                    .padding(horizontal = 20.dp, vertical = 20.dp)
                    .testTag("version_footer"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.cinema_stream_logo_1784238499040),
                        contentDescription = stringResource(id = R.string.app_name),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(64.dp)
                            .shadow(elevation = 8.dp, shape = RoundedCornerShape(16.dp))
                            .clip(RoundedCornerShape(16.dp))
                            .border(
                                width = 1.5.dp,
                                color = CinemaCrimson.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(16.dp)
                            )
                            .testTag("app_brand_logo")
                    )

                    Text(
                        text = stringResource(id = R.string.app_name),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onBackground,
                        letterSpacing = 0.5.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("app_brand_name")
                    )

                    Surface(
                        color = CinemaCrimson.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, CinemaCrimson.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = "v2.0.0",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = CinemaCrimson,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }

                    Text(
                        text = buildString {
                            append("جميع الحقوق محفوظة © 2026")
                            if (isDeveloperMode) append("\nوضع المطور مفعّل")
                        },
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        lineHeight = 18.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showPrivacyDialog) {
        PrivacyPolicyDialog(onDismiss = { showPrivacyDialog = false })
    }

    updateState?.let { updateInfo ->
        AppUpdateDialog(
            updateInfo = updateInfo,
            onDismiss = { viewModel.dismissUpdate() },
            onUpdateClick = { url ->
                try {
                    val intent = Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse(url)
                    ).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                } catch (e: Exception) {
                    Toast.makeText(context, "تعذر فتح الرابط للتحديث.", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }
}

@Composable
private fun SettingsIconBadge(icon: ImageVector) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .background(CinemaCrimson.copy(alpha = 0.14f), shape = RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = CinemaCrimson,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        color = CinemaCrimson,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 2.dp),
        textAlign = TextAlign.Right
    )
}

@Composable
fun SettingsToggleCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        ),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = CinemaCrimson,
                    uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                modifier = Modifier.testTag(testTag)
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.End
            ) {
                Column(
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                ) {
                    Text(
                        text = title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Right
                    )
                    Text(
                        text = subtitle,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Right,
                        lineHeight = 15.sp
                    )
                }

                SettingsIconBadge(icon = icon)
            }
        }
    }
}

@Composable
fun SettingsActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    actionLabel: String,
    onClick: () -> Unit,
    testTag: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        ),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Button(
                onClick = onClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CinemaCrimson,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .testTag(testTag)
            ) {
                Text(text = actionLabel, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.End
            ) {
                Column(
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                ) {
                    Text(
                        text = title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Right
                    )
                    Text(
                        text = subtitle,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Right,
                        lineHeight = 15.sp
                    )
                }

                SettingsIconBadge(icon = icon)
            }
        }
    }
}

@Composable
fun SettingsClickableRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .testTag(testTag),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        ),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.End
            ) {
                Column(
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                ) {
                    Text(
                        text = title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Right
                    )
                    Text(
                        text = subtitle,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Right,
                        lineHeight = 15.sp
                    )
                }

                SettingsIconBadge(icon = icon)
            }
        }
    }
}

@Composable
fun PrivacyPolicyDialog(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = CinemaCrimson)
            ) {
                Text("موافق ومتابعة", fontWeight = FontWeight.Bold)
            }
        },
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "سياسة الخصوصية لـ Cinema Stream",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Right,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Default.PrivacyTip,
                    contentDescription = null,
                    tint = CinemaCrimson,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 350.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = "نحن في Cinema Stream نلتزم بحماية خصوصية مستخدمينا وضمان تجربة آمنة تماماً. يوضح هذا المستند البنود القانونية لخصوصية البيانات:",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Right,
                    lineHeight = 18.sp
                )
                Spacer(modifier = Modifier.height(12.dp))

                PrivacyClause(
                    title = "١. البيانات الشخصية وجمع المعلومات",
                    body = "تطبيق Cinema Stream لا يقوم بجمع أو تخزين أي بيانات شخصية مباشرة من المستخدمين. لا نطلب تسجيل حساب، ولا نصل إلى بياناتك الشخصية الحساسة."
                )
                PrivacyClause(
                    title = "٢. التخزين المحلي وسجل المتابعة",
                    body = "يتم حفظ قائمتك المفضلة (Watchlist) وسجل متابعتك ومشاهدتك محلياً بالكامل على جهازك الشخصي باستخدام تقنيات قواعد البيانات المحلية الآمنة (Room Database). لا نقوم بمشاركة هذه البيانات خارج جهازك أبداً."
                )
                PrivacyClause(
                    title = "٣. الروابط الخارجية وتليجرام",
                    body = "قد يتضمن التطبيق روابط خارجية إلى قنوات تليجرام أو مواقع الدعم الفني. تليجرام وأي أطراف خارجية لديهم سياسات خصوصية مستقلة تماماً لا نملك أي سيطرة عليها ولا نتحمل مسؤولية محتواها."
                )
                PrivacyClause(
                    title = "٤. أمان الاتصال والشبكة",
                    body = "يستخدم التطبيق بروتوكولات شبكة آمنة ومشفرة (HTTPS) بالكامل للتواصل مع الواجهات الخارجية (API) وجلب معلومات الأفلام لضمان حماية حركة المرور الخاصة بك ومنع أي تجسس."
                )
                PrivacyClause(
                    title = "٥. التعديلات والتحديثات",
                    body = "قد نقوم بتحديث سياسة الخصوصية هذه من وقت لآخر لمواكبة التغيرات التقنية أو التنظيمية. استمرارك في استخدام التطبيق يعتبر موافقة ضمنية على الشروط المحدثة."
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.testTag("privacy_dialog")
    )
}

@Composable
private fun PrivacyClause(title: String, body: String) {
    Text(
        text = title,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Right,
        modifier = Modifier.fillMaxWidth()
    )
    Text(
        text = body,
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Right,
        lineHeight = 17.sp,
        modifier = Modifier.fillMaxWidth()
    )
    Spacer(modifier = Modifier.height(8.dp))
}

@Composable
fun AppUpdateDialog(
    updateInfo: UpdateInfo,
    onDismiss: () -> Unit,
    onUpdateClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Button(
                onClick = { onUpdateClick(updateInfo.updateUrl) },
                colors = ButtonDefaults.buttonColors(containerColor = CinemaCrimson, contentColor = Color.White),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("تحديث الآن", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            if (!updateInfo.isForceUpdate) {
                TextButton(
                    onClick = onDismiss,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant)
                ) {
                    Text("لاحقاً")
                }
            }
        },
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "تحديث جديد متوفر! (v${updateInfo.latestVersion})",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Right,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Default.SystemUpdate,
                    contentDescription = null,
                    tint = CinemaCrimson,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = "يتوفر إصدار جديد من Cinema Stream برقم v${updateInfo.latestVersion}. يرجى التحديث فوراً للحصول على الميزات والإصلاحات الجديدة التالية:",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Right,
                    lineHeight = 18.sp
                )
                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "سجل التغييرات والتحديثات:",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Right,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = updateInfo.releaseNotes,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Right,
                    lineHeight = 18.sp,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.testTag("update_dialog")
    )
}

@Composable
fun SettingsKeyInputCard(
    title: String,
    subtitle: String,
    placeholder: String,
    value: String,
    onValueChange: (String) -> Unit,
    icon: ImageVector,
    statusActive: Boolean,
    statusText: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        ),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.End
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Status Badge
                Box(
                    modifier = Modifier
                        .background(
                            if (statusActive) Color(0xFF2E7D32).copy(alpha = 0.16f)
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = statusText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (statusActive) Color(0xFF4CAF50) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.weight(1f).padding(start = 8.dp)
                ) {
                    Text(
                        text = title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Right,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(CinemaCrimson.copy(alpha = 0.14f), shape = RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = CinemaCrimson,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Right,
                lineHeight = 15.sp,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                placeholder = {
                    Text(
                        text = placeholder,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Right,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                singleLine = true,
                textStyle = TextStyle(
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Left
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CinemaCrimson,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
