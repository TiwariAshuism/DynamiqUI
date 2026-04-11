package com.example.sdui.feature.shell

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log

private const val TAG = "SduiShell"

internal fun openDeepLinkOrFallback(
    context: Context,
    uri: String,
    fallbackUrl: String?,
) {
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (intent.resolveActivity(context.packageManager) != null) {
            context.startActivity(intent)
        } else if (fallbackUrl != null) {
            val fallback =
                Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            context.startActivity(fallback)
        }
    } catch (e: Exception) {
        Log.e(TAG, "Deep link failed: $uri", e)
    }
}

internal fun sharePlainText(context: Context, title: String, url: String) {
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title.ifBlank { "Check this out" })
        putExtra(Intent.EXTRA_TEXT, url)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(
        Intent.createChooser(shareIntent, title.ifBlank { "Share" }).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        },
    )
}
