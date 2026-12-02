package ru.schoolwidget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import java.time.DayOfWeek
import java.time.LocalDateTime

// Строго чёрно-белая палитра.
private val White = ColorProvider(Color.White)
private val WhiteSoft = ColorProvider(Color(0xB3FFFFFF))
private val WhiteDim = ColorProvider(Color(0x66FFFFFF))
private val Black = ColorProvider(Color.Black)

class SchoolWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val now = LocalDateTime.now()

        val prefs = getAppWidgetState(context, PreferencesGlanceStateDefinition, id)
        val pinnedDay = prefs[WidgetKeys.PinnedDay]
        val pinnedUntil = prefs[WidgetKeys.PinnedUntil] ?: 0L
        val pinned = pinnedDay != null && pinnedUntil > System.currentTimeMillis()

        val dayView = if (pinned) {
            ScheduleEngine.dayView(DayOfWeek.of(pinnedDay!!), now)
        } else null
        val state = if (!pinned) ScheduleEngine.compute(now) else null

        // Каждый раз, когда виджет перерисовывается, ставим следующий будильник
        // (в режиме дня — ещё и таймер автовозврата).
        RefreshScheduler.schedule(context, now, if (pinned) pinnedUntil else null)

        provideContent {
            if (dayView != null) DayContent(dayView, now) else Content(state)
        }
    }
}

// ============================================================
//  Общая подложка
// ============================================================
@Composable
private fun Shell(modifier: GlanceModifier = GlanceModifier, content: @Composable () -> Unit) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(ImageProvider(R.drawable.widget_bg))
            .cornerRadius(28.dp)
            .padding(14.dp),
    ) {
        content()
    }
}

private fun iconText(slot: Slot): String =
    if (ScheduleData.SHOW_EMOJI) slot.lesson.emoji else slot.number.toString()

// ============================================================
//  Режим 1: «Следующий урок»
// ============================================================
@Composable
private fun Content(state: WidgetState?) {
    if (state == null) {
        Shell {
            Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "Уроков нет",
                    style = TextStyle(color = White, fontSize = 15.sp, fontWeight = FontWeight.Bold),
                )
            }
        }
        return
    }

    // Нажатие на виджет открывает расписание этого дня.
    Shell(
        GlanceModifier.clickable(
            actionRunCallback<ShowDayAction>(
                actionParametersOf(WidgetKeys.DayParam to state.date.dayOfWeek.value),
            ),
        ),
    ) {
        Lesson(state)
    }
}

