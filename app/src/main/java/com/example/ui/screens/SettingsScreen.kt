package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.domain.JalaliCalendar
import com.example.ui.components.MemberAvatar
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalSegahPalette
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.MemberSlotColors
import com.example.ui.theme.parseHexColor
import java.io.ByteArrayOutputStream

private val avatarColorHexes = listOf("#0F766E", "#2563EB", "#4F46E5", "#7C3AED", "#DB2777", "#D97706", "#DC2626", "#059669")
private val subjectColorHexes = listOf("#0F766E", "#2563EB", "#D97706", "#7C3AED", "#DB2777", "#DC2626", "#059669")

@Composable
fun SettingsScreen(
    snapshot: SegahSnapshot,
    serverBaseUrl: String,
    notificationsEnabled: Boolean,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onTestNotification: () -> Unit,
    onUpdateProfile: (String, String, String, String, AvatarFrame, String, String, String, StudyStyle, String, String, Int) -> Unit,
    onUploadAvatar: (String) -> Unit,
    onChangePassword: (String, String) -> Unit,
    onUpdateSquadGoal: (Int, String) -> Unit,
    onAddSubject: (String, String, String) -> Unit,
    onDeleteSubject: (String) -> Unit,
    onManageMember: (String, String, String, String) -> Unit,
    onAddMemberSlot: (String) -> Unit,
    onDeleteMemberSlot: (String) -> Unit,
    onNotify: (String) -> Unit,
    onDisconnectServer: () -> Unit
) {
    val p = LocalSegahPalette.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val isAdmin = snapshot.user.isAdmin
    val me = snapshot.members.firstOrNull { it.id == snapshot.user.memberId }

    var name by remember(me?.id) { mutableStateOf(me?.name.orEmpty()) }
    var avatarUrl by remember(me?.id) { mutableStateOf(me?.avatarUrl.orEmpty()) }
    var avatarBgColor by remember(me?.id) { mutableStateOf(me?.avatarBgColor.orEmpty()) }
    var frame by remember(me?.id) { mutableStateOf(me?.avatarFrame ?: AvatarFrame.SIMPLE) }
    var statusText by remember(me?.id) { mutableStateOf(me?.statusText.orEmpty()) }
    var bio by remember(me?.id) { mutableStateOf(me?.bio.orEmpty()) }
    var majorGoal by remember(me?.id) { mutableStateOf(me?.majorGoal.orEmpty()) }
    var motto by remember(me?.id) { mutableStateOf(me?.motto.orEmpty()) }
    var studyStyle by remember(me?.id) { mutableStateOf(me?.studyStyle ?: StudyStyle.FLEXIBLE) }
    var dailyGoal by remember(me?.id) { mutableStateOf((me?.dailyGoalMinutes ?: 180).toString()) }

    var currentPw by remember { mutableStateOf("") }
    var newPw by remember { mutableStateOf("") }

    var groupGoalInput by remember(snapshot.squad.dailyGroupGoalMinutes) {
        mutableStateOf(snapshot.squad.dailyGroupGoalMinutes.toString())
    }
    var weeklyPactInput by remember(snapshot.squad.weeklyPact) { mutableStateOf(snapshot.squad.weeklyPact) }

    var newSubjName by remember { mutableStateOf("") }
    var newSubjColor by remember { mutableStateOf(subjectColorHexes.first()) }
    var newSubjEmoji by remember { mutableStateOf("📘") }

    var editingMember by remember { mutableStateOf<Member?>(null) }
    var newSlotName by remember { mutableStateOf("") }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val bmp = BitmapFactory.decodeStream(stream) ?: return@use
                    val scaled = Bitmap.createScaledBitmap(bmp, 256, 256, true)
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 76, out)
                    val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                    onUploadAvatar("data:image/jpeg;base64,$b64")
                }
            }.onFailure { onNotify("امکان خواندن تصویر انتخاب‌شده وجود ندارد.") }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Authorized Members
        item {
            ThemedCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("اعضای مجاز سه‌گاه", style = MaterialTheme.typography.titleMedium)
                    Text("${JalaliCalendar.toPersianDigits(snapshot.members.size)} عضو", style = MaterialTheme.typography.labelSmall, color = p.textSecondary)
                }
                Spacer(modifier = Modifier.height(10.dp))
                snapshot.members.forEach { m ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MemberAvatar(member = m, size = 38.dp, showLivePulse = false)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${m.name} (جایگاه ${JalaliCalendar.toPersianDigits(m.slot)})",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                if (m.username.isNotBlank()) "نام کاربری: ${m.username}" else "هنوز حساب ورود ساخته نشده",
                                style = MonoCodeStyle.copy(fontSize = 11.sp, color = p.textSecondary)
                            )
                        }
                        if (isAdmin) {
                            IconButton(onClick = { editingMember = m }) {
                                Icon(Icons.Outlined.Edit, contentDescription = "مدیریت حساب", tint = p.primary)
                            }
                            if (m.slot >= 4 && !m.hasAccount) {
                                IconButton(onClick = { onDeleteMemberSlot(m.id) }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "حذف جایگاه", tint = p.danger)
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = p.border.copy(alpha = 0.5f))
                }
                if (isAdmin && snapshot.members.size < 5) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newSlotName,
                            onValueChange = { newSlotName = it },
                            label = { Text("نام عضو جدید (جایگاه ۴ یا ۵)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                if (newSlotName.isNotBlank()) {
                                    onAddMemberSlot(newSlotName)
                                    newSlotName = ""
                                }
                            },
                            modifier = Modifier.height(48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = p.primary)
                        ) { Text("افزودن") }
                    }
                }
            }
        }

        // 2. Simple Light / Dark Mode Switch
        item {
            ThemedCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Icon(
                        if (isDarkTheme) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
                        contentDescription = null,
                        tint = p.primary
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("حالت تاریک", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (isDarkTheme) "تم تاریک فعال است" else "تم روشن فعال است",
                            style = MaterialTheme.typography.bodySmall,
                            color = p.textSecondary
                        )
                    }
                    Switch(checked = isDarkTheme, onCheckedChange = { onToggleTheme() })
                }
            }
        }

        // 3. Profile & Customization
        if (me != null) {
            item {
                ThemedCard {
                    Text("پروفایل و شخصی‌سازی حساب", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        MemberAvatar(
                            member = me.copy(avatarBgColor = avatarBgColor, avatarFrame = frame, avatarUrl = avatarUrl, name = name.ifBlank { me.name }),
                            size = 56.dp,
                            showLivePulse = false
                        )
                        OutlinedButton(
                            onClick = {
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("انتخاب عکس")
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("رنگ آواتار:", style = MaterialTheme.typography.labelLarge, color = p.textSecondary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        avatarColorHexes.forEach { hex ->
                            val selected = avatarBgColor.equals(hex, ignoreCase = true)
                            Surface(
                                onClick = { avatarBgColor = hex },
                                shape = CircleShape,
                                color = parseHexColor(hex),
                                border = if (selected) BorderStroke(2.5.dp, p.textPrimary) else null,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(36.dp)
                            ) {
                                if (selected) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Filled.Check, contentDescription = "انتخاب‌شده", tint = Color.White, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("قاب آواتار:", style = MaterialTheme.typography.labelLarge, color = p.textSecondary)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AvatarFrame.entries.forEach { f ->
                            FilterChip(selected = frame == f, onClick = { frame = f }, label = { Text(f.label) }, modifier = Modifier.height(48.dp))
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("نام نمایشی") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(value = avatarUrl, onValueChange = { avatarUrl = it }, label = { Text("لینک HTTPS عکس (اختیاری)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(value = statusText, onValueChange = { statusText = it }, label = { Text("متن وضعیت") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(value = bio, onValueChange = { bio = it }, label = { Text("بیوگرافی کوتاه") }, modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(value = majorGoal, onValueChange = { majorGoal = it }, label = { Text("رشته یا هدف اصلی") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(value = motto, onValueChange = { motto = it }, label = { Text("شعار شخصی") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("سبک مطالعه:", style = MaterialTheme.typography.labelLarge, color = p.textSecondary)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StudyStyle.entries.forEach { s ->
                            FilterChip(selected = studyStyle == s, onClick = { studyStyle = s }, label = { Text(s.label) }, modifier = Modifier.height(48.dp))
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = dailyGoal,
                        onValueChange = { dailyGoal = it.filter(Char::isDigit) },
                        label = { Text("هدف روزانه شخصی (دقیقه)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            onUpdateProfile(
                                name, me.avatarEmoji, avatarUrl, avatarBgColor, frame,
                                statusText, bio, me.favoriteSubjectId, studyStyle,
                                majorGoal, motto, dailyGoal.toIntOrNull() ?: 180
                            )
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = p.primary)
                    ) { Text("ذخیره تغییرات پروفایل") }
                }
            }
        }

        // 4. Change Password
        item {
            ThemedCard {
                Text("تغییر رمز عبور من", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = currentPw,
                    onValueChange = { currentPw = it },
                    label = { Text("رمز عبور فعلی") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().semantics { contentType = ContentType.Password }
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = newPw,
                    onValueChange = { newPw = it },
                    label = { Text("رمز عبور جدید (حداقل ۶ کاراکتر)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().semantics { contentType = ContentType.NewPassword }
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        onChangePassword(currentPw, newPw)
                        currentPw = ""
                        newPw = ""
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = p.primary)
                ) { Text("به‌روزرسانی رمز عبور") }
            }
        }

        // 5. Squad Shared Goal
        item {
            ThemedCard {
                Text("هدف مشترک گروه", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = groupGoalInput,
                    onValueChange = { groupGoalInput = it.filter(Char::isDigit) },
                    label = { Text("هدف دقیقه روزانه کل گروه") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = weeklyPactInput,
                    onValueChange = { weeklyPactInput = it },
                    label = { Text("قرار دوستانه هفته") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { onUpdateSquadGoal(groupGoalInput.toIntOrNull() ?: 480, weeklyPactInput) },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = p.primary)
                ) { Text("ذخیره هدف گروه") }
            }
        }

        // 6. Subjects Manager
        item {
            ThemedCard {
                Text("موضوع‌های مطالعه", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                snapshot.subjects.forEach { subj ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(parseHexColor(subj.colorHex))
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(subj.name, modifier = Modifier.weight(1f))
                        if (!subj.isDefault || isAdmin) {
                            IconButton(onClick = { onDeleteSubject(subj.id) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "حذف موضوع", tint = p.danger, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newSubjName,
                        onValueChange = { newSubjName = it },
                        label = { Text("نام موضوع جدید") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (newSubjName.isNotBlank()) {
                                onAddSubject(newSubjName, newSubjColor, newSubjEmoji)
                                newSubjName = ""
                            }
                        },
                        modifier = Modifier.height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = p.primary)
                    ) { Text("افزودن") }
                }
            }
        }

        // 7. Notifications & Server Info
        item {
            ThemedCard {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("اعلان‌های گوشی", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "نمایش روی گوشی هنگام پیام، تلنگر و شروع مطالعه",
                            style = MaterialTheme.typography.labelSmall,
                            color = p.textSecondary
                        )
                    }
                    Switch(checked = notificationsEnabled, onCheckedChange = onToggleNotifications)
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onTestNotification,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Outlined.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("ارسال اعلان آزمایشی")
                }
                HorizontalDivider(color = p.border, modifier = Modifier.padding(vertical = 10.dp))
                Text("سرور متصل‌شده (PHP / MySQL)", style = MaterialTheme.typography.labelLarge, color = p.textSecondary)
                Text(serverBaseUrl, style = MonoCodeStyle.copy(color = p.primary))
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onDisconnectServer,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    border = BorderStroke(1.dp, p.danger.copy(alpha = 0.5f))
                ) {
                    Text("تغییر آدرس سرور", color = p.danger)
                }
            }
        }
    }

    editingMember?.let { m ->
        var mName by remember(m.id) { mutableStateOf(m.name) }
        var mUsername by remember(m.id) { mutableStateOf(m.username) }
        var mPassword by remember(m.id) { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { editingMember = null },
            title = { Text("مدیریت حساب ${m.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = mName, onValueChange = { mName = it }, label = { Text("نام نمایشی") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = mUsername, onValueChange = { mUsername = it }, label = { Text("نام کاربری") }, textStyle = MonoCodeStyle.copy(color = p.textPrimary), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = mPassword, onValueChange = { mPassword = it }, label = { Text("رمز عبور جدید (خالی = بدون تغییر)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (mUsername.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                val text = buildString {
                                    append("سه‌گاه - اطلاعات ورود\n")
                                    append("نام کاربری: $mUsername")
                                    if (mPassword.isNotBlank()) append("\nرمز عبور: $mPassword")
                                }
                                clipboard.setText(AnnotatedString(text))
                                onNotify("اطلاعات ورود کپی شد.")
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("کپی نام کاربری و رمز")
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onManageMember(m.id, mName, mUsername, mPassword)
                        editingMember = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = p.primary)
                ) { Text("ذخیره") }
            },
            dismissButton = { TextButton(onClick = { editingMember = null }) { Text("انصراف") } }
        )
    }
}
