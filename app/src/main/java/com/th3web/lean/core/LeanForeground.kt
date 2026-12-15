package com.th3web.lean.core

import android.app.Activity
import android.app.Application
import android.os.Bundle
import java.util.concurrent.CopyOnWriteArrayList

object LeanForeground {
    @Volatile
    var visible: Boolean = false
        private set

    private var started = 0
    private val listeners = CopyOnWriteArrayList<(Boolean) -> Unit>()

    fun addListener(listener: (Boolean) -> Unit): () -> Unit {
        listeners += listener
        return { listeners.remove(listener) }
    }

    private fun setVisible(nowVisible: Boolean) {
        if (visible == nowVisible) return
        visible = nowVisible
        listeners.forEach { listener -> runCatching { listener(nowVisible) } }
    }

    fun track(application: Application) {
        application.registerActivityLifecycleCallbacks(
            object : Application.ActivityLifecycleCallbacks {
                override fun onActivityStarted(activity: Activity) {
                    started++
                    setVisible(true)
                }

                override fun onActivityStopped(activity: Activity) {
                    started = (started - 1).coerceAtLeast(0)
                    setVisible(started > 0)
                }

                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
                override fun onActivityResumed(activity: Activity) = Unit
                override fun onActivityPaused(activity: Activity) = Unit
                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
                override fun onActivityDestroyed(activity: Activity) = Unit
            },
        )
    }
}
