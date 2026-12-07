package com.ldrwidget.app.ui.home

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.ldrwidget.app.data.model.MomentHistoryItem
import com.ldrwidget.app.data.model.MomentType
import com.ldrwidget.app.data.model.MoodPresets
import com.ldrwidget.app.ui.components.CuteEmptyEnvelopeArt
import com.ldrwidget.app.ui.components.LdrPrimaryButton
import com.ldrwidget.app.ui.components.LdrSecondaryButton
import com.ldrwidget.app.ui.components.LdrTextField
import com.ldrwidget.app.ui.components.TwoDotConnectionMark
import com.ldrwidget.app.ui.components.WashiTapeStrip
import com.ldrwidget.app.ui.components.moodOutlinedIcon
import com.ldrwidget.app.ui.components.tactilePress
import com.ldrwidget.app.ui.theme.LdrMotion
import com.ldrwidget.app.ui.theme.LdrRadius
import com.ldrwidget.app.ui.theme.LdrSpacing
import com.ldrwidget.app.ui.theme.LdrTheme
import com.ldrwidget.app.ui.theme.LdrType
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenDoodle: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }
    val colors = LdrTheme.colors

    var pendingImageUri by remember { mutableStateOf<Uri?>(null) }
    var captionDraft by remember { mutableStateOf("") }
    var cameraTempUri by remember { mutableStateOf<Uri?>(null) }
    var previewHistoryItem by remember { mutableStateOf<MomentHistoryItem?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = {},
    )
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(state.feedbackMessage) {
        val msg = state.feedbackMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearFeedback()
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            captionDraft = ""
            pendingImageUri = uri
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        if (success && cameraTempUri != null) {
            captionDraft = ""
            pendingImageUri = cameraTempUri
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
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = state.partnerName,
                            style = LdrType.headerSerif,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(LdrSpacing.sm),
                        ) {
                            TwoDotConnectionMark(
                                paired = true,
                                width = 20.dp,
                                dotSize = 4.dp,
                            )
                            val partnerMood = state.partnerMood
                            if (partnerMood != null) {
                                Text(
                                    text = partnerMood.mood,
                                    style = LdrType.secondary,
                                    color = colors.textSecondary,
                                )
                                Text(
                                    text = formatTime(partnerMood.updatedAtMillis),
                                    style = LdrType.metaMono,
                                    color = colors.textMuted,
                                )
                            } else {
                                Text(
                                    text = "Terhubung",
                                    style = LdrType.secondary,
                                    color = colors.textMuted,
                                )
                            }
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Pengaturan",
                            tint = colors.textMuted,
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
            // 1. Primary Moment: Framed Instant Print (clean image, quiet paper margin below)
            FramedInstantPrint(
                state = state,
                isSending = state.isSendingMoment,
            )

            // 2. Capture & Heartbeat Controls (grouped closer together than section gaps)
            Column(verticalArrangement = Arrangement.spacedBy(LdrSpacing.md)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(LdrSpacing.sm),
                ) {
                    LdrPrimaryButton(
                        onClick = {
                            val uri = createTempCameraUri(context)
                            cameraTempUri = uri
                            takePictureLauncher.launch(uri)
                        },
                        enabled = !state.isSendingMoment,
                        modifier = Modifier.weight(1.3f),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PhotoCamera,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Kamera",
                            style = LdrType.body,
                            fontWeight = FontWeight.Medium,
                        )
                    }

                    LdrSecondaryButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        enabled = !state.isSendingMoment,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PhotoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Galeri",
                            style = LdrType.body,
                            fontWeight = FontWeight.Medium,
                        )
                    }

                    LdrSecondaryButton(
                        onClick = onOpenDoodle,
                        enabled = !state.isSendingMoment,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Draw,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Coretan",
                            style = LdrType.body,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                // Compact Heartbeat Signal Strip (carries the single cinnabar accent CTA)
                HeartbeatSignalRow(
                    partnerName = state.partnerName,
                    isSending = state.isSendingPoke,
                    onSendPoke = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.sendPoke()
                    },
                )
            }

            // 3. Status Mood Selector (no emojis, outlined icon set, 8dp radius chips)
            Column(verticalArrangement = Arrangement.spacedBy(LdrSpacing.md)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Status kamu",
                        style = LdrType.sectionTitle,
                        color = colors.textPrimary,
                    )
                    state.myMood?.let { mood ->
                        Text(
                            text = formatTime(mood.updatedAtMillis),
                            style = LdrType.metaMono,
                            color = colors.textMuted,
                        )
                    }
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(LdrSpacing.sm),
                ) {
                    items(MoodPresets.items, key = { it.label }) { preset ->
                        val isSelected = state.myMood?.mood.equals(preset.label, ignoreCase = true)
                        MoodOptionChip(
                            label = preset.label,
                            selected = isSelected,
                            enabled = state.updatingMoodLabel == null,
                            onClick = { viewModel.updateMyMood(preset.label) },
                        )
                    }
                }
            }

            // 4. Archive Strip (mini instant print frames + quiet tabular count)
            if (state.recentMoments.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(LdrSpacing.md)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Arsip",
                            style = LdrType.sectionTitle,
                            color = colors.textPrimary,
                        )
                        Text(
                            text = "${state.recentMoments.size} cetak",
                            style = LdrType.metaMono,
                            color = colors.textMuted,
                        )
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(LdrSpacing.md),
                        modifier = Modifier.padding(vertical = LdrSpacing.xs),
                    ) {
                        itemsIndexed(state.recentMoments, key = { _, item -> item.id }) { index, item ->
                            MiniArchivePrint(
                                item = item,
                                tiltDegrees = if (index % 2 == 0) -1.4f else 1.4f,
                                onClick = { previewHistoryItem = item },
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(LdrSpacing.lg))
        }
    }

    // Photo Caption Dialog before Cloudinary upload
    pendingImageUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingImageUri = null },
            containerColor = colors.surface,
            shape = RoundedCornerShape(LdrRadius.card),
            title = {
                Text(
                    text = "Kirim ke bingkai",
                    style = LdrType.sectionTitle,
                    color = colors.textPrimary,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(LdrSpacing.md)) {
                    AsyncImage(
                        model = uri,
                        contentDescription = "Pratinjau foto",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(LdrRadius.chip))
                            .border(BorderStroke(1.dp, colors.hairline), RoundedCornerShape(LdrRadius.chip)),
                    )
                    LdrTextField(
                        value = captionDraft,
                        onValueChange = { captionDraft = it.take(40) },
                        label = "Catatan singkat",
                        supportingText = {
                            Text(
                                text = "${captionDraft.length}/40",
                                style = LdrType.metaMono,
                                color = colors.textMuted,
                            )
                        },
                    )
                }
            },
            confirmButton = {
                LdrPrimaryButton(
                    onClick = {
                        val chosenUri = uri
                        val chosenCaption = captionDraft
                        pendingImageUri = null
                        viewModel.sendPhotoFromUri(chosenUri, chosenCaption)
                    },
                    height = 40.dp,
                ) {
                    Text(
                        text = "Kirim",
                        style = LdrType.body,
                        fontWeight = FontWeight.Medium,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingImageUri = null }) {
                    Text(
                        text = "Batal",
                        style = LdrType.body,
                        color = colors.textSecondary,
                    )
                }
            },
        )
    }

    // Archive Print Detail Dialog
    previewHistoryItem?.let { item ->
        val sender = if (item.senderUid == state.myUid) {
            state.myProfile?.displayName ?: "Kamu"
        } else {
            state.partnerName
        }

        AlertDialog(
            onDismissRequest = { previewHistoryItem = null },
            containerColor = colors.surface,
            shape = RoundedCornerShape(LdrRadius.card),
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = sender,
                        style = LdrType.sectionTitle,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = formatDateTime(item.createdAtMillis),
                        style = LdrType.metaMono,
                        color = colors.textMuted,
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(LdrSpacing.md)) {
                    AsyncImage(
                        model = item.imageUrl,
                        contentDescription = item.caption,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(LdrRadius.chip))
                            .border(BorderStroke(1.dp, colors.hairline), RoundedCornerShape(LdrRadius.chip)),
                    )
                    if (!item.caption.isNullOrBlank()) {
                        Text(
                            text = item.caption,
                            style = LdrType.body,
                            color = colors.textPrimary,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { previewHistoryItem = null }) {
                    Text(
                        text = "Tutup",
                        style = LdrType.body,
                        color = colors.textPrimary,
                    )
                }
            },
        )
    }
}

