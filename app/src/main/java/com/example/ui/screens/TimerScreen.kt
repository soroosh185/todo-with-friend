package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ActiveTimerState
import com.example.data.model.SegahSnapshot
import com.example.data.model.StudyLog
import com.example.domain.JalaliCalendar
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalSegahPalette
import com.example.ui.theme.TabularNumberStyle

@Composable
fun TimerScreen(
    snapshot: SegahSnapshot,
    timer: ActiveTimerState,
    onSelectMode: (Boolean, Int) -> Unit,
    onSelectSubject: (String) -> Unit,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onOpenSaveDialog: () -> Unit,
    onDismissSaveDialog: () -> Unit,
    onStop: () -> Unit,
    onSaveTimerNote: (String) -> Unit,
    onDiscardTimer: () -> Unit,
    onEditLog: (StudyLog) -> Unit,
    onDeleteLog: (String) -> Unit
) {
    val p = LocalSegahPalette.current
    val meId = snapshot.user.memberId
    var customPomoText by remember(timer.pomodoroMinutes) { mutableStateOf(timer.pomodoroMinutes.toString()) }
    var saveNote by remember { mutableStateOf("") }

    val displaySeconds = if (timer.isPomodoro) {
        (timer.pomodoroMinutes * 60L - timer.elapsedSeconds).coerceAtLeast(0L)
    } else {
        timer.elapsedSeconds
    }
    val progress = if (timer.isPomodoro) {
        (timer.elapsedSeconds.toFloat() / (timer.pomodoroMinutes * 60f).coerceAtLeast(60f)).coerceIn(0f, 1f)
    } else {
        ((timer.elapsedSeconds % 3600L) / 3600f)
    }

    val membersById = remember(snapshot.members) { snapshot.members.associateBy { it.id } }
    val subjectsById = remember(snapshot.subjects) { snapshot.subjects.associateBy { it.id } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ThemedCard(contentPadding = PaddingValues(18.dp)) {
                // Clean segmented mode toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(p.surfaceVariant)
                        .padding(4.dp)
                ) {
                    listOf(false to "کرنومتر", true to "پومودورو").forEach { (isPomo, label) ->
                        val active = timer.isPomodoro == isPomo
                        Surface(
                            onClick = { if (!timer.isRunning) onSelectMode(isPomo, timer.pomodoroMinutes) },
                            shape = RoundedCornerShape(9.dp),
                            color = if (active) p.surface else p.surfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) p.textPrimary else p.textSecondary
                                )
                            }
                        }
                    }
                }

                if (timer.isPomodoro && !timer.isRunning) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = customPomoText,
                        onValueChange = { raw ->
                            val clean = raw.filter(Char::isDigit).take(3)
                            customPomoText = clean
                            clean.toIntOrNull()?.let { onSelectMode(true, it) }
                        },
                        label = { Text("مدت پومودورو (دقیقه)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    snapshot.subjects.forEach { subj ->
                        val selected = timer.subjectId == subj.id
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectSubject(subj.id) },
                            label = { Text(subj.name) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = p.primarySoft,
                                selectedLabelColor = p.primary
                            ),
                            modifier = Modifier.height(44.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))
                Box(
                    modifier = Modifier
                        .size(210.dp)
                        .align(Alignment.CenterHorizontally),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        progress = { if (timer.isRunning || timer.isPaused) progress else 0f },
                        modifier = Modifier.fillMaxSize(),
                        strokeWidth = 8.dp,
                        color = p.primary,
                        trackColor = p.surfaceVariant
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = JalaliCalendar.formatTimerClock(displaySeconds),
                            style = TabularNumberStyle.copy(
                                fontSize = 42.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.textPrimary
                            )
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = when {
                                timer.isRunning && !timer.isPaused -> "در حال ثبت زنده"
                                timer.isPaused -> "متوقف"
                                else -> "آماده شروع"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (timer.isRunning && !timer.isPaused) p.success else p.textSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))
                when {
                    timer.isPaused -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = onStart,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .testTag("timer_resume_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = p.primary)
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("ادامه")
                                }
                                FilledTonalButton(
                                    onClick = onOpenSaveDialog,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .testTag("timer_pause_save_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = p.success.copy(alpha = 0.14f),
                                        contentColor = p.success
                                    )
                                ) {
                                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("ثبت جلسه", fontWeight = FontWeight.Bold)
                                }
                            }
                            TextButton(
                                onClick = onDiscardTimer,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("timer_discard_button")
                            ) {
                                Icon(Icons.Outlined.Close, contentDescription = null, tint = p.danger, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("لغو بدون ثبت", color = p.danger)
                            }
                        }
                    }
                    timer.isRunning -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onPause,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("timer_pause_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Filled.Pause, contentDescription = null, tint = p.textPrimary, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("مکث", color = p.textPrimary)
                            }
                            Button(
                                onClick = onStop,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("timer_stop_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = p.primary)
                            ) {
                                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("پایان و ثبت")
                            }
                        }
                    }
                    else -> {
                        Button(
                            onClick = onStart,
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .height(52.dp)
                                .widthIn(min = 180.dp)
                                .testTag("timer_start_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = p.primary)
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("شروع تمرکز")
                        }
                    }
                }
            }
        }

        // Clean grouped recent logs
        item {
            SectionHeader(title = "تاریخچه جلسات")
            val logs = snapshot.studyLogs.take(30)
            if (logs.isEmpty()) {
                ThemedCard {
                    EmptyStateCard(
                        icon = Icons.Outlined.History,
                        title = "هنوز گزارشی ثبت نشده",
                        subtitle = "جلسات تایمر یا ثبت سریع اینجا نمایش داده می‌شوند."
                    )
                }
            } else {
                ThemedCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                    logs.forEachIndexed { idx, log ->
                        val member = membersById[log.memberId]
                        val subj = subjectsById[log.subjectId]
                        val isMine = log.memberId == meId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${subj?.name ?: "مطالعه"} · ${JalaliCalendar.formatDurationPersian(log.minutes)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = p.textPrimary
                                )
                                Text(
                                    "${member?.name ?: ""} · ${JalaliCalendar.formatShortPersianDate(log.date)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = p.textSecondary
                                )
                                if (log.note.isNotBlank()) {
                                    Text(log.note, style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
                                }
                            }
                            if (isMine) {
                                IconButton(onClick = { onEditLog(log) }) {
                                    Icon(Icons.Outlined.Edit, contentDescription = "ویرایش", tint = p.textSecondary, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onDeleteLog(log.id) }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "حذف", tint = p.danger, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        if (idx < logs.lastIndex) {
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = p.border,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (timer.showSaveDialog) {
        val mins = ((timer.pendingSaveSeconds + 30) / 60).toInt().coerceAtLeast(1)
        AlertDialog(
            onDismissRequest = onDismissSaveDialog,
            containerColor = p.surface,
            title = { Text("ذخیره جلسه مطالعه") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "مدت: ${JalaliCalendar.formatDurationPersian(mins)}",
                        style = MaterialTheme.typography.titleSmall,
                        color = p.primary
                    )
                    OutlinedTextField(
                        value = saveNote,
                        onValueChange = { saveNote = it },
                        label = { Text("یادداشت کوتاه (اختیاری)") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveTimerNote(saveNote)
                        saveNote = ""
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = p.primary)
                ) { Text("ثبت") }
            },
            dismissButton = {
                TextButton(onClick = {
                    saveNote = ""
                    onDiscardTimer()
                }) { Text("بستن بدون ثبت", color = p.danger) }
            }
        )
    }
}
