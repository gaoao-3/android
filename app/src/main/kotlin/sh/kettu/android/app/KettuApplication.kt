package sh.kettu.android.app

import android.app.Application
import android.content.ComponentCallbacks2
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import sh.kettu.android.system.Traces
import sh.kettu.android.ui.artifacts.ArtifactAssetCache
import sh.kettu.android.ui.common.RichBlockRenderer

/** Kettu Android 应用入口类，负责初始化全局 [AppModel] 并监听前后台切换与内存回收。 */
class KettuApplication : Application() {
    lateinit var appModel: AppModel
        private set

    override fun onCreate() {
        super.onCreate()
        appModel = Traces.section(Traces.START_APP) { AppModel(applicationContext) }
        ProcessLifecycleOwner.get().lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) {
                    appModel.onEnterForeground()
                }

                override fun onStop(owner: LifecycleOwner) {
                    appModel.onEnterBackground()
                    // Reclaim idle off-screen Chromium WebView & trim render caches in the background.
                    RichBlockRenderer.trimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
                    ArtifactAssetCache.trimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
                }
            },
        )
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        RichBlockRenderer.trimMemory(level)
        ArtifactAssetCache.trimMemory(level)
    }

    override fun onLowMemory() {
        super.onLowMemory()
        RichBlockRenderer.trimMemory(ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
        ArtifactAssetCache.trimMemory(ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
    }
}
