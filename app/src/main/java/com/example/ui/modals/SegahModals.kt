package com.example.ui.modals

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.model.*
import com.example.domain.JalaliCalendar
import com.example.domain.ScoringEngine
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MemberAvatar
import com.example.ui.components.SubjectDot
import com.example.ui.components.ThemedCard
import com.example.ui.components.badgeIcon
import com.example.ui.theme.LocalSegahPalette
import com.example.ui.theme.SegahThemes

/**
 * Clean QuickLogModal without clutter preset chips:
 * only subject selector, custom hours + minutes numeric fields, date, and note.
 */
@Composable
fun QuickLogModal(
    snapshot: SegahSnapshot,
    editingLog: StudyLog?,
    onDismiss: () -> Unit,
    onSubmit: (String?, String, Int, String, String) -> Unit
) {
    val p = LocalSegahPalette.current
    var subjectId by remember(editingLog) {
        mutableStateOf(editingLog?.subjectId ?: snapshot.subjects.firstOrNull()?.id.orEmpty())
    }
    var hoursText by remember(editingLog) {
        mutableStateOf(editingLog?.let { (it.minutes / 60).toString() }.orEmpty())
    }
    var minutesText by remember(editingLog) {
        mutableStateOf(editingLog?.let { (it.minutes % 60).toString() }.orEmpty())
    }
    var dateOffset by remember { mutableIntStateOf(0) }
    val selectedDate = editingLog?.date ?: JalaliCalendar.offsetDaysIso(dateOffset)
    var note by remember(editingLog) { mutableStateOf(editingLog?.note.orEmpty()) }

    Dialog(onDismissRequest = onDismiss) {
        ThemedCard(contentPadding = PaddingValues(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    if (editingLog == null) "ثبت سریع مطالعه" else "ویرایش گزارش مطالعه",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "بستن") }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text("موضوع:", style = MaterialTheme.typography.labelLarge, color = p.textSecondary)
            Spacer(modifier = Modifier.height(6.dp))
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
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = hoursText,
                    onValueChange = { hoursText = it.filter(Char::isDigit).take(2) },
                    label = { Text("ساعت") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = minutesText,
                    onValueChange = { minutesText = it.filter(Char::isDigit).take(3) },
                    label = { Text("دقیقه") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }
            if (editingLog == null) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to "امروز", -1 to "دیروز", -2 to "پریروز").forEach { (off, label) ->
                        FilterChip(
                            selected = dateOffset == off,
                            onClick = { dateOffset = off },
                            label = { Text(label) },
                            modifier = Modifier.height(48.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("یادداشت کوتاه (اختیاری)") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = {
                    val total = (hoursText.toIntOrNull() ?: 0) * 60 + (minutesText.toIntOrNull() ?: 0)
                    onSubmit(editingLog?.id, subjectId, total, selectedDate, note)
                },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = p.primary)
            ) {
                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("ثبت مطالعه")
            }
        }
    }
}

