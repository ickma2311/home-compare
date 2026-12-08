package com.ickma.homecompare.platform

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.ickma.homecompare.data.HomeRepository
import com.ickma.homecompare.io.BackupManager
import com.ickma.homecompare.io.ExternalActions
import com.ickma.homecompare.io.PanoramaImporter
import com.ickma.homecompare.io.VisitReminders
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * The work after a pick runs in the app scope, not the activity scope, so it finishes even if
 * this activity is closed early.
 *
 * A small activity without its own screen. It opens the system file picker (or the permission
 * prompt), handles the result, then closes. Spatial windows start it with [start].
 */
class PickerActivity : ComponentActivity() {
    companion object {
        private const val TAG = "HomeCompare/Picker"
        private const val EXTRA_ACTION = "action"
        private const val EXTRA_HOME_ID = "home_id"
        private const val EXTRA_ROOM_NAME = "room_name"
        const val ACTION_IMPORT_PANORAMA = "import_panorama"
        const val ACTION_EXPORT_BACKUP = "export_backup"
        const val ACTION_IMPORT_BACKUP = "import_backup"
        const val ACTION_NOTIFICATIONS = "notifications"

        fun start(context: Context, action: String, homeId: String? = null, roomName: String? = null) {
            context.startActivity(
                Intent(context, PickerActivity::class.java)
                    .putExtra(EXTRA_ACTION, action)
                    .putExtra(EXTRA_HOME_ID, homeId)
                    .putExtra(EXTRA_ROOM_NAME, roomName)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    private val openImage =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> onImagePicked(uri) }
    private val openBackup =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> onBackupPicked(uri) }
    private val createBackup =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri -> onBackupTarget(uri) }
    private val askNotifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            ExternalActions.toast(
                this,
                if (granted) "Visit reminders are on." else "Reminders need the notification permission. The visit is still saved.",
            )
            finish()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return // The picker is already open after a recreate.
        when (intent.getStringExtra(EXTRA_ACTION)) {
            ACTION_IMPORT_PANORAMA -> launchOrFail { openImage.launch(arrayOf("image/*")) }
            ACTION_IMPORT_BACKUP -> launchOrFail { openBackup.launch(arrayOf("application/zip", "application/octet-stream")) }
            ACTION_EXPORT_BACKUP -> {
                val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                launchOrFail { createBackup.launch("home-compare-backup-$stamp.zip") }
            }
            ACTION_NOTIFICATIONS ->
                if (Build.VERSION.SDK_INT >= 33 && !VisitReminders.canNotify(this)) {
                    launchOrFail { askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) }
                } else finish()
            else -> finish()
        }
    }

    private fun launchOrFail(block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            Log.e(TAG, "Picker failed", e)
            ExternalActions.toast(this, "This device has no file picker.")
            finish()
        }
    }

    private fun onImagePicked(uri: Uri?) {
        val homeId = intent.getStringExtra(EXTRA_HOME_ID)
        if (uri == null || homeId == null) return finish()
        val name = intent.getStringExtra(EXTRA_ROOM_NAME)?.takeIf { it.isNotBlank() }
        HomeRepository.appScope.launch(Dispatchers.Main) {
            try {
                val ref = PanoramaImporter.import(applicationContext, uri)
                val count = HomeRepository.data.value.home(homeId)?.rooms?.size ?: 0
                HomeRepository.addRoom(homeId, name ?: "Room ${count + 1}", ref)
                ExternalActions.toast(applicationContext, "360 photo added.")
            } catch (e: PanoramaImporter.NotPanoramaException) {
                ExternalActions.toast(applicationContext, e.message ?: "Not a 360 photo.")
            } catch (e: Exception) {
                Log.e(TAG, "Import failed", e)
                ExternalActions.toast(applicationContext, "Cannot add this photo.")
            } finally {
                finish()
            }
        }
    }

    private fun onBackupTarget(uri: Uri?) {
        if (uri == null) return finish()
        HomeRepository.appScope.launch(Dispatchers.Main) {
            try {
                val r = BackupManager.export(applicationContext, uri)
                ExternalActions.toast(applicationContext, "Backup saved: ${r.homes} homes, ${r.photos} photos.")
            } catch (e: Exception) {
                Log.e(TAG, "Export failed", e)
                ExternalActions.toast(applicationContext, "Backup failed.")
            } finally {
                finish()
            }
        }
    }

    private fun onBackupPicked(uri: Uri?) {
        if (uri == null) return finish()
        HomeRepository.appScope.launch(Dispatchers.Main) {
            try {
                val r = BackupManager.import(applicationContext, uri)
                ExternalActions.toast(applicationContext, "Backup loaded: ${r.homes} homes, ${r.photos} photos.")
            } catch (e: IllegalArgumentException) {
                ExternalActions.toast(applicationContext, e.message ?: "Not a Home Compare backup.")
            } catch (e: Exception) {
                Log.e(TAG, "Import failed", e)
                ExternalActions.toast(applicationContext, "Cannot load this backup.")
            } finally {
                finish()
            }
        }
    }
}
