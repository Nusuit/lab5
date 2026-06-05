package com.example.threadsclone.ui

import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.threadsclone.data.model.Comment
import com.example.threadsclone.data.model.Post
import com.example.threadsclone.data.model.REACTION_LIST
import com.example.threadsclone.data.model.User
import com.example.threadsclone.util.UiState

private enum class AppTab { Feed, Search, Profile }

@Composable
fun ThreadsApp(
    vm: MainViewModel,
    onNotify: (String) -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val currentUser by vm.currentUser.collectAsState()
    val notifications by vm.notifications.collectAsState()
    val shownNotifications = remember { mutableSetOf<String>() }

    LaunchedEffect(notifications.size) {
        notifications.lastOrNull()?.let { notification ->
            if (shownNotifications.add(notification.id)) {
                onNotify(notification.message)
                vm.markNotificationRead(notification)
            }
        }
    }

    MaterialTheme {
        if (currentUser == null) {
            AuthScreen(vm)
        } else {
            var tab by remember { mutableStateOf(AppTab.Feed) }
            Scaffold(
                bottomBar = {
                    NavigationBar {
                        NavigationBarItem(
                            selected = tab == AppTab.Feed,
                            onClick = { tab = AppTab.Feed },
                            icon = { Text("F") },
                            label = { Text("Feed") }
                        )
                        NavigationBarItem(
                            selected = tab == AppTab.Search,
                            onClick = { tab = AppTab.Search },
                            icon = { Text("S") },
                            label = { Text("Search") }
                        )
                        NavigationBarItem(
                            selected = tab == AppTab.Profile,
                            onClick = {
                                currentUser?.uid?.let(vm::openProfile)
                                tab = AppTab.Profile
                            },
                            icon = { Text("P") },
                            label = { Text("Profile") }
                        )
                    }
                }
            ) { innerPadding ->
                Box(Modifier.padding(innerPadding)) {
                    when (tab) {
                        AppTab.Feed -> HomeScreen(
                            vm = vm,
                            onOpenProfile = {
                                vm.openProfile(it)
                                tab = AppTab.Profile
                            },
                            onOpenUrl = onOpenUrl
                        )

                        AppTab.Search -> SearchScreen(
                            vm = vm,
                            onOpenProfile = {
                                vm.openProfile(it)
                                tab = AppTab.Profile
                            }
                        )

                        AppTab.Profile -> ProfileScreen(
                            vm = vm,
                            onOpenProfile = {
                                vm.openProfile(it)
                                tab = AppTab.Profile
                            },
                            onOpenUrl = onOpenUrl
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthScreen(vm: MainViewModel) {
    val authState by vm.authState.collectAsState()
    var isLogin by remember { mutableStateOf(true) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = if (isLogin) "Login" else "Create account",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(16.dp))
        if (!isLogin) {
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Username") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
        }
        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Email") },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Password") },
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                if (isLogin) vm.login(email, password) else vm.register(email, password, username)
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (authState is UiState.Loading) "Please wait..." else if (isLogin) "Login" else "Register")
        }
        TextButton(onClick = { isLogin = !isLogin }) {
            Text(if (isLogin) "Need an account? Register" else "Already have an account? Login")
        }
        StateText(authState)
    }
}

@Composable
private fun HomeScreen(
    vm: MainViewModel,
    onOpenProfile: (String) -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val currentUser by vm.currentUser.collectAsState()
    val posts by vm.posts.collectAsState()
    val postState by vm.postState.collectAsState()
    val commentsByPost by vm.commentsByPost.collectAsState()
    val reactions by vm.userReactions.collectAsState()
    var content by remember { mutableStateOf("") }
    var locationUrl by remember { mutableStateOf("") }
    var imageUris by remember { mutableStateOf<List<Uri>>(emptyList()) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) {
        imageUris = it
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ElevatedCard(colors = CardDefaults.elevatedCardColors(containerColor = Color.White)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(currentUser?.avatarUrl.orEmpty(), 42)
                        Spacer(Modifier.width(10.dp))
                        Text(currentUser?.username.orEmpty(), fontWeight = FontWeight.Bold)
                    }
                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it },
                        label = { Text("What is happening?") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                    OutlinedTextField(
                        value = locationUrl,
                        onValueChange = { locationUrl = it },
                        label = { Text("Google Maps link") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (imageUris.isNotEmpty()) {
                        Text("${imageUris.size} images selected")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { imagePicker.launch("image/*") }) {
                            Text("Images")
                        }
                        Button(
                            onClick = {
                                vm.createPost(content, imageUris, locationUrl)
                                content = ""
                                locationUrl = ""
                                imageUris = emptyList()
                            }
                        ) {
                            Text("Post")
                        }
                    }
                    StateText(postState)
                }
            }
        }
        items(posts, key = { it.postId }) { post ->
            LaunchedEffect(post.postId) {
                vm.loadComments(post.postId)
            }
            PostItem(
                post = post,
                currentUserId = currentUser?.uid.orEmpty(),
                comments = commentsByPost[post.postId].orEmpty(),
                selectedReaction = reactions[post.postId],
                onOpenProfile = onOpenProfile,
                onReact = { vm.react(post, it) },
                onSendComment = { vm.addComment(post, it) },
                onDelete = { vm.deletePost(post) },
                onRepost = { vm.repost(post, it) },
                onOpenUrl = onOpenUrl
            )
        }
    }
}

