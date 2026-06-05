package com.example.threadsclone.data.model

import com.google.firebase.Timestamp

data class Post(
    val postId: String = "",
    val authorId: String = "",
    val authorUsername: String = "",
    val authorAvatarUrl: String = "",
    val content: String = "",
    val imageUrls: List<String> = emptyList(),
    val locationUrl: String = "",
    val createdAt: Timestamp? = null,
    val reactions: Map<String, Int> = emptyMap(),
    val commentsCount: Int = 0,
    val repostOfPostId: String = "",
    val originalAuthorUsername: String = "",
    val originalContent: String = "",
    val originalImageUrls: List<String> = emptyList(),
    val originalLocationUrl: String = ""
)
