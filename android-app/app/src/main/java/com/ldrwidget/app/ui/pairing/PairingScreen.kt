package com.ldrwidget.app.ui.pairing

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ldrwidget.app.ui.components.DashedTicketDivider
import com.ldrwidget.app.ui.components.LdrPanel
import com.ldrwidget.app.ui.components.LdrPrimaryButton
import com.ldrwidget.app.ui.components.LdrSecondaryButton
import com.ldrwidget.app.ui.components.LdrTextField
import com.ldrwidget.app.ui.components.TwoDotConnectionMark
import com.ldrwidget.app.ui.theme.LdrRadius
import com.ldrwidget.app.ui.theme.LdrSpacing
import com.ldrwidget.app.ui.theme.LdrTheme
import com.ldrwidget.app.ui.theme.LdrType
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PairingScreen(
    viewModel: PairingViewModel,
    existingInviteCode: String?,
    partnerLeftNotice: String? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val colors = LdrTheme.colors

    LaunchedEffect(existingInviteCode) {
        viewModel.syncExistingInviteCode(existingInviteCode)
    }

    LaunchedEffect(partnerLeftNotice) {
        if (!partnerLeftNotice.isNullOrBlank()) {
            snackbarHostState.showSnackbar(partnerLeftNotice)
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(LdrSpacing.md),
                    ) {
                        TwoDotConnectionMark(paired = false)
                        Text(
                            text = "Hubungkan ruang",
                            style = LdrType.headerSerif,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::signOut) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Logout,
                            contentDescription = "Keluar",
                            tint = colors.textMuted,
                            modifier = Modifier.size(18.dp),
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
                .padding(horizontal = LdrSpacing.xxl, vertical = LdrSpacing.md),
        ) {
            Text(
                text = "Satu ruang privat hanya untuk dua perangkat",
                style = LdrType.body,
                color = colors.textSecondary,
            )

            Spacer(modifier = Modifier.height(LdrSpacing.xl))

            // Quiet segmented control with nested radius (outer 10dp - 4dp padding = 6dp inner)
            PairingSegmentedControl(
                selectedTab = state.selectedTab,
                onSelect = viewModel::selectTab,
            )

            Spacer(modifier = Modifier.height(LdrSpacing.xl))

            if (state.selectedTab == 0) {
                CreateCodeTab(
                    code = state.activeInviteCode,
                    isLoading = state.isLoading,
                    statusMessage = state.statusMessage,
                    errorMessage = state.errorMessage,
                    onGenerate = viewModel::generateOrRefreshCode,
                    onCopy = { code ->
                        clipboard.setText(AnnotatedString(code))
                        scope.launch {
                            snackbarHostState.showSnackbar("Kode $code disalin")
                        }
                    },
                    onShare = { code ->
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(
                                Intent.EXTRA_TEXT,
                                "Gabung ke ruang CloseBy kita dengan kode: $code",
                            )
                        }
                        context.startActivity(Intent.createChooser(intent, "Bagikan kode ruang"))
                    },
                )
            } else {
                JoinCodeTab(
                    inputCode = state.inputCode,
                    isLoading = state.isLoading,
                    errorMessage = state.errorMessage,
                    onCodeChange = viewModel::onInputCodeChange,
                    onJoin = viewModel::joinWithCode,
                )
            }
        }
    }
}

