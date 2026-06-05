package com.example.threadsclone.data.repository

import com.example.threadsclone.data.model.AppNotification
import com.example.threadsclone.data.model.Comment
import com.example.threadsclone.data.model.Post
import com.example.threadsclone.data.model.User
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class PostRepository(private val db: FirebaseFirestore) {
    fun observeFeed(): Flow<List<Post>> = callbackFlow {
        val listener = db.collection("posts")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(50)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val posts = snapshot?.documents?.mapNotNull { it.toObject(Post::class.java) }.orEmpty()
                trySend(posts)
            }
        awaitClose { listener.remove() }
    }

    fun observeUserPosts(uid: String): Flow<List<Post>> = callbackFlow {
        val listener = db.collection("posts")
            .whereEqualTo("authorId", uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val posts = snapshot?.documents
                    ?.mapNotNull { it.toObject(Post::class.java) }
                    ?.sortedByDescending { it.createdAt?.seconds ?: 0L }
                    .orEmpty()
                trySend(posts)
            }
        awaitClose { listener.remove() }
    }

    suspend fun createPost(
        author: User,
        content: String,
        imageUrls: List<String>,
        locationUrl: String,
        original: Post? = null
    ): Result<Unit> = runCatching {
        val ref = db.collection("posts").document()
        val post = Post(
            postId = ref.id,
            authorId = author.uid,
            authorUsername = author.username,
            authorAvatarUrl = author.avatarUrl,
            content = content.trim(),
            imageUrls = imageUrls,
            locationUrl = locationUrl.trim(),
            createdAt = Timestamp.now(),
            repostOfPostId = original?.postId.orEmpty(),
            originalAuthorUsername = original?.authorUsername.orEmpty(),
            originalContent = original?.content.orEmpty(),
            originalImageUrls = original?.imageUrls.orEmpty(),
            originalLocationUrl = original?.locationUrl.orEmpty()
        )
        ref.set(post).await()
    }

    suspend fun deletePost(uid: String, post: Post): Result<Unit> = runCatching {
        require(post.authorId == uid) { "You can only delete your own posts." }
        val comments = db.collection("posts").document(post.postId).collection("comments").get().await()
        comments.documents.forEach { it.reference.delete().await() }

        val reactions = db.collection("reactions").whereEqualTo("postId", post.postId).get().await()
        reactions.documents.forEach { it.reference.delete().await() }

        db.collection("posts").document(post.postId).delete().await()
    }

    suspend fun toggleReaction(uid: String, postId: String, emoji: String): Result<String?> = runCatching {
        val reactionRef = db.collection("reactions").document("${uid}_$postId")
        val postRef = db.collection("posts").document(postId)

        db.runTransaction { transaction ->
            val reactionSnapshot = transaction.get(reactionRef)
            val postSnapshot = transaction.get(postRef)
            val oldEmoji = reactionSnapshot.getString("emoji")
            val rawCounts = postSnapshot.get("reactions") as? Map<*, *> ?: emptyMap<String, Long>()
            val counts = rawCounts.mapKeys { it.key.toString() }
                .mapValues { (_, value) -> (value as? Number)?.toInt() ?: 0 }
                .toMutableMap()

            var newEmoji: String? = emoji
            if (oldEmoji == emoji) {
                counts[emoji] = maxOf(0, (counts[emoji] ?: 0) - 1)
                transaction.delete(reactionRef)
                newEmoji = null
            } else {
                if (!oldEmoji.isNullOrBlank()) {
                    counts[oldEmoji] = maxOf(0, (counts[oldEmoji] ?: 0) - 1)
                }
                counts[emoji] = (counts[emoji] ?: 0) + 1
                transaction.set(reactionRef, mapOf("userId" to uid, "postId" to postId, "emoji" to emoji))
            }
            transaction.update(postRef, "reactions", counts)
            newEmoji
        }.await()
    }

    suspend fun addComment(
        author: User,
        post: Post,
        content: String
    ): Result<Unit> = runCatching {
        val commentRef = db.collection("posts").document(post.postId).collection("comments").document()
        val comment = Comment(
            commentId = commentRef.id,
            postId = post.postId,
            authorId = author.uid,
            authorUsername = author.username,
            content = content.trim(),
            createdAt = Timestamp.now()
        )
        commentRef.set(comment).await()
        db.collection("posts").document(post.postId)
            .update("commentsCount", FieldValue.increment(1))
            .await()

        if (post.authorId.isNotBlank() && post.authorId != author.uid) {
            createNotification(
                targetUid = post.authorId,
                fromUsername = author.username,
                postId = post.postId,
                message = "${author.username} commented on your post"
            )
        }
    }

    fun observeComments(postId: String): Flow<List<Comment>> = callbackFlow {
        val listener = db.collection("posts").document(postId).collection("comments")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                trySend(snapshot?.documents?.mapNotNull { it.toObject(Comment::class.java) }.orEmpty())
            }
        awaitClose { listener.remove() }
    }

    fun observeNotifications(uid: String): Flow<AppNotification> = callbackFlow {
        val listener = db.collection("users").document(uid).collection("notifications")
            .whereEqualTo("read", false)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                snapshot?.documentChanges
                    ?.filter { it.type == DocumentChange.Type.ADDED }
                    ?.mapNotNull { it.document.toObject(AppNotification::class.java) }
                    ?.forEach { trySend(it) }
            }
        awaitClose { listener.remove() }
    }

    suspend fun markNotificationRead(uid: String, notificationId: String) {
        db.collection("users").document(uid).collection("notifications")
            .document(notificationId)
            .update("read", true)
            .await()
    }

    private suspend fun createNotification(
        targetUid: String,
        fromUsername: String,
        postId: String,
        message: String
    ) {
        val ref = db.collection("users").document(targetUid).collection("notifications").document()
        val notification = AppNotification(
            id = ref.id,
            fromUsername = fromUsername,
            postId = postId,
            message = message,
            read = false,
            createdAt = Timestamp.now()
        )
        ref.set(notification).await()
    }
}
