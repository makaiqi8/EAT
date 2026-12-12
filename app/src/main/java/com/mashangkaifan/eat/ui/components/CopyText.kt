package com.mashangkaifan.eat.ui.components

import android.content.ClipboardManager
import android.content.ClipData
import android.content.Context

fun copyText(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}
