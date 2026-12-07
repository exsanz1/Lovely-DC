package com.ldrwidget.app.widget

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.ldrwidget.app.LdrApplication
import com.ldrwidget.app.MainActivity
import com.ldrwidget.app.R
import com.ldrwidget.app.data.model.WidgetState
import com.ldrwidget.app.util.ImageUtils
import com.ldrwidget.app.worker.WidgetSyncWorker
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CoupleWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(SIZE_2X2, SIZE_4X2),
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val dataStore = (context.applicationContext as LdrApplication).container.widgetDataStore
        val initialState = dataStore.getState()

        provideContent {
            val state by dataStore.stateFlow.collectAsState(initial = initialState)
            val bitmap = remember(state.localImagePath) {
                ImageUtils.loadSafeWidgetBitmap(
                    localPath = state.localImagePath,
                    maxDimension = ImageUtils.MAX_WIDGET_DIMENSION,
                )
            }

            GlanceTheme {
                val currentSize = LocalSize.current
                if (currentSize.width >= WIDE_BREAKPOINT) {
                    WideInstantPrintWidget(state = state, bitmap = bitmap)
                } else {
                    SquareInstantPrintWidget(state = state, bitmap = bitmap)
                }
            }
        }
    }

    /**
     * 2x2 Layout: soft Polaroid instant-print frame (20dp outer - 8dp padding = 12dp inner photo)
     * with unobstructed photograph and a sweet milk-paper caption margin underneath.
     */
    @Composable
    private fun SquareInstantPrintWidget(state: WidgetState, bitmap: Bitmap?) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .cornerRadius(20.dp)
                .background(ColorProvider(PAPER_FRAME))
                .clickable(actionStartActivity<MainActivity>())
                .padding(8.dp),
        ) {
            // Photo window (exact nested radius 20 - 8 = 12dp)
            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .defaultWeight()
                    .cornerRadius(12.dp)
                    .background(ColorProvider(PAPER_RAISED)),
                contentAlignment = Alignment.Center,
            ) {
                if (bitmap != null) {
                    Image(
                        provider = ImageProvider(bitmap),
                        contentDescription = "Momen terbaru pasangan",
                        contentScale = ContentScale.Crop,
                        modifier = GlanceModifier.fillMaxSize(),
                    )
                } else {
                    EmptyPrintGlyph(partnerName = state.partnerName)
                }
            }

            Spacer(modifier = GlanceModifier.height(8.dp))

            // Lower paper strip: caption + subtle berry heart mood tag on left, refresh on right
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    val primaryLine = state.caption.ifBlank {
                        if (bitmap != null) {
                            state.senderName.ifBlank { state.partnerName }
                        } else {
                            "Ketuk untuk kirim"
                        }
                    }
                    Text(
                        text = primaryLine,
                        maxLines = 1,
                        style = TextStyle(
                            color = ColorProvider(INK_PRIMARY),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                    if (state.partnerMood.isNotBlank()) {
                        Spacer(modifier = GlanceModifier.height(2.dp))
                        SoftBlushMoodTag(mood = state.partnerMood)
                    }
                }

                Spacer(modifier = GlanceModifier.width(8.dp))
                RefreshIconButton()
            }
        }
    }

    /**
     * 4x2 Layout: soft Polaroid card (20dp outer - 12dp padding = 8dp inner photo)
     * with photo on left and partner name, blush heart mood tag, caption, and time on right.
     */
    @Composable
    private fun WideInstantPrintWidget(state: WidgetState, bitmap: Bitmap?) {
        Row(
            modifier = GlanceModifier
                .fillMaxSize()
                .cornerRadius(20.dp)
                .background(ColorProvider(PAPER_FRAME))
                .clickable(actionStartActivity<MainActivity>())
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left: Square photo print (exact nested radius 20 - 12 = 8dp)
            Box(
                modifier = GlanceModifier
                    .fillMaxHeight()
                    .width(120.dp)
                    .cornerRadius(8.dp)
                    .background(ColorProvider(PAPER_RAISED)),
                contentAlignment = Alignment.Center,
            ) {
                if (bitmap != null) {
                    Image(
                        provider = ImageProvider(bitmap),
                        contentDescription = "Foto pasangan",
                        contentScale = ContentScale.Crop,
                        modifier = GlanceModifier.fillMaxSize(),
                    )
                } else {
                    CoupleHeartGlyph()
                }
            }

            Spacer(modifier = GlanceModifier.width(12.dp))

            // Right: Partner metadata, soft blush mood tag, caption, and timestamp
            Column(
                modifier = GlanceModifier
                    .defaultWeight()
                    .fillMaxHeight(),
                verticalAlignment = Alignment.Top,
            ) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = state.partnerName.ifBlank { "CloseBy" },
                        maxLines = 1,
                        modifier = GlanceModifier.defaultWeight(),
                        style = TextStyle(
                            color = ColorProvider(INK_PRIMARY),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                    RefreshIconButton()
                }

                if (state.partnerMood.isNotBlank()) {
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    SoftBlushMoodTag(mood = state.partnerMood)
                }

                Spacer(modifier = GlanceModifier.height(8.dp))

                Text(
                    text = state.caption.ifBlank {
                        if (bitmap != null) {
                            "Dari ${state.senderName.ifBlank { state.partnerName }}"
                        } else {
                            "Ketuk untuk kirim momen"
                        }
                    },
                    maxLines = 2,
                    style = TextStyle(
                        color = ColorProvider(INK_SECONDARY),
                        fontSize = 12.sp,
                    ),
                )

                Spacer(modifier = GlanceModifier.defaultWeight())

                val latestTs = maxOf(state.momentCreatedAt, state.partnerMoodUpdatedAt)
                if (latestTs > 0L) {
                    Text(
                        text = formatTime(latestTs),
                        maxLines = 1,
                        style = TextStyle(
                            color = ColorProvider(INK_MUTED),
                            fontSize = 11.sp,
                        ),
                    )
                }
            }
        }
    }

    @Composable
    private fun SoftBlushMoodTag(mood: String) {
        Row(
            modifier = GlanceModifier
                .cornerRadius(6.dp)
                .background(ColorProvider(BLUSH_SOFT))
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_notification_heart),
                contentDescription = null,
                colorFilter = ColorFilter.tint(ColorProvider(ACCENT_BERRY)),
                modifier = GlanceModifier.size(10.dp),
            )
            Spacer(modifier = GlanceModifier.width(4.dp))
            Text(
                text = mood,
                maxLines = 1,
                style = TextStyle(
                    color = ColorProvider(ACCENT_BERRY),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                ),
            )
        }
    }

    @Composable
    private fun CoupleHeartGlyph() {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = GlanceModifier
                    .size(6.dp)
                    .cornerRadius(3.dp)
                    .background(ColorProvider(INK_PRIMARY)),
            ) {}
            Spacer(modifier = GlanceModifier.width(4.dp))
            Image(
                provider = ImageProvider(R.drawable.ic_notification_heart),
                contentDescription = null,
                colorFilter = ColorFilter.tint(ColorProvider(ACCENT_BERRY)),
                modifier = GlanceModifier.size(14.dp),
            )
            Spacer(modifier = GlanceModifier.width(4.dp))
            Box(
                modifier = GlanceModifier
                    .size(6.dp)
                    .cornerRadius(3.dp)
                    .background(ColorProvider(ACCENT_BERRY)),
            ) {}
        }
    }

    @Composable
    private fun EmptyPrintGlyph(partnerName: String) {
        Column(
            modifier = GlanceModifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CoupleHeartGlyph()
            Spacer(modifier = GlanceModifier.height(8.dp))
            Text(
                text = partnerName.ifBlank { "CloseBy" },
                maxLines = 1,
                style = TextStyle(
                    color = ColorProvider(INK_SECONDARY),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                ),
            )
        }
    }

    @Composable
    private fun RefreshIconButton() {
        Box(
            modifier = GlanceModifier
                .size(24.dp)
                .cornerRadius(8.dp)
                .background(ColorProvider(PAPER_RAISED))
                .clickable(actionRunCallback<RefreshWidgetAction>()),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_widget_refresh),
                contentDescription = "Sinkronkan widget",
                colorFilter = ColorFilter.tint(ColorProvider(INK_MUTED)),
                modifier = GlanceModifier.size(14.dp),
            )
        }
    }

    private fun formatTime(epochMillis: Long): String {
        val formatter = SimpleDateFormat("HH:mm", Locale.getDefault())
        return formatter.format(Date(epochMillis))
    }

    companion object {
        private val SIZE_2X2 = DpSize(120.dp, 120.dp)
        private val SIZE_4X2 = DpSize(260.dp, 120.dp)
        private val WIDE_BREAKPOINT = 210.dp

        private val PAPER_FRAME = Color(0xFFFFFFFF)
        private val PAPER_RAISED = Color(0xFFF7ECEA)
        private val BLUSH_SOFT = Color(0xFFFCECEF)
        private val INK_PRIMARY = Color(0xFF2D2124)
        private val INK_SECONDARY = Color(0xFF6B575C)
        private val INK_MUTED = Color(0xFF836E73)
        private val ACCENT_BERRY = Color(0xFFC84B66)
    }
}

class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        WidgetSyncWorker.enqueueFirestoreRefresh(context.applicationContext)
    }
}
