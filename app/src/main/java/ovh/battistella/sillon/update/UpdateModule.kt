package ovh.battistella.sillon.update

import android.content.Context
import android.os.Build
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import ovh.battistella.sillon.BuildConfig
import ovh.battistella.sillon.data.settings.SettingsStore
import ovh.battistella.sillon.data.update.UpdateFeed
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object UpdateModule {
    private const val PLAY_STORE = "com.android.vending"

    @Provides
    @Singleton
    fun provideAppUpdater(@ApplicationContext context: Context, client: OkHttpClient, settings: SettingsStore): AppUpdater = AppUpdater(
        feed = UpdateFeed(client, UpdateFeed.ANDROID_INSTALLER, UpdateFeed.ANDROID_CHECKSUMS),
        client = client,
        settings = settings,
        dir = File(context.cacheDir, AppUpdater.DIR),
        currentVersion = BuildConfig.VERSION_NAME,
        fromStore = BuildConfig.PLAY_BUILD || installer(context) == PLAY_STORE,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    )

    private fun installer(context: Context): String? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getInstallerPackageName(context.packageName)
        }
    }.getOrNull()
}
