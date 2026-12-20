package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.AppTab
import com.example.domain.ScoringEngine
import com.example.notifications.SegahNotificationHelper
import com.example.ui.components.AmbientThemeBackdrop
import com.example.ui.components.SegahBottomBar
import com.example.ui.components.SegahDrawerContent
import com.example.ui.components.SegahTopBar
import com.example.ui.modals.MemberProfileModal
import com.example.ui.modals.NotificationsModal
import com.example.ui.modals.QuickLogModal
import com.example.ui.modals.ThemePickerModal
import com.example.ui.screens.*
import com.example.ui.theme.SegahTheme
import com.example.ui.viewmodel.AuthPhase
import com.example.ui.viewmodel.SegahViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: SegahViewModel = viewModel()
            val state by vm.uiState.collectAsStateWithLifecycle()

            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val obs = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_RESUME -> vm.setAppForeground(true)
                        Lifecycle.Event.ON_PAUSE -> vm.setAppForeground(false)
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(obs)
                onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
            }

            SegahTheme(themeId = state.activeThemeId) {
                val snackbarHostState = remember { SnackbarHostState() }
                LaunchedEffect(state.toastMessage) {
                    val msg = state.toastMessage
                    if (!msg.isNullOrBlank()) {
                        snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
                        vm.dismissToast()
                    }
                }

                if (state.authPhase != AuthPhase.Authenticated) {
                    AuthScreen(
                        state = state,
                        onServerUrlChange = vm::updateServerUrlInput,
                        onConnectServer = vm::connectToServer,
                        onRetryConnection = vm::checkConnectionAndAuth,
                        onChangeServer = vm::clearServerUrl,
                        onSetupAdmin = vm::setupAdmin,
                        onLogin = vm::login
                    )
                } else {
                    val notifPermissionLauncher = rememberLauncherForActivityResult(
                        contract = ActivityResultContracts.RequestPermission()
                    ) { granted ->
                        if (!granted) {
                            vm.showToast("برای نمایش اعلان روی گوشی، مجوز اعلان را فعال کنید.")
                        }
                    }
                    LaunchedEffect(Unit) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !SegahNotificationHelper.hasSystemPermission(this@MainActivity)
                        ) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }

                    val drawerState = rememberDrawerState(DrawerValue.Closed)
                    val scope = rememberCoroutineScope()
                    val myStats = remember(state.snapshot) {
                        state.me?.let { ScoringEngine.computeProfileStats(state.snapshot, it) }
                    }

                    // Return from secondary tabs to Dashboard on back press
                    BackHandler(enabled = state.currentTab != AppTab.DASHBOARD && !drawerState.isOpen) {
                        vm.selectTab(AppTab.DASHBOARD)
                    }
                    BackHandler(enabled = drawerState.isOpen) {
                        scope.launch { drawerState.close() }
                    }

                    ModalNavigationDrawer(
                        drawerState = drawerState,
                        drawerContent = {
                            SegahDrawerContent(
                                currentTab = state.currentTab,
                                me = state.me,
                                myStats = myStats,
                                unreadCount = state.unreadCount,
                                onSelectTab = { tab ->
                                    vm.selectTab(tab)
                                    scope.launch { drawerState.close() }
                                },
                                onOpenNotifications = {
                                    scope.launch { drawerState.close() }
                                    vm.setNotificationsDrawer(true)
                                },
                                onToggleTheme = {
                                    scope.launch { drawerState.close() }
                                    vm.toggleLightDark()
                                },
                                onOpenMyProfile = {
                                    scope.launch { drawerState.close() }
                                    state.me?.let(vm::openMemberProfile)
                                },
                                onLogout = {
                                    scope.launch { drawerState.close() }
                                    vm.logout()
                                }
                            )
                        }
                    ) {
                        Scaffold(
                            snackbarHost = { SnackbarHost(snackbarHostState) },
                            contentWindowInsets = WindowInsets(0, 0, 0, 0),
                            topBar = {
                                SegahTopBar(
                                    currentTab = state.currentTab,
                                    studyingMembers = state.studyingMembers,
                                    unreadCount = state.unreadCount,
                                    onMenuClick = { scope.launch { drawerState.open() } },
                                    onThemeClick = vm::toggleLightDark,
                                    onNotificationsClick = { vm.setNotificationsDrawer(true) }
                                )
                            },
                            bottomBar = {
                                SegahBottomBar(
                                    currentTab = state.currentTab,
                                    onSelectTab = vm::selectTab
                                )
                            },
                            floatingActionButton = {
                                if (state.currentTab == AppTab.DASHBOARD || state.currentTab == AppTab.COMPETE) {
                                    FloatingActionButton(
                                        onClick = { vm.openQuickLog() },
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Add,
                                            contentDescription = "ثبت مطالعه"
                                        )
                                    }
                                }
                            }
                        ) { innerPadding ->
                            AmbientThemeBackdrop(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding)
                            ) {
                                when (state.currentTab) {
                                    AppTab.DASHBOARD -> DashboardScreen(
                                        snapshot = state.snapshot,
                                        examTitle = state.examTitle,
                                        examTargetIso = state.examTargetIso,
                                        onSaveExamCountdown = vm::saveExamCountdown,
                                        onClearExamCountdown = vm::clearExamCountdown,
                                        onQuickStartFocus = vm::quickStartPomodoro,
                                        onQuickLog = { vm.openQuickLog() },
                                        onGoTimer = { vm.selectTab(AppTab.TIMER) },
                                        onNudge = { m -> vm.sendNudge(m.id, m.name) },
                                        onOpenProfile = vm::openMemberProfile,
                                        onToggleRoutine = { rid -> vm.toggleRoutine(rid) },
                                        onReactActivity = { id, em -> vm.toggleReaction("activity", id, em) }
                                    )
                                    AppTab.TIMER -> TimerScreen(
                                        snapshot = state.snapshot,
                                        timer = state.timer,
                                        onSelectMode = vm::setTimerMode,
                                        onSelectSubject = vm::setTimerSubject,
                                        onStart = vm::startTimer,
                                        onPause = vm::pauseTimer,
                                        onOpenSaveDialog = vm::openSaveTimerDialog,
                                        onDismissSaveDialog = vm::dismissSaveTimerDialog,
                                        onStop = vm::requestStopTimer,
                                        onSaveTimerNote = vm::saveTimerSession,
                                        onDiscardTimer = vm::discardTimerAndStopServer,
                                        onEditLog = { log -> vm.openQuickLog(log) },
                                        onDeleteLog = vm::deleteStudyLog
                                    )
                                    AppTab.COMPETE -> CompeteScreen(
                                        snapshot = state.snapshot,
                                        onOpenProfile = vm::openMemberProfile
                                    )
                                    AppTab.CHAT -> ChatScreen(
                                        snapshot = state.snapshot,
                                        onSendMessage = { txt, replyId, linkUrl, linkTitle ->
                                            vm.sendChatMessage(txt, replyId, linkUrl, linkTitle)
                                        },
                                        onEditMessage = vm::editChatMessage,
                                        onShareStats = vm::shareTodayStatsInChat,
                                        onDeleteMessage = vm::deleteChatMessage,
                                        onReactMessage = { id, em -> vm.toggleReaction("message", id, em) }
                                    )
                                    AppTab.PLAN -> PlanScreen(
                                        snapshot = state.snapshot,
                                        onToggleRoutine = { rid -> vm.toggleRoutine(rid) },
                                        onAddRoutine = vm::saveRoutine,
                                        onDeleteRoutine = vm::deleteRoutine,
                                        onAddTask = vm::saveTask,
                                        onToggleTask = vm::toggleTask,
                                        onDeleteTask = vm::deleteTask
                                    )
                                    AppTab.NOTES -> NotesScreen(
                                        snapshot = state.snapshot,
                                        onAddNote = vm::saveNote,
                                        onEditNote = vm::editNote,
                                        onPinNote = vm::pinNote,
                                        onStarNote = vm::starNote,
                                        onDeleteNote = vm::deleteNote
                                    )
                                    AppTab.SETTINGS -> SettingsScreen(
                                        snapshot = state.snapshot,
                                        serverBaseUrl = vm.preferences.serverBaseUrl,
                                        notificationsEnabled = state.notificationsEnabled,
                                        isDarkTheme = state.activeThemeId.isDark,
                                        onToggleTheme = vm::toggleLightDark,
                                        onToggleNotifications = vm::toggleNotificationsPreference,
                                        onTestNotification = vm::sendTestNotification,
                                        onUpdateProfile = vm::updateProfile,
                                        onUploadAvatar = vm::uploadAvatarBase64,
                                        onChangePassword = vm::changePassword,
                                        onUpdateSquadGoal = vm::updateSquadGoal,
                                        onAddSubject = vm::saveSubject,
                                        onDeleteSubject = vm::deleteSubject,
                                        onManageMember = vm::manageMember,
                                        onAddMemberSlot = vm::addMemberSlot,
                                        onDeleteMemberSlot = vm::deleteMemberSlot,
                                        onNotify = vm::showToast,
                                        onDisconnectServer = vm::clearServerUrl
                                    )
                                }
                            }
                        }
                    }

                    // Modals
                    if (state.showQuickLogModal) {
                        QuickLogModal(
                            snapshot = state.snapshot,
                            editingLog = state.editingLog,
                            onDismiss = vm::closeQuickLog,
                            onSubmit = vm::logOrEditStudy
                        )
                    }

                    state.viewingProfileMember?.let { member ->
                        MemberProfileModal(
                            snapshot = state.snapshot,
                            member = member,
                            isMe = member.id == state.snapshot.user.memberId,
                            onDismiss = vm::closeMemberProfile,
                            onNudge = {
                                vm.sendNudge(member.id, member.name)
                                vm.closeMemberProfile()
                            },
                            onEditProfile = {
                                vm.closeMemberProfile()
                                vm.selectTab(AppTab.SETTINGS)
                            },
                            onOpenThemePicker = {
                                vm.toggleLightDark()
                            }
                        )
                    }

                    if (state.showNotificationsDrawer) {
                        NotificationsModal(
                            notifications = state.snapshot.notifications,
                            onMarkRead = vm::markNotificationRead,
                            onMarkAllRead = vm::markAllNotificationsRead,
                            onClearAll = vm::clearAllNotifications,
                            onDelete = vm::deleteNotification,
                            onDismiss = { vm.setNotificationsDrawer(false) }
                        )
                    }
                }
            }
        }
    }
}
