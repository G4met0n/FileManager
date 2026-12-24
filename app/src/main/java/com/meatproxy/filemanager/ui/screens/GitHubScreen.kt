package com.meatproxy.filemanager.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meatproxy.filemanager.data.github.GitHubRepo
import com.meatproxy.filemanager.data.github.GitHubRepository
import com.meatproxy.filemanager.data.github.GitHubUser
import com.meatproxy.filemanager.ui.components.EmptyFolderState
import com.meatproxy.filemanager.ui.components.HyperOsTopBar
import com.meatproxy.filemanager.ui.components.LargePageTitle
import com.meatproxy.filemanager.ui.components.ToolbarCircleButton
import com.meatproxy.filemanager.ui.theme.FmColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GitHubScreen(
    onOpenRepo: (owner: String, repo: String, defaultBranch: String) -> Unit,
    onNotify: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var activeTab by remember { mutableStateOf(0) } // 0 = My Repos, 1 = Explore / Public URL
    var token by remember { mutableStateOf(GitHubRepository.getToken(context)) }
    var user by remember { mutableStateOf<GitHubUser?>(null) }
    var myRepos by remember { mutableStateOf<List<GitHubRepo>>(emptyList()) }
    var isLoadingMyRepos by remember { mutableStateOf(false) }

    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<GitHubRepo>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }

    var showTokenSheet by remember { mutableStateOf(false) }
    var showCreateRepoSheet by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }

    fun loadMyRepos(activeToken: String) {
        if (activeToken.isBlank()) {
            user = null
            myRepos = emptyList()
            return
        }
        isLoadingMyRepos = true
        scope.launch {
            GitHubRepository.fetchCurrentUser(activeToken).onSuccess { user = it }
            GitHubRepository.listMyRepos(activeToken).fold(
                onSuccess = { myRepos = it },
                onFailure = { onNotify(it.message ?: "Failed to load repositories") }
            )
            isLoadingMyRepos = false
        }
    }

    LaunchedEffect(token) {
        loadMyRepos(token)
    }

    val collapseFractionProvider: () -> Float = {
        if (listState.firstVisibleItemIndex > 0) 1f
        else (listState.firstVisibleItemScrollOffset / 120f).coerceIn(0f, 1f)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FmColors.Background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            HyperOsTopBar(
                title = "GitHub",
                collapseFraction = collapseFractionProvider,
                showBack = true,
                onBack = onBack,
                actions = { bgAlpha ->
                    if (token.isNotBlank()) {
                        ToolbarCircleButton(
                            icon = Icons.Outlined.Add,
                            contentDescription = "New repository",
                            bgAlpha = bgAlpha,
                            onClick = { showCreateRepoSheet = true }
                        )
                        ToolbarCircleButton(
                            icon = Icons.AutoMirrored.Outlined.Logout,
                            contentDescription = "Sign out",
                            bgAlpha = bgAlpha,
                            onClick = { showSignOutConfirm = true }
                        )
                    }
                }
            )

            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(bottom = 64.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "title") {
                    LargePageTitle(title = "GitHub", collapseFraction = collapseFractionProvider)
                }

                // Segmented tab bar: My Repos | Explore / URL
                item(key = "tabs") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        listOf("My Repos", "Explore / Public URL").forEachIndexed { idx, label ->
                            val selected = activeTab == idx
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (selected) FmColors.AccentBlue else FmColors.SurfaceCard)
                                    .clickable { activeTab = idx }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = if (selected) Color.White else FmColors.TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                if (activeTab == 0) {
                    if (token.isBlank()) {
                        item(key = "signin_card") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(FmColors.SurfaceCard)
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "Sign in to your GitHub account",
                                    color = FmColors.TextPrimary,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Connect a GitHub Personal Access Token (stored encrypted with Android Keystore) to browse private repos, create repos, and commit/upload files directly from the file manager. Public repositories can be browsed in Explore without signing in.",
                                    color = FmColors.TextSecondary,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = { showTokenSheet = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = FmColors.AccentBlueButton)
                                    ) {
                                        Text("Connect GitHub Token", color = Color.White)
                                    }
                                    OutlinedButton(onClick = { activeTab = 1 }) {
                                        Text("Browse Public")
                                    }
                                }
                            }
                        }
                    } else {
                        user?.let { u ->
                            item(key = "user_header") {
                                Text(
                                    text = "Signed in as @${u.login} · ${myRepos.size} repositories",
                                    color = FmColors.TextSectionHeader,
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 6.dp)
                                )
                            }
                        }
                        if (isLoadingMyRepos) {
                            item(key = "loading_my") {
                                Box(modifier = Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator()
                                }
                            }
                        } else if (myRepos.isEmpty()) {
                            item(key = "empty_my") {
                                EmptyFolderState(message = "No repositories found")
                            }
                        } else {
                            items(items = myRepos, key = { it.id }) { repo ->
                                GitHubRepoRow(
                                    repo = repo,
                                    onClick = { onOpenRepo(repo.owner, repo.name, repo.defaultBranch) }
                                )
                            }
                        }
                    }
                } else {
                    // Explore / Public URL tab
                    item(key = "explore_bar") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Search or paste owner/repo URL") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                enabled = searchQuery.isNotBlank() && !isSearching,
                                colors = ButtonDefaults.buttonColors(containerColor = FmColors.AccentBlueButton),
                                onClick = {
                                    val direct = GitHubRepository.parseRepoRef(searchQuery)
                                    isSearching = true
                                    scope.launch {
                                        if (direct != null && !searchQuery.contains(" ")) {
                                            GitHubRepository.getRepo(direct.first, direct.second, token).fold(
                                                onSuccess = { repo ->
                                                    isSearching = false
                                                    onOpenRepo(repo.owner, repo.name, repo.defaultBranch)
                                                },
                                                onFailure = {
                                                    // Fall back to search
                                                    GitHubRepository.searchPublicRepos(searchQuery, token).fold(
                                                        onSuccess = { searchResults = it },
                                                        onFailure = { err -> onNotify(err.message ?: "Search failed") }
                                                    )
                                                    isSearching = false
                                                }
                                            )
                                        } else {
                                            GitHubRepository.searchPublicRepos(searchQuery, token).fold(
                                                onSuccess = { searchResults = it },
                                                onFailure = { err -> onNotify(err.message ?: "Search failed") }
                                            )
                                            isSearching = false
                                        }
                                    }
                                }
                            ) {
                                Icon(Icons.Outlined.Search, contentDescription = "Search", tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    if (isSearching) {
                        item(key = "searching") {
                            Box(modifier = Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                    } else if (searchResults.isEmpty()) {
                        item(key = "explore_hint") {
                            EmptyFolderState(message = "Search any public GitHub repo or paste a github.com/owner/repo link")
                        }
                    } else {
                        items(items = searchResults, key = { it.id }) { repo ->
                            GitHubRepoRow(
                                repo = repo,
                                onClick = { onOpenRepo(repo.owner, repo.name, repo.defaultBranch) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showTokenSheet) {
        var patInput by remember { mutableStateOf("") }
        var verifying by remember { mutableStateOf(false) }
        var errMsg by remember { mutableStateOf<String?>(null) }

        ModalBottomSheet(
            onDismissRequest = { showTokenSheet = false },
            containerColor = FmColors.DialogSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Connect GitHub Account", color = FmColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "Paste a GitHub Personal Access Token (classic `repo` scope or Fine-Grained Contents read/write). Stored encrypted on this device.",
                    color = FmColors.TextSecondary,
                    fontSize = 13.sp
                )
                OutlinedTextField(
                    value = patInput,
                    onValueChange = { patInput = it },
                    label = { Text("GitHub Token (ghp_... / github_pat_...)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                errMsg?.let { Text(it, color = FmColors.DangerRed, fontSize = 12.sp) }
                Button(
                    enabled = patInput.isNotBlank() && !verifying,
                    colors = ButtonDefaults.buttonColors(containerColor = FmColors.AccentBlueButton),
                    onClick = {
                        verifying = true
                        errMsg = null
                        scope.launch {
                            GitHubRepository.fetchCurrentUser(patInput.trim()).fold(
                                onSuccess = { u ->
                                    GitHubRepository.saveToken(context, patInput.trim())
                                    token = patInput.trim()
                                    verifying = false
                                    showTokenSheet = false
                                    onNotify("Signed in as @${u.login}")
                                },
                                onFailure = { e ->
                                    verifying = false
                                    errMsg = e.message ?: "Invalid token"
                                }
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (verifying) CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                    else Text("Verify & Sign In", color = Color.White)
                }
            }
        }
    }

    if (showCreateRepoSheet) {
        var repoName by remember { mutableStateOf("") }
        var repoDesc by remember { mutableStateOf("") }
        var isPrivate by remember { mutableStateOf(false) }
        var creating by remember { mutableStateOf(false) }

        ModalBottomSheet(
            onDismissRequest = { showCreateRepoSheet = false },
            containerColor = FmColors.DialogSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Create new repository", color = FmColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = repoName,
                    onValueChange = { repoName = it },
                    label = { Text("Repository name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = repoDesc,
                    onValueChange = { repoDesc = it },
                    label = { Text("Description (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isPrivate, onCheckedChange = { isPrivate = it })
                    Text("Private repository", color = FmColors.TextPrimary, fontSize = 14.sp)
                }
                Button(
                    enabled = repoName.isNotBlank() && !creating,
                    colors = ButtonDefaults.buttonColors(containerColor = FmColors.AccentBlueButton),
                    onClick = {
                        creating = true
                        scope.launch {
                            GitHubRepository.createRepository(token, repoName, repoDesc, isPrivate).fold(
                                onSuccess = { created ->
                                    creating = false
                                    showCreateRepoSheet = false
                                    loadMyRepos(token)
                                    onNotify("Created ${created.fullName}")
                                    onOpenRepo(created.owner, created.name, created.defaultBranch)
                                },
                                onFailure = {
                                    creating = false
                                    onNotify(it.message ?: "Failed to create repo")
                                }
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (creating) "Creating…" else "Create Repository", color = Color.White)
                }
            }
        }
    }

    if (showSignOutConfirm) {
        com.meatproxy.filemanager.ui.components.ConfirmActionDialog(
            title = "Sign out of GitHub?",
            message = "You will need to enter your token again to access private repositories or commit files.",
            confirmLabel = "Sign out",
            destructive = true,
            onDismiss = { showSignOutConfirm = false },
            onConfirm = {
                showSignOutConfirm = false
                GitHubRepository.clearToken(context)
                token = ""
                onNotify("Signed out of GitHub")
            }
        )
    }
}

@Composable
private fun GitHubRepoRow(
    repo: GitHubRepo,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 5.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(FmColors.SurfaceCard)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (repo.isPrivate) Icons.Outlined.Lock else Icons.Outlined.Public,
            contentDescription = null,
            tint = if (repo.isPrivate) FmColors.AmberActive else FmColors.AccentBlue,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = repo.fullName,
                color = FmColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (repo.description.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = repo.description,
                    color = FmColors.TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (repo.language.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Code, contentDescription = null, tint = FmColors.TextSecondary, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(repo.language, color = FmColors.TextSecondary, fontSize = 11.sp)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.StarBorder, contentDescription = null, tint = FmColors.TextSecondary, modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("${repo.stars}", color = FmColors.TextSecondary, fontSize = 11.sp)
                }
                if (repo.updatedAt.isNotBlank()) {
                    Text(repo.updatedAt, color = FmColors.TextSecondary, fontSize = 11.sp)
                }
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = FmColors.TextSecondary,
            modifier = Modifier.size(20.dp)
        )
    }
}
