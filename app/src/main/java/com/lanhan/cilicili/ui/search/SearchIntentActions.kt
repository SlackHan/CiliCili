package com.lanhan.cilicili.ui.search

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri

internal fun copyText(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("magnet", text))
}

internal fun launchOriginalPage(context: Context, url: String): Boolean {
    val uri = Uri.parse(url)
    val intent = Intent(Intent.ACTION_VIEW, uri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return runCatching {
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}

internal fun launchMagnetIntent(
    context: Context,
    magnetUri: String,
    preferredPackage: String = "",
): Boolean {
    val uri = Uri.parse(magnetUri)
    val pkg = preferredPackage.trim()
    if (pkg.isNotEmpty()) {
        val targeted = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage(pkg)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launched = runCatching {
            context.startActivity(targeted)
            true
        }.getOrDefault(false)
        if (launched) return true
    }
    val fallback = Intent(Intent.ACTION_VIEW, uri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return runCatching {
        context.startActivity(fallback)
        true
    }.getOrDefault(false)
}
