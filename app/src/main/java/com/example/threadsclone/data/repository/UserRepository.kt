package com.example.threadsclone.data.repository

import com.example.threadsclone.data.model.AppNotification
import com.example.threadsclone.data.model.User
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

class UserRepository(private val db: FirebaseFirestore) {
    suspend fun getUser(uid: String): Result<User> = runCatching {
        db.collection("users").document(uid).get().await().toObject(User::class.java)
            ?: User(uid = uid, username = "Unknown")
    }

    suspend fun updateProfile(uid: String, username: String, avatarUrl: String?): Result<Unit> = runCatching {
        val updates = mutableMapOf<String, Any>("username" to username.trim())
        if (!avatarUrl.isNullOrBlank()) updates["avatarUrl"] = avatarUrl
        db.collection("users").document(uid).update(updates).await()
    }

    suspend fun searchUsers(query: String, currentUid: String): Result<List<User>> = runCatching {
        val text = query.trim().lowercase()
        if (text.isBlank()) return@runCatching emptyList()
        db.collection("users").limit(80).get().await().documents
            .mapNotNull { it.toObject(User::class.java) }
            .filter { it.uid != currentUid && it.username.lowercase().contains(text) }
    }

    suspend fun isFollowing(currentUid: String, targetUid: String): Boolean {
        return db.collection("users").document(currentUid)
            .collection("following").document(targetUid).get().await().exists()
    }

    suspend fun toggleFollow(current: User, target: User): Result<Boolean> = runCatching {
        val followingRef = db.collection("users").document(current.uid).collection("following").document(target.uid)
        val followerRef = db.collection("users").document(target.uid).collection("followers").document(current.uid)
        val exists = followingRef.get().await().exists()
        if (exists) {
            followingRef.delete().await()
            followerRef.delete().await()
            false
        } else {
            val relation = mapOf("uid" to target.uid, "createdAt" to Timestamp.now())
            followingRef.set(relation).await()
            followerRef.set(mapOf("uid" to current.uid, "createdAt" to Timestamp.now())).await()
            createNotification(
                targetUid = target.uid,
                fromUsername = current.username,
                postId = "",
                message = "${current.username} followed you"
            )
            true
        }
    }

    suspend fun isBlocked(currentUid: String, targetUid: String): Boolean {
        return db.collection("users").document(currentUid)
            .collection("blocked").document(targetUid).get().await().exists()
    }

    suspend fun isBlockedBy(viewerUid: String, ownerUid: String): Boolean {
        return db.collection("users").document(ownerUid)
            .collection("blocked").document(viewerUid).get().await().exists()
    }

    suspend fun toggleBlock(currentUid: String, targetUid: String): Result<Boolean> = runCatching {
        val ref = db.collection("users").document(currentUid).collection("blocked").document(targetUid)
        val exists = ref.get().await().exists()
        if (exists) {
            ref.delete().await()
            false
        } else {
            ref.set(mapOf("uid" to targetUid, "createdAt" to Timestamp.now())).await()
            db.collection("users").document(currentUid)
                .collection("following").document(targetUid).delete().await()
            db.collection("users").document(targetUid)
                .collection("followers").document(currentUid).delete().await()
            db.collection("users").document(targetUid)
                .collection("following").document(currentUid).delete().await()
            db.collection("users").document(currentUid)
                .collection("followers").document(targetUid).delete().await()
            true
        }
    }

    suspend fun hiddenUserIds(currentUid: String): Set<String> {
        val hidden = mutableSetOf<String>()
        db.collection("users").document(currentUid).collection("blocked").get().await().documents
            .forEach { hidden += it.id }

        db.collection("users").limit(100).get().await().documents.forEach { userDoc ->
            if (userDoc.id != currentUid && isBlockedBy(viewerUid = currentUid, ownerUid = userDoc.id)) {
                hidden += userDoc.id
            }
        }
        return hidden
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
