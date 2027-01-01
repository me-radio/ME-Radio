package org.onedroid.radiowave.presentation.news

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import kotlinx.coroutines.delay
import coil3.compose.AsyncImage
import org.onedroid.radiowave.presentation.settings.SettingViewModel
import org.onedroid.radiowave.app.theme.FocusHaloIndication
import org.onedroid.radiowave.presentation.settings.components.SpeechEngineDialog
import org.onedroid.radiowave.data.news.RadioMatchItem
import org.onedroid.radiowave.data.news.RadioNewsItem

private val NewsNavy = Color(0xFF071426)
private val NewsPanel = Color(0xFF10243A)
private val NewsPanelAlt = Color(0xFF162D43)
private val NewsGold = Color(0xFFC5A059)
private val NewsMuted = Color(0xFF9AAABD)
private val NewsWhite = Color(0xFFF3F6F8)

private enum class NewsTab { NEWS, MATCHES }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewsMatchesScreen(
    rootNavController: NavController,
    initialTab: String = "news",
    viewModel: NewsMatchesViewModel,
    settingViewModel: SettingViewModel
) {
    var selectedTab by remember(initialTab) {
        mutableStateOf(if (initialTab == "matches") NewsTab.MATCHES else NewsTab.NEWS)
    }
    val uriHandler = LocalUriHandler.current

    if (settingViewModel.isSpeechEngineDialog) {
        SpeechEngineDialog(
            installed = settingViewModel.speechEngineInstalled,
            downloading = settingViewModel.isSpeechEngineDownloading,
            progress = settingViewModel.speechEngineProgress,
            error = settingViewModel.speechEngineError,
            warning = settingViewModel.speechEngineWarning,
            selectedVoice = settingViewModel.newsSpeechVoice,
            onInstall = settingViewModel::installSpeechEngine,
            onDelete = settingViewModel::deleteSpeechEngine,
            onVoiceChange = settingViewModel::changeNewsSpeechVoice,
            onDismiss = settingViewModel::speechEngineDialogToggle
        )
    }

    // Load only the selected feed. Keep the inactive tab idle so slow
    // sources never compete for bandwidth or parsing time.
    LaunchedEffect(selectedTab) {
        when (selectedTab) {
            NewsTab.NEWS -> viewModel.refreshNews()
            NewsTab.MATCHES -> viewModel.refreshMatches()
        }
        while (true) {
            when (selectedTab) {
                NewsTab.NEWS -> {
                    delay(120_000)
                    viewModel.refreshNews()
                }
                NewsTab.MATCHES -> {
                    delay(60_000)
                    viewModel.refreshMatches()
                }
            }
        }
    }

    Scaffold(
        containerColor = NewsNavy,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("ME RADIO", color = NewsGold, fontWeight = FontWeight.Black, fontSize = 17.sp)
                        Text("الأخبار والمباريات", color = NewsMuted, fontSize = 11.sp)
                    }
                },
                actions = {
                    val settingsInteraction = remember { MutableInteractionSource() }
                    val backInteraction = remember { MutableInteractionSource() }
                    IconButton(
                        onClick = { settingViewModel.speechEngineDialogToggle() },
                        modifier = Modifier.indication(settingsInteraction, FocusHaloIndication),
                        interactionSource = settingsInteraction
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = "إعدادات الصوت",
                            tint = NewsGold
                        )
                    }
                    Surface(
                        modifier = Modifier
                            .size(36.dp)
                            .clickable(
                                interactionSource = backInteraction,
                                indication = FocusHaloIndication
                            ) { rootNavController.navigateUp() },
                        shape = RoundedCornerShape(50),
                        color = NewsPanelAlt
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("×", color = NewsGold, fontSize = 25.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = NewsNavy)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TabButton("النشرة الإخبارية", selectedTab == NewsTab.NEWS, Modifier.weight(1f)) {
                    selectedTab = NewsTab.NEWS
                }
                TabButton("المباريات", selectedTab == NewsTab.MATCHES, Modifier.weight(1f)) {
                    selectedTab = NewsTab.MATCHES
                }
            }
            when (selectedTab) {
                NewsTab.NEWS -> NewsFeed(viewModel, onOpen = { url ->
                    if (url.isNotBlank()) runCatching { uriHandler.openUri(url) }
                })
                NewsTab.MATCHES -> MatchesFeed(viewModel, onOpen = { url ->
                    if (url.isNotBlank()) runCatching { uriHandler.openUri(url) }
                })
            }
        }
    }
}

