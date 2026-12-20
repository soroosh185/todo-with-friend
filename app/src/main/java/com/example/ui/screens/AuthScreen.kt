package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalSegahPalette
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.viewmodel.AuthPhase
import com.example.ui.viewmodel.SegahUiState

@Composable
fun AuthScreen(
    state: SegahUiState,
    onServerUrlChange: (String) -> Unit,
    onConnectServer: () -> Unit,
    onRetryConnection: () -> Unit,
    onChangeServer: () -> Unit,
    onSetupAdmin: (String) -> Unit,
    onLogin: (String, String) -> Unit
) {
    val p = LocalSegahPalette.current
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(p.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            // Clean minimal brand header with compact illustration
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_study_desk_hero),
                    contentDescription = "میز مطالعه سه‌گاه",
                    modifier = Modifier
                        .size(88.dp)
                        .clip(RoundedCornerShape(22.dp)),
                    contentScale = ContentScale.Crop
                )
                Text(
                    "سه‌گاه",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary
                )
                Text(
                    "اتاق مطالعه، برنامه و گفت‌وگوی گروهی",
                    style = MaterialTheme.typography.bodyMedium,
                    color = p.textSecondary
                )
            }

            ThemedCard(
                modifier = Modifier.widthIn(max = 420.dp),
                contentPadding = PaddingValues(20.dp)
            ) {
                when (val phase = state.authPhase) {
                    AuthPhase.Checking -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator(color = p.primary, strokeWidth = 3.dp)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("در حال اتصال به سرور...", style = MaterialTheme.typography.bodyMedium, color = p.textSecondary)
                        }
                    }

                    AuthPhase.NeedsServerConfig -> {
                        Text("اتصال به سرور", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "آدرس سایت سه‌گاه را وارد کنید تا به دیتابیس مشترک متصل شوید.",
                            style = MaterialTheme.typography.bodySmall,
                            color = p.textSecondary
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        OutlinedTextField(
                            value = state.serverUrlInput,
                            onValueChange = onServerUrlChange,
                            label = { Text("آدرس سایت (مثلاً https://site.ir/study)") },
                            singleLine = true,
                            textStyle = MonoCodeStyle.copy(color = p.textPrimary),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("server_url_input")
                        )
                        if (!state.authError.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(state.authError, color = p.danger, style = MaterialTheme.typography.bodySmall)
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = onConnectServer,
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("connect_server_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = p.primary)
                        ) {
                            Text("اتصال", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    is AuthPhase.ConfigMissing -> {
                        Text("دیتابیس هنوز آماده نیست", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = p.warning)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(phase.message, style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = onRetryConnection,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = p.primary)
                        ) { Text("بررسی مجدد") }
                        TextButton(onClick = onChangeServer, modifier = Modifier.fillMaxWidth()) {
                            Text("تغییر آدرس سرور", color = p.textSecondary)
                        }
                    }

                    is AuthPhase.NeedsAdminSetup -> {
                        Text("تنظیم رمز حساب مدیر", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = phase.defaultUsername,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("نام کاربری") },
                            textStyle = MonoCodeStyle.copy(color = p.textPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("رمز عبور جدید (حداقل ۶ کاراکتر)") },
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                        contentDescription = "نمایش رمز"
                                    )
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { contentType = ContentType.NewPassword }
                                .testTag("setup_password_input")
                        )
                        if (!state.authError.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(state.authError, color = p.danger, style = MaterialTheme.typography.bodySmall)
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = { onSetupAdmin(password) },
                            enabled = !state.isBusy,
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("setup_admin_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = p.primary)
                        ) { Text(if (state.isBusy) "در حال ساخت..." else "ساخت حساب و ورود") }
                    }

                    is AuthPhase.Error -> {
                        Text("خطا در اتصال به سرور", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = p.danger)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(phase.message, style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = onRetryConnection,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = p.primary)
                        ) { Text("تلاش مجدد") }
                        TextButton(onClick = onChangeServer, modifier = Modifier.fillMaxWidth()) {
                            Text("تغییر آدرس سرور", color = p.textSecondary)
                        }
                    }

                    AuthPhase.NeedsLogin, AuthPhase.Authenticated -> {
                        Text("ورود", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(14.dp))
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text("نام کاربری") },
                            singleLine = true,
                            textStyle = MonoCodeStyle.copy(color = p.textPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { contentType = ContentType.Username }
                                .testTag("username_input")
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("رمز عبور") },
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                        contentDescription = "نمایش رمز"
                                    )
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { contentType = ContentType.Password }
                                .testTag("password_input")
                        )
                        if (!state.authError.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(state.authError, color = p.danger, style = MaterialTheme.typography.bodySmall)
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = { onLogin(username, password) },
                            enabled = !state.isBusy,
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("login_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = p.primary)
                        ) {
                            if (state.isBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = p.onPrimary, strokeWidth = 2.dp)
                            } else {
                                Text("ورود", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                state.serverUrlInput,
                                style = MonoCodeStyle.copy(fontSize = 11.sp, color = p.textSecondary),
                                maxLines = 1
                            )
                            TextButton(onClick = onChangeServer) {
                                Text("تغییر سرور", color = p.primary, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}
