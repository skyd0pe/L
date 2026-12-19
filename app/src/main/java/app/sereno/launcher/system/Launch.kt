package app.sereno.launcher.system

import android.annotation.SuppressLint
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.net.Uri
import android.os.Build
import android.os.UserManager
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import app.sereno.launcher.data.AppEntry

object Launch {

    fun app(context: Context, app: AppEntry) {
        val launcherApps = context.getSystemService(LauncherApps::class.java)
        try {
            launcherApps.startMainActivity(app.component, app.user, null, null)
        } catch (e: Exception) {
            // Perfil de trabajo en pausa: pedimos reactivarlo.
            val users = context.getSystemService(UserManager::class.java)
            if (Build.VERSION.SDK_INT >= 28 && runCatching { users.isQuietModeEnabled(app.user) }.getOrDefault(false)) {
                runCatching { users.requestQuietModeEnabled(false, app.user) }
            } else {
                toast(context, "No se pudo abrir ${app.label}")
            }
        }
    }

    fun alarms(context: Context) =
        start(context, Intent(AlarmClock.ACTION_SHOW_ALARMS)) ||
            start(context, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, "android.intent.category.APP_CLOCK"))

    fun calendar(context: Context, time: Long = System.currentTimeMillis()) {
        val uri = CalendarContract.CONTENT_URI.buildUpon().appendPath("time").let {
            ContentUris.appendId(it, time)
            it.build()
        }
        start(context, Intent(Intent.ACTION_VIEW, uri)) ||
            start(context, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR))
    }

    fun event(context: Context, id: Long, begin: Long, end: Long) {
        val intent = Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id))
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, end)
        start(context, intent) || run { calendar(context, begin); true }
    }

    fun camera(context: Context) =
        start(context, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) ||
            start(context, Intent(MediaStore.INTENT_ACTION_VIDEO_CAMERA))

    fun dialer(context: Context) = start(context, Intent(Intent.ACTION_DIAL))

    fun battery(context: Context) =
        start(context, Intent(Intent.ACTION_POWER_USAGE_SUMMARY)) ||
            start(context, Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))

    fun webSearch(context: Context, query: String) {
        val intent = Intent(Intent.ACTION_WEB_SEARCH).putExtra(android.app.SearchManager.QUERY, query)
        start(context, intent) ||
            start(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(query))))
    }

    fun playStore(context: Context, query: String) {
        start(context, Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=" + Uri.encode(query)))) ||
            start(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/search?q=" + Uri.encode(query) + "&c=apps")))
    }

    fun appInfo(context: Context, app: AppEntry) {
        runCatching {
            context.getSystemService(LauncherApps::class.java).startAppDetailsActivity(app.component, app.user, null, null)
        }.onFailure {
            start(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", app.packageName, null)))
        }
    }

    fun uninstall(context: Context, app: AppEntry) {
        @Suppress("DEPRECATION")
        val intent = Intent(Intent.ACTION_UNINSTALL_PACKAGE, Uri.fromParts("package", app.packageName, null))
            .putExtra(Intent.EXTRA_USER, app.user)
        start(context, intent)
    }

    fun homeSettings(context: Context) {
        start(context, Intent(Settings.ACTION_HOME_SETTINGS)) || start(context, Intent(Settings.ACTION_SETTINGS))
    }

    fun isDefaultLauncher(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 29) {
            val roles = context.getSystemService(RoleManager::class.java)
            if (roles != null && roles.isRoleAvailable(RoleManager.ROLE_HOME)) return roles.isRoleHeld(RoleManager.ROLE_HOME)
        }
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val res = context.packageManager.resolveActivity(home, 0)
        return res?.activityInfo?.packageName == context.packageName
    }

    /** Baja la cortina de notificaciones (API oculta, pero la usan muchos launchers). */
    @SuppressLint("WrongConstant")
    fun expandNotifications(context: Context) {
        runCatching {
            val service = context.getSystemService("statusbar")
            Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(service)
        }
    }

    private fun start(context: Context, intent: Intent): Boolean {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            false
        } catch (e: SecurityException) {
            false
        }
    }

    fun toast(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
}