/**
 * Hero moment: cute Polaroid instant-print frame pinned with pastel washi tape
 * (20dp outer - 12dp paper padding = 8dp inner photo). Keeps the image unobstructed.
 */
@Composable
private fun FramedInstantPrint(
    state: HomeUiState,
    isSending: Boolean,
) {
    val colors = LdrTheme.colors
    val latest = state.latestMoment
    val outerShape = RoundedCornerShape(LdrRadius.card)
    val innerPhotoShape = RoundedCornerShape(LdrRadius.innerPhoto)

    val frameModifier = if (colors.isDark) {
        Modifier
            .fillMaxWidth()
            .padding(top = LdrSpacing.sm)
            .clip(outerShape)
            .background(colors.printFrame)
            .border(BorderStroke(1.dp, colors.hairline), outerShape)
    } else {
        Modifier
            .fillMaxWidth()
            .padding(top = LdrSpacing.sm)
            .shadow(
                elevation = 8.dp,
                shape = outerShape,
                ambientColor = Color(0x142D2124),
                spotColor = Color(0x142D2124),
            )
            .clip(outerShape)
            .background(colors.printFrame)
            .border(BorderStroke(1.dp, colors.hairline), outerShape)
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = frameModifier.padding(LdrSpacing.md),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.06f)
                    .clip(innerPhotoShape)
                    .background(colors.raised)
                    .border(BorderStroke(1.dp, colors.hairline), innerPhotoShape),
                contentAlignment = Alignment.Center,
            ) {
                if (latest != null && latest.imageUrl.isNotBlank()) {
                    AsyncImage(
                        model = latest.imageUrl,
                        contentDescription = "Momen terbaru",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Column(
                        modifier = Modifier.padding(LdrSpacing.xxl),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(LdrSpacing.sm),
                    ) {
                        CuteEmptyEnvelopeArt()
                        Spacer(modifier = Modifier.height(LdrSpacing.xs))
                        Text(
                            text = "Belum ada kiriman",
                            style = LdrType.sectionTitle,
                            color = colors.textPrimary,
                        )
                        Text(
                            text = "Kirim foto atau coretan pertama untuk ${state.partnerName}",
                            style = LdrType.secondary,
                            color = colors.textSecondary,
                        )
                    }
                }

                if (isSending) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0x992D2124)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(LdrSpacing.sm),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.dp,
                                color = Color(0xFFFFFFFF),
                            )
                            Text(
                                text = "Mengirim ke bingkai",
                                style = LdrType.secondary,
                                color = Color(0xFFFFFFFF),
                            )
                        }
                    }
                }
            }

            // Lower paper print margin: caption + tabular metadata
            Spacer(modifier = Modifier.height(LdrSpacing.md))

            val senderName = when {
                latest == null -> null
                latest.senderUid == state.myUid -> state.myProfile?.displayName ?: "Kamu"
                else -> state.partnerName
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = LdrSpacing.xs, vertical = LdrSpacing.xs),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(LdrSpacing.xs),
                ) {
                    if (latest != null) {
                        if (!latest.caption.isNullOrBlank()) {
                            Text(
                                text = latest.caption,
                                style = LdrType.body,
                                fontWeight = FontWeight.Medium,
                                color = colors.printInk,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        val typeLabel = if (latest.type == MomentType.DOODLE) "Coretan" else "Foto"
                        Text(
                            text = "$typeLabel dari $senderName",
                            style = LdrType.secondary,
                            color = colors.printMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        Text(
                            text = "Bingkai ${state.partnerName}",
                            style = LdrType.secondary,
                            color = colors.printMuted,
                        )
                    }
                }

                if (latest != null && latest.createdAtMillis > 0L) {
                    Spacer(modifier = Modifier.width(LdrSpacing.md))
                    Text(
                        text = formatTime(latest.createdAtMillis),
                        style = LdrType.metaMono,
                        color = colors.printMuted,
                    )
                }
            }
        }

        // Cute pastel washi-tape strip pinning the top edge of the Polaroid
        WashiTapeStrip(modifier = Modifier.align(Alignment.TopCenter))
    }
}