@Composable
fun MemberProfileModal(
    snapshot: SegahSnapshot,
    member: Member,
    isMe: Boolean,
    onDismiss: () -> Unit,
    onNudge: () -> Unit,
    onEditProfile: () -> Unit,
    onOpenThemePicker: () -> Unit
) {
    val p = LocalSegahPalette.current
    val memberPalette = SegahThemes.paletteFor(member.themeId)
    val stats = remember(snapshot, member.id) { ScoringEngine.computeProfileStats(snapshot, member) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(memberPalette.cardCornerRadius),
            color = p.surface,
            border = BorderStroke(1.dp, memberPalette.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.linearGradient(listOf(memberPalette.bannerStart, memberPalette.bannerEnd)))
                            .padding(16.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                MemberAvatar(member = member, size = 58.dp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(member.name, style = MaterialTheme.typography.titleLarge, color = Color.White)
                                    Text(
                                        "سطح ${JalaliCalendar.toPersianDigits(stats.level.index)}: ${stats.level.title}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White.copy(alpha = 0.9f)
                                    )
                                    if (member.statusText.isNotBlank()) {
                                        Text(member.statusText, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))
                                    }
                                }
                                IconButton(onClick = onDismiss) {
                                    Icon(Icons.Filled.Close, contentDescription = "بستن", tint = Color.White)
                                }
                            }
                            LinearProgressIndicator(
                                progress = { stats.level.progress },
                                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(99.dp)),
                                color = Color.White,
                                trackColor = Color.White.copy(alpha = 0.25f)
                            )
                            Text(
                                text = stats.level.nextLevelPoints?.let {
                                    "${JalaliCalendar.toPersianDigits(stats.totalPoints)} از ${JalaliCalendar.toPersianDigits(it)} امتیاز تا سطح بعدی"
                                } ?: "بالاترین سطح سه‌گاه!",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.9f)
                            )
                        }
                    }
                }

                item {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (member.bio.isNotBlank() || member.motto.isNotBlank()) {
                            Surface(color = p.surfaceVariant, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (member.bio.isNotBlank()) Text(member.bio, style = MaterialTheme.typography.bodySmall)
                                    if (member.motto.isNotBlank()) Text("«${member.motto}»", style = MaterialTheme.typography.labelMedium, color = p.primary)
                                }
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ProfileStatPill("کل مطالعه", JalaliCalendar.formatDurationCompact(stats.totalMinutes), Modifier.weight(1f))
                            ProfileStatPill("برد روزانه", JalaliCalendar.toPersianDigits(stats.winCount), Modifier.weight(1f))
                            ProfileStatPill("زنجیره", "${JalaliCalendar.toPersianDigits(stats.streak)} روز", Modifier.weight(1f))
                        }

                        Text("مدال‌های افتخار", style = MaterialTheme.typography.titleSmall)
                        stats.badges.chunked(2).forEach { pair ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                pair.forEach { badge ->
                                    Surface(
                                        color = if (badge.unlocked) p.primary.copy(alpha = 0.14f) else p.surfaceVariant,
                                        border = if (badge.unlocked) BorderStroke(1.dp, p.primary.copy(alpha = 0.5f)) else null,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = badgeIcon(badge.id, badge.unlocked),
                                                contentDescription = null,
                                                tint = if (badge.unlocked) p.primary else p.textSecondary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Column {
                                                Text(badge.title, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                                Text(badge.description, style = MaterialTheme.typography.labelSmall, color = p.textSecondary, fontSize = 9.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (isMe) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = onEditProfile,
                                    modifier = Modifier.weight(1f).height(48.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = p.primary)
                                ) { Text("ویرایش پروفایل") }
                                OutlinedButton(
                                    onClick = onOpenThemePicker,
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) { Text(if (p.isDark) "حالت روشن" else "حالت تاریک") }
                            }
                        } else {
                            Button(
                                onClick = onNudge,
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = p.primary)
                            ) {
                                Icon(Icons.Outlined.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("ارسال تلنگر دوستانه")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileStatPill(label: String, value: String, modifier: Modifier = Modifier) {
    val p = LocalSegahPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(p.surfaceVariant)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, style = MaterialTheme.typography.titleSmall, color = p.primary, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = p.textSecondary)
    }
}

@Composable
fun ThemePickerModal(
    selectedThemeId: SegahThemeId,
    onSelect: (SegahThemeId) -> Unit,
    onDismiss: () -> Unit
) {
    val p = LocalSegahPalette.current
    Dialog(onDismissRequest = onDismiss) {
        ThemedCard(contentPadding = PaddingValues(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("انتخاب تم شخصی", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "بستن") }
            }
            Text(
                "تم انتخابی ظاهر صفحه شما را تغییر می‌دهد و حباب پیام‌های شما در چت برای دیگران نیز با همین تم نمایش داده می‌شود.",
                style = MaterialTheme.typography.bodySmall,
                color = p.textSecondary
            )
            Spacer(modifier = Modifier.height(10.dp))
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.heightIn(max = 420.dp)
            ) {
                items(SegahThemes.all, key = { it.id.id }) { theme ->
                    val active = theme.id == selectedThemeId
                    Surface(
                        onClick = { onSelect(theme.id) },
                        shape = RoundedCornerShape(theme.cardCornerRadius.coerceAtLeast(10.dp)),
                        color = theme.surface,
                        border = BorderStroke(if (active) 2.dp else 1.dp, if (active) theme.primary else theme.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(theme.id.title, style = MaterialTheme.typography.titleSmall, color = theme.textPrimary)
                                    if (active) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(Icons.Filled.CheckCircle, contentDescription = "فعال", tint = theme.primary, modifier = Modifier.size(16.dp))
                                    }
                                }
                                Text(theme.id.mood, style = MaterialTheme.typography.labelSmall, color = theme.textSecondary)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                theme.swatches.forEach { sw ->
                                    Box(
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(sw)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NotificationsModal(
    notifications: List<AppNotification>,
    onMarkRead: (String) -> Unit,
    onMarkAllRead: () -> Unit,
    onClearAll: () -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val p = LocalSegahPalette.current
    Dialog(onDismissRequest = onDismiss) {
        ThemedCard(contentPadding = PaddingValues(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("اعلان‌ها", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "بستن") }
            }
            if (notifications.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (notifications.any { !it.isRead }) {
                        TextButton(
                            onClick = onMarkAllRead,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Outlined.DoneAll, contentDescription = null, tint = p.primary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("خواندن همه", color = p.primary)
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(
                        onClick = onClearAll,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Outlined.DeleteSweep, contentDescription = null, tint = p.danger, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("پاک کردن همه", color = p.danger)
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            if (notifications.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Outlined.NotificationsNone,
                    title = "اعلانی وجود ندارد",
                    subtitle = "شروع مطالعه، تلنگرها و پیام‌های جدید اینجا نمایش داده می‌شوند."
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.heightIn(max = 420.dp)
                ) {
                    items(notifications, key = { it.id }) { n ->
                        Surface(
                            onClick = { if (!n.isRead) onMarkRead(n.id) },
                            color = if (n.isRead) p.surfaceVariant.copy(alpha = 0.5f) else p.primary.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(n.title, style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
                                    Text(n.body, style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
                                    Text(JalaliCalendar.formatTimeAgo(n.createdAt), style = MaterialTheme.typography.labelSmall, color = p.textSecondary)
                                }
                                IconButton(onClick = { onDelete(n.id) }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "حذف اعلان", tint = p.danger, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
