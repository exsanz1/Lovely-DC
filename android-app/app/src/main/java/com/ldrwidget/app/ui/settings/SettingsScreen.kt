package com.ldrwidget.app.ui.settings

import android.appwidget.AppWidgetManager
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ldrwidget.app.BuildConfig
import com.ldrwidget.app.ui.components.LdrPanel
import com.ldrwidget.app.ui.components.LdrPrimaryButton
import com.ldrwidget.app.ui.components.LdrSecondaryButton
import com.ldrwidget.app.ui.components.LdrTextField
import com.ldrwidget.app.ui.components.TwoDotConnectionMark
import com.ldrwidget.app.ui.theme.LdrRadius
import com.ldrwidget.app.ui.theme.LdrSpacing
import com.ldrwidget.app.ui.theme.LdrTheme
import com.ldrwidget.app.ui.theme.LdrType
import com.ldrwidget.app.widget.CoupleWidgetReceiver
import com.ldrwidget.app.worker.WidgetSyncWorker
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    roomId: String,
    widgetSecret: String,
    partnerName: String,
    onNavigateBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val colors = LdrTheme.colors

    var showUnpairConfirm by remember { mutableStateOf(false) }
    var revealWidgetFeedUrl by remember { mutableStateOf(false) }

    var isBatteryUnrestricted by remember {
        mutableStateOf(
            (context.getSystemService(Context.POWER_SERVICE) as PowerManager)
                .isIgnoringBatteryOptimizations(context.packageName),
        )
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
                isBatteryUnrestricted = pm.isIgnoringBatteryOptimizations(context.packageName)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.message) {
        val msg = state.message
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.background,
                    titleContentColor = colors.textPrimary,
                ),
                title = {
                    Text(
                        text = "Pengaturan",
                        style = LdrType.headerSerif,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Kembali",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = LdrSpacing.xl, vertical = LdrSpacing.md),
            verticalArrangement = Arrangement.spacedBy(LdrSpacing.xxl),
        ) {
            // Section 1: Profil
            SettingsSection(title = "Profil") {
                LdrPanel(padding = LdrSpacing.lg) {
                    Column(verticalArrangement = Arrangement.spacedBy(LdrSpacing.md)) {
                        LdrTextField(
                            value = state.displayNameInput,
                            onValueChange = viewModel::onDisplayNameChange,
                            label = "Nama panggilan",
                        )
                        LdrPrimaryButton(
                            onClick = viewModel::saveDisplayName,
                            enabled = !state.isSavingName,
                            loading = state.isSavingName,
                            height = 40.dp,
                        ) {
                            Text(
                                text = "Simpan nama",
                                style = LdrType.secondary,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            // Section 2: Perangkat & widget (grouped into one surface with hairline divider)
            SettingsSection(title = "Perangkat dan widget") {
                LdrPanel(padding = LdrSpacing.lg) {
                    Column(verticalArrangement = Arrangement.spacedBy(LdrSpacing.lg)) {
                        // Battery optimization status row
                        Column(verticalArrangement = Arrangement.spacedBy(LdrSpacing.sm)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(LdrSpacing.sm),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (isBatteryUnrestricted) colors.positive else colors.accent),
                                )
                                Text(
                                    text = if (isBatteryUnrestricted) {
                                        "Optimasi baterai nonaktif"
                                    } else {
                                        "Optimasi baterai masih aktif"
                                    },
                                    style = LdrType.sectionTitle,
                                    color = colors.textPrimary,
                                )
                            }
                            Text(
                                text = if (isBatteryUnrestricted) {
                                    "Widget dan getaran detak jantung dapat diperbarui saat layar mati."
                                } else {
                                    "Matikan pembatasan baterai dan aktifkan Autostart agar foto serta detak jantung tidak tertunda di Xiaomi, Oppo, Vivo, atau Samsung."
                                },
                                style = LdrType.secondary,
                                color = colors.textSecondary,
                            )
                            Spacer(modifier = Modifier.height(LdrSpacing.xs))
                            LdrSecondaryButton(
                                onClick = { openBatteryOptimizationSettings(context) },
                                height = 40.dp,
                            ) {
                                Text(
                                    text = "Buka pengaturan baterai",
                                    style = LdrType.secondary,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }

                        HorizontalDivider(color = colors.hairline)

                        // Home screen widget guide + pin/sync actions
                        Column(verticalArrangement = Arrangement.spacedBy(LdrSpacing.sm)) {
                            Text(
                                text = "Widget layar utama",
                                style = LdrType.sectionTitle,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = "Tekan lama Home Screen, pilih Widget, cari CloseBy LDR, lalu atur ukuran 2x2 atau 4x2.",
                                style = LdrType.secondary,
                                color = colors.textSecondary,
                            )
                            Spacer(modifier = Modifier.height(LdrSpacing.xs))
                            Row(horizontalArrangement = Arrangement.spacedBy(LdrSpacing.sm)) {
                                LdrSecondaryButton(
                                    onClick = {
                                        val pinned = requestPinCoupleWidget(context)
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                if (pinned) "Permintaan pasang widget dikirim ke launcher"
                                                else "Pasang manual lewat menu Widget di Home Screen",
                                            )
                                        }
                                    },
                                    height = 40.dp,
                                ) {
                                    Text(
                                        text = "Pasang widget",
                                        style = LdrType.secondary,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }

                                LdrSecondaryButton(
                                    onClick = {
                                        WidgetSyncWorker.enqueueFirestoreRefresh(context)
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Menyinkronkan widget")
                                        }
                                    },
                                    height = 40.dp,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Refresh,
                                        contentDescription = null,
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = "Sinkronkan",
                                        style = LdrType.secondary,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Section 3: iPhone Scriptable Feed (secret passed via X-Widget-Secret header, never URL query)
            SettingsSection(title = "Widget iPhone") {
                LdrPanel(padding = LdrSpacing.lg) {
                    Column(verticalArrangement = Arrangement.spacedBy(LdrSpacing.md)) {
                        Text(
                            text = "Gunakan endpoint dan header X-Widget-Secret di Scriptable iPhone pasangan",
                            style = LdrType.secondary,
                            color = colors.textSecondary,
                        )
                        val baseUrl = BuildConfig.WORKER_BASE_URL.trimEnd('/').ifBlank { "https://<worker-url>" }
                        val feedEndpoint = "$baseUrl/widget-feed?roomId=$roomId"
                        val boxShape = RoundedCornerShape(LdrRadius.chip)

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(boxShape)
                                .background(colors.background)
                                .border(BorderStroke(1.dp, colors.hairline), boxShape)
                                .padding(start = LdrSpacing.md, top = LdrSpacing.xs, bottom = LdrSpacing.xs, end = LdrSpacing.xs),
                        ) {
                            Text(
                                text = feedEndpoint,
                                style = LdrType.metaMono,
                                color = colors.textPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(feedEndpoint))
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Endpoint feed disalin")
                                    }
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ContentCopy,
                                    contentDescription = "Salin endpoint",
                                    tint = colors.textMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(boxShape)
                                .background(colors.background)
                                .border(BorderStroke(1.dp, colors.hairline), boxShape)
                                .padding(start = LdrSpacing.md, top = LdrSpacing.xs, bottom = LdrSpacing.xs, end = LdrSpacing.xs),
                        ) {
                            Text(
                                text = if (revealWidgetFeedUrl) {
                                    "X-Widget-Secret: $widgetSecret"
                                } else {
                                    "X-Widget-Secret: ••••••••••••••••"
                                },
                                style = LdrType.metaMono,
                                color = colors.textPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { revealWidgetFeedUrl = !revealWidgetFeedUrl }) {
                                Icon(
                                    imageVector = if (revealWidgetFeedUrl) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = "Tampilkan secret",
                                    tint = colors.textMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    copySensitiveSecret(context, "X-Widget-Secret", widgetSecret)
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Secret header disalin secara aman")
                                    }
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ContentCopy,
                                    contentDescription = "Salin secret",
                                    tint = colors.textMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Section 4: Koneksi & Akun (quiet neutral surface, restrained destructive action)
            SettingsSection(title = "Koneksi dan akun") {
                LdrPanel(padding = LdrSpacing.lg) {
                    Column(verticalArrangement = Arrangement.spacedBy(LdrSpacing.md)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(LdrSpacing.sm),
                        ) {
                            TwoDotConnectionMark(paired = true, width = 22.dp, dotSize = 5.dp)
                            Text(
                                text = "Terhubung dengan $partnerName",
                                style = LdrType.body,
                                color = colors.textPrimary,
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(LdrSpacing.sm),
                        ) {
                            LdrSecondaryButton(
                                onClick = viewModel::signOut,
                                height = 40.dp,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Logout,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "Keluar",
                                    style = LdrType.secondary,
                                    fontWeight = FontWeight.Medium,
                                )
                            }

                            LdrSecondaryButton(
                                onClick = { showUnpairConfirm = true },
                                enabled = !state.isUnpairing,
                                loading = state.isUnpairing,
                                height = 40.dp,
                                containerColor = colors.surface,
                                contentColor = colors.negative,
                                borderColor = colors.negative.copy(alpha = 0.35f),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.LinkOff,
                                    contentDescription = null,
                                    tint = colors.negative,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "Putus ruang",
                                    style = LdrType.secondary,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(LdrSpacing.lg))
        }
    }

    if (showUnpairConfirm) {
        AlertDialog(
            onDismissRequest = { showUnpairConfirm = false },
            containerColor = colors.surface,
            shape = RoundedCornerShape(LdrRadius.card),
            title = {
                Text(
                    text = "Putus koneksi ruang?",
                    style = LdrType.sectionTitle,
                    color = colors.textPrimary,
                )
            },
            text = {
                Text(
                    text = "Kamu akan keluar dari ruang bersama $partnerName dan bingkai widget akan dikosongkan. Aplikasi pasangan juga kembali ke layar hubungkan ruang.",
                    style = LdrType.body,
                    color = colors.textSecondary,
                )
            },
            confirmButton = {
                LdrPrimaryButton(
                    onClick = {
                        showUnpairConfirm = false
                        viewModel.unpair(roomId = roomId, onDone = {})
                    },
                    height = 40.dp,
                    containerColor = colors.negative,
                    contentColor = colors.accentOnFill,
                ) {
                    Text(
                        text = "Putus ruang",
                        style = LdrType.secondary,
                        fontWeight = FontWeight.Medium,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnpairConfirm = false }) {
                    Text(
                        text = "Batal",
                        style = LdrType.secondary,
                        color = colors.textSecondary,
                    )
                }
            },
        )
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(LdrSpacing.sm)) {
        Text(
            text = title,
            style = LdrType.secondary,
            fontWeight = FontWeight.Medium,
            color = LdrTheme.colors.textMuted,
            modifier = Modifier.padding(horizontal = LdrSpacing.xs),
        )
        content()
    }
}

private fun openBatteryOptimizationSettings(context: Context) {
    val batteryIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    val fallbackIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
    }
    runCatching { context.startActivity(batteryIntent) }
        .onFailure { runCatching { context.startActivity(fallbackIntent) } }
}

private fun requestPinCoupleWidget(context: Context): Boolean {
    val appWidgetManager = AppWidgetManager.getInstance(context)
    if (!appWidgetManager.isRequestPinAppWidgetSupported) return false
    val provider = ComponentName(context, CoupleWidgetReceiver::class.java)
    return appWidgetManager.requestPinAppWidget(provider, null, null)
}

private fun copySensitiveSecret(context: Context, label: String, secret: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText(label, secret)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        clip.description.extras = PersistableBundle().apply {
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
    }
    cm.setPrimaryClip(clip)
}