@Composable
private fun SearchScreen(vm: MainViewModel, onOpenProfile: (String) -> Unit) {
    val results by vm.searchResults.collectAsState()
    var query by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Search users", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = query,
            onValueChange = {
                query = it
                vm.searchUsers(it)
            },
            label = { Text("Username") },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(results, key = { it.uid }) { user ->
                UserRow(user = user, onClick = { onOpenProfile(user.uid) })
            }
        }
    }
}

@Composable
private fun ProfileScreen(
    vm: MainViewModel,
    onOpenProfile: (String) -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val currentUser by vm.currentUser.collectAsState()
    val profileUser by vm.profileUser.collectAsState()
    val posts by vm.profilePosts.collectAsState()
    val profileState by vm.profileState.collectAsState()
    val commentsByPost by vm.commentsByPost.collectAsState()
    val reactions by vm.userReactions.collectAsState()
    val isFollowing by vm.isFollowing.collectAsState()
    val isBlocked by vm.isBlocked.collectAsState()
    var username by remember { mutableStateOf("") }
    var avatarUri by remember { mutableStateOf<Uri?>(null) }
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) {
        avatarUri = it
    }

    LaunchedEffect(profileUser?.uid) {
        username = profileUser?.username.orEmpty()
        avatarUri = null
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            if (profileUser == null) {
                StateText(profileState)
            } else {
                val isOwnProfile = profileUser?.uid == currentUser?.uid
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(avatarUri?.toString() ?: profileUser?.avatarUrl.orEmpty(), 72)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(profileUser?.username.orEmpty(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(profileUser?.email.orEmpty(), color = Color.Gray)
                        }
                    }

                    if (isOwnProfile) {
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text("Username") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { avatarPicker.launch("image/*") }) {
                                Text("Avatar")
                            }
                            Button(onClick = { vm.updateProfile(username, avatarUri) }) {
                                Text("Update")
                            }
                            OutlinedButton(onClick = { vm.logout() }) {
                                Text("Logout")
                            }
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!isBlocked) {
                                Button(onClick = { vm.toggleFollow() }) {
                                    Text(if (isFollowing) "Unfollow" else "Follow")
                                }
                            }
                            OutlinedButton(onClick = { vm.toggleBlock() }) {
                                Text(if (isBlocked) "Unblock" else "Block")
                            }
                        }
                    }
                    StateText(profileState)
                    Divider()
                    Text("Posts", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
        items(posts, key = { it.postId }) { post ->
            LaunchedEffect(post.postId) {
                vm.loadComments(post.postId)
            }
            PostItem(
                post = post,
                currentUserId = currentUser?.uid.orEmpty(),
                comments = commentsByPost[post.postId].orEmpty(),
                selectedReaction = reactions[post.postId],
                onOpenProfile = onOpenProfile,
                onReact = { vm.react(post, it) },
                onSendComment = { vm.addComment(post, it) },
                onDelete = { vm.deletePost(post) },
                onRepost = { vm.repost(post, it) },
                onOpenUrl = onOpenUrl
            )
        }
    }
}

@Composable
private fun PostItem(
    post: Post,
    currentUserId: String,
    comments: List<Comment>,
    selectedReaction: String?,
    onOpenProfile: (String) -> Unit,
    onReact: (String) -> Unit,
    onSendComment: (String) -> Unit,
    onDelete: () -> Unit,
    onRepost: (String) -> Unit,
    onOpenUrl: (String) -> Unit
) {
    var confirmDelete by remember { mutableStateOf(false) }
    var showRepost by remember { mutableStateOf(false) }
    var commentText by remember(post.postId) { mutableStateOf("") }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(post.authorAvatarUrl, 42)
                Spacer(Modifier.width(10.dp))
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onOpenProfile(post.authorId) }
                ) {
                    Text(post.authorUsername, fontWeight = FontWeight.Bold)
                    Text(post.createdAt?.toDate()?.toString().orEmpty(), color = Color.Gray, maxLines = 1)
                }
                if (post.authorId == currentUserId) {
                    TextButton(onClick = { confirmDelete = true }) { Text("Delete") }
                }
            }

            if (post.content.isNotBlank()) {
                Text(post.content)
            }
            ImageStrip(post.imageUrls)
            if (post.locationUrl.isNotBlank()) {
                TextButton(onClick = { onOpenUrl(post.locationUrl) }) {
                    Text("Open location")
                }
            }
            if (post.repostOfPostId.isNotBlank()) {
                OriginalPostCard(post, onOpenUrl)
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(REACTION_LIST) { emoji ->
                    val count = post.reactions[emoji] ?: 0
                    FilterChip(
                        selected = selectedReaction == emoji,
                        onClick = { onReact(emoji) },
                        label = { Text("$emoji $count") }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { showRepost = true }) {
                    Text("Repost")
                }
            }

            Divider()
            Text("Comments ${comments.size}", fontWeight = FontWeight.Bold)
            if (comments.isEmpty()) {
                Text("No comments yet.", color = Color.Gray)
            } else {
                comments.takeLast(4).forEach { comment ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFFF7F7F7), RoundedCornerShape(8.dp))
                            .padding(10.dp)
                    ) {
                        Text(comment.authorUsername, fontWeight = FontWeight.Bold)
                        Text(comment.content)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = commentText,
                    onValueChange = { commentText = it },
                    label = { Text("Write a comment") },
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val value = commentText.trim()
                        if (value.isNotBlank()) {
                            onSendComment(value)
                            commentText = ""
                        }
                    }
                ) {
                    Text("Send")
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete post?") },
            text = { Text("This post and its related comments/reactions will be removed.") },
            confirmButton = {
                Button(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
            }
        )
    }

    if (showRepost) {
        RepostDialog(
            post = post,
            onDismiss = { showRepost = false },
            onRepost = {
                showRepost = false
                onRepost(it)
            }
        )
    }
}

