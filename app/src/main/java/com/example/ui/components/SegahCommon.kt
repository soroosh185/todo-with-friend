package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.*
import com.example.domain.JalaliCalendar
import com.example.domain.ScoringEngine
import com.example.ui.theme.LocalSegahPalette
import com.example.ui.theme.memberSlotColor
import com.example.ui.theme.parseHexColor

fun tabIcon(tab: AppTab, selected: Boolean): ImageVector = when (tab) {
    AppTab.DASHBOARD -> if (selected) Icons.Filled.Home else Icons.Outlined.Home
    AppTab.TIMER -> if (selected) Icons.Filled.Timer else Icons.Outlined.Timer
    AppTab.COMPETE -> if (selected) Icons.Filled.Leaderboard else Icons.Outlined.Leaderboard
    AppTab.CHAT -> if (selected) Icons.Filled.ChatBubble else Icons.Outlined.ChatBubbleOutline
    AppTab.PLAN -> if (selected) Icons.Filled.CheckCircle else Icons.Outlined.CheckCircle
    AppTab.NOTES -> if (selected) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder
    AppTab.SETTINGS -> if (selected) Icons.Filled.Settings else Icons.Outlined.Settings
}

fun reactionIcon(key: String): ImageVector = when (key) {
    "❤️" -> Icons.Filled.Favorite
    "🔥" -> Icons.Filled.LocalFireDepartment
    "⭐" -> Icons.Filled.Star
    "😄" -> Icons.Filled.SentimentSatisfied
    "👏", "👍" -> Icons.Filled.ThumbUp
    else -> Icons.Filled.ThumbUp
}

fun badgeIcon(id: String, unlocked: Boolean): ImageVector {
    if (!unlocked) return Icons.Outlined.Lock
    return when (id) {
        "first_win" -> Icons.Filled.EmojiEvents
        "star_compete" -> Icons.Filled.Star
        "five_day_streak" -> Icons.Filled.LocalFireDepartment
        "ten_golden_hours" -> Icons.Filled.Schedule
        "deep_focus" -> Icons.Filled.Psychology
        "plan_keeper" -> Icons.Filled.TaskAlt
        else -> Icons.Filled.Verified
    }
}

@Composable
fun SubjectDot(colorHex: String, size: Dp = 8.dp) {
    val p = LocalSegahPalette.current
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(parseHexColor(colorHex, p.primary))
    )
}

/**
 * Lightweight solid backdrop — zero Canvas overdraw or laggy animation loops on mobile.
 */
@Composable
fun AmbientThemeBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val p = LocalSegahPalette.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(p.background),
        content = content
    )
}

/**
 * Clean, flat native mobile card surface with subtle hairline border and zero decoration clutter.
 */
