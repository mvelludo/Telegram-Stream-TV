package com.saiesh.tele.presentation.media

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import android.widget.Toast
import com.saiesh.tele.R
import com.saiesh.tele.domain.model.MediaItem

object PlayerLauncher {
    private const val TAG = "PlayerLauncher"
    private const val MPV_PACKAGE = "is.xyz.mpv"
    private const val MPV_ACTIVITY = "is.xyz.mpv.MPVActivity"

    fun playWithMpv(
        context: Context,
        item: MediaItem,
        uri: Uri,
    ) {
        val mime = resolveMimeType(item, uri)
        val hasMpv =
            try {
                context.packageManager.getPackageInfo(MPV_PACKAGE, 0)
                true
            } catch (_: PackageManager.NameNotFoundException) {
                false
            }
        if (hasMpv) {
            val intent =
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, mime)
                    .setClassName(MPV_PACKAGE, MPV_ACTIVITY)
                    .putExtra(Intent.EXTRA_TITLE, item.title)
            try {
                context.startActivity(intent)
                return
            } catch (e: ActivityNotFoundException) {
                Log.w(TAG, "MPV activity not found, falling back to chooser", e)
            } catch (e: SecurityException) {
                Log.w(TAG, "MPV activity not exported, falling back to chooser", e)
            }
        } else {
            Log.w(TAG, "MPV package not installed: $MPV_PACKAGE")
        }
        openWithChooser(context, item, uri)
    }

    fun openWithChooser(
        context: Context,
        item: MediaItem,
        uri: Uri,
    ) {
        val mime = resolveMimeType(item, uri)
        val viewIntent =
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, mime)
                .addCategory(Intent.CATEGORY_BROWSABLE)
                .putExtra(Intent.EXTRA_TITLE, item.title)
        val chooser = Intent.createChooser(viewIntent, context.getString(R.string.context_open_other_player))
        try {
            context.startActivity(chooser)
        } catch (_: ActivityNotFoundException) {
            // For non-video web links, retry without video/* mime filter so browsers match.
            val fallback = Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
            try {
                context.startActivity(Intent.createChooser(fallback, context.getString(R.string.context_open_other_player)))
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(context, R.string.toast_no_player_found, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun resolveMimeType(
        item: MediaItem,
        uri: Uri,
    ): String {
        item.mimeType?.takeIf { it.isNotBlank() }?.let { return it }
        val scheme = uri.scheme?.lowercase()
        return if (scheme == "http" || scheme == "https") "video/*" else "*/*"
    }
}
