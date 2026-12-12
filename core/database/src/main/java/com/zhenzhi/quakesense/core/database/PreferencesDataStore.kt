package com.zhenzhi.quakesense.core.database

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore

/**
 * 全 App 唯一的偏好 DataStore 实例。
 *
 * 用 top-level 扩展属性保证「一个文件只有一个实例」——
 * 如果两处各自 preferencesDataStore() 同名文件，运行时会抛
 * IllegalStateException: There are multiple DataStores active for the same file。
 */
val Context.quakePreferences: DataStore<Preferences> by preferencesDataStore(
    name = "quake_settings",
)