@Composable
private fun TabButton(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier.clickable(
            interactionSource = interactionSource,
            indication = FocusHaloIndication,
            onClick = onClick
        ),
        color = if (selected) NewsGold else NewsPanel,
        shape = RoundedCornerShape(14.dp)
    ) {
        Text(
            label,
            modifier = Modifier.padding(vertical = 13.dp, horizontal = 10.dp),
            color = if (selected) NewsNavy else NewsWhite,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun NewsFeed(viewModel: NewsMatchesViewModel, onOpen: (String) -> Unit) {
    when {
        viewModel.isLoadingNews && viewModel.news.isEmpty() -> LoadingState()
        viewModel.newsError != null && viewModel.news.isEmpty() -> ErrorState(viewModel.newsError!!) {
            viewModel.refreshNews()
        }
        viewModel.news.isEmpty() -> EmptyState("لا توجد أخبار متاحة حاليًا")
        else -> LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (viewModel.newsError != null) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF5A2027)),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text(
                            viewModel.newsError!!,
                            modifier = Modifier.padding(13.dp),
                            color = Color.White,
                            fontSize = 13.sp
                        )
                    }
                }
            }
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = NewsPanelAlt),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        val previousInteraction = remember { MutableInteractionSource() }
                        val readInteraction = remember { MutableInteractionSource() }
                        val nextInteraction = remember { MutableInteractionSource() }
                        val stopInteraction = remember { MutableInteractionSource() }
                        Text("النشرة الصوتية", color = NewsGold, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(
                            viewModel.news.getOrNull(viewModel.selectedNewsIndex)?.title.orEmpty(),
                            color = NewsWhite,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Button(
                                onClick = viewModel::previousNews,
                                modifier = Modifier.indication(previousInteraction, FocusHaloIndication),
                                interactionSource = previousInteraction,
                                colors = ButtonDefaults.buttonColors(containerColor = NewsPanel, contentColor = NewsWhite)
                            ) { Text("السابق", fontSize = 11.sp) }
                            Button(
                                onClick = {
                                    when {
                                        !viewModel.isReading -> viewModel.startReading()
                                        viewModel.isSpeechPaused -> viewModel.resumeReading()
                                        else -> viewModel.pauseReading()
                                    }
                                },
                                modifier = Modifier.indication(readInteraction, FocusHaloIndication),
                                interactionSource = readInteraction,
                                colors = ButtonDefaults.buttonColors(containerColor = NewsGold, contentColor = NewsNavy)
                            ) {
                                Text(
                                    when {
                                        !viewModel.isReading -> "▶ قراءة"
                                        viewModel.isSpeechPaused -> "▶ استكمال"
                                        else -> "Ⅱ إيقاف مؤقت"
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Button(
                                onClick = viewModel::nextNews,
                                modifier = Modifier.indication(nextInteraction, FocusHaloIndication),
                                interactionSource = nextInteraction,
                                colors = ButtonDefaults.buttonColors(containerColor = NewsPanel, contentColor = NewsWhite)
                            ) { Text("التالي", fontSize = 11.sp) }
                            if (viewModel.isReading) {
                                Button(
                                    onClick = viewModel::stopReading,
                                    modifier = Modifier.indication(stopInteraction, FocusHaloIndication),
                                    interactionSource = stopInteraction,
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF5A2027), contentColor = Color.White)
                                ) { Text("إنهاء", fontSize = 11.sp) }
                            }
                        }
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("النشرة الإخبارية", color = NewsGold, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Spacer(Modifier.weight(1f))
                        Text("${viewModel.news.size} خبر", color = NewsMuted, fontSize = 12.sp)
                    }
                }
            }
            items(viewModel.news, key = { it.id }) { item ->
                NewsCard(item) { onOpen(item.url) }
            }
        }
    }
}

