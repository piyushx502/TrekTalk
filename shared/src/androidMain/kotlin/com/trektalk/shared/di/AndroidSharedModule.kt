package com.trektalk.shared.di

import androidx.room.Room
import com.trektalk.shared.storage.KeystoreSecretBox
import com.trektalk.shared.storage.LocalSettings
import com.trektalk.shared.storage.SecretBox
import com.trektalk.shared.storage.SharedPreferencesSettings
import com.trektalk.shared.storage.TrekDatabase
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.module

/** Storage and the network client on Android. The name of the database file must never change. */
val androidSharedModule: Module = module {
    single<CoroutineContext>(IO) { Dispatchers.IO }
    single<CoroutineContext>(BACKGROUND) { Dispatchers.Default }
    single { Room.databaseBuilder(androidContext(), TrekDatabase::class.java, "treks.db").build() }
    single<LocalSettings> { SharedPreferencesSettings(androidContext()) }
    single<SecretBox> { KeystoreSecretBox() }
    single<HttpClientEngine> { OkHttp.create() }
}
