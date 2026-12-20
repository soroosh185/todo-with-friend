<?php
declare(strict_types=1);

header('Content-Type: application/json; charset=utf-8');
header('X-Content-Type-Options: nosniff');

function jsonOut(array $data, int $code = 200): void {
    http_response_code($code);
    echo json_encode($data, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
    exit;
}

function nowMs(): int { return (int) round(microtime(true) * 1000); }
function uid(string $prefix = 'id'): string { return $prefix . '_' . bin2hex(random_bytes(6)); }
function bodyJson(): array {
    $raw = file_get_contents('php://input');
    if (!$raw) return [];
    $d = json_decode($raw, true);
    return is_array($d) ? $d : [];
}
function safeWebUrl(string $url): bool {
    $u = strtolower(trim($url));
    return $u === '' || strpos($u, 'https://') === 0 || strpos($u, 'http://') === 0;
}
function safeAvatarUrl(string $url): bool {
    $u = strtolower(trim($url));
    return $u === '' || strpos($u, 'https://') === 0 || strpos($u, 'data:image/') === 0;
}

$configPath = __DIR__ . '/config.php';
$action = $_GET['action'] ?? 'status';

if (!file_exists($configPath)) {
    jsonOut([
        'ok' => $action === 'status',
        'config_missing' => true,
        'status' => 'config_missing',
        'message' => 'فایل api/config.php هنوز ساخته نشده است. config.example.php را کپی و تنظیمات MySQL را تکمیل کنید.',
    ], $action === 'status' ? 200 : 503);
}

$config = require $configPath;
$dsn = sprintf(
    'mysql:host=%s;port=%d;dbname=%s;charset=utf8mb4',
    $config['db_host'],
    (int)($config['db_port'] ?? 3306),
    $config['db_name']
);

try {
    $pdo = new PDO($dsn, $config['db_user'], $config['db_pass'], [
        PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION,
        PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC,
        PDO::ATTR_EMULATE_PREPARES => false,
    ]);
} catch (Throwable $e) {
    jsonOut(['ok' => false, 'config_missing' => true, 'message' => 'اتصال به دیتابیس MySQL برقرار نشد.'], 503);
}

// Auto-bootstrap all 17 tables & seed default squad/members/subjects on first run (self-contained, works even if schema.sql is not uploaded)
function ensureSchema(PDO $pdo): void {
    $ddl = [
        "CREATE TABLE IF NOT EXISTS segah_squad (
            id VARCHAR(32) PRIMARY KEY,
            name VARCHAR(100) NOT NULL DEFAULT 'سه‌گاه',
            daily_group_goal_minutes INT NOT NULL DEFAULT 480,
            weekly_pact TEXT NOT NULL,
            state_version BIGINT NOT NULL DEFAULT 1,
            updated_at BIGINT NOT NULL
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",
        "CREATE TABLE IF NOT EXISTS segah_members (
            id VARCHAR(40) PRIMARY KEY,
            slot INT NOT NULL UNIQUE,
            name VARCHAR(80) NOT NULL,
            theme_id VARCHAR(32) NOT NULL DEFAULT 'classic_light',
            avatar_emoji VARCHAR(16) NOT NULL DEFAULT '📚',
            avatar_url MEDIUMTEXT NULL,
            avatar_bg_color VARCHAR(16) NOT NULL DEFAULT '',
            avatar_frame VARCHAR(24) NOT NULL DEFAULT 'simple',
            status_text VARCHAR(160) NOT NULL DEFAULT '',
            bio TEXT NULL,
            favorite_subject_id VARCHAR(40) NOT NULL DEFAULT '',
            study_style VARCHAR(24) NOT NULL DEFAULT 'flexible',
            major_goal VARCHAR(120) NOT NULL DEFAULT '',
            motto VARCHAR(160) NOT NULL DEFAULT '',
            daily_goal_minutes INT NOT NULL DEFAULT 180,
            is_studying TINYINT(1) NOT NULL DEFAULT 0,
            studying_subject_id VARCHAR(40) NOT NULL DEFAULT '',
            studying_started_at BIGINT NOT NULL DEFAULT 0
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",
        "CREATE TABLE IF NOT EXISTS segah_users (
            id VARCHAR(40) PRIMARY KEY,
            member_id VARCHAR(40) NOT NULL UNIQUE,
            username VARCHAR(50) NOT NULL UNIQUE,
            password_hash VARCHAR(255) NOT NULL,
            is_admin TINYINT(1) NOT NULL DEFAULT 0,
            created_at BIGINT NOT NULL,
            CONSTRAINT fk_segah_users_member FOREIGN KEY (member_id) REFERENCES segah_members(id) ON DELETE CASCADE
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",
        "CREATE TABLE IF NOT EXISTS segah_sessions (
            token_hash CHAR(64) PRIMARY KEY,
            user_id VARCHAR(40) NOT NULL,
            expires_at BIGINT NOT NULL,
            created_at BIGINT NOT NULL,
            INDEX idx_segah_sessions_user (user_id),
            CONSTRAINT fk_segah_sessions_user FOREIGN KEY (user_id) REFERENCES segah_users(id) ON DELETE CASCADE
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",
        "CREATE TABLE IF NOT EXISTS segah_login_attempts (
            id BIGINT AUTO_INCREMENT PRIMARY KEY,
            ip_address VARCHAR(64) NOT NULL,
            username VARCHAR(50) NOT NULL DEFAULT '',
            attempted_at BIGINT NOT NULL,
            INDEX idx_segah_login_ip_time (ip_address, attempted_at)
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",
        "CREATE TABLE IF NOT EXISTS segah_subjects (
            id VARCHAR(40) PRIMARY KEY,
            name VARCHAR(80) NOT NULL,
            color_hex VARCHAR(16) NOT NULL DEFAULT '#0F766E',
            icon_emoji VARCHAR(16) NOT NULL DEFAULT '📘',
            is_default TINYINT(1) NOT NULL DEFAULT 0,
            created_at BIGINT NOT NULL
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",
        "CREATE TABLE IF NOT EXISTS segah_study_logs (
            id VARCHAR(40) PRIMARY KEY,
            member_id VARCHAR(40) NOT NULL,
            subject_id VARCHAR(40) NOT NULL,
            minutes INT NOT NULL,
            log_date CHAR(10) NOT NULL,
            started_at BIGINT NOT NULL DEFAULT 0,
            note TEXT NULL,
            routine_id VARCHAR(40) NULL,
            created_at BIGINT NOT NULL,
            INDEX idx_segah_logs_member_date (member_id, log_date),
            CONSTRAINT fk_segah_logs_member FOREIGN KEY (member_id) REFERENCES segah_members(id) ON DELETE CASCADE
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",
        "CREATE TABLE IF NOT EXISTS segah_routines (
            id VARCHAR(40) PRIMARY KEY,
            title VARCHAR(140) NOT NULL,
            scope VARCHAR(16) NOT NULL DEFAULT 'group',
            owner_id VARCHAR(40) NOT NULL,
            subject_id VARCHAR(40) NOT NULL DEFAULT '',
            target_minutes INT NOT NULL DEFAULT 0,
            created_at BIGINT NOT NULL
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",
        "CREATE TABLE IF NOT EXISTS segah_routine_checkins (
            id VARCHAR(40) PRIMARY KEY,
            routine_id VARCHAR(40) NOT NULL,
            member_id VARCHAR(40) NOT NULL,
            checkin_date CHAR(10) NOT NULL,
            auto_log_id VARCHAR(40) NULL,
            UNIQUE KEY uq_routine_member_date (routine_id, member_id, checkin_date),
            CONSTRAINT fk_segah_rc_routine FOREIGN KEY (routine_id) REFERENCES segah_routines(id) ON DELETE CASCADE
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",
        "CREATE TABLE IF NOT EXISTS segah_tasks (
            id VARCHAR(40) PRIMARY KEY,
            member_id VARCHAR(40) NOT NULL,
            title VARCHAR(160) NOT NULL,
            task_date CHAR(10) NOT NULL,
            subject_id VARCHAR(40) NOT NULL DEFAULT '',
            planned_minutes INT NOT NULL DEFAULT 0,
            is_done TINYINT(1) NOT NULL DEFAULT 0,
            created_at BIGINT NOT NULL,
            INDEX idx_segah_tasks_date (task_date)
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",
        "CREATE TABLE IF NOT EXISTS segah_squad_rules (
            id VARCHAR(40) PRIMARY KEY,
            title VARCHAR(180) NOT NULL,
            rule_type VARCHAR(8) NOT NULL DEFAULT 'do',
            target_member_id VARCHAR(40) NULL,
            created_by VARCHAR(40) NOT NULL,
            created_at BIGINT NOT NULL
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",
        "CREATE TABLE IF NOT EXISTS segah_rule_checkins (
            id VARCHAR(40) PRIMARY KEY,
            rule_id VARCHAR(40) NOT NULL,
            member_id VARCHAR(40) NOT NULL,
            checkin_date CHAR(10) NOT NULL,
            status VARCHAR(16) NOT NULL,
            UNIQUE KEY uq_rule_member_date (rule_id, member_id, checkin_date),
            CONSTRAINT fk_segah_rulec_rule FOREIGN KEY (rule_id) REFERENCES segah_squad_rules(id) ON DELETE CASCADE
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",
        "CREATE TABLE IF NOT EXISTS segah_personal_rules (
            id VARCHAR(40) PRIMARY KEY,
            member_id VARCHAR(40) NOT NULL,
            title VARCHAR(180) NOT NULL,
            rule_type VARCHAR(8) NOT NULL DEFAULT 'do',
            checked_dates_json TEXT NOT NULL,
            created_at BIGINT NOT NULL
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",
        "CREATE TABLE IF NOT EXISTS segah_notes (
            id VARCHAR(40) PRIMARY KEY,
            author_id VARCHAR(40) NOT NULL,
            subject_id VARCHAR(40) NOT NULL DEFAULT '',
            title VARCHAR(160) NOT NULL,
            content TEXT NOT NULL,
            link_url VARCHAR(500) NOT NULL DEFAULT '',
            is_pinned TINYINT(1) NOT NULL DEFAULT 0,
            starred_by_json TEXT NOT NULL,
            created_at BIGINT NOT NULL
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",
        "CREATE TABLE IF NOT EXISTS segah_messages (
            id VARCHAR(40) PRIMARY KEY,
            sender_id VARCHAR(40) NOT NULL,
            text_body TEXT NOT NULL,
            reply_to_id VARCHAR(40) NULL,
            link_url VARCHAR(500) NOT NULL DEFAULT '',
            link_title VARCHAR(180) NOT NULL DEFAULT '',
            message_type VARCHAR(16) NOT NULL DEFAULT 'text',
            created_at BIGINT NOT NULL,
            INDEX idx_segah_messages_time (created_at)
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",
        "CREATE TABLE IF NOT EXISTS segah_reactions (
            id VARCHAR(40) PRIMARY KEY,
            target_type VARCHAR(16) NOT NULL,
            target_id VARCHAR(40) NOT NULL,
            member_id VARCHAR(40) NOT NULL,
            emoji VARCHAR(16) NOT NULL,
            UNIQUE KEY uq_react (target_type, target_id, member_id, emoji)
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",
        "CREATE TABLE IF NOT EXISTS segah_notifications (
            id VARCHAR(40) PRIMARY KEY,
            recipient_id VARCHAR(40) NOT NULL,
            actor_id VARCHAR(40) NOT NULL DEFAULT '',
            notif_type VARCHAR(24) NOT NULL,
            title VARCHAR(140) NOT NULL,
            body TEXT NOT NULL,
            is_read TINYINT(1) NOT NULL DEFAULT 0,
            created_at BIGINT NOT NULL,
            INDEX idx_segah_notifs_rec (recipient_id, created_at)
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",
    ];

    $pdo->exec('SET NAMES utf8mb4');
    $check = $pdo->query("SHOW TABLES LIKE 'segah_squad'")->fetch();
    if (!$check) {
        foreach ($ddl as $sql) {
            $pdo->exec($sql);
        }
    }

    $sq = $pdo->query("SELECT id FROM segah_squad WHERE id = 'default'")->fetch();
    if (!$sq) {
        $t = nowMs();
        $pdo->prepare("INSERT INTO segah_squad (id, name, daily_group_goal_minutes, weekly_pact, state_version, updated_at) VALUES ('default','سه‌گاه',480,'هر روز حداقل ۲ ساعت مطالعه متمرکز',1,?)")
            ->execute([$t]);
        $defaults = [
            ['m_1', 1, 'سروش', 'classic_light', '🎯'],
            ['m_2', 2, 'متین', 'obsidian_forge', '⚡'],
            ['m_3', 3, 'آوا', 'bloom_garden', '🌸'],
        ];
        $insM = $pdo->prepare("INSERT IGNORE INTO segah_members (id, slot, name, theme_id, avatar_emoji, daily_goal_minutes) VALUES (?,?,?,?,?,180)");
        foreach ($defaults as $m) { $insM->execute($m); }

        $subjects = [
            ['sub_uni', 'درس و دانشگاه', '#0F766E', '🎓'],
            ['sub_ai', 'هوش مصنوعی', '#2563EB', '🤖'],
            ['sub_en', 'زبان انگلیسی', '#D97706', '🌍'],
            ['sub_code', 'برنامه‌نویسی', '#7C3AED', '💻'],
            ['sub_proj', 'پروژه عملی', '#DB2777', '🛠️'],
            ['sub_free', 'مطالعه آزاد', '#059669', '📚'],
        ];
        $insS = $pdo->prepare("INSERT IGNORE INTO segah_subjects (id, name, color_hex, icon_emoji, is_default, created_at) VALUES (?,?,?,?,1,?)");
        foreach ($subjects as $s) { $insS->execute([$s[0], $s[1], $s[2], $s[3], $t]); }
    }
}

try {
    ensureSchema($pdo);
} catch (Throwable $e) {
    jsonOut([
        'ok' => false,
        'message' => 'خطا در ساخت خودکار جداول MySQL: ' . $e->getMessage(),
    ], 500);
}

// CSRF defense for state-changing POST requests
if ($_SERVER['REQUEST_METHOD'] === 'POST') {
    $xhr = $_SERVER['HTTP_X_REQUESTED_WITH'] ?? '';
    if (strtolower($xhr) !== 'xmlhttprequest') {
        jsonOut(['ok' => false, 'message' => 'درخواست نامعتبر (CSRF).'], 403);
    }
    $origin = $_SERVER['HTTP_ORIGIN'] ?? '';
    if ($origin !== '') {
        $originHost = parse_url($origin, PHP_URL_HOST);
        $serverHost = $_SERVER['HTTP_HOST'] ? parse_url('http://' . $_SERVER['HTTP_HOST'], PHP_URL_HOST) : '';
        if ($originHost && $serverHost && strcasecmp($originHost, $serverHost) !== 0) {
            jsonOut(['ok' => false, 'message' => 'مبدا درخواست مجاز نیست.'], 403);
        }
    }
}

$cookieName = $config['session_cookie_name'] ?? 'segah_sid';
$sessionTtl = (int)($config['session_ttl_seconds'] ?? 2592000);

function setSessionCookie(string $name, string $token, int $expiresSec): void {
    $isHttps = (!empty($_SERVER['HTTPS']) && $_SERVER['HTTPS'] !== 'off');
    setcookie($name, $token, [
        'expires' => $expiresSec,
        'path' => '/',
        'httponly' => true,
        'samesite' => 'Lax',
        'secure' => $isHttps,
    ]);
}

function createSession(PDO $pdo, string $userId, string $cookieName, int $ttl): void {
    $token = bin2hex(random_bytes(32));
    $hash = hash('sha256', $token);
    $now = nowMs();
    $exp = $now + ($ttl * 1000);
    $pdo->prepare("INSERT INTO segah_sessions (token_hash, user_id, expires_at, created_at) VALUES (?,?,?,?)")
        ->execute([$hash, $userId, $exp, $now]);
    setSessionCookie($cookieName, $token, time() + $ttl);
}

function currentUser(PDO $pdo, string $cookieName): ?array {
    $token = $_COOKIE[$cookieName] ?? '';
    if ($token === '') return null;
    $hash = hash('sha256', $token);
    $stmt = $pdo->prepare("SELECT u.id, u.member_id, u.username, u.is_admin, s.expires_at FROM segah_sessions s JOIN segah_users u ON u.id = s.user_id WHERE s.token_hash = ? LIMIT 1");
    $stmt->execute([$hash]);
    $row = $stmt->fetch();
    if (!$row || (int)$row['expires_at'] < nowMs()) return null;
    return [
        'id' => $row['id'],
        'member_id' => $row['member_id'],
        'username' => $row['username'],
        'is_admin' => (bool)$row['is_admin'],
    ];
}

function bumpVersion(PDO $pdo): int {
    $pdo->prepare("UPDATE segah_squad SET state_version = state_version + 1, updated_at = ? WHERE id = 'default'")
        ->execute([nowMs()]);
    return (int)$pdo->query("SELECT state_version FROM segah_squad WHERE id = 'default'")->fetchColumn();
}

function notifyOthers(PDO $pdo, string $actorId, string $type, string $title, string $body, ?string $onlyRecipient = null): void {
    $t = nowMs();
    $ins = $pdo->prepare("INSERT INTO segah_notifications (id, recipient_id, actor_id, notif_type, title, body, is_read, created_at) VALUES (?,?,?,?,?,?,0,?)");
    if ($onlyRecipient !== null) {
        $ins->execute([uid('ntf'), $onlyRecipient, $actorId, $type, $title, $body, $t]);
        return;
    }
    $members = $pdo->query("SELECT id FROM segah_members")->fetchAll(PDO::FETCH_COLUMN);
    foreach ($members as $mid) {
        if ($mid !== $actorId) {
            $ins->execute([uid('ntf'), $mid, $actorId, $type, $title, $body, $t]);
        }
    }
}

function buildState(PDO $pdo, array $user): array {
    $meId = $user['member_id'];
    $squad = $pdo->query("SELECT * FROM segah_squad WHERE id = 'default'")->fetch();
    $version = (int)($squad['state_version'] ?? 1);

    $membersRaw = $pdo->query("SELECT m.*, u.username, u.is_admin, (u.id IS NOT NULL) AS has_account FROM segah_members m LEFT JOIN segah_users u ON u.member_id = m.id ORDER BY m.slot ASC")->fetchAll();
    $members = array_map(static function ($m) {
        return [
            'id' => $m['id'],
            'slot' => (int)$m['slot'],
            'name' => $m['name'],
            'username' => (string)($m['username'] ?? ''),
            'has_account' => (bool)$m['has_account'],
            'is_admin' => (bool)($m['is_admin'] ?? false),
            'theme_id' => $m['theme_id'],
            'avatar_emoji' => $m['avatar_emoji'],
            'avatar_url' => (string)($m['avatar_url'] ?? ''),
            'avatar_bg_color' => $m['avatar_bg_color'],
            'avatar_frame' => $m['avatar_frame'],
            'status_text' => $m['status_text'],
            'bio' => (string)($m['bio'] ?? ''),
            'favorite_subject_id' => $m['favorite_subject_id'],
            'study_style' => $m['study_style'],
            'major_goal' => $m['major_goal'],
            'motto' => $m['motto'],
            'daily_goal_minutes' => (int)$m['daily_goal_minutes'],
            'is_studying' => (bool)$m['is_studying'],
            'studying_subject_id' => $m['studying_subject_id'],
            'studying_started_at' => (int)$m['studying_started_at'],
        ];
    }, $membersRaw);

    $subjects = array_map(static function ($s) {
        return [
            'id' => $s['id'], 'name' => $s['name'], 'color_hex' => $s['color_hex'],
            'icon_emoji' => $s['icon_emoji'], 'is_default' => (bool)$s['is_default'],
        ];
    }, $pdo->query("SELECT * FROM segah_subjects ORDER BY created_at ASC")->fetchAll());

    $logs = array_map(static function ($l) {
        return [
            'id' => $l['id'], 'member_id' => $l['member_id'], 'subject_id' => $l['subject_id'],
            'minutes' => (int)$l['minutes'], 'date' => $l['log_date'],
            'started_at' => (int)$l['started_at'], 'note' => (string)($l['note'] ?? ''),
            'routine_id' => $l['routine_id'], 'created_at' => (int)$l['created_at'],
        ];
    }, $pdo->query("SELECT * FROM segah_study_logs ORDER BY created_at DESC LIMIT 600")->fetchAll());

    $routines = array_map(static function ($r) {
        return [
            'id' => $r['id'], 'title' => $r['title'], 'scope' => $r['scope'],
            'owner_id' => $r['owner_id'], 'subject_id' => $r['subject_id'],
            'target_minutes' => (int)$r['target_minutes'],
        ];
    }, $pdo->query("SELECT * FROM segah_routines ORDER BY created_at ASC")->fetchAll());

    $routineCheckins = array_map(static function ($c) {
        return [
            'id' => $c['id'], 'routine_id' => $c['routine_id'], 'member_id' => $c['member_id'],
            'date' => $c['checkin_date'], 'auto_log_id' => $c['auto_log_id'],
        ];
    }, $pdo->query("SELECT * FROM segah_routine_checkins")->fetchAll());

    $tasks = array_map(static function ($t) {
        return [
            'id' => $t['id'], 'member_id' => $t['member_id'], 'title' => $t['title'],
            'date' => $t['task_date'], 'subject_id' => $t['subject_id'],
            'planned_minutes' => (int)$t['planned_minutes'], 'is_done' => (bool)$t['is_done'],
            'created_at' => (int)$t['created_at'],
        ];
    }, $pdo->query("SELECT * FROM segah_tasks ORDER BY created_at DESC LIMIT 400")->fetchAll());

    $squadRules = array_map(static function ($r) {
        return [
            'id' => $r['id'], 'title' => $r['title'], 'type' => $r['rule_type'],
            'target_member_id' => $r['target_member_id'], 'created_by' => $r['created_by'],
        ];
    }, $pdo->query("SELECT * FROM segah_squad_rules ORDER BY created_at ASC")->fetchAll());

    $ruleCheckins = array_map(static function ($c) {
        return [
            'id' => $c['id'], 'rule_id' => $c['rule_id'], 'member_id' => $c['member_id'],
            'date' => $c['checkin_date'], 'status' => $c['status'],
        ];
    }, $pdo->query("SELECT * FROM segah_rule_checkins")->fetchAll());

    $prStmt = $pdo->prepare("SELECT * FROM segah_personal_rules WHERE member_id = ? ORDER BY created_at ASC");
    $prStmt->execute([$meId]);
    $todayIso = gmdate('Y-m-d');
    $personalRules = array_map(static function ($r) use ($todayIso) {
        $dates = json_decode($r['checked_dates_json'], true);
        if (!is_array($dates)) $dates = [];
        return [
            'id' => $r['id'], 'member_id' => $r['member_id'], 'title' => $r['title'],
            'type' => $r['rule_type'], 'checked_today' => in_array($todayIso, $dates, true),
            'checked_dates' => $dates,
        ];
    }, $prStmt->fetchAll());

    $notes = array_map(static function ($n) {
        $stars = json_decode($n['starred_by_json'], true);
        return [
            'id' => $n['id'], 'author_id' => $n['author_id'], 'subject_id' => $n['subject_id'],
            'title' => $n['title'], 'content' => $n['content'], 'link_url' => $n['link_url'],
            'is_pinned' => (bool)$n['is_pinned'], 'starred_by' => is_array($stars) ? $stars : [],
            'created_at' => (int)$n['created_at'],
        ];
    }, $pdo->query("SELECT * FROM segah_notes ORDER BY is_pinned DESC, created_at DESC LIMIT 200")->fetchAll());

    $memberNames = [];
    foreach ($members as $m) $memberNames[$m['id']] = $m['name'];
    $msgsRaw = $pdo->query("SELECT * FROM segah_messages ORDER BY created_at ASC LIMIT 250")->fetchAll();
    $msgMap = [];
    foreach ($msgsRaw as $m) $msgMap[$m['id']] = $m;
    $messages = array_map(static function ($m) use ($msgMap, $memberNames) {
        $rep = $m['reply_to_id'] && isset($msgMap[$m['reply_to_id']]) ? $msgMap[$m['reply_to_id']] : null;
        return [
            'id' => $m['id'], 'sender_id' => $m['sender_id'], 'text' => $m['text_body'],
            'reply_to_id' => $m['reply_to_id'],
            'reply_preview_text' => $rep ? mb_substr($rep['text_body'], 0, 80) : '',
            'reply_sender_name' => $rep ? ($memberNames[$rep['sender_id']] ?? '') : '',
            'link_url' => $m['link_url'], 'link_title' => $m['link_title'],
            'message_type' => $m['message_type'], 'created_at' => (int)$m['created_at'],
        ];
    }, $msgsRaw);

    $reactions = $pdo->query("SELECT id, target_type, target_id, member_id, emoji FROM segah_reactions")->fetchAll();

    $ntfStmt = $pdo->prepare("SELECT * FROM segah_notifications WHERE recipient_id = ? ORDER BY created_at DESC LIMIT 80");
    $ntfStmt->execute([$meId]);
    $notifications = array_map(static function ($n) {
        return [
            'id' => $n['id'], 'type' => $n['notif_type'], 'title' => $n['title'],
            'body' => $n['body'], 'actor_id' => $n['actor_id'],
            'is_read' => (bool)$n['is_read'], 'created_at' => (int)$n['created_at'],
        ];
    }, $ntfStmt->fetchAll());

    return [
        'version' => $version,
        'user' => $user,
        'squad' => [
            'id' => $squad['id'], 'name' => $squad['name'],
            'daily_group_goal_minutes' => (int)$squad['daily_group_goal_minutes'],
            'weekly_pact' => $squad['weekly_pact'],
            'state_version' => $version,
        ],
        'members' => $members, 'subjects' => $subjects, 'study_logs' => $logs,
        'routines' => $routines, 'routine_checkins' => $routineCheckins,
        'tasks' => $tasks, 'squad_rules' => $squadRules, 'rule_checkins' => $ruleCheckins,
        'personal_rules' => $personalRules, 'notes' => $notes, 'messages' => $messages,
        'reactions' => $reactions, 'notifications' => $notifications,
    ];
}

// --- Public routes ---
if ($action === 'status') {
    $adminExists = (bool)$pdo->query("SELECT id FROM segah_users WHERE is_admin = 1 LIMIT 1")->fetch();
    $u = currentUser($pdo, $cookieName);
    jsonOut([
        'ok' => true,
        'needs_setup' => !$adminExists,
        'admin_username' => 'soroosh',
        'authenticated' => $u !== null,
        'user' => $u,
    ]);
}

if ($action === 'setup_admin' && $_SERVER['REQUEST_METHOD'] === 'POST') {
    $adminExists = (bool)$pdo->query("SELECT id FROM segah_users WHERE is_admin = 1 LIMIT 1")->fetch();
    if ($adminExists) jsonOut(['ok' => false, 'message' => 'حساب مدیر قبلاً ساخته شده و قفل است.'], 409);
    $b = bodyJson();
    $pw = (string)($b['password'] ?? '');
    if (strlen($pw) < 6) jsonOut(['ok' => false, 'message' => 'رمز عبور باید حداقل ۶ کاراکتر باشد.'], 400);
    $uid = uid('usr');
    $pdo->prepare("INSERT INTO segah_users (id, member_id, username, password_hash, is_admin, created_at) VALUES (?, 'm_1', 'soroosh', ?, 1, ?)")
        ->execute([$uid, password_hash($pw, PASSWORD_DEFAULT), nowMs()]);
    createSession($pdo, $uid, $cookieName, $sessionTtl);
    bumpVersion($pdo);
    jsonOut(['ok' => true]);
}

if ($action === 'login' && $_SERVER['REQUEST_METHOD'] === 'POST') {
    $ip = $_SERVER['REMOTE_ADDR'] ?? '0.0.0.0';
    $cutoff = nowMs() - (15 * 60 * 1000);
    $cntStmt = $pdo->prepare("SELECT COUNT(*) FROM segah_login_attempts WHERE ip_address = ? AND attempted_at > ?");
    $cntStmt->execute([$ip, $cutoff]);
    if ((int)$cntStmt->fetchColumn() >= 10) {
        jsonOut(['ok' => false, 'message' => 'تعداد تلاش ناموفق زیاد بوده است. ۱۵ دقیقه بعد دوباره امتحان کنید.'], 429);
    }
    $b = bodyJson();
    $username = strtolower(trim((string)($b['username'] ?? '')));
    $pw = (string)($b['password'] ?? '');
    $stmt = $pdo->prepare("SELECT * FROM segah_users WHERE LOWER(username) = ? LIMIT 1");
    $stmt->execute([$username]);
    $row = $stmt->fetch();
    if (!$row || !password_verify($pw, $row['password_hash'])) {
        $pdo->prepare("INSERT INTO segah_login_attempts (ip_address, username, attempted_at) VALUES (?,?,?)")
            ->execute([$ip, $username, nowMs()]);
        jsonOut(['ok' => false, 'message' => 'نام کاربری یا رمز عبور اشتباه است.'], 401);
    }
    createSession($pdo, $row['id'], $cookieName, $sessionTtl);
    jsonOut(['ok' => true]);
}

if ($action === 'logout' && $_SERVER['REQUEST_METHOD'] === 'POST') {
    $token = $_COOKIE[$cookieName] ?? '';
    if ($token !== '') {
        $pdo->prepare("DELETE FROM segah_sessions WHERE token_hash = ?")->execute([hash('sha256', $token)]);
    }
    setSessionCookie($cookieName, '', time() - 3600);
    jsonOut(['ok' => true]);
}

// --- Protected routes ---
$user = currentUser($pdo, $cookieName);
if (!$user) jsonOut(['ok' => false, 'message' => 'ابتدا وارد حساب خود شوید.'], 401);
$meId = $user['member_id'];
$isAdmin = $user['is_admin'];
$b = $_SERVER['REQUEST_METHOD'] === 'POST' ? bodyJson() : [];

if ($action === 'poll') {
    $clientVersion = (int)($_GET['version'] ?? 0);
    $serverVersion = (int)$pdo->query("SELECT state_version FROM segah_squad WHERE id = 'default'")->fetchColumn();
    if ($clientVersion === $serverVersion) {
        jsonOut(['ok' => true, 'changed' => false, 'version' => $serverVersion]);
    }
    jsonOut(['ok' => true, 'changed' => true, 'version' => $serverVersion, 'state' => buildState($pdo, $user)]);
}

if ($action === 'state') {
    jsonOut(['ok' => true, 'data' => buildState($pdo, $user)]);
}

$meName = (string)$pdo->query("SELECT name FROM segah_members WHERE id = " . $pdo->quote($meId))->fetchColumn();

switch ($action) {
    case 'log_study':
        $mins = max(1, (int)($b['minutes'] ?? 0));
        $subj = (string)($b['subject_id'] ?? '');
        $date = (string)($b['date'] ?? gmdate('Y-m-d'));
        $note = trim((string)($b['note'] ?? ''));
        $pdo->prepare("INSERT INTO segah_study_logs (id, member_id, subject_id, minutes, log_date, started_at, note, created_at) VALUES (?,?,?,?,?,?,?,?)")
            ->execute([uid('log'), $meId, $subj, $mins, $date, nowMs(), $note, nowMs()]);
        notifyOthers($pdo, $meId, 'study_log', 'ثبت مطالعه جدید', "$meName مقدار $mins دقیقه مطالعه ثبت کرد.");
        bumpVersion($pdo);
        break;

    case 'edit_study':
        $id = (string)($b['id'] ?? '');
        $pdo->prepare("UPDATE segah_study_logs SET subject_id = ?, minutes = ?, log_date = ?, note = ? WHERE id = ? AND member_id = ?")
            ->execute([(string)$b['subject_id'], max(1, (int)$b['minutes']), (string)$b['date'], trim((string)($b['note'] ?? '')), $id, $meId]);
        bumpVersion($pdo);
        break;

    case 'delete_study':
        $pdo->prepare("DELETE FROM segah_study_logs WHERE id = ? AND member_id = ?")->execute([(string)$b['id'], $meId]);
        bumpVersion($pdo);
        break;

    case 'timer_start':
        $subj = (string)($b['subject_id'] ?? '');
        $pdo->prepare("UPDATE segah_members SET is_studying = 1, studying_subject_id = ?, studying_started_at = ? WHERE id = ?")
            ->execute([$subj, nowMs(), $meId]);
        notifyOthers($pdo, $meId, 'timer_start', 'شروع مطالعه زنده', "$meName همین الان تایمر مطالعه را روشن کرد.");
        bumpVersion($pdo);
        break;

    case 'timer_stop':
        $pdo->prepare("UPDATE segah_members SET is_studying = 0, studying_subject_id = '', studying_started_at = 0 WHERE id = ?")->execute([$meId]);
        if (!empty($b['save'])) {
            $mins = max(1, (int)($b['minutes'] ?? 1));
            $pdo->prepare("INSERT INTO segah_study_logs (id, member_id, subject_id, minutes, log_date, started_at, note, created_at) VALUES (?,?,?,?,?,?,?,?)")
                ->execute([uid('log'), $meId, (string)$b['subject_id'], $mins, (string)($b['date'] ?? gmdate('Y-m-d')), nowMs(), trim((string)($b['note'] ?? '')), nowMs()]);
        }
        bumpVersion($pdo);
        break;

    case 'nudge':
        $target = (string)($b['target_member_id'] ?? '');
        if ($target !== '' && $target !== $meId) {
            notifyOthers($pdo, $meId, 'nudge', 'تلنگر دوستانه 👋', "$meName منتظر شروع مطالعه امروز توست!", $target);
            bumpVersion($pdo);
        }
        break;

    case 'toggle_routine':
        $rid = (string)($b['routine_id'] ?? '');
        $date = (string)($b['date'] ?? gmdate('Y-m-d'));
        $ex = $pdo->prepare("SELECT * FROM segah_routine_checkins WHERE routine_id = ? AND member_id = ? AND checkin_date = ?");
        $ex->execute([$rid, $meId, $date]);
        $row = $ex->fetch();
        if ($row) {
            if (!empty($row['auto_log_id'])) {
                $pdo->prepare("DELETE FROM segah_study_logs WHERE id = ? AND member_id = ?")->execute([$row['auto_log_id'], $meId]);
            }
            $pdo->prepare("DELETE FROM segah_routine_checkins WHERE id = ?")->execute([$row['id']]);
        } else {
            $rStmt = $pdo->prepare("SELECT * FROM segah_routines WHERE id = ?");
            $rStmt->execute([$rid]);
            $routine = $rStmt->fetch();
            $autoLogId = null;
            if ($routine && (int)$routine['target_minutes'] > 0 && $routine['subject_id'] !== '') {
                $logged = $pdo->prepare("SELECT COALESCE(SUM(minutes),0) FROM segah_study_logs WHERE member_id = ? AND subject_id = ? AND log_date = ?");
                $logged->execute([$meId, $routine['subject_id'], $date]);
                $remaining = max(0, (int)$routine['target_minutes'] - (int)$logged->fetchColumn());
                if ($remaining > 0) {
                    $autoLogId = uid('rlog');
                    $pdo->prepare("INSERT INTO segah_study_logs (id, member_id, subject_id, minutes, log_date, started_at, note, routine_id, created_at) VALUES (?,?,?,?,?,?,?,?,?)")
                        ->execute([$autoLogId, $meId, $routine['subject_id'], $remaining, $date, nowMs(), 'ثبت خودکار از روتین: ' . $routine['title'], $rid, nowMs()]);
                }
            }
            $pdo->prepare("INSERT INTO segah_routine_checkins (id, routine_id, member_id, checkin_date, auto_log_id) VALUES (?,?,?,?,?)")
                ->execute([uid('rc'), $rid, $meId, $date, $autoLogId]);
            if ($routine) notifyOthers($pdo, $meId, 'routine', 'تکمیل روتین', "$meName روتین «{$routine['title']}» را انجام داد.");
        }
        bumpVersion($pdo);
        break;

    case 'save_routine':
        $pdo->prepare("INSERT INTO segah_routines (id, title, scope, owner_id, subject_id, target_minutes, created_at) VALUES (?,?,?,?,?,?,?)")
            ->execute([uid('rt'), trim((string)$b['title']), (string)($b['scope'] ?? 'group'), $meId, (string)($b['subject_id'] ?? ''), max(0, (int)($b['target_minutes'] ?? 0)), nowMs()]);
        bumpVersion($pdo);
        break;

    case 'delete_routine':
        $id = (string)($b['id'] ?? '');
        if ($isAdmin) $pdo->prepare("DELETE FROM segah_routines WHERE id = ?")->execute([$id]);
        else $pdo->prepare("DELETE FROM segah_routines WHERE id = ? AND owner_id = ?")->execute([$id, $meId]);
        bumpVersion($pdo);
        break;

    case 'save_task':
        $pdo->prepare("INSERT INTO segah_tasks (id, member_id, title, task_date, subject_id, planned_minutes, is_done, created_at) VALUES (?,?,?,?,?,?,0,?)")
            ->execute([uid('tsk'), $meId, trim((string)$b['title']), (string)($b['date'] ?? gmdate('Y-m-d')), (string)($b['subject_id'] ?? ''), max(0, (int)($b['planned_minutes'] ?? 0)), nowMs()]);
        bumpVersion($pdo);
        break;

    case 'toggle_task':
        $pdo->prepare("UPDATE segah_tasks SET is_done = NOT is_done WHERE id = ? AND member_id = ?")->execute([(string)$b['id'], $meId]);
        bumpVersion($pdo);
        break;

    case 'delete_task':
        $pdo->prepare("DELETE FROM segah_tasks WHERE id = ? AND member_id = ?")->execute([(string)$b['id'], $meId]);
        bumpVersion($pdo);
        break;

    case 'save_rule':
        $target = !empty($b['target_member_id']) ? (string)$b['target_member_id'] : null;
        $pdo->prepare("INSERT INTO segah_squad_rules (id, title, rule_type, target_member_id, created_by, created_at) VALUES (?,?,?,?,?,?)")
            ->execute([uid('rl'), trim((string)$b['title']), ($b['type'] ?? 'do') === 'dont' ? 'dont' : 'do', $target, $meId, nowMs()]);
        notifyOthers($pdo, $meId, 'rule', 'قانون جدید', "$meName قانون جدیدی اضافه کرد.");
        bumpVersion($pdo);
        break;

    case 'checkin_rule':
        $rid = (string)($b['rule_id'] ?? '');
        $date = (string)($b['date'] ?? gmdate('Y-m-d'));
        $status = ($b['status'] ?? 'kept') === 'violated' ? 'violated' : 'kept';
        $pdo->prepare("INSERT INTO segah_rule_checkins (id, rule_id, member_id, checkin_date, status) VALUES (?,?,?,?,?) ON DUPLICATE KEY UPDATE status = VALUES(status)")
            ->execute([uid('rlc'), $rid, $meId, $date, $status]);
        bumpVersion($pdo);
        break;

    case 'delete_rule':
        $id = (string)($b['id'] ?? '');
        if ($isAdmin) $pdo->prepare("DELETE FROM segah_squad_rules WHERE id = ?")->execute([$id]);
        else $pdo->prepare("DELETE FROM segah_squad_rules WHERE id = ? AND created_by = ?")->execute([$id, $meId]);
        bumpVersion($pdo);
        break;

    case 'save_personal_rule':
        $pdo->prepare("INSERT INTO segah_personal_rules (id, member_id, title, rule_type, checked_dates_json, created_at) VALUES (?,?,?,?,'[]',?)")
            ->execute([uid('pr'), $meId, trim((string)$b['title']), ($b['type'] ?? 'do') === 'dont' ? 'dont' : 'do', nowMs()]);
        bumpVersion($pdo);
        break;

    case 'toggle_personal_rule':
        $id = (string)($b['id'] ?? '');
        $date = (string)($b['date'] ?? gmdate('Y-m-d'));
        $st = $pdo->prepare("SELECT checked_dates_json FROM segah_personal_rules WHERE id = ? AND member_id = ?");
        $st->execute([$id, $meId]);
        $raw = $st->fetchColumn();
        if ($raw !== false) {
            $dates = json_decode((string)$raw, true);
            if (!is_array($dates)) $dates = [];
            if (in_array($date, $dates, true)) $dates = array_values(array_diff($dates, [$date]));
            else $dates[] = $date;
            $pdo->prepare("UPDATE segah_personal_rules SET checked_dates_json = ? WHERE id = ? AND member_id = ?")
                ->execute([json_encode($dates), $id, $meId]);
            bumpVersion($pdo);
        }
        break;

    case 'delete_personal_rule':
        $pdo->prepare("DELETE FROM segah_personal_rules WHERE id = ? AND member_id = ?")->execute([(string)$b['id'], $meId]);
        bumpVersion($pdo);
        break;

    case 'save_note':
        $link = trim((string)($b['link_url'] ?? ''));
        if (!safeWebUrl($link)) jsonOut(['ok' => false, 'message' => 'لینک نامعتبر است.'], 400);
        $pdo->prepare("INSERT INTO segah_notes (id, author_id, subject_id, title, content, link_url, is_pinned, starred_by_json, created_at) VALUES (?,?,?,?,?,?,0,'[]',?)")
            ->execute([uid('nt'), $meId, (string)($b['subject_id'] ?? ''), trim((string)$b['title']), trim((string)$b['content']), $link, nowMs()]);
        notifyOthers($pdo, $meId, 'note', 'یادداشت جدید', "$meName یادداشت جدیدی منتشر کرد.");
        bumpVersion($pdo);
        break;

    case 'edit_note':
        $id = (string)($b['id'] ?? '');
        $link = trim((string)($b['link_url'] ?? ''));
        if (!safeWebUrl($link)) jsonOut(['ok' => false, 'message' => 'لینک نامعتبر است.'], 400);
        if ($isAdmin) {
            $pdo->prepare("UPDATE segah_notes SET title=?, content=?, subject_id=?, link_url=? WHERE id=?")
                ->execute([trim((string)$b['title']), trim((string)$b['content']), (string)($b['subject_id'] ?? ''), $link, $id]);
        } else {
            $pdo->prepare("UPDATE segah_notes SET title=?, content=?, subject_id=?, link_url=? WHERE id=? AND author_id=?")
                ->execute([trim((string)$b['title']), trim((string)$b['content']), (string)($b['subject_id'] ?? ''), $link, $id, $meId]);
        }
        bumpVersion($pdo);
        break;

    case 'pin_note':
        $pdo->prepare("UPDATE segah_notes SET is_pinned = NOT is_pinned WHERE id = ?")->execute([(string)$b['id']]);
        bumpVersion($pdo);
        break;

    case 'star_note':
        $id = (string)($b['id'] ?? '');
        $st = $pdo->prepare("SELECT starred_by_json FROM segah_notes WHERE id = ?");
        $st->execute([$id]);
        $raw = $st->fetchColumn();
        if ($raw !== false) {
            $stars = json_decode((string)$raw, true);
            if (!is_array($stars)) $stars = [];
            if (in_array($meId, $stars, true)) $stars = array_values(array_diff($stars, [$meId]));
            else $stars[] = $meId;
            $pdo->prepare("UPDATE segah_notes SET starred_by_json = ? WHERE id = ?")->execute([json_encode($stars), $id]);
            bumpVersion($pdo);
        }
        break;

    case 'delete_note':
        $id = (string)($b['id'] ?? '');
        if ($isAdmin) $pdo->prepare("DELETE FROM segah_notes WHERE id = ?")->execute([$id]);
        else $pdo->prepare("DELETE FROM segah_notes WHERE id = ? AND author_id = ?")->execute([$id, $meId]);
        bumpVersion($pdo);
        break;

    case 'send_message':
        $link = trim((string)($b['link_url'] ?? ''));
        if (!safeWebUrl($link)) jsonOut(['ok' => false, 'message' => 'لینک نامعتبر است.'], 400);
        $text = trim((string)($b['text'] ?? ''));
        $pdo->prepare("INSERT INTO segah_messages (id, sender_id, text_body, reply_to_id, link_url, link_title, message_type, created_at) VALUES (?,?,?,?,?,?,?,?)")
            ->execute([uid('msg'), $meId, $text, !empty($b['reply_to_id']) ? (string)$b['reply_to_id'] : null, $link, trim((string)($b['link_title'] ?? '')), (string)($b['message_type'] ?? 'text'), nowMs()]);
        notifyOthers($pdo, $meId, 'chat', 'پیام جدید در گروه', "$meName: " . mb_substr($text, 0, 60));
        bumpVersion($pdo);
        break;

    case 'delete_message':
        $id = (string)($b['id'] ?? '');
        if ($isAdmin) $pdo->prepare("DELETE FROM segah_messages WHERE id = ?")->execute([$id]);
        else $pdo->prepare("DELETE FROM segah_messages WHERE id = ? AND sender_id = ?")->execute([$id, $meId]);
        bumpVersion($pdo);
        break;

    case 'edit_message':
        $id = (string)($b['id'] ?? '');
        $text = trim((string)($b['text'] ?? ''));
        if ($text !== '') {
            $pdo->prepare("UPDATE segah_messages SET text_body = ? WHERE id = ? AND sender_id = ?")
                ->execute([$text, $id, $meId]);
            bumpVersion($pdo);
        }
        break;

    case 'react':
        $tt = (string)($b['target_type'] ?? 'message');
        $tid = (string)($b['target_id'] ?? '');
        $em = (string)($b['emoji'] ?? '🔥');
        $ex = $pdo->prepare("SELECT id FROM segah_reactions WHERE target_type = ? AND target_id = ? AND member_id = ? AND emoji = ?");
        $ex->execute([$tt, $tid, $meId, $em]);
        $rid = $ex->fetchColumn();
        if ($rid) $pdo->prepare("DELETE FROM segah_reactions WHERE id = ?")->execute([$rid]);
        else $pdo->prepare("INSERT INTO segah_reactions (id, target_type, target_id, member_id, emoji) VALUES (?,?,?,?,?)")->execute([uid('rx'), $tt, $tid, $meId, $em]);
        bumpVersion($pdo);
        break;

    case 'update_theme':
        $allowed = ['bloom_garden', 'obsidian_forge', 'botanical_night', 'cyber_iron', 'classic_light', 'classic_dark'];
        $tid = (string)($b['theme_id'] ?? 'classic_light');
        if (!in_array($tid, $allowed, true)) $tid = 'classic_light';
        $pdo->prepare("UPDATE segah_members SET theme_id = ? WHERE id = ?")->execute([$tid, $meId]);
        bumpVersion($pdo);
        break;

    case 'update_profile':
        $avatarUrl = trim((string)($b['avatar_url'] ?? ''));
        if (!safeAvatarUrl($avatarUrl)) jsonOut(['ok' => false, 'message' => 'آدرس عکس باید HTTPS باشد.'], 400);
        $pdo->prepare("UPDATE segah_members SET name=?, avatar_emoji=?, avatar_url=?, avatar_bg_color=?, avatar_frame=?, status_text=?, bio=?, favorite_subject_id=?, study_style=?, major_goal=?, motto=?, daily_goal_minutes=? WHERE id=?")
            ->execute([
                trim((string)$b['name']), (string)($b['avatar_emoji'] ?? '📚'), $avatarUrl,
                (string)($b['avatar_bg_color'] ?? ''), (string)($b['avatar_frame'] ?? 'simple'),
                trim((string)($b['status_text'] ?? '')), trim((string)($b['bio'] ?? '')),
                (string)($b['favorite_subject_id'] ?? ''), (string)($b['study_style'] ?? 'flexible'),
                trim((string)($b['major_goal'] ?? '')), trim((string)($b['motto'] ?? '')),
                max(15, (int)($b['daily_goal_minutes'] ?? 180)), $meId
            ]);
        bumpVersion($pdo);
        break;

    case 'upload_avatar':
        $data = (string)($b['image_data'] ?? '');
        if (!preg_match('/^data:image\/(jpeg|png|webp);base64,/', $data) || strlen($data) > 350000) {
            jsonOut(['ok' => false, 'message' => 'فرمت یا حجم تصویر مجاز نیست.'], 400);
        }
        $pdo->prepare("UPDATE segah_members SET avatar_url = ? WHERE id = ?")->execute([$data, $meId]);
        bumpVersion($pdo);
        break;

    case 'change_password':
        $cur = (string)($b['current_password'] ?? '');
        $next = (string)($b['new_password'] ?? '');
        if (strlen($next) < 6) jsonOut(['ok' => false, 'message' => 'رمز جدید باید حداقل ۶ کاراکتر باشد.'], 400);
        $st = $pdo->prepare("SELECT password_hash FROM segah_users WHERE id = ?");
        $st->execute([$user['id']]);
        if (!password_verify($cur, (string)$st->fetchColumn())) {
            jsonOut(['ok' => false, 'message' => 'رمز فعلی اشتباه است.'], 400);
        }
        $pdo->prepare("UPDATE segah_users SET password_hash = ? WHERE id = ?")->execute([password_hash($next, PASSWORD_DEFAULT), $user['id']]);
        $pdo->prepare("DELETE FROM segah_sessions WHERE user_id = ?")->execute([$user['id']]);
        createSession($pdo, $user['id'], $cookieName, $sessionTtl);
        break;

    case 'update_squad_goal':
        $pdo->prepare("UPDATE segah_squad SET daily_group_goal_minutes = ?, weekly_pact = ?, updated_at = ? WHERE id = 'default'")
            ->execute([max(60, (int)($b['daily_group_goal_minutes'] ?? 480)), trim((string)($b['weekly_pact'] ?? '')), nowMs()]);
        bumpVersion($pdo);
        break;

    case 'save_subject':
        $pdo->prepare("INSERT INTO segah_subjects (id, name, color_hex, icon_emoji, is_default, created_at) VALUES (?,?,?,?,0,?)")
            ->execute([uid('sub'), trim((string)$b['name']), (string)($b['color_hex'] ?? '#0F766E'), (string)($b['icon_emoji'] ?? '📘'), nowMs()]);
        bumpVersion($pdo);
        break;

    case 'delete_subject':
        $pdo->prepare("DELETE FROM segah_subjects WHERE id = ?")->execute([(string)$b['id']]);
        bumpVersion($pdo);
        break;

    case 'manage_member':
        if (!$isAdmin) jsonOut(['ok' => false, 'message' => 'فقط مدیر به این بخش دسترسی دارد.'], 403);
        $mid = (string)($b['member_id'] ?? '');
        $name = trim((string)($b['name'] ?? ''));
        $uname = strtolower(trim((string)($b['username'] ?? '')));
        $pw = (string)($b['password'] ?? '');
        if ($name !== '') $pdo->prepare("UPDATE segah_members SET name = ? WHERE id = ?")->execute([$name, $mid]);
        if ($uname !== '') {
            $ex = $pdo->prepare("SELECT id FROM segah_users WHERE member_id = ?");
            $ex->execute([$mid]);
            $uidFound = $ex->fetchColumn();
            if ($uidFound) {
                if ($pw !== '') {
                    $pdo->prepare("UPDATE segah_users SET username = ?, password_hash = ? WHERE id = ?")->execute([$uname, password_hash($pw, PASSWORD_DEFAULT), $uidFound]);
                } else {
                    $pdo->prepare("UPDATE segah_users SET username = ? WHERE id = ?")->execute([$uname, $uidFound]);
                }
                $pdo->prepare("DELETE FROM segah_sessions WHERE user_id = ?")->execute([$uidFound]);
            } elseif (strlen($pw) >= 6) {
                $pdo->prepare("INSERT INTO segah_users (id, member_id, username, password_hash, is_admin, created_at) VALUES (?,?,?,?,0,?)")
                    ->execute([uid('usr'), $mid, $uname, password_hash($pw, PASSWORD_DEFAULT), nowMs()]);
            }
        }
        bumpVersion($pdo);
        break;

    case 'add_member_slot':
        if (!$isAdmin) jsonOut(['ok' => false, 'message' => 'فقط مدیر مجاز است.'], 403);
        $count = (int)$pdo->query("SELECT COUNT(*) FROM segah_members")->fetchColumn();
        if ($count >= 5) jsonOut(['ok' => false, 'message' => 'حداکثر ۵ عضو مجاز است.'], 400);
        $nextSlot = (int)$pdo->query("SELECT COALESCE(MAX(slot),0) + 1 FROM segah_members")->fetchColumn();
        $pdo->prepare("INSERT INTO segah_members (id, slot, name, theme_id, avatar_emoji, daily_goal_minutes) VALUES (?,?,?,'classic_light','✨',180)")
            ->execute([uid('m'), $nextSlot, trim((string)($b['name'] ?? 'عضو جدید'))]);
        bumpVersion($pdo);
        break;

    case 'delete_member_slot':
        if (!$isAdmin) jsonOut(['ok' => false, 'message' => 'فقط مدیر مجاز است.'], 403);
        $mid = (string)($b['member_id'] ?? '');
        $pdo->prepare("DELETE FROM segah_members WHERE id = ? AND slot >= 4")->execute([$mid]);
        bumpVersion($pdo);
        break;

    case 'mark_notification_read':
        $pdo->prepare("UPDATE segah_notifications SET is_read = 1 WHERE id = ? AND recipient_id = ?")->execute([(string)$b['id'], $meId]);
        bumpVersion($pdo);
        break;

    case 'mark_all_notifications_read':
        $pdo->prepare("UPDATE segah_notifications SET is_read = 1 WHERE recipient_id = ?")->execute([$meId]);
        bumpVersion($pdo);
        break;

    case 'delete_notification':
        $pdo->prepare("DELETE FROM segah_notifications WHERE id = ? AND recipient_id = ?")->execute([(string)$b['id'], $meId]);
        bumpVersion($pdo);
        break;

    case 'clear_notifications':
        $pdo->prepare("DELETE FROM segah_notifications WHERE recipient_id = ?")->execute([$meId]);
        bumpVersion($pdo);
        break;

    default:
        jsonOut(['ok' => false, 'message' => 'اکشن نامعتبر است.'], 404);
}

jsonOut(['ok' => true, 'state' => buildState($pdo, $user)]);
