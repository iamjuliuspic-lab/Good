package com.example.player

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational
import com.example.R

/**
 * Safely configures and enters Picture-in-Picture mode with RemoteActions
 * (Previous, Play/Pause, Next) and clamped aspect ratio [0.45, 2.35].
 */
object PictureInPictureHelper {

    const val ACTION_PIP_CONTROL = "com.example.action.PIP_CONTROL"
    const val EXTRA_CONTROL_TYPE = "control_type"
    const val CONTROL_PREV = 1
    const val CONTROL_PLAY_PAUSE = 2
    const val CONTROL_NEXT = 3

    fun buildParams(
        activity: Activity,
        videoWidth: Int,
        videoHeight: Int,
        isPlaying: Boolean,
        autoEnter: Boolean
    ): PictureInPictureParams? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null

        val ratio = if (videoWidth > 0 && videoHeight > 0) {
            val raw = videoWidth.toFloat() / videoHeight.toFloat()
            val clamped = raw.coerceIn(0.45f, 2.35f)
            Rational((clamped * 100).toInt(), 100)
        } else {
            Rational(16, 9)
        }

        val actions = listOf(
            createRemoteAction(
                activity = activity,
                iconRes = android.R.drawable.ic_media_previous,
                title = activity.getString(R.string.player_prev),
                controlType = CONTROL_PREV,
                requestCode = 101
            ),
            createRemoteAction(
                activity = activity,
                iconRes = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                title = activity.getString(if (isPlaying) R.string.action_pause else R.string.action_play),
                controlType = CONTROL_PLAY_PAUSE,
                requestCode = 102
            ),
            createRemoteAction(
                activity = activity,
                iconRes = android.R.drawable.ic_media_next,
                title = activity.getString(R.string.player_next),
                controlType = CONTROL_NEXT,
                requestCode = 103
            )
        )

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(ratio)
            .setActions(actions)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnter)
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    private fun createRemoteAction(
        activity: Activity,
        iconRes: Int,
        title: String,
        controlType: Int,
        requestCode: Int
    ): RemoteAction {
        val intent = Intent(ACTION_PIP_CONTROL).apply {
            setPackage(activity.packageName)
            putExtra(EXTRA_CONTROL_TYPE, controlType)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            activity,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return RemoteAction(
            Icon.createWithResource(activity, iconRes),
            title,
            title,
            pendingIntent
        )
    }

    fun updatePipParams(
        activity: Activity,
        videoWidth: Int,
        videoHeight: Int,
        isPlaying: Boolean,
        autoEnter: Boolean = isPlaying
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val params = buildParams(activity, videoWidth, videoHeight, isPlaying, autoEnter = autoEnter) ?: return
        runCatching { activity.setPictureInPictureParams(params) }
    }

    fun enterPip(
        activity: Activity,
        videoWidth: Int,
        videoHeight: Int,
        isPlaying: Boolean = true
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        if (!activity.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            return false
        }
        val params = buildParams(activity, videoWidth, videoHeight, isPlaying, autoEnter = false) ?: return false
        return runCatching {
            activity.enterPictureInPictureMode(params)
        }.getOrDefault(false)
    }
}
