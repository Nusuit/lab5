package com.example.threadsclone.data.model

import com.google.firebase.Timestamp

data class AppNotification(
    val id: String = "",
    val fromUsername: String = "",
    val postId: String = "",
    val message: String = "",
    val read: Boolean = false,
    val createdAt: Timestamp? = null
)