@Composable
private fun HeartbeatSignalRow(
    partnerName: String,
    isSending: Boolean,
    onSendPoke: () -> Unit,
) {
    val colors = LdrTheme.colors
    val shape = RoundedCornerShape(LdrRadius.card)
    var pulseTick by remember { mutableStateOf(false) }

    LaunchedEffect(pulseTick) {
        if (pulseTick) {
            delay(180)
            pulseTick = false
        }
    }

    val heartScale by animateFloatAsState(
        targetValue = if (pulseTick) 1.2f else 1f,
        animationSpec = tween(durationMillis = LdrMotion.FAST_MS, easing = LdrMotion.easeOut),
        label = "heartPop",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.peachSoft)
            .border(BorderStroke(1.dp, colors.hairline), shape)
            .padding(horizontal = LdrSpacing.lg, vertical = LdrSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(LdrSpacing.md),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(colors.surface)
                .border(BorderStroke(1.dp, colors.hairline), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Favorite,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier
                    .size(18.dp)
                    .graphicsLayer {
                        scaleX = heartScale
                        scaleY = heartScale
                    },
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "Kirim detak jantung",
                style = LdrType.body,
                fontWeight = FontWeight.Medium,
                color = colors.textPrimary,
            )
            Text(
                text = "Biar $partnerName tahu kamu mikirin dia",
                style = LdrType.secondary,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        LdrPrimaryButton(
            onClick = {
                pulseTick = true
                onSendPoke()
            },
            enabled = !isSending,
            loading = isSending,
            height = 36.dp,
            containerColor = colors.accent,
            contentColor = colors.accentOnFill,
        ) {
            Text(
                text = "Kirim",
                style = LdrType.secondary,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun MoodOptionChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = LdrTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(LdrRadius.chip)
    val bg by animateColorAsState(
        targetValue = if (selected) colors.accentSoft else colors.surface,
        animationSpec = tween(durationMillis = LdrMotion.FAST_MS, easing = LdrMotion.easeOut),
        label = "moodBg",
    )
    val border by animateColorAsState(
        targetValue = if (selected) colors.accent else colors.hairline,
        animationSpec = tween(durationMillis = LdrMotion.FAST_MS, easing = LdrMotion.easeOut),
        label = "moodBorder",
    )
    val iconTint = if (selected) colors.accent else colors.textMuted
    val textColor = if (selected) colors.textPrimary else colors.textSecondary

    Row(
        modifier = Modifier
            .height(36.dp)
            .tactilePress(interactionSource, enabled)
            .clip(shape)
            .background(bg)
            .border(BorderStroke(1.dp, border), shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = LdrSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(LdrSpacing.sm),
    ) {
        Icon(
            imageVector = moodOutlinedIcon(label),
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            style = LdrType.secondary,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = textColor,
        )
    }
}

@Composable
private fun MiniArchivePrint(
    item: MomentHistoryItem,
    tiltDegrees: Float,
    onClick: () -> Unit,
) {
    val colors = LdrTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val outerShape = RoundedCornerShape(LdrRadius.chip)
    val innerShape = RoundedCornerShape(LdrRadius.tag) // 12dp - 4dp padding = 8dp

    Column(
        modifier = Modifier
            .width(88.dp)
            .rotate(tiltDegrees)
            .tactilePress(interactionSource)
            .clip(outerShape)
            .background(colors.printFrame)
            .border(BorderStroke(1.dp, colors.hairline), outerShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(LdrSpacing.xs),
        verticalArrangement = Arrangement.spacedBy(LdrSpacing.xs),
    ) {
        AsyncImage(
            model = item.imageUrl,
            contentDescription = item.caption,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(innerShape)
                .background(colors.raised),
        )
        Text(
            text = formatTime(item.createdAtMillis),
            style = LdrType.metaMono,
            color = colors.printMuted,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}

private fun createTempCameraUri(context: Context): Uri {
    val dir = File(context.cacheDir, "camera").apply { mkdirs() }
    val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}

private fun formatTime(epochMillis: Long): String {
    if (epochMillis <= 0L) return ""
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochMillis))
}

private fun formatDateTime(epochMillis: Long): String {
    if (epochMillis <= 0L) return ""
    return SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(Date(epochMillis))
}