@Composable
private fun OriginalPostCard(post: Post, onOpenUrl: (String) -> Unit) {
    Card(
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFF7F7F7))
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Reposted from ${post.originalAuthorUsername}", fontWeight = FontWeight.Bold)
            Text(post.originalContent, maxLines = 5, overflow = TextOverflow.Ellipsis)
            ImageStrip(post.originalImageUrls)
            if (post.originalLocationUrl.isNotBlank()) {
                TextButton(onClick = { onOpenUrl(post.originalLocationUrl) }) { Text("Open original location") }
            }
        }
    }
}

@Composable
private fun CommentDialog(
    post: Post,
    comments: List<Comment>,
    onDismiss: () -> Unit,
    onSend: (String) -> Unit
) {
    var text by remember(post.postId) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Comments") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LazyColumn(modifier = Modifier.height(220.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(comments, key = { it.commentId }) { comment ->
                        Column {
                            Text(comment.authorUsername, fontWeight = FontWeight.Bold)
                            Text(comment.content)
                        }
                    }
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Write a comment") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onSend(text)
                text = ""
            }) { Text("Send") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun RepostDialog(post: Post, onDismiss: () -> Unit, onRepost: (String) -> Unit) {
    var text by remember(post.postId) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Repost") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Add your content") },
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Original: ${post.content}", maxLines = 4, overflow = TextOverflow.Ellipsis)
            }
        },
        confirmButton = {
            Button(onClick = { onRepost(text) }) { Text("Repost") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun UserRow(user: User, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(user.avatarUrl, 44)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(user.username, fontWeight = FontWeight.Bold)
                Text(user.email, color = Color.Gray)
            }
        }
    }
}

@Composable
private fun Avatar(url: String, size: Int) {
    if (url.isBlank()) {
        Box(
            modifier = Modifier
                .size(size.dp)
                .clip(CircleShape)
                .background(Color(0xFFE0E0E0)),
            contentAlignment = Alignment.Center
        ) {
            Text("U", fontWeight = FontWeight.Bold)
        }
    } else {
        InlineOrRemoteImage(
            source = url,
            modifier = Modifier.size(size.dp).clip(CircleShape),
            contentScale = ContentScale.Crop
        )
    }
}

@Composable
private fun ImageStrip(urls: List<String>) {
    if (urls.isEmpty()) return
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(urls) { url ->
            InlineOrRemoteImage(
                source = url,
                modifier = Modifier
                    .size(160.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFFEDEDED)),
                contentScale = ContentScale.Crop
            )
        }
    }
}

@Composable
private fun InlineOrRemoteImage(
    source: String,
    modifier: Modifier,
    contentScale: ContentScale
) {
    val imageBitmap = remember(source) {
        source.takeIf { it.startsWith("data:image") }
            ?.substringAfter("base64,", missingDelimiterValue = "")
            ?.takeIf { it.isNotBlank() }
            ?.let { encoded ->
                runCatching {
                    val bytes = Base64.decode(encoded, Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                }.getOrNull()
            }
    }

    if (imageBitmap != null) {
        Image(
            bitmap = imageBitmap,
            contentDescription = null,
            modifier = modifier,
            contentScale = contentScale
        )
    } else {
        AsyncImage(
            model = source,
            contentDescription = null,
            modifier = modifier,
            contentScale = contentScale
        )
    }
}

@Composable
private fun StateText(state: UiState<*>) {
    when (state) {
        is UiState.Error -> Text(state.message.toFriendlyError(), color = MaterialTheme.colorScheme.error)
        is UiState.Loading -> Text("Loading...", color = Color.Gray)
        else -> Unit
    }
}

private fun String.toFriendlyError(): String {
    return when {
        contains("FAILED_PRECONDITION") && contains("requires an index") ->
            "Firestore needs an index for this query. The app was updated to avoid that index; reopen this screen."
        contains("PERMISSION_DENIED") ->
            "Firestore permission denied. Check Firestore Rules."
        else -> lineSequence().firstOrNull().orEmpty().take(180)
    }
}
