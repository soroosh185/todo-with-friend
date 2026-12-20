package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.model.SegahSnapshot
import com.example.domain.JalaliCalendar
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SubjectDot
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalSegahPalette
import com.example.ui.theme.memberSlotColor

@Composable
fun PlanScreen(
    snapshot: SegahSnapshot,
    onToggleRoutine: (String) -> Unit,
    onAddRoutine: (String, String, String, Int) -> Unit,
    onDeleteRoutine: (String) -> Unit,
    onAddTask: (String, String, String, Int) -> Unit,
    onToggleTask: (String) -> Unit,
    onDeleteTask: (String) -> Unit
) {
    val p = LocalSegahPalette.current
    val meId = snapshot.user.memberId
    val today = JalaliCalendar.todayIso()
    var selectedDateOffset by remember { mutableIntStateOf(0) }
    val activeDate = JalaliCalendar.offsetDaysIso(selectedDateOffset, today)

    var showAddRoutine by remember { mutableStateOf(false) }
    var showAddTask by remember { mutableStateOf(false) }

    val visibleRoutines = remember(snapshot, meId) {
        snapshot.routines.filter { it.scope == "group" || it.ownerId == meId }
    }
    val dateTasks = remember(snapshot, activeDate) {
        snapshot.tasks.filter { it.date == activeDate }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Fixed Routines Section
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("روتین‌های ثابت روزانه", style = MaterialTheme.typography.titleMedium)
                FilledTonalButton(
                    onClick = { showAddRoutine = true },
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("روتین جدید")
                }
            }
        }

        if (visibleRoutines.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Outlined.Repeat,
                    title = "روتینی ثبت نشده",
                    subtitle = "روتین مشترک یا شخصی بسازید تا هر روز با یک تیک امتیاز بگیرید."
                )
            }
        } else {
            items(visibleRoutines, key = { it.id }) { routine ->
                val checked = snapshot.routineCheckins.any {
                    it.routineId == routine.id && it.memberId == meId && it.date == today
                }
                val subject = snapshot.subjects.firstOrNull { it.id == routine.subjectId }
                val canDelete = routine.ownerId == meId || snapshot.user.isAdmin

                ThemedCard(contentPadding = PaddingValues(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { onToggleRoutine(routine.id) },
                            colors = CheckboxDefaults.colors(checkedColor = p.primary)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(routine.title, style = MaterialTheme.typography.titleSmall)
                            Text(
                                buildString {
                                    append(if (routine.scope == "group") "مشترک گروه" else "شخصی")
                                    if (subject != null) append(" · ${subject.name}")
                                    if (routine.targetMinutes > 0) append(" · ${JalaliCalendar.formatDurationCompact(routine.targetMinutes)}")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = p.textSecondary
                            )
                        }
                        if (canDelete) {
                            IconButton(onClick = { onDeleteRoutine(routine.id) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "حذف روتین", tint = p.danger, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    if (routine.scope == "group") {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 12.dp)
                        ) {
                            snapshot.members.forEach { m ->
                                val mDone = snapshot.routineCheckins.any {
                                    it.routineId == routine.id && it.memberId == m.id && it.date == today
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(if (mDone) memberSlotColor(m.slot) else p.surfaceVariant)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(m.name, style = MaterialTheme.typography.labelSmall, color = p.textSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Daily Tasks Section
        item {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("کارهای روزانه", style = MaterialTheme.typography.titleMedium)
                Button(
                    onClick = { showAddTask = true },
                    modifier = Modifier.height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = p.primary)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("کار جدید")
                }
            }
        }

        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(-1 to "دیروز", 0 to "امروز", 1 to "فردا", 2 to "پس‌فردا").forEach { (off, label) ->
                    FilterChip(
                        selected = selectedDateOffset == off,
                        onClick = { selectedDateOffset = off },
                        label = { Text("$label (${JalaliCalendar.formatCompactNumeric(JalaliCalendar.offsetDaysIso(off, today))})") },
                        modifier = Modifier.height(48.dp)
                    )
                }
            }
        }

        if (dateTasks.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Outlined.Checklist,
                    title = "کاری برای این روز ثبت نشده",
                    subtitle = "کارهای خودت را اضافه کن تا اعضای گروه هم در جریان برنامه‌ات باشند."
                )
            }
        } else {
            items(dateTasks, key = { it.id }) { task ->
                val owner = snapshot.members.firstOrNull { it.id == task.memberId }
                val isMine = task.memberId == meId
                val subject = snapshot.subjects.firstOrNull { it.id == task.subjectId }
                ThemedCard(contentPadding = PaddingValues(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = task.isDone,
                            onCheckedChange = { if (isMine) onToggleTask(task.id) },
                            enabled = isMine,
                            colors = CheckboxDefaults.colors(checkedColor = p.primary)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = task.title,
                                style = MaterialTheme.typography.bodyMedium,
                                textDecoration = if (task.isDone) TextDecoration.LineThrough else TextDecoration.None,
                                color = if (task.isDone) p.textSecondary else p.textPrimary
                            )
                            Text(
                                buildString {
                                    append(owner?.name ?: "عضو")
                                    if (subject != null) append(" · ${subject.name}")
                                    if (task.plannedMinutes > 0) append(" · ${JalaliCalendar.formatDurationCompact(task.plannedMinutes)}")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = p.textSecondary
                            )
                        }
                        if (isMine) {
                            IconButton(onClick = { onDeleteTask(task.id) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "حذف کار", tint = p.danger, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddRoutine) {
        AddRoutineDialog(
            snapshot = snapshot,
            onDismiss = { showAddRoutine = false },
            onSave = { title, scope, subjectId, mins ->
                onAddRoutine(title, scope, subjectId, mins)
                showAddRoutine = false
            }
        )
    }

    if (showAddTask) {
        AddTaskDialog(
            snapshot = snapshot,
            defaultDate = activeDate,
            onDismiss = { showAddTask = false },
            onSave = { title, date, subjectId, mins ->
                onAddTask(title, date, subjectId, mins)
                showAddTask = false
            }
        )
    }
}

@Composable
private fun AddRoutineDialog(
    snapshot: SegahSnapshot,
    onDismiss: () -> Unit,
    onSave: (String, String, String, Int) -> Unit
) {
    val p = LocalSegahPalette.current
    var title by remember { mutableStateOf("") }
    var scope by remember { mutableStateOf("group") }
    var subjectId by remember { mutableStateOf(snapshot.subjects.firstOrNull()?.id.orEmpty()) }
    var targetMins by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("افزودن روتین ثابت") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("عنوان روتین") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = scope == "group",
                        onClick = { scope = "group" },
                        label = { Text("مشترک گروه") },
                        modifier = Modifier.height(48.dp)
                    )
                    FilterChip(
                        selected = scope == "personal",
                        onClick = { scope = "personal" },
                        label = { Text("شخصی") },
                        modifier = Modifier.height(48.dp)
                    )
                }
                OutlinedTextField(
                    value = targetMins,
                    onValueChange = { targetMins = it.filter(Char::isDigit) },
                    label = { Text("زمان هدف به دقیقه (اختیاری)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    snapshot.subjects.forEach { subj ->
                        FilterChip(
                            selected = subjectId == subj.id,
                            onClick = { subjectId = subj.id },
                            leadingIcon = { SubjectDot(colorHex = subj.colorHex, size = 8.dp) },
                            label = { Text(subj.name) },
                            modifier = Modifier.height(48.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (title.isNotBlank()) onSave(title, scope, subjectId, targetMins.toIntOrNull() ?: 0) },
                colors = ButtonDefaults.buttonColors(containerColor = p.primary)
            ) { Text("ذخیره") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } }
    )
}

@Composable
private fun AddTaskDialog(
    snapshot: SegahSnapshot,
    defaultDate: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String, Int) -> Unit
) {
    val p = LocalSegahPalette.current
    var title by remember { mutableStateOf("") }
    var subjectId by remember { mutableStateOf(snapshot.subjects.firstOrNull()?.id.orEmpty()) }
    var plannedMins by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("افزودن کار روزانه (${JalaliCalendar.formatShortPersianDate(defaultDate)})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("عنوان کار") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = plannedMins,
                    onValueChange = { plannedMins = it.filter(Char::isDigit) },
                    label = { Text("زمان برنامه‌ریزی‌شده (دقیقه)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    snapshot.subjects.forEach { subj ->
                        FilterChip(
                            selected = subjectId == subj.id,
                            onClick = { subjectId = subj.id },
                            leadingIcon = { SubjectDot(colorHex = subj.colorHex, size = 8.dp) },
                            label = { Text(subj.name) },
                            modifier = Modifier.height(48.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (title.isNotBlank()) onSave(title, defaultDate, subjectId, plannedMins.toIntOrNull() ?: 0) },
                colors = ButtonDefaults.buttonColors(containerColor = p.primary)
            ) { Text("افزودن") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } }
    )
}