@Composable
private fun Lesson(state: WidgetState) {
    // На низких виджетах влезает только 2 урока в панель «Дальше».
    val maxLater = if (LocalSize.current.height >= 140.dp) 3 else 2

    Row(
        modifier = GlanceModifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // ---------- Левая часть ----------
        Column(modifier = GlanceModifier.defaultWeight().fillMaxHeight()) {
            Text(
                "СЛЕДУЮЩИЙ УРОК",
                style = TextStyle(color = WhiteSoft, fontSize = 10.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
            Spacer(GlanceModifier.height(6.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = GlanceModifier
                        .size(44.dp)
                        .background(ImageProvider(R.drawable.icon_bg)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        iconText(state.next),
                        style = TextStyle(
                            color = Black,
                            fontSize = if (ScheduleData.SHOW_EMOJI) 24.sp else 22.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
                Spacer(GlanceModifier.width(10.dp))
                Column {
                    val hasRoom = state.next.lesson.rooms.isNotBlank()
                    Text(
                        state.next.lesson.subject,
                        style = TextStyle(
                            color = White,
                            fontSize = if (hasRoom) 15.sp else 13.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = if (hasRoom) 1 else 3,
                    )
                    if (hasRoom) {
                        Spacer(GlanceModifier.height(3.dp))
                        Box(
                            modifier = GlanceModifier
                                .background(ImageProvider(R.drawable.chip_bg))
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                "каб. ${state.next.lesson.rooms}",
                                style = TextStyle(color = White, fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            Spacer(GlanceModifier.defaultWeight())

            Text(
                ScheduleEngine.range(state.next.bell),
                style = TextStyle(color = White, fontSize = 24.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
            Text(
                state.dayLabel,
                style = TextStyle(color = WhiteSoft, fontSize = 14.sp, fontWeight = FontWeight.Medium),
                maxLines = 1,
            )
            Spacer(GlanceModifier.height(8.dp))

            // Точки: сколько уроков в дне и какой из них сейчас показан.
            Row(verticalAlignment = Alignment.CenterVertically) {
                for (i in 0 until state.totalInDay.coerceAtMost(10)) {
                    Image(
                        provider = ImageProvider(
                            if (i == state.indexInDay) R.drawable.dot_on else R.drawable.dot_off,
                        ),
                        contentDescription = null,
                        modifier = GlanceModifier.size(6.dp),
                    )
                    Spacer(GlanceModifier.width(5.dp))
                }
            }
        }

        Spacer(GlanceModifier.width(8.dp))

        // ---------- Правая панель «Дальше» ----------
        Column(
            modifier = GlanceModifier
                .width(136.dp)
                .fillMaxHeight()
                .background(ImageProvider(R.drawable.panel_bg))
                .padding(10.dp),
        ) {
            Text(
                "ДАЛЬШЕ",
                style = TextStyle(color = WhiteSoft, fontSize = 10.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
            Spacer(GlanceModifier.height(4.dp))

            val shown = state.later.take(maxLater)
            if (shown.isEmpty()) {
                Text(
                    "Это последний урок",
                    style = TextStyle(color = White, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                )
            } else {
                shown.forEach { slot ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            iconText(slot),
                            style = TextStyle(
                                color = WhiteSoft,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        Spacer(GlanceModifier.width(5.dp))
                        Text(
                            slot.lesson.short,
                            style = TextStyle(color = White, fontSize = 12.sp, fontWeight = FontWeight.Bold),
                            maxLines = 1,
                        )
                    }
                    Text(
                        if (slot.lesson.rooms.isBlank()) {
                            ScheduleEngine.time(slot.bell.start)
                        } else {
                            "${ScheduleEngine.time(slot.bell.start)} · каб. ${slot.lesson.rooms}"
                        },
                        style = TextStyle(color = WhiteSoft, fontSize = 9.sp, fontWeight = FontWeight.Medium),
                        maxLines = 1,
                    )
                    Spacer(GlanceModifier.height(4.dp))
                }
            }
        }
    }
}

// ============================================================
//  Режим 2: «Расписание дня» со стрелками ‹ ›
// ============================================================
@Composable
private fun DayContent(view: DayView, now: LocalDateTime) {
    val prev = ScheduleEngine.neighbor(view.day, -1)
    val next = ScheduleEngine.neighbor(view.day, +1)

    Shell {
        Column(modifier = GlanceModifier.fillMaxSize()) {
            // ----- Шапка: день слева, кнопки справа -----
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    view.name,
                    style = TextStyle(color = White, fontSize = 18.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
                if (view.label != null) {
                    Spacer(GlanceModifier.width(8.dp))
                    Text(
                        view.label,
                        style = TextStyle(color = WhiteSoft, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                        maxLines = 1,
                    )
                }
                Spacer(GlanceModifier.defaultWeight())
                RoundButton("‹", ShowDayAction::class.java, prev.value)
                Spacer(GlanceModifier.width(6.dp))
                RoundButton("›", ShowDayAction::class.java, next.value)
                Spacer(GlanceModifier.width(6.dp))
                RoundButton("✕", CloseDayAction::class.java, null)
            }

            Spacer(GlanceModifier.height(8.dp))

            // ----- Уроки в две колонки -----
            val half = (view.slots.size + 1) / 2
            Row(modifier = GlanceModifier.fillMaxWidth()) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    view.slots.take(half).forEach { SlotLine(it, view, now) }
                }
                Spacer(GlanceModifier.width(10.dp))
                Column(modifier = GlanceModifier.defaultWeight()) {
                    view.slots.drop(half).forEach { SlotLine(it, view, now) }
                }
            }
        }
    }
}

@Composable
private fun SlotLine(slot: Slot, view: DayView, now: LocalDateTime) {
    // Для сегодняшнего дня уже прошедшие уроки приглушаем.
    val isPast = view.label == "Сегодня" && slot.bell.end.isBefore(now.toLocalTime())
    val main = if (isPast) WhiteDim else White
    val soft = if (isPast) WhiteDim else WhiteSoft

    Row(
        modifier = GlanceModifier.padding(bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            iconText(slot),
            modifier = GlanceModifier.width(14.dp),
            style = TextStyle(color = soft, fontSize = 11.sp, fontWeight = FontWeight.Bold),
        )
        Text(
            ScheduleEngine.time(slot.bell.start),
            modifier = GlanceModifier.width(34.dp),
            style = TextStyle(color = soft, fontSize = 11.sp, fontWeight = FontWeight.Medium),
            maxLines = 1,
        )
        Text(
            slot.lesson.short,
            style = TextStyle(color = main, fontSize = 12.sp, fontWeight = FontWeight.Bold),
            maxLines = 1,
        )
    }
}

@Composable
private fun RoundButton(
    symbol: String,
    action: Class<out androidx.glance.appwidget.action.ActionCallback>,
    day: Int?,
) {
    val params = if (day != null) actionParametersOf(WidgetKeys.DayParam to day) else actionParametersOf()
    Box(
        modifier = GlanceModifier
            .size(30.dp)
            .background(ImageProvider(R.drawable.btn_bg))
            .clickable(actionRunCallback(action, params)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            symbol,
            style = TextStyle(color = White, fontSize = 16.sp, fontWeight = FontWeight.Bold),
        )
    }
}
