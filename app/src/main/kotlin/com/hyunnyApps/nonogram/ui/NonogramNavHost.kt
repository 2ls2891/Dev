package com.hyunnyApps.nonogram.ui

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.hyunnyApps.nonogram.AppContainer
import com.hyunnyApps.nonogram.core.daily.DailyCalendar
import com.hyunnyApps.nonogram.data.DAILY
import com.hyunnyApps.nonogram.ui.gallery.GalleryScreen
import com.hyunnyApps.nonogram.ui.archive.ArchiveScreen
import com.hyunnyApps.nonogram.ui.game.GameScreen
import com.hyunnyApps.nonogram.ui.stats.StatsScreen
import com.hyunnyApps.nonogram.ui.game.GameViewModel
import com.hyunnyApps.nonogram.ui.home.HomeScreen
import com.hyunnyApps.nonogram.ui.pack.PackScreen
import com.hyunnyApps.nonogram.ui.pack.PackViewModel
import com.hyunnyApps.nonogram.ui.settings.LicensesScreen
import com.hyunnyApps.nonogram.ui.settings.SettingsScreen
import com.hyunnyApps.nonogram.ui.tutorial.TutorialScreen
import kotlinx.coroutines.launch
import java.time.LocalDate

private object Routes {
    const val HOME = "home"
    const val PACK = "pack/{${PackViewModel.ARG_PACK_ID}}"
    const val GAME = "game/{${GameViewModel.ARG_SOURCE}}/{${GameViewModel.ARG_PUZZLE_ID}}?${GameViewModel.ARG_DAY}={${GameViewModel.ARG_DAY}}"
    const val SETTINGS = "settings"
    const val LICENSES = "licenses"
    const val TUTORIAL = "tutorial"
    const val GALLERY = "gallery"
    const val STATS = "stats"
    const val ARCHIVE = "archive"

    fun pack(id: String) = "pack/${Uri.encode(id)}"
    fun game(source: String, id: String) = "game/${Uri.encode(source)}/${Uri.encode(id)}"
    /** 데일리는 그 날(dayIndex)까지 넘겨야 날짜별 진행으로 저장된다 */
    fun daily(id: String, day: Long) = "game/$DAILY/${Uri.encode(id)}?${GameViewModel.ARG_DAY}=$day"
}

/**
 * @param openDaily 알림을 눌러 들어온 경우 true → 오늘의 퍼즐로 바로 이동
 */
@Composable
fun NonogramNavHost(
    container: AppContainer,
    modifier: Modifier = Modifier,
    openDaily: Boolean = false,
    onDailyOpened: () -> Unit = {},
) {
    val nav = rememberNavController()
    val scope = rememberCoroutineScope()
    val hapticOn by container.player.hapticOn.collectAsStateWithLifecycle(initialValue = true)

    LaunchedEffect(openDaily) {
        if (!openDaily) return@LaunchedEffect
        val daily = container.content.daily()
        val index = DailyCalendar.dayIndex(LocalDate.parse(daily.epoch), container.today())
        val puzzle = daily.puzzles[DailyCalendar.puzzlePosition(index, daily.puzzles.size)]
        nav.navigate(Routes.daily(puzzle.id, index)) { launchSingleTop = true }
        onDailyOpened()
    }

    NavHost(nav, startDestination = Routes.HOME, modifier = modifier) {
        composable(Routes.HOME) {
            HomeScreen(
                rewarded = container.rewarded,
                player = container.player,
                onOpenPuzzle = { source, id -> nav.navigate(Routes.game(source, id)) },
                onOpenDaily = { id, day -> nav.navigate(Routes.daily(id, day)) },
                onOpenPack = { nav.navigate(Routes.pack(it)) },
                onOpenSettings = { nav.navigate(Routes.SETTINGS) },
                onOpenTutorial = { nav.navigate(Routes.TUTORIAL) { launchSingleTop = true } },
                onOpenGallery = { nav.navigate(Routes.GALLERY) },
                onOpenStats = { nav.navigate(Routes.STATS) },
                onOpenArchive = { nav.navigate(Routes.ARCHIVE) },
            )
        }
        composable(Routes.PACK, arguments = listOf(navArgument(PackViewModel.ARG_PACK_ID) { type = NavType.StringType })) {
            PackScreen(
                onBack = { nav.popBackStack() },
                onOpenPuzzle = { source, id -> nav.navigate(Routes.game(source, id)) },
            )
        }
        composable(
            Routes.GAME,
            arguments = listOf(
                navArgument(GameViewModel.ARG_SOURCE) { type = NavType.StringType },
                navArgument(GameViewModel.ARG_PUZZLE_ID) { type = NavType.StringType },
                navArgument(GameViewModel.ARG_DAY) {
                    type = NavType.LongType
                    defaultValue = GameViewModel.NO_DAY
                },
            ),
        ) {
            GameScreen(
                rewarded = container.rewarded,
                interstitial = container.interstitial,
                review = container.review,
                sound = container.sound,
                hapticEnabled = hapticOn,
                onBack = { nav.popBackStack() },
                // 다음 퍼즐은 현재 게임 화면을 대체한다 (뒤로 가기 시 목록으로)
                onOpenPuzzle = { source, id ->
                    nav.navigate(Routes.game(source, id)) {
                        popUpTo(Routes.GAME) { inclusive = true }
                    }
                },
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                container.consent,
                container.player,
                onBack = { nav.popBackStack() },
                onOpenRules = { nav.navigate(Routes.TUTORIAL) },
                onOpenLicenses = { nav.navigate(Routes.LICENSES) },
                onConsentChanged = container.ads::initializeIfAllowed,
            )
        }
        composable(Routes.LICENSES) { LicensesScreen(onBack = { nav.popBackStack() }) }
        composable(Routes.GALLERY) {
            GalleryScreen(
                onBack = { nav.popBackStack() },
                onOpenPuzzle = { source, id -> nav.navigate(Routes.game(source, id)) },
                onOpenDaily = { id, day -> nav.navigate(Routes.daily(id, day)) },
            )
        }
        composable(Routes.STATS) { StatsScreen(onBack = { nav.popBackStack() }) }
        composable(Routes.ARCHIVE) {
            ArchiveScreen(container.rewarded, onBack = { nav.popBackStack() }, onOpenDaily = { id, day -> nav.navigate(Routes.daily(id, day)) })
        }
        composable(Routes.TUTORIAL) {
            TutorialScreen(
                onMarkSeen = container.player::markTutorialSeen,
                onDone = { nav.popBackStack() },
                onStart = {
                    scope.launch {
                        // 아직 푼 퍼즐이 없으면 가장 쉬운 퍼즐로 바로 (오늘의 퍼즐은 요일에 따라 30×30 도 나온다)
                        val statuses = container.progress.loadedStatuses()
                        val first = if (statuses.values.any { it.everSolved }) null else runCatching { container.content.firstUnsolved("mono", statuses) }.getOrNull()
                        // 찾는 동안 이미 다른 화면으로 나갔으면(두 번 누름·뒤로 가기) 그대로 둔다
                        if (nav.currentDestination?.route != Routes.TUTORIAL) return@launch
                        if (first == null) nav.popBackStack()
                        else nav.navigate(Routes.game(first.source, first.puzzleId)) { popUpTo(Routes.TUTORIAL) { inclusive = true } }
                    }
                },
            )
        }
    }
}
