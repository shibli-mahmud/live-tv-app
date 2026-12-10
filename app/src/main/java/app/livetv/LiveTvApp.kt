package app.livetv

import android.app.Application
import app.livetv.data.RefreshWorker

class LiveTvApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppGraph.get(this)
        runCatching { RefreshWorker.schedule(this) }
    }
}
