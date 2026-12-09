package com.example.taskflow.util

import android.net.Uri

/**
 * Trimmed copy of TaskFlow's Notifications object: only the business rule the ViewModels use
 * (the deep-link format). Channel/PendingIntent code is UI plumbing and stays in assignment 2.
 */
object Notifications {
    const val CHANNEL_SYNC = "sync"
    const val CHANNEL_FOCUS = "focus"

    fun deepLinkUri(taskId: Long): Uri = Uri.parse("taskflow://task/$taskId")
}
