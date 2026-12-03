package com.banglakeys.app

import android.app.Activity
import android.app.Application
import android.content.ComponentCallbacks2
import android.os.Bundle

/**
 * Tracks app foreground/background lifecycle so home-screen launcher icon alias switches
 * only execute after the user leaves/exits the app, preventing Android from force-closing
 * the active screen while picking an EMO theme or app icon.
 */
class EmoKeysApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}

            override fun onActivityStarted(activity: Activity) {
                LauncherIconController.onActivityStarted()
            }

            override fun onActivityResumed(activity: Activity) {
                LauncherIconController.markExternalPickerFinished()
            }

            override fun onActivityPaused(activity: Activity) {}

            override fun onActivityStopped(activity: Activity) {
                LauncherIconController.onActivityStopped(
                    ctx = applicationContext,
                    isChangingConfigurations = activity.isChangingConfigurations,
                    isFinishing = activity.isFinishing,
                )
            }

            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}

            override fun onActivityDestroyed(activity: Activity) {
                if (activity.isFinishing && !activity.isChangingConfigurations) {
                    LauncherIconController.onActivityDestroyedFinishing(applicationContext)
                }
            }
        })
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            LauncherIconController.onUiHidden(applicationContext)
        }
    }
}