@Composable
fun ThemedCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    containerColor: Color? = null,
    borderColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val p = LocalSegahPalette.current
    val shape = RoundedCornerShape(p.cardCornerRadius)
    val bg = containerColor ?: p.surface
    val border = borderColor ?: p.border

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = shape,
        color = bg,
        border = BorderStroke(if (p.isDark) 0.75.dp else 0.75.dp, border),
        tonalElevation = 0.dp
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun MemberAvatar(
    member: Member,
    size: Dp = 42.dp,
    showLivePulse: Boolean = true,
    onClick: (() -> Unit)? = null
) {
    val p = LocalSegahPalette.current
    val bgColor = if (member.avatarBgColor.isNotBlank()) {
        parseHexColor(member.avatarBgColor, memberSlotColor(member.slot))
    } else {
        memberSlotColor(member.slot)
    }

    Box(
        modifier = Modifier
            .then(
                if (onClick != null) Modifier.minimumInteractiveComponentSize().clickable(onClick = onClick)
                else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(bgColor.copy(alpha = if (p.isDark) 0.24f else 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            if (member.avatarUrl.isNotBlank() &&
                (ScoringEngine.isSafeHttpsImageUrl(member.avatarUrl) || member.avatarUrl.startsWith("data:image/"))
            ) {
                AsyncImage(
                    model = member.avatarUrl,
                    contentDescription = "آواتار ${member.name}",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Text(
                    text = member.name.trim().take(1).ifBlank { "س" },
                    fontSize = (size.value * 0.42f).sp,
                    fontWeight = FontWeight.Bold,
                    color = bgColor
                )
            }
        }
        if (showLivePulse && member.isStudying) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .size((size * 0.28f).coerceIn(9.dp, 12.dp))
                    .clip(CircleShape)
                    .background(p.success)
                    .border(2.dp, p.surface, CircleShape)
            )
        }
    }
}

@Composable
fun SegahTopBar(
    currentTab: AppTab,
    studyingMembers: List<Member>,
    unreadCount: Int,
    onMenuClick: () -> Unit,
    onThemeClick: () -> Unit,
    onNotificationsClick: () -> Unit
) {
    val p = LocalSegahPalette.current
    Surface(
        color = p.surface,
        tonalElevation = 0.dp
    ) {
        Column(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onMenuClick,
                    modifier = Modifier.testTag("menu_button")
                ) {
                    Icon(Icons.Filled.Menu, contentDescription = "منو", tint = p.textPrimary)
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = currentTab.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = p.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (currentTab == AppTab.CHAT && studyingMembers.isNotEmpty()) {
                        Text(
                            text = "${studyingMembers.joinToString("، ") { it.name }} مشغول مطالعه",
                            style = MaterialTheme.typography.labelSmall,
                            color = p.success,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Text(
                            text = JalaliCalendar.formatFullPersianDate(),
                            style = MaterialTheme.typography.labelSmall,
                            color = p.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Simple one-tap Light/Dark switch
                IconButton(
                    onClick = onThemeClick,
                    modifier = Modifier.testTag("theme_button")
                ) {
                    Icon(
                        imageVector = if (p.isDark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                        contentDescription = if (p.isDark) "حالت روشن" else "حالت تاریک",
                        tint = p.textPrimary
                    )
                }

                IconButton(
                    onClick = onNotificationsClick,
                    modifier = Modifier.testTag("notifications_button")
                ) {
                    BadgedBox(
                        badge = {
                            if (unreadCount > 0) {
                                Badge(containerColor = p.danger) {
                                    Text(
                                        JalaliCalendar.toPersianDigits(unreadCount.coerceAtMost(99)),
                                        color = Color.White,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Notifications,
                            contentDescription = "اعلان‌ها",
                            tint = p.textPrimary
                        )
                    }
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = p.border)
        }
    }
}

@Composable
fun SegahBottomBar(
    currentTab: AppTab,
    onSelectTab: (AppTab) -> Unit
) {
    val p = LocalSegahPalette.current
    val items = AppTab.entries.filter { it.showInBottomBar }
    Column {
        HorizontalDivider(thickness = 0.5.dp, color = p.border)
        NavigationBar(
            containerColor = p.surface,
            tonalElevation = 0.dp,
            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            items.forEach { tab ->
                val selected = currentTab == tab
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelectTab(tab) },
                    modifier = Modifier.testTag("nav_${tab.route}"),
                    icon = {
                        Icon(
                            imageVector = tabIcon(tab, selected),
                            contentDescription = tab.shortTitle
                        )
                    },
                    label = {
                        Text(
                            text = tab.shortTitle,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = p.primary,
                        selectedTextColor = p.primary,
                        indicatorColor = p.primarySoft,
                        unselectedIconColor = p.textSecondary,
                        unselectedTextColor = p.textSecondary
                    )
                )
            }
        }
    }
}

@Composable
fun SegahDrawerContent(
    currentTab: AppTab,
    me: Member?,
    myStats: MemberProfileStats?,
    unreadCount: Int,
    onSelectTab: (AppTab) -> Unit,
    onOpenNotifications: () -> Unit,
    onToggleTheme: () -> Unit,
    onOpenMyProfile: () -> Unit,
    onLogout: () -> Unit
) {
    val p = LocalSegahPalette.current
    ModalDrawerSheet(
        drawerContainerColor = p.surface,
        drawerContentColor = p.textPrimary,
        modifier = Modifier.widthIn(max = 280.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 14.dp)
                .verticalScroll(rememberScrollState())
        ) {
            // Simple clean profile header inside drawer
            if (me != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenMyProfile)
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MemberAvatar(member = me, size = 46.dp, showLivePulse = false)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            me.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = p.textPrimary
                        )
                        Text(
                            myStats?.let {
                                "سطح ${JalaliCalendar.toPersianDigits(it.level.index)} · ${JalaliCalendar.toPersianDigits(it.totalPoints)} امتیاز"
                            } ?: "سه‌گاه",
                            style = MaterialTheme.typography.bodySmall,
                            color = p.textSecondary
                        )
                    }
                    Icon(Icons.Filled.ChevronLeft, contentDescription = null, tint = p.textSecondary)
                }
            } else {
                Text(
                    "سه‌گاه",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(10.dp)
                )
            }

            HorizontalDivider(color = p.border, modifier = Modifier.padding(vertical = 8.dp))

            AppTab.entries.forEach { tab ->
                val selected = tab == currentTab
                NavigationDrawerItem(
                    label = { Text(tab.title, style = MaterialTheme.typography.bodyLarge) },
                    icon = { Icon(tabIcon(tab, selected), contentDescription = null) },
                    selected = selected,
                    onClick = { onSelectTab(tab) },
                    colors = NavigationDrawerItemDefaults.colors(
                        selectedContainerColor = p.primarySoft,
                        selectedIconColor = p.primary,
                        selectedTextColor = p.primary,
                        unselectedIconColor = p.textSecondary,
                        unselectedTextColor = p.textPrimary
                    ),
                    modifier = Modifier.padding(vertical = 1.dp)
                )
            }

            HorizontalDivider(color = p.border, modifier = Modifier.padding(vertical = 8.dp))

            NavigationDrawerItem(
                label = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("اعلان‌ها", modifier = Modifier.weight(1f))
                        if (unreadCount > 0) {
                            Surface(color = p.danger, shape = CircleShape) {
                                Text(
                                    JalaliCalendar.toPersianDigits(unreadCount),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                },
                icon = { Icon(Icons.Outlined.Notifications, contentDescription = null) },
                selected = false,
                onClick = onOpenNotifications
            )

            NavigationDrawerItem(
                label = { Text(if (p.isDark) "حالت روشن" else "حالت تاریک") },
                icon = {
                    Icon(
                        if (p.isDark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                        contentDescription = null
                    )
                },
                selected = false,
                onClick = onToggleTheme
            )

            Spacer(modifier = Modifier.weight(1f))

            TextButton(
                onClick = onLogout,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("logout_button")
            ) {
                Icon(Icons.Filled.Logout, contentDescription = null, tint = p.danger, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("خروج از حساب", color = p.danger)
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val p = LocalSegahPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp, start = 2.dp, end = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = p.textSecondary,
            fontWeight = FontWeight.SemiBold
        )
        if (actionLabel != null && onAction != null) {
            TextButton(
                onClick = onAction,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text(actionLabel, style = MaterialTheme.typography.labelLarge, color = p.primary)
            }
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    val p = LocalSegahPalette.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 28.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = p.textSecondary.copy(alpha = 0.55f),
            modifier = Modifier.size(36.dp)
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
        Spacer(modifier = Modifier.height(4.dp))
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
    }
}
