package app.superalarmy.super_alarmy

import android.app.Activity
import android.os.Build
import android.view.WindowManager

/** Les deux méthodes d'Activity ne sont disponibles qu'à partir d'Android 8.1. */
@Suppress("DEPRECATION")
internal fun Activity.showAlarmWhenLocked() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
        setShowWhenLocked(true)
        setTurnScreenOn(true)
    } else {
        window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
        )
    }
}