@Composable
private fun NewsCard(item: RadioNewsItem, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    Card(
        modifier = Modifier.fillMaxWidth().clickable(
            interactionSource = interactionSource,
            indication = FocusHaloIndication,
            enabled = item.url.isNotBlank(),
            onClick = onClick
        ),
        colors = CardDefaults.cardColors(containerColor = NewsPanel),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).background(NewsGold, RoundedCornerShape(50)))
                Spacer(Modifier.width(7.dp))
                Text(item.source, color = NewsGold, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                if (item.publishedAt.isNotBlank()) {
                    Text(item.publishedAt.take(16).replace("T", " "), color = NewsMuted, fontSize = 10.sp)
                }
            }
            if (item.imageUrl.startsWith("https://") || item.imageUrl.startsWith("http://")) {
                AsyncImage(
                    model = item.imageUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxWidth().height(150.dp),
                    contentScale = ContentScale.Crop
                )
            }
            Text(item.title, color = NewsWhite, fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 26.sp)
            if (item.summary.isNotBlank()) {
                Text(item.summary, color = NewsMuted, fontSize = 13.sp, lineHeight = 21.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            if (item.url.isNotBlank()) Text("اقرأ التفاصيل  ←", color = NewsGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun MatchesFeed(viewModel: NewsMatchesViewModel, onOpen: (String) -> Unit) {
    when {
        viewModel.isLoadingMatches && viewModel.matches.isEmpty() -> LoadingState()
        viewModel.matchesError != null && viewModel.matches.isEmpty() -> ErrorState(viewModel.matchesError!!) {
            viewModel.refreshMatches()
        }
        viewModel.matches.isEmpty() -> EmptyState("لا توجد مباريات ظاهرة في مركز يلاكورة حاليًا")
        else -> LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("مركز المباريات", color = NewsWhite, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Spacer(Modifier.weight(1f))
                    Text("${viewModel.matches.size} مباراة", color = NewsMuted, fontSize = 12.sp)
                }
            }
            viewModel.matches.groupBy { it.competition }.forEach { (competition, fixtures) ->
                item(key = "competition-$competition") {
                    CompetitionHeader(
                        name = competition,
                        imageUrl = fixtures.firstOrNull()?.competitionImageUrl.orEmpty()
                    )
                }
                items(fixtures, key = { it.id }) { match ->
                    MatchCard(match) { onOpen(match.url) }
                }
            }
        }
    }
}

@Composable
private fun CompetitionHeader(name: String, imageUrl: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (imageUrl.startsWith("https://") || imageUrl.startsWith("http://")) {
            AsyncImage(
                model = imageUrl,
                contentDescription = name,
                modifier = Modifier.size(42.dp),
                contentScale = ContentScale.Fit
            )
        } else {
            Surface(
                modifier = Modifier.size(42.dp),
                color = NewsPanelAlt,
                shape = RoundedCornerShape(12.dp)
            ) {
                Box(contentAlignment = Alignment.Center) { Text("🏆", fontSize = 21.sp) }
            }
        }
        Column {
            Text(name, color = NewsGold, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text("مباريات البطولة", color = NewsMuted, fontSize = 10.sp)
        }
    }
}

@Composable
private fun MatchCard(match: RadioMatchItem, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val live = match.status.contains("الشوط") || match.status.contains("مباشر") ||
        match.status.contains("إضافي") || match.status.contains("ترجيح")
    Card(
        modifier = Modifier.fillMaxWidth().clickable(
            interactionSource = interactionSource,
            indication = FocusHaloIndication,
            onClick = onClick
        ),
        colors = CardDefaults.cardColors(containerColor = NewsPanel),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                Surface(color = if (live) Color(0xFF5A2027) else NewsPanelAlt, shape = RoundedCornerShape(6.dp)) {
                    Text(match.status, color = if (live) Color.White else NewsGold, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TeamBadge(match.homeImageUrl, match.home)
                    Text(match.home, color = NewsWhite, fontWeight = FontWeight.Bold, fontSize = 13.sp, textAlign = TextAlign.Center, maxLines = 2)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 8.dp)) {
                    if (match.homeScore.isNotBlank() && match.awayScore.isNotBlank()) {
                        Text(
                            "${match.homeScore}  -  ${match.awayScore}",
                            color = NewsGold,
                            fontWeight = FontWeight.Black,
                            fontSize = 21.sp
                        )
                    } else {
                        Text("VS", color = NewsGold, fontWeight = FontWeight.Black, fontSize = 16.sp)
                    }
                    Text(match.time, color = NewsMuted, fontSize = 12.sp)
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TeamBadge(match.awayImageUrl, match.away)
                    Text(match.away, color = NewsWhite, fontWeight = FontWeight.Bold, fontSize = 13.sp, textAlign = TextAlign.Center, maxLines = 2)
                }
            }
            Text("تفاصيل المباراة  ←", color = NewsGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun TeamBadge(imageUrl: String, teamName: String) {
    var imageFailed by remember(imageUrl) { mutableStateOf(false) }
    val hasRemoteImage = imageUrl.startsWith("https://") || imageUrl.startsWith("http://")

    if (hasRemoteImage && !imageFailed) {
        AsyncImage(
            model = imageUrl,
            contentDescription = teamName,
            modifier = Modifier.size(38.dp),
            contentScale = ContentScale.Fit,
            onError = { imageFailed = true }
        )
    } else {
        Surface(
            modifier = Modifier.size(38.dp),
            color = NewsPanelAlt,
            shape = RoundedCornerShape(50)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    teamName.trim().take(1),
                    color = NewsGold,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            }
        }
    }
}

@Composable
private fun LoadingState() {
    Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = NewsGold)
    }
}

@Composable
private fun ErrorState(message: String, retry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("تعذر تحميل البيانات", color = NewsWhite, fontWeight = FontWeight.Bold)
        Text(message, color = NewsMuted, textAlign = TextAlign.Center, fontSize = 12.sp)
        val retryInteraction = remember { MutableInteractionSource() }
        Button(
            onClick = retry,
            modifier = Modifier.indication(retryInteraction, FocusHaloIndication),
            interactionSource = retryInteraction,
            colors = ButtonDefaults.buttonColors(containerColor = NewsGold, contentColor = NewsNavy)
        ) {
            Text("إعادة المحاولة")
        }
    }
}

@Composable
private fun EmptyState(message: String) {
    Box(Modifier.fillMaxWidth().padding(30.dp), contentAlignment = Alignment.Center) {
        Text(message, color = NewsMuted, textAlign = TextAlign.Center)
    }
}
