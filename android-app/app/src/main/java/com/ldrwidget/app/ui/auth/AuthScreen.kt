package com.ldrwidget.app.ui.auth

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ldrwidget.app.ui.components.LdrPanel
import com.ldrwidget.app.ui.components.LdrPrimaryButton
import com.ldrwidget.app.ui.components.LdrSecondaryButton
import com.ldrwidget.app.ui.components.LdrTextField
import com.ldrwidget.app.ui.components.TwoDotConnectionMark
import com.ldrwidget.app.ui.theme.LdrMotion
import com.ldrwidget.app.ui.theme.LdrSpacing
import com.ldrwidget.app.ui.theme.LdrTheme
import com.ldrwidget.app.ui.theme.LdrType

@Composable
fun AuthScreen(viewModel: AuthViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val colors = LdrTheme.colors

    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }

    val alpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(durationMillis = LdrMotion.ENTER_MS, easing = LdrMotion.easeOut),
        label = "authAlpha",
    )
    val offsetY by animateDpAsState(
        targetValue = if (entered) 0.dp else 8.dp,
        animationSpec = tween(durationMillis = LdrMotion.ENTER_MS, easing = LdrMotion.easeOut),
        label = "authRise",
    )

    Scaffold(containerColor = colors.background) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = LdrSpacing.xxl, vertical = LdrSpacing.section)
                .graphicsLayer {
                    this.alpha = alpha
                    translationY = offsetY.toPx()
                },
            verticalArrangement = Arrangement.Center,
        ) {
            // Flat wordmark + signature two-dot connection mark
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(LdrSpacing.sm),
            ) {
                TwoDotConnectionMark(paired = true)
                Text(
                    text = "CloseBy",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary,
                )
            }

            Spacer(modifier = Modifier.height(LdrSpacing.xl))

            Text(
                text = "Ruang kecil di layar utama untuk kamu dan dia",
                style = LdrType.displaySerif,
                color = colors.textPrimary,
            )

            Spacer(modifier = Modifier.height(LdrSpacing.sm))

            Text(
                text = "Kirim foto harian, coretan tangan, mood, dan detak jantung dari jauh",
                style = LdrType.body,
                color = colors.textSecondary,
            )

            Spacer(modifier = Modifier.height(LdrSpacing.section))

            LdrPanel(padding = LdrSpacing.xl) {
                Column(verticalArrangement = Arrangement.spacedBy(LdrSpacing.md)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (state.isRegisterMode) "Buat akun" else "Masuk",
                            style = LdrType.sectionTitle,
                            color = colors.textPrimary,
                        )
                        Text(
                            text = if (state.isRegisterMode) "Sudah punya akun" else "Daftar baru",
                            style = LdrType.secondary,
                            fontWeight = FontWeight.Medium,
                            color = colors.accent,
                            modifier = Modifier
                                .clickable(enabled = !state.isLoading, onClick = viewModel::toggleMode)
                                .padding(vertical = LdrSpacing.xs),
                        )
                    }

                    Spacer(modifier = Modifier.height(LdrSpacing.xs))

                    if (state.isRegisterMode) {
                        LdrTextField(
                            value = state.displayName,
                            onValueChange = viewModel::onDisplayNameChange,
                            label = "Nama panggilan",
                            enabled = !state.isLoading,
                        )
                    }

                    LdrTextField(
                        value = state.email,
                        onValueChange = viewModel::onEmailChange,
                        label = "Email",
                        enabled = !state.isLoading,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    )

                    LdrTextField(
                        value = state.password,
                        onValueChange = viewModel::onPasswordChange,
                        label = "Password",
                        enabled = !state.isLoading,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )

                    if (!state.errorMessage.isNullOrBlank()) {
                        Text(
                            text = state.errorMessage.orEmpty(),
                            style = LdrType.secondary,
                            color = colors.negative,
                        )
                    }

                    Spacer(modifier = Modifier.height(LdrSpacing.xs))

                    LdrPrimaryButton(
                        onClick = viewModel::submitEmailAuth,
                        enabled = !state.isLoading,
                        loading = state.isLoading,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = if (state.isRegisterMode) "Buat akun" else "Masuk",
                            style = LdrType.body,
                            fontWeight = FontWeight.Medium,
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = LdrSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HorizontalDivider(modifier = Modifier.weight(1f), color = colors.hairline)
                        Text(
                            text = "atau",
                            style = LdrType.metaMono,
                            color = colors.textMuted,
                            modifier = Modifier.padding(horizontal = LdrSpacing.md),
                        )
                        HorizontalDivider(modifier = Modifier.weight(1f), color = colors.hairline)
                    }

                    LdrSecondaryButton(
                        onClick = { viewModel.signInWithGoogle(context) },
                        enabled = !state.isLoading,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Lanjutkan dengan Google",
                            style = LdrType.body,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}