@Composable
private fun PairingSegmentedControl(
    selectedTab: Int,
    onSelect: (Int) -> Unit,
) {
    val colors = LdrTheme.colors
    val outerShape = RoundedCornerShape(LdrRadius.control)
    val innerShape = RoundedCornerShape(LdrRadius.tag)
    val labels = listOf("Buat kode", "Masukkan kode")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(outerShape)
            .background(colors.raised)
            .border(BorderStroke(1.dp, colors.hairline), outerShape)
            .padding(LdrSpacing.xs),
        horizontalArrangement = Arrangement.spacedBy(LdrSpacing.xs),
    ) {
        labels.forEachIndexed { index, label ->
            val selected = selectedTab == index
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(innerShape)
                    .background(if (selected) colors.surface else colors.raised)
                    .then(
                        if (selected) {
                            Modifier.border(BorderStroke(1.dp, colors.hairline), innerShape)
                        } else {
                            Modifier
                        },
                    )
                    .clickable { onSelect(index) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = LdrType.body,
                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                    color = if (selected) colors.textPrimary else colors.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun CreateCodeTab(
    code: String?,
    isLoading: Boolean,
    statusMessage: String?,
    errorMessage: String?,
    onGenerate: () -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
) {
    val colors = LdrTheme.colors

    LdrPanel(padding = LdrSpacing.xl) {
        Column(verticalArrangement = Arrangement.spacedBy(LdrSpacing.lg)) {
            if (!code.isNullOrBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Tiket ruang",
                        style = LdrType.sectionTitle,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "Berlaku 24 jam",
                        style = LdrType.metaMono,
                        color = colors.textMuted,
                    )
                }

                DashedTicketDivider()

                // Soft blush couple ticket box for 6-char tabular code
                val codeShape = RoundedCornerShape(LdrRadius.chip)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(codeShape)
                        .background(colors.accentSoft)
                        .border(BorderStroke(1.dp, colors.accent.copy(alpha = 0.25f)), codeShape)
                        .padding(vertical = LdrSpacing.xl),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = code.chunked(3).joinToString(" "),
                        style = LdrType.codeDisplay,
                        color = colors.accent,
                    )
                }

                Text(
                    text = statusMessage ?: "Menunggu pasangan memasukkan kode ini",
                    style = LdrType.secondary,
                    color = colors.textSecondary,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(LdrSpacing.sm),
                ) {
                    LdrSecondaryButton(
                        onClick = { onCopy(code) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Salin",
                            style = LdrType.body,
                            fontWeight = FontWeight.Medium,
                        )
                    }

                    LdrPrimaryButton(
                        onClick = { onShare(code) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Bagikan",
                            style = LdrType.body,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .clip(RoundedCornerShape(LdrRadius.tag))
                        .clickable(enabled = !isLoading, onClick = onGenerate)
                        .padding(horizontal = LdrSpacing.md, vertical = LdrSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(LdrSpacing.sm),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = null,
                        tint = colors.textMuted,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Buat kode baru",
                        style = LdrType.secondary,
                        color = colors.textSecondary,
                    )
                }
            } else {
                Text(
                    text = "Buat kode 6 karakter lalu kirim ke pasangan untuk menghubungkan widget kalian",
                    style = LdrType.body,
                    color = colors.textSecondary,
                )

                LdrPrimaryButton(
                    onClick = onGenerate,
                    enabled = !isLoading,
                    loading = isLoading,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Buat kode ruang",
                        style = LdrType.body,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    style = LdrType.secondary,
                    color = colors.negative,
                )
            }
        }
    }
}

@Composable
private fun JoinCodeTab(
    inputCode: String,
    isLoading: Boolean,
    errorMessage: String?,
    onCodeChange: (String) -> Unit,
    onJoin: () -> Unit,
) {
    val colors = LdrTheme.colors

    LdrPanel(padding = LdrSpacing.xl) {
        Column(verticalArrangement = Arrangement.spacedBy(LdrSpacing.lg)) {
            Text(
                text = "Masukkan 6 karakter kode dari pasangan",
                style = LdrType.body,
                color = colors.textSecondary,
            )

            LdrTextField(
                value = inputCode,
                onValueChange = onCodeChange,
                label = "Kode ruang",
                enabled = !isLoading,
            )

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    style = LdrType.secondary,
                    color = colors.negative,
                )
            }

            LdrPrimaryButton(
                onClick = onJoin,
                enabled = !isLoading && inputCode.length == 6,
                loading = isLoading,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Link,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Hubungkan",
                    style = LdrType.body,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}
