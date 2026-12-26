package dev.autumn852.kit

import android.app.Application
import dev.autumn852.kit.data.KeyVault
import dev.autumn852.kit.data.KitDatabase
import dev.autumn852.kit.data.SettingsStore

class KitApp : Application() {
    val database: KitDatabase by lazy { KitDatabase.create(this) }
    val settingsStore: SettingsStore by lazy { SettingsStore(this) }
    val keyVault: KeyVault by lazy { KeyVault(this) }
}
