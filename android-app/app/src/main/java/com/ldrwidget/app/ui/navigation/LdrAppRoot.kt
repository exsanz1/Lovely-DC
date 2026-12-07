package com.ldrwidget.app.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.ldrwidget.app.data.model.RoomData
import com.ldrwidget.app.di.AppContainer
import com.ldrwidget.app.ui.auth.AuthScreen
import com.ldrwidget.app.ui.auth.AuthViewModel
import com.ldrwidget.app.ui.doodle.DoodleCanvasScreen
import com.ldrwidget.app.ui.home.HomeScreen
import com.ldrwidget.app.ui.home.HomeViewModel
import com.ldrwidget.app.ui.pairing.PairingScreen
import com.ldrwidget.app.ui.pairing.PairingViewModel
import com.ldrwidget.app.ui.settings.SettingsScreen
import com.ldrwidget.app.ui.settings.SettingsViewModel
import com.ldrwidget.app.ui.theme.LdrTheme
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

private sealed interface RoomLoadState {
    data object Loading : RoomLoadState
    data class Loaded(val room: RoomData?) : RoomLoadState
}

@Composable
fun LdrAppRoot(container: AppContainer) {
    val appContext = LocalContext.current.applicationContext
    val currentUser by container.authRepository.currentUserFlow
        .collectAsStateWithLifecycle(initialValue = container.authRepository.currentUser)

    var partnerLeftNotice by remember { mutableStateOf<String?>(null) }

    val user = currentUser
    if (user == null) {
        val authViewModel: AuthViewModel = viewModel(
            factory = AuthViewModel.Factory(container.authRepository),
        )
        AuthScreen(viewModel = authViewModel)
        return
    }

    LaunchedEffect(user.uid) {
        runCatching {
            container.authRepository.ensureUserProfileDocument(user)
            container.authRepository.syncFcmToken()
        }
    }

    val userProfileFlow = remember(user.uid) {
        container.roomRepository.observeUser(user.uid)
    }
    val userProfile by userProfileFlow.collectAsStateWithLifecycle(initialValue = null)

    if (userProfile == null) {
        LdrLoadingBackdrop()
        return
    }

    val roomId = userProfile?.roomId
    val roomLoadStateFlow = remember(roomId) {
        if (roomId.isNullOrBlank()) {
            flowOf<RoomLoadState>(RoomLoadState.Loaded(null))
        } else {
            container.roomRepository.observeRoom(roomId).map { RoomLoadState.Loaded(it) }
        }
    }
    val roomLoadState by roomLoadStateFlow.collectAsStateWithLifecycle(
        initialValue = if (roomId.isNullOrBlank()) RoomLoadState.Loaded(null) else RoomLoadState.Loading,
    )

    if (roomLoadState is RoomLoadState.Loading) {
        LdrLoadingBackdrop()
        return
    }

    val activeRoom = (roomLoadState as RoomLoadState.Loaded).room

    // Auto-detect if partner unpaired (memberUids < 2 AND activeInviteCode == null)
    LaunchedEffect(activeRoom?.roomId, activeRoom?.memberUids, activeRoom?.activeInviteCode) {
        val currentRoom = activeRoom ?: return@LaunchedEffect
        if (!currentRoom.isPaired && currentRoom.activeInviteCode == null) {
            container.roomRepository.cleanupAfterPartnerLeft(user.uid, currentRoom.roomId)
            partnerLeftNotice = "Pasangan memutus koneksi ruang"
        }
    }

    if (activeRoom == null || !activeRoom.isPaired) {
        val pairingViewModel: PairingViewModel = viewModel(
            key = "pairing_${user.uid}",
            factory = PairingViewModel.Factory(
                authRepository = container.authRepository,
                roomRepository = container.roomRepository,
                initialInviteCode = activeRoom?.activeInviteCode,
            ),
        )
        PairingScreen(
            viewModel = pairingViewModel,
            existingInviteCode = activeRoom?.activeInviteCode,
            partnerLeftNotice = partnerLeftNotice,
        )
        return
    }

    // Clear notice once re-paired
    LaunchedEffect(activeRoom.roomId) {
        partnerLeftNotice = null
    }

    val navController = rememberNavController()
    val homeViewModel: HomeViewModel = viewModel(
        key = "home_${user.uid}_${activeRoom.roomId}",
        factory = HomeViewModel.Factory(
            appContext = appContext,
            myUid = user.uid,
            roomId = activeRoom.roomId,
            roomRepository = container.roomRepository,
            widgetDataStore = container.widgetDataStore,
            okHttpClient = container.okHttpClient,
        ),
    )
    val homeState by homeViewModel.uiState.collectAsStateWithLifecycle()

    NavHost(
        navController = navController,
        startDestination = Routes.HOME,
    ) {
        composable(Routes.HOME) {
            HomeScreen(
                viewModel = homeViewModel,
                onOpenDoodle = { navController.navigate(Routes.DOODLE) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
            )
        }

        composable(Routes.DOODLE) {
            DoodleCanvasScreen(
                isSending = homeState.isSendingMoment,
                onNavigateBack = { navController.popBackStack() },
                onExportAndSend = { bitmap, caption ->
                    homeViewModel.sendDoodleBitmap(bitmap, caption) {
                        navController.popBackStack()
                    }
                },
            )
        }

        composable(Routes.SETTINGS) {
            val settingsViewModel: SettingsViewModel = viewModel(
                key = "settings_${user.uid}_${activeRoom.roomId}",
                factory = SettingsViewModel.Factory(
                    initialDisplayName = homeState.myProfile?.displayName
                        ?: userProfile?.displayName
                        ?: "",
                    authRepository = container.authRepository,
                    roomRepository = container.roomRepository,
                ),
            )
            SettingsScreen(
                viewModel = settingsViewModel,
                roomId = activeRoom.roomId,
                widgetSecret = activeRoom.widgetSecret,
                partnerName = homeState.partnerName,
                onNavigateBack = { navController.popBackStack() },
            )
        }
    }
}

private object Routes {
    const val HOME = "home"
    const val DOODLE = "doodle"
    const val SETTINGS = "settings"
}

@Composable
private fun LdrLoadingBackdrop() {
    val colors = LdrTheme.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(24.dp),
            strokeWidth = 2.dp,
            color = colors.textPrimary,
        )
    }
}
