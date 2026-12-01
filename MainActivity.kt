package com.example.startupazs

/*
 * Онлайн АЗС · Алматы
 * Данные: напрямую из Supabase (Auth + функции базы, клиент - Api.kt, ключи - SupabaseConfig.kt).
 * АЗС/АГЗС/ЭЗС - реальные точки из OpenStreetMap.
 * Карта: CARTO Voyager / Esri World Imagery. Здесь только точка входа.
 *
 * Зависимости:
 *   implementation("org.osmdroid:osmdroid-android:6.1.18")
 *   implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.4")
 *   implementation("androidx.compose.material:material-icons-extended")
 *
 * Разрешения:
 *   INTERNET, ACCESS_NETWORK_STATE, ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION
 */

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import org.osmdroid.config.Configuration

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val osmConfig = Configuration.getInstance()
        osmConfig.load(this, getSharedPreferences("osm", Context.MODE_PRIVATE))
        osmConfig.userAgentValue = "OnlineGasStudentApp/1.0 ($packageName)"
        osmConfig.tileDownloadThreads = 4.toShort()
        osmConfig.tileFileSystemThreads = 4.toShort()
        osmConfig.tileDownloadMaxQueueSize = 40.toShort()
        osmConfig.tileFileSystemMaxQueueSize = 40.toShort()
        osmConfig.cacheMapTileCount = 32.toShort()
        osmConfig.tileFileSystemCacheMaxBytes = 200L * 1024 * 1024
        osmConfig.tileFileSystemCacheTrimBytes = 150L * 1024 * 1024

        setContent {
            SinoTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    OnlineGasApp()
                }
            }
        }
    }
}
