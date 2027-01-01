package org.onedroid.radiowave.presentation.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.sp
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.onedroid.radiowave.app.navigation.Route
import org.onedroid.radiowave.app.theme.Shapes
import org.onedroid.radiowave.app.theme.compactFeedWidth
import org.onedroid.radiowave.app.theme.extraSmall
import org.onedroid.radiowave.app.theme.medium
import org.onedroid.radiowave.app.theme.small
import org.onedroid.radiowave.app.utils.cancelSleepTimer
import org.onedroid.radiowave.app.utils.closeAppNow
import org.onedroid.radiowave.app.utils.getSleepTimerRemainingMillis
import org.onedroid.radiowave.app.utils.scheduleSleepTimer
import org.onedroid.radiowave.app.utils.shareLink
import org.onedroid.radiowave.domain.Radio
import org.onedroid.radiowave.presentation.home.components.ErrorMsgView
import org.onedroid.radiowave.presentation.home.components.Feed
import org.onedroid.radiowave.presentation.home.components.FeedTitle
import org.onedroid.radiowave.presentation.home.components.FullScreenDialog
import org.onedroid.radiowave.presentation.home.components.HomeTopAppBar
import org.onedroid.radiowave.presentation.home.components.RadioGridItem
import org.onedroid.radiowave.presentation.home.components.RadioHorizontalGridItem
import org.onedroid.radiowave.presentation.home.components.RadioSearchResult
import org.onedroid.radiowave.presentation.home.components.row
import org.onedroid.radiowave.presentation.home.components.single
import org.onedroid.radiowave.presentation.home.components.title
import radiowave.composeapp.generated.resources.Res
import radiowave.composeapp.generated.resources.about_app
import radiowave.composeapp.generated.resources.app_icon
import radiowave.composeapp.generated.resources.app_name
import radiowave.composeapp.generated.resources.contact_email
import radiowave.composeapp.generated.resources.contact_label
import radiowave.composeapp.generated.resources.developer
import radiowave.composeapp.generated.resources.github_label
import radiowave.composeapp.generated.resources.github_url
import radiowave.composeapp.generated.resources.ic_launcher
import radiowave.composeapp.generated.resources.last_updated_date
import radiowave.composeapp.generated.resources.last_updated_label
import radiowave.composeapp.generated.resources.license_label
import radiowave.composeapp.generated.resources.license_type
import radiowave.composeapp.generated.resources.maintainer
import radiowave.composeapp.generated.resources.recently_updated
import radiowave.composeapp.generated.resources.splash_landscape
import radiowave.composeapp.generated.resources.splash_portrait
import radiowave.composeapp.generated.resources.version_label
import radiowave.composeapp.generated.resources.version_number
import radiowave.composeapp.generated.resources.webpage_label
import radiowave.composeapp.generated.resources.webpage_url

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    rootNavController: NavController,
    viewModel: HomeViewModel = koinViewModel()
) {
    val gridState = rememberLazyGridState()
    val activeStationScope = if (viewModel.showFavoritesOnly) viewModel.savedRadios else viewModel.filteredRadios
    val uniqueRadios = viewModel.filteredRadios.distinctBy { it.id }
    val radiosSize = uniqueRadios.size
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val bottomSheetState = rememberBottomSheetScaffoldState()
    val urlHandler = LocalUriHandler.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val deviceConfiguration = LocalConfiguration.current
    val useWideRadioLayout = deviceConfiguration.screenWidthDp >= 700 && deviceConfiguration.screenHeightDp <= 650
    var showExitOptions by remember { mutableStateOf(false) }
    var showSleepTimerOptions by remember { mutableStateOf(false) }
    var sleepTimerRemainingMillis by remember { mutableStateOf(0L) }
    var showCustomSleepTimer by remember { mutableStateOf(false) }
    var customSleepTimerMinutes by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        while (true) {
            sleepTimerRemainingMillis = getSleepTimerRemainingMillis()
            delay(1_000L)
        }
    }
    val sleepTimerText = sleepTimerRemainingMillis
        .takeIf { it > 0L }
        ?.let(::formatSleepTimerCountdown)

    // The initial catalog load happens in ViewModel init. Skip the first
    // ON_RESUME event to avoid duplicate startup requests, then refresh every
    // time the app returns to the foreground.
    DisposableEffect(lifecycleOwner, viewModel) {
        var hasResumedOnce = false
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (hasResumedOnce) viewModel.refreshStations()
                else hasResumedOnce = true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(activeStationScope) {
        viewModel.playerRepository.updateStationQueue(activeStationScope, viewModel.selectedRadio?.id)
    }

    // Open the Bookingwep radio console as the app's landing screen.
    LaunchedEffect(viewModel.selectedRadio?.id) {
        if (viewModel.selectedRadio != null) bottomSheetState.bottomSheetState.expand()
    }

    BottomSheetScaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        scaffoldState = bottomSheetState,
        sheetContainerColor = Color.Black,
        sheetShape = RectangleShape,
        sheetMaxWidth = if (useWideRadioLayout) Dp.Unspecified else BottomSheetDefaults.SheetMaxWidth,
        sheetContentColor = Color(0xFFF5F0E6),
        sheetSwipeEnabled = false,
        sheetDragHandle = null,
        containerColor = Color.Black,
        sheetContent = {
            viewModel.selectedRadio?.let {
                viewModel.playerRepository.PLayerUI(
                    radio = it,
                    stations = activeStationScope,
                    savedStations = viewModel.savedRadios,
                    categories = viewModel.categories,
                    selectedCategory = viewModel.selectedCategory,
                    isSaved = viewModel.isSaved,
                    isTuning = viewModel.isTuning,
                    playerMessage = viewModel.playerMessage,
                    isAutoSearch = viewModel.isAutoSearch,
                    sleepTimerText = sleepTimerText,
                    onCategoryClick = viewModel::selectCategory,
                    onFavoritesClick = viewModel::toggleFavoritesOnly,
                    onStationClick = viewModel::selectedRadio,
                    onStationFavoriteClick = { viewModel.toggleSavedRadio(it) },
                    onPreviousClick = viewModel::playPrevious,
                    onNextClick = viewModel::playNext,
                    onAutoSearchClick = viewModel::toggleAutoSearch,
                    onWebpageClick = {
                        it.homepage?.let { it1 -> urlHandler.openUri(it1) }
                    },
                    onShareClick = {
                        shareLink(it.playableUrl)
                    },
                    onSaveClick = {
                        viewModel.saveRadio(it)
                    },
                    onRetryClick = viewModel::retrySelectedRadio,
                    onCloseClick = { showExitOptions = true },
                    onNewsClick = { rootNavController.navigate(Route.NewsMatches("news")) },
                    onMatchesClick = { rootNavController.navigate(Route.NewsMatches("matches")) },
                    onSettingsClick = { }
                )
            }
        },
        sheetPeekHeight = if (viewModel.selectedRadio != null) BottomSheetDefaults.SheetPeekHeight else 0.dp,
    ) {
        // Keep the original catalogue UI out of the first frame. The radio
        // console is the app's landing screen; show only a dark loading surface
        // until the station catalogue selects its initial station.
        Box(
            modifier = Modifier.fillMaxSize().background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            if (viewModel.selectedRadio == null) {
                Image(
                    painter = painterResource(
                        if (deviceConfiguration.screenWidthDp >= deviceConfiguration.screenHeightDp) {
                            Res.drawable.splash_landscape
                        } else {
                            Res.drawable.splash_portrait
                        }
                    ),
                    contentDescription = "ME Radio",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
        }
    }


    if (showExitOptions) {
        val closeFocusRequester = remember { FocusRequester() }
        val sleepFocusRequester = remember { FocusRequester() }
        val backFocusRequester = remember { FocusRequester() }
        // AlertDialog has no confirm button to receive initial focus, so
        // D-pad focus never entered the body buttons on TV. Start on the
        // safe option (رجوع).
        LaunchedEffect(Unit) {
            delay(100)
            backFocusRequester.requestFocus()
        }
        AlertDialog(
            onDismissRequest = { showExitOptions = false },
            title = { Text("إغلاق ME Radio") },
            text = {
                // Three actions do not fit side by side in the dialog button
                // row (they overlapped on phone widths), so stack them
                // full-width in the dialog body instead.
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        "اختر إغلاق التطبيق الآن أو تشغيل مؤقت النوم.",
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    ExitDialogButton(
                        text = "إغلاق التطبيق",
                        color = Color(0xFFFF8A80),
                        focusRequester = closeFocusRequester,
                        down = sleepFocusRequester,
                        onClick = {
                            showExitOptions = false
                            closeAppNow()
                        }
                    )
                    ExitDialogButton(
                        text = "مؤقت النوم",
                        color = Color(0xFFE8CC8B),
                        focusRequester = sleepFocusRequester,
                        up = closeFocusRequester,
                        down = backFocusRequester,
                        onClick = {
                            showExitOptions = false
                            showSleepTimerOptions = true
                        }
                    )
                    ExitDialogButton(
                        text = "رجوع",
                        color = Color(0xFFE8CC8B),
                        focusRequester = backFocusRequester,
                        up = sleepFocusRequester,
                        onClick = { showExitOptions = false }
                    )
                }
            },
            confirmButton = {},
            containerColor = Color(0xFF142641),
            titleContentColor = Color(0xFFE8CC8B),
            textContentColor = Color(0xFFF5F0E6)
        )
    }

    if (showSleepTimerOptions) {
        val timerOptions = listOf(
            15 to "15 دقيقة",
            30 to "30 دقيقة",
            45 to "45 دقيقة",
            60 to "ساعة واحدة",
            90 to "ساعة ونصف",
            120 to "ساعتان"
        )
        // Same TV-remote pattern as the exit dialog: explicit focus
        // requesters + up/down chain + visible focused state, with
        // initial focus on the first duration option.
        val optionFocusRequesters = remember { timerOptions.map { FocusRequester() } }
        val customToggleFocusRequester = remember { FocusRequester() }
        val customFieldFocusRequester = remember { FocusRequester() }
        val customStartFocusRequester = remember { FocusRequester() }
        val cancelTimerFocusRequester = remember { FocusRequester() }
        val sleepBackFocusRequester = remember { FocusRequester() }
        val customStartEnabled =
            customSleepTimerMinutes.toIntOrNull()?.let { it > 0 } == true
        LaunchedEffect(Unit) {
            delay(100)
            optionFocusRequesters.first().requestFocus()
        }
        AlertDialog(
            onDismissRequest = { showSleepTimerOptions = false },
            title = { Text("مؤقت النوم") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        "سيستمر الصوت حتى انتهاء المدة، ثم يتوقف التشغيل ويُغلق التطبيق تلقائيًا.",
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    timerOptions.forEachIndexed { index, (minutes, label) ->
                        ExitDialogButton(
                            text = label,
                            color = Color(0xFFE8CC8B),
                            focusRequester = optionFocusRequesters[index],
                            up = optionFocusRequesters.getOrNull(index - 1),
                            down = optionFocusRequesters.getOrNull(index + 1)
                                ?: customToggleFocusRequester,
                            onClick = {
                                scheduleSleepTimer(minutes)
                                showSleepTimerOptions = false
                            }
                        )
                    }
                    ExitDialogButton(
                        text = if (showCustomSleepTimer) "إخفاء الوقت المخصص" else "مدة مخصصة",
                        color = Color(0xFFE8CC8B),
                        focusRequester = customToggleFocusRequester,
                        up = optionFocusRequesters.last(),
                        down = if (showCustomSleepTimer) {
                            customFieldFocusRequester
                        } else {
                            cancelTimerFocusRequester
                        },
                        onClick = { showCustomSleepTimer = !showCustomSleepTimer }
                    )
                    if (showCustomSleepTimer) {
                        OutlinedTextField(
                            value = customSleepTimerMinutes,
                            onValueChange = { value ->
                                customSleepTimerMinutes = value.filter(Char::isDigit)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(customFieldFocusRequester)
                                .focusProperties {
                                    up = customToggleFocusRequester
                                    down = if (customStartEnabled) {
                                        customStartFocusRequester
                                    } else {
                                        cancelTimerFocusRequester
                                    }
                                },
                            label = { Text("المدة بالدقائق") },
                            placeholder = { Text("مثال: 75") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        ExitDialogButton(
                            text = "تشغيل المدة المخصصة",
                            color = Color(0xFFE8CC8B),
                            focusRequester = customStartFocusRequester,
                            up = customFieldFocusRequester,
                            down = cancelTimerFocusRequester,
                            enabled = customStartEnabled,
                            onClick = {
                                customSleepTimerMinutes.toIntOrNull()?.takeIf { it > 0 }?.let {
                                    scheduleSleepTimer(it)
                                    showSleepTimerOptions = false
                                    showCustomSleepTimer = false
                                }
                            }
                        )
                    }
                    ExitDialogButton(
                        text = "إلغاء المؤقت الحالي",
                        color = Color(0xFFFF8A80),
                        focusRequester = cancelTimerFocusRequester,
                        up = when {
                            showCustomSleepTimer && customStartEnabled ->
                                customStartFocusRequester
                            showCustomSleepTimer -> customFieldFocusRequester
                            else -> customToggleFocusRequester
                        },
                        down = sleepBackFocusRequester,
                        onClick = {
                            cancelSleepTimer()
                            showSleepTimerOptions = false
                            showCustomSleepTimer = false
                        }
                    )
                }
            },
            confirmButton = {
                ExitDialogButton(
                    text = "رجوع",
                    color = Color(0xFFE8CC8B),
                    focusRequester = sleepBackFocusRequester,
                    up = cancelTimerFocusRequester,
                    onClick = { showSleepTimerOptions = false }
                )
            },
            containerColor = Color(0xFF142641),
            titleContentColor = Color(0xFFE8CC8B),
            textContentColor = Color(0xFFF5F0E6)
        )
    }

    if (viewModel.isAboutDialogShowing) {
        ShowAboutDialog(
            onDismiss = { viewModel.toggleAboutDialog() }
        )
    }

}

private fun formatSleepTimerCountdown(remainingMillis: Long): String {
    val totalSeconds = (remainingMillis + 999L) / 1_000L
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "${hours.toString().padStart(2, '0')}:${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
    } else {
        "${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
    }
}

@Composable
private fun ShowAboutDialog(
    onDismiss: () -> Unit,
) {
    FullScreenDialog(
        onDismissRequest = { onDismiss() },
        modifier = Modifier.padding(16.dp).clip(Shapes.medium),
        actions = {
            Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(onClick = { onDismiss() }) {
                    Text("Close")
                }
            }
        },
        content = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Image(
                    modifier = Modifier.size(100.dp).padding(bottom = medium),
                    painter = painterResource(Res.drawable.ic_launcher),
                    contentDescription = stringResource(Res.string.app_icon)
                )
                Text(
                    style = MaterialTheme.typography.titleLarge,
                    text = stringResource(Res.string.app_name)
                )
                Text(
                    style = MaterialTheme.typography.bodyMedium,
                    text = stringResource(Res.string.developer)
                )
                Text(
                    modifier = Modifier.padding(bottom = small),
                    style = MaterialTheme.typography.bodyMedium,
                    text = stringResource(Res.string.maintainer)
                )
                Spacer(
                    modifier = Modifier.height(2.dp).fillMaxWidth(0.8f)
                        .background(MaterialTheme.colorScheme.primary)
                )
                Text(
                    modifier = Modifier.padding(vertical = medium),
                    style = MaterialTheme.typography.bodyMedium,
                    text = stringResource(Res.string.about_app)
                )

                Text(
                    style = MaterialTheme.typography.labelLarge,
                    text = stringResource(Res.string.last_updated_label)
                )
                Text(
                    style = MaterialTheme.typography.bodyMedium,
                    text = stringResource(Res.string.last_updated_date)
                )

                Text(
                    modifier = Modifier.padding(top = medium),
                    style = MaterialTheme.typography.labelLarge,
                    text = stringResource(Res.string.contact_label)
                )
                Text(
                    style = MaterialTheme.typography.bodyMedium,
                    text = stringResource(Res.string.contact_email)
                )

                Text(
                    modifier = Modifier.padding(top = medium),
                    style = MaterialTheme.typography.labelLarge,
                    text = stringResource(Res.string.webpage_label)
                )
                Text(
                    style = MaterialTheme.typography.bodyMedium,
                    text = stringResource(Res.string.webpage_url)
                )

                Text(
                    modifier = Modifier.padding(top = medium),
                    style = MaterialTheme.typography.labelLarge,
                    text = stringResource(Res.string.github_label)
                )
                Text(
                    style = MaterialTheme.typography.bodyMedium,
                    text = stringResource(Res.string.github_url)
                )

                Text(
                    modifier = Modifier.padding(top = medium),
                    style = MaterialTheme.typography.labelLarge,
                    text = stringResource(Res.string.license_label)
                )
                Text(
                    style = MaterialTheme.typography.bodyMedium,
                    text = stringResource(Res.string.license_type)
                )

                Text(
                    modifier = Modifier.padding(top = medium),
                    style = MaterialTheme.typography.labelLarge,
                    text = stringResource(Res.string.version_label)
                )
                Text(
                    style = MaterialTheme.typography.bodyMedium,
                    text = stringResource(Res.string.version_number)
                )
            }
        }
    )
}
/**
 * Full-width dialog action that is visibly focusable with a TV remote:
 * gold background/border while focused, explicit D-pad up/down chain.
 * Enter/center activation comes from TextButton's clickable semantics.
 */
@Composable
private fun ExitDialogButton(
    text: String,
    color: Color,
    focusRequester: FocusRequester,
    up: FocusRequester? = null,
    down: FocusRequester? = null,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    TextButton(
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .focusProperties {
                if (up != null) this.up = up
                if (down != null) this.down = down
            }
            .onFocusChanged { focused = it.isFocused }
            .background(
                if (focused) Color(0xFFC5A059) else Color.Transparent,
                RoundedCornerShape(8.dp)
            )
            .border(
                width = if (focused) 2.dp else 0.dp,
                color = if (focused) Color(0xFFE8CC8B) else Color.Transparent,
                shape = RoundedCornerShape(8.dp)
            ),
        enabled = enabled,
        onClick = onClick
    ) {
        Text(text, color = if (focused) Color(0xFF10243A) else color)
    }
}
