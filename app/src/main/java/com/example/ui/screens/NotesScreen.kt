package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.model.NoteItem
import com.example.data.model.SegahSnapshot
import com.example.domain.JalaliCalendar
import com.example.domain.ScoringEngine
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SubjectDot
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalSegahPalette

@Composable
fun NotesScreen(
    snapshot: SegahSnapshot,
    onAddNote: (String, String, String, String) -> Unit,
    onEditNote: (String, String, String, String, String) -> Unit,
    onPinNote: (String) -> Unit,
    onStarNote: (String) -> Unit,
    onDeleteNote: (String) -> Unit
) {
    val p = LocalSegahPalette.current
    val uriHandler = LocalUriHandler.current
    val meId = snapshot.user.memberId
    var filterSubjectId by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var showAddNote by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf<NoteItem?>(null) }

    val membersById = remember(snapshot.members) { snapshot.members.associateBy { it.id } }
    val subjectsById = remember(snapshot.subjects) { snapshot.subjects.associateBy { it.id } }

    val filtered = remember(snapshot.notes, filterSubjectId, searchQuery) {
        val q = searchQuery.trim().lowercase()
        snapshot.notes.filter { note ->
            val matchSubj = filterSubjectId.isBlank() || note.subjectId == filterSubjectId
            val matchQuery = q.isEmpty() ||
                note.title.lowercase().contains(q) ||
                note.content.lowercase().contains(q) ||
                note.linkUrl.lowercase().contains(q)
            matchSubj && matchQuery
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("یادداشت‌ها و منابع", style = MaterialTheme.typography.titleMedium)
                Button(
                    onClick = { showAddNote = true },
                    modifier = Modifier.height(48.dp).testTag("add_note_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = p.primary)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("یادداشت جدید")
                }
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("جست‌وجو در یادداشت‌ها...") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = p.textSecondary) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "پاک کردن", modifier = Modifier.size(18.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("notes_search_input")
            )
        }

        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = filterSubjectId.isBlank(),
                    onClick = { filterSubjectId = "" },
                    label = { Text("همه") },
                    modifier = Modifier.height(48.dp)
                )
                snapshot.subjects.forEach { subj ->
                    FilterChip(
                        selected = filterSubjectId == subj.id,
                        onClick = { filterSubjectId = subj.id },
                        leadingIcon = { SubjectDot(colorHex = subj.colorHex, size = 8.dp) },
                        label = { Text(subj.name) },
                        modifier = Modifier.height(48.dp)
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                ThemedCard {
                    EmptyStateCard(
                        icon = Icons.Outlined.BookmarkBorder,
                        title = if (searchQuery.isBlank()) "یادداشتی در این بخش نیست" else "نتیجه‌ای پیدا نشد",
                        subtitle = "خلاصه درس‌ها، لینک‌های مفید یا منابع مطالعاتی را اینجا بگذارید."
                    )
                }
            }
        } else {
            items(filtered, key = { it.id }) { note ->
                val author = membersById[note.authorId]
                val subject = subjectsById[note.subjectId]
                val isStarred = meId in note.starredBy
                val canModify = note.authorId == meId || snapshot.user.isAdmin

                ThemedCard(borderColor = if (note.isPinned) p.primary.copy(alpha = 0.6f) else p.border) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (note.isPinned) {
                            Icon(Icons.Filled.PushPin, contentDescription = "سنجاق‌شده", tint = p.primary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(note.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        if (subject != null) {
                            Surface(color = p.surfaceVariant, shape = RoundedCornerShape(99.dp)) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    SubjectDot(colorHex = subject.colorHex, size = 7.dp)
                                    Text(subject.name, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(note.content, style = MaterialTheme.typography.bodyMedium, color = p.textPrimary)
                    if (note.linkUrl.isNotBlank() && ScoringEngine.isSafeWebUrl(note.linkUrl)) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            onClick = { runCatching { uriHandler.openUri(note.linkUrl) } },
                            color = p.primarySoft,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Outlined.OpenInNew, contentDescription = null, tint = p.primary, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    note.linkUrl,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = p.primary,
                                    textDecoration = TextDecoration.Underline,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    HorizontalDivider(thickness = 0.5.dp, color = p.border)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${author?.name ?: "عضو"} · ${JalaliCalendar.formatTimeAgo(note.createdAt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = p.textSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { onStarNote(note.id) }) {
                            Icon(
                                if (isStarred) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                contentDescription = "ستاره",
                                tint = if (isStarred) p.warning else p.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(onClick = { onPinNote(note.id) }) {
                            Icon(
                                if (note.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                contentDescription = "سنجاق",
                                tint = if (note.isPinned) p.primary else p.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        if (canModify) {
                            IconButton(
                                onClick = { editingNote = note },
                                modifier = Modifier.testTag("edit_note_${note.id}")
                            ) {
                                Icon(Icons.Outlined.Edit, contentDescription = "ویرایش یادداشت", tint = p.textSecondary, modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = { onDeleteNote(note.id) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "حذف یادداشت", tint = p.danger, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddNote || editingNote != null) {
        val currentEdit = editingNote
        var title by remember(currentEdit?.id) { mutableStateOf(currentEdit?.title.orEmpty()) }
        var content by remember(currentEdit?.id) { mutableStateOf(currentEdit?.content.orEmpty()) }
        var linkUrl by remember(currentEdit?.id) { mutableStateOf(currentEdit?.linkUrl.orEmpty()) }
        var subjectId by remember(currentEdit?.id) {
            mutableStateOf(currentEdit?.subjectId?.ifBlank { null } ?: snapshot.subjects.firstOrNull()?.id.orEmpty())
        }

        AlertDialog(
            onDismissRequest = {
                showAddNote = false
                editingNote = null
            },
            containerColor = p.surface,
            title = { Text(if (currentEdit == null) "ثبت یادداشت جدید" else "ویرایش یادداشت") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("عنوان") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it },
                        label = { Text("متن یادداشت") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = linkUrl,
                        onValueChange = { linkUrl = it },
                        label = { Text("لینک منبع (اختیاری)") },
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
                    onClick = {
                        if (title.isNotBlank() && content.isNotBlank()) {
                            if (currentEdit == null) {
                                onAddNote(title, content, subjectId, linkUrl)
                            } else {
                                onEditNote(currentEdit.id, title, content, subjectId, linkUrl)
                            }
                            showAddNote = false
                            editingNote = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = p.primary)
                ) { Text(if (currentEdit == null) "انتشار" else "ذخیره تغییرات") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showAddNote = false
                    editingNote = null
                }) { Text("انصراف") }
            }
        )
    }
}
