package com.example.startupazs

/**
 * Подключение к Supabase (приложение ходит туда напрямую, без Node-сервера).
 *
 * Значения подставляет Gradle при сборке (BuildConfig) из local.properties или переменных окружения CI:
 *   SUPABASE_URL=...   SUPABASE_KEY=...   (для staging можно задать SUPABASE_STAGING_URL / SUPABASE_STAGING_KEY)
 * В репозиторий ключи не попадают.
 *
 * KEY - ПУБЛИЧНЫЙ ключ (publishable / anon): данные защищает RLS и права на функции
 * (supabase/migrations/002_app_direct.sql). Ключ service_role / sb_secret_ в приложение класть НЕЛЬЗЯ никогда.
 */
object SupabaseConfig {
    val URL: String = BuildConfig.SUPABASE_URL
    val KEY: String = BuildConfig.SUPABASE_KEY
}
