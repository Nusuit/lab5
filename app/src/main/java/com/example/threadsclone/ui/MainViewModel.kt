package com.example.threadsclone.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.threadsclone.data.model.AppNotification
import com.example.threadsclone.data.model.Comment
import com.example.threadsclone.data.model.Post
import com.example.threadsclone.data.model.User
import com.example.threadsclone.data.repository.AuthRepository
import com.example.threadsclone.data.repository.PostRepository
import com.example.threadsclone.data.repository.StorageRepository
import com.example.threadsclone.data.repository.UserRepository
import com.example.threadsclone.util.UiState
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val authRepository = AuthRepository(FirebaseAuth.getInstance(), FirebaseFirestore.getInstance())
    private val userRepository = UserRepository(FirebaseFirestore.getInstance())
    private val postRepository = PostRepository(FirebaseFirestore.getInstance())
    private val storageRepository = StorageRepository(application)

    private val _authState = MutableStateFlow<UiState<Unit>>(UiState.Idle)
    val authState: StateFlow<UiState<Unit>> = _authState.asStateFlow()

    private val _postState = MutableStateFlow<UiState<Unit>>(UiState.Idle)
    val postState: StateFlow<UiState<Unit>> = _postState.asStateFlow()

    private val _profileState = MutableStateFlow<UiState<Unit>>(UiState.Idle)
    val profileState: StateFlow<UiState<Unit>> = _profileState.asStateFlow()

    private val _currentUser = MutableStateFlow<User?>(null)
    val currentUser: StateFlow<User?> = _currentUser.asStateFlow()

    private val _posts = MutableStateFlow<List<Post>>(emptyList())
    val posts: StateFlow<List<Post>> = _posts.asStateFlow()
    private var allPosts: List<Post> = emptyList()

    private val _profileUser = MutableStateFlow<User?>(null)
    val profileUser: StateFlow<User?> = _profileUser.asStateFlow()

    private val _profilePosts = MutableStateFlow<List<Post>>(emptyList())
    val profilePosts: StateFlow<List<Post>> = _profilePosts.asStateFlow()

    private val _comments = MutableStateFlow<List<Comment>>(emptyList())
    val comments: StateFlow<List<Comment>> = _comments.asStateFlow()

    private val _commentsByPost = MutableStateFlow<Map<String, List<Comment>>>(emptyMap())
    val commentsByPost: StateFlow<Map<String, List<Comment>>> = _commentsByPost.asStateFlow()

    private val _notifications = MutableStateFlow<List<AppNotification>>(emptyList())
    val notifications: StateFlow<List<AppNotification>> = _notifications.asStateFlow()

    private val _searchResults = MutableStateFlow<List<User>>(emptyList())
    val searchResults: StateFlow<List<User>> = _searchResults.asStateFlow()

    private val _userReactions = MutableStateFlow<Map<String, String>>(emptyMap())
    val userReactions: StateFlow<Map<String, String>> = _userReactions.asStateFlow()

    private val _isFollowing = MutableStateFlow(false)
    val isFollowing: StateFlow<Boolean> = _isFollowing.asStateFlow()

    private val _isBlocked = MutableStateFlow(false)
    val isBlocked: StateFlow<Boolean> = _isBlocked.asStateFlow()

    private var feedJob: Job? = null
    private var profileJob: Job? = null
    private var commentsJob: Job? = null
    private val commentJobs = mutableMapOf<String, Job>()
    private var notificationJob: Job? = null
    private var hiddenUserIds: Set<String> = emptySet()

    init {
        if (authRepository.isLoggedIn()) {
            loadCurrentUser()
        }
    }

    fun register(email: String, password: String, username: String) {
        viewModelScope.launch {
            _authState.value = UiState.Loading
            authRepository.register(email, password, username)
                .onSuccess {
                    _authState.value = UiState.Success(Unit)
                    loadCurrentUser()
                }
                .onFailure { _authState.value = UiState.Error(it.message ?: "Register failed") }
        }
    }

    fun login(email: String, password: String) {
        viewModelScope.launch {
            _authState.value = UiState.Loading
            authRepository.login(email, password)
                .onSuccess {
                    _authState.value = UiState.Success(Unit)
                    loadCurrentUser()
                }
                .onFailure { _authState.value = UiState.Error(it.message ?: "Login failed") }
        }
    }

    fun logout() {
        authRepository.logout()
        feedJob?.cancel()
        profileJob?.cancel()
        commentsJob?.cancel()
        commentJobs.values.forEach { it.cancel() }
        commentJobs.clear()
        notificationJob?.cancel()
        _currentUser.value = null
        _profileUser.value = null
        _posts.value = emptyList()
        _profilePosts.value = emptyList()
        _comments.value = emptyList()
        _commentsByPost.value = emptyMap()
        _notifications.value = emptyList()
        _authState.value = UiState.Idle
    }

    fun createPost(content: String, imageUris: List<Uri>, locationUrl: String) {
        val author = _currentUser.value ?: return
        viewModelScope.launch {
            if (content.isBlank() && imageUris.isEmpty() && locationUrl.isBlank()) {
                _postState.value = UiState.Error("Post content, images, or location is required.")
                return@launch
            }
            if (imageUris.size == 1) {
                _postState.value = UiState.Error("Please select at least 2 images, or remove the single image.")
                return@launch
            }

            _postState.value = UiState.Loading
            val imageUrls = if (imageUris.isNotEmpty()) {
                storageRepository.uploadPostImages(author.uid, imageUris)
                    .getOrElse {
                        _postState.value = UiState.Error(it.message ?: "Image upload failed")
                        return@launch
                    }
            } else {
                emptyList()
            }

            postRepository.createPost(author, content, imageUrls, locationUrl)
                .onSuccess { _postState.value = UiState.Success(Unit) }
                .onFailure { _postState.value = UiState.Error(it.message ?: "Create post failed") }
        }
    }

    fun repost(original: Post, content: String) {
        val author = _currentUser.value ?: return
        viewModelScope.launch {
            _postState.value = UiState.Loading
            postRepository.createPost(author, content, emptyList(), "", original)
                .onSuccess { _postState.value = UiState.Success(Unit) }
                .onFailure { _postState.value = UiState.Error(it.message ?: "Repost failed") }
        }
    }

    fun deletePost(post: Post) {
        val uid = _currentUser.value?.uid ?: return
        viewModelScope.launch {
            _postState.value = UiState.Loading
            postRepository.deletePost(uid, post)
                .onSuccess { _postState.value = UiState.Success(Unit) }
                .onFailure { _postState.value = UiState.Error(it.message ?: "Delete failed") }
        }
    }

    fun react(post: Post, emoji: String) {
        val uid = _currentUser.value?.uid ?: return
        viewModelScope.launch {
            postRepository.toggleReaction(uid, post.postId, emoji)
                .onSuccess { newEmoji ->
                    _userReactions.value = _userReactions.value.toMutableMap().apply {
                        if (newEmoji == null) remove(post.postId) else put(post.postId, newEmoji)
                    }
                }
                .onFailure { _postState.value = UiState.Error(it.message ?: "Reaction failed") }
        }
    }

    fun loadComments(postId: String) {
        if (commentJobs[postId]?.isActive == true) return
        commentJobs[postId] = viewModelScope.launch {
            postRepository.observeComments(postId)
                .catch { _postState.value = UiState.Error(it.message ?: "Load comments failed") }
                .collect { comments ->
                    _commentsByPost.value = _commentsByPost.value.toMutableMap().apply {
                        put(postId, comments)
                    }
                    _comments.value = comments
                }
        }
    }

    fun loadCommentsForDialog(postId: String) {
        commentsJob?.cancel()
        _comments.value = emptyList()
        commentsJob = viewModelScope.launch {
            postRepository.observeComments(postId)
                .catch { _postState.value = UiState.Error(it.message ?: "Load comments failed") }
                .collect { _comments.value = it }
        }
    }

    fun addComment(post: Post, content: String) {
        val author = _currentUser.value ?: return
        if (content.isBlank()) return
        viewModelScope.launch {
            postRepository.addComment(author, post, content)
                .onFailure { _postState.value = UiState.Error(it.message ?: "Comment failed") }
        }
    }

    fun openProfile(uid: String) {
        val current = _currentUser.value ?: return
        viewModelScope.launch {
            _profileState.value = UiState.Loading
            if (uid != current.uid) {
                val blockedByTarget = userRepository.isBlockedBy(viewerUid = current.uid, ownerUid = uid)
                if (blockedByTarget) {
                    _profileUser.value = null
                    _profilePosts.value = emptyList()
                    _isBlocked.value = false
                    _isFollowing.value = false
                    _profileState.value = UiState.Error("This profile is unavailable because this user blocked you.")
                    return@launch
                }
            }

            userRepository.getUser(uid)
                .onSuccess { user ->
                    val blockedByCurrent = uid != current.uid && userRepository.isBlocked(current.uid, uid)
                    _profileUser.value = user
                    _isBlocked.value = blockedByCurrent
                    _isFollowing.value = uid != current.uid && !blockedByCurrent && userRepository.isFollowing(current.uid, uid)
                    if (blockedByCurrent) {
                        profileJob?.cancel()
                        _profilePosts.value = emptyList()
                        _profileState.value = UiState.Error("You blocked this user. Unblock to view their profile posts.")
                    } else {
                        observeProfilePosts(uid)
                        _profileState.value = UiState.Success(Unit)
                    }
                }
                .onFailure { _profileState.value = UiState.Error(it.message ?: "Load profile failed") }
        }
    }

    fun updateProfile(username: String, avatarUri: Uri?) {
        val current = _currentUser.value ?: return
        viewModelScope.launch {
            _profileState.value = UiState.Loading
            val avatarUrl = avatarUri?.let {
                storageRepository.uploadAvatar(current.uid, it).getOrElse { error ->
                    _profileState.value = UiState.Error(error.message ?: "Avatar upload failed")
                    return@launch
                }
            }
            userRepository.updateProfile(current.uid, username, avatarUrl)
                .onSuccess {
                    loadCurrentUser()
                    openProfile(current.uid)
                    _profileState.value = UiState.Success(Unit)
                }
                .onFailure { _profileState.value = UiState.Error(it.message ?: "Update profile failed") }
        }
    }

    fun toggleFollow() {
        val current = _currentUser.value ?: return
        val target = _profileUser.value ?: return
        if (current.uid == target.uid) return
        viewModelScope.launch {
            userRepository.toggleFollow(current, target)
                .onSuccess { _isFollowing.value = it }
                .onFailure { _profileState.value = UiState.Error(it.message ?: "Follow failed") }
        }
    }

    fun toggleBlock() {
        val current = _currentUser.value ?: return
        val target = _profileUser.value ?: return
        if (current.uid == target.uid) return
        viewModelScope.launch {
            userRepository.toggleBlock(current.uid, target.uid)
                .onSuccess {
                    _isBlocked.value = it
                    _isFollowing.value = false
                    if (it) {
                        profileJob?.cancel()
                        _profilePosts.value = emptyList()
                        _profileState.value = UiState.Error("You blocked this user. Unblock to view their profile posts.")
                    } else {
                        openProfile(target.uid)
                    }
                    refreshHiddenUsers()
                }
                .onFailure { _profileState.value = UiState.Error(it.message ?: "Block failed") }
        }
    }

    fun searchUsers(query: String) {
        val uid = _currentUser.value?.uid ?: return
        viewModelScope.launch {
            userRepository.searchUsers(query, uid)
                .onSuccess { users -> _searchResults.value = users.filterNot { hiddenUserIds.contains(it.uid) } }
                .onFailure { _profileState.value = UiState.Error(it.message ?: "Search failed") }
        }
    }

    fun markNotificationRead(notification: AppNotification) {
        val uid = _currentUser.value?.uid ?: return
        viewModelScope.launch {
            postRepository.markNotificationRead(uid, notification.id)
        }
    }

    private fun loadCurrentUser() {
        val uid = authRepository.currentUid ?: return
        viewModelScope.launch {
            userRepository.getUser(uid)
                .onSuccess {
                    _currentUser.value = it
                    refreshHiddenUsers()
                    observeFeed()
                    observeNotifications(uid)
                    openProfile(uid)
                }
                .onFailure { _authState.value = UiState.Error(it.message ?: "Load user failed") }
        }
    }

    private fun observeFeed() {
        if (feedJob != null) return
        feedJob = viewModelScope.launch {
            postRepository.observeFeed()
                .catch { _postState.value = UiState.Error(it.message ?: "Feed listener failed") }
                .collect {
                    allPosts = it
                    applyFeedFilter()
                }
        }
    }

    private fun observeProfilePosts(uid: String) {
        profileJob?.cancel()
        profileJob = viewModelScope.launch {
            postRepository.observeUserPosts(uid)
                .catch { _profileState.value = UiState.Error(it.message ?: "Profile posts failed") }
                .collect { posts ->
                    _profilePosts.value = posts.filterNot { hiddenUserIds.contains(it.authorId) }
                }
        }
    }

    private fun observeNotifications(uid: String) {
        notificationJob?.cancel()
        notificationJob = viewModelScope.launch {
            postRepository.observeNotifications(uid)
                .catch { _postState.value = UiState.Error(it.message ?: "Notification listener failed") }
                .collect { notification ->
                    _notifications.value = (_notifications.value + notification).distinctBy { it.id }
                }
        }
    }

    private fun refreshHiddenUsers() {
        val uid = _currentUser.value?.uid ?: return
        viewModelScope.launch {
            hiddenUserIds = userRepository.hiddenUserIds(uid)
            applyFeedFilter()
            _profilePosts.value = _profilePosts.value.filterNot { hiddenUserIds.contains(it.authorId) }
        }
    }

    private fun applyFeedFilter() {
        _posts.value = allPosts.filterNot { hiddenUserIds.contains(it.authorId) }
    }
}
