<?php
// این فایل را به config.php کپی کنید و اطلاعات اتصال دیتابیس MySQL هاست خود را وارد کنید.
return [
    'db_host' => 'localhost',
    'db_name' => 'segah_db',
    'db_user' => 'segah_user',
    'db_pass' => 'CHANGE_ME_STRONG_PASSWORD',
    'db_port' => 3306,
    'session_cookie_name' => 'segah_sid',
    'session_ttl_seconds' => 60 * 60 * 24 * 30,
];
