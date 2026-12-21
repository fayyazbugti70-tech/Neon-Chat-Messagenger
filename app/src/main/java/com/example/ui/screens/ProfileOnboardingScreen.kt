package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.normalizeUsername
import com.example.data.validateUsername
import com.example.ui.NeonChatViewModel
import com.example.ui.theme.DangerRed
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonIndigo
import com.example.ui.theme.OnlineGreen
import kotlinx.coroutines.delay

@Composable
fun ProfileOnboardingScreen(
    viewModel: NeonChatViewModel,
    uploadProgress: String?,
    onSignOut: () -> Unit,
) {
    val defaultName = viewModel.initialDisplayName.ifBlank {
        viewModel.currentUserEmail.substringBefore("@").replace(".", " ")
    }
    val suggestedHandle = remember(defaultName, viewModel.currentUserEmail) {
        val base = normalizeUsername(viewModel.currentUserEmail.substringBefore("@").ifBlank { defaultName })
        if (base.length >= 3) base else "neon_${viewModel.currentUserId.take(5).lowercase()}"
    }

    var displayName by remember { mutableStateOf(defaultName) }
    var username by remember { mutableStateOf(suggestedHandle) }
    var bio by remember { mutableStateOf("") }
    var pickedAvatarUri by remember { mutableStateOf<Uri?>(null) }

    var usernameError by remember { mutableStateOf<String?>(null) }
    var usernameWarning by remember { mutableStateOf<String?>(null) }
    var usernameAvailable by remember { mutableStateOf<Boolean?>(null) }
    var checkingUsername by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) pickedAvatarUri = uri
    }

    LaunchedEffect(username) {
        val cleaned = normalizeUsername(username)
        if (cleaned != username) {
            username = cleaned
            return@LaunchedEffect
        }
        val localErr = validateUsername(cleaned)
        if (localErr != null) {
            usernameError = localErr
            usernameWarning = null
            usernameAvailable = false
            checkingUsername = false
            return@LaunchedEffect
        }
        usernameError = null
        usernameWarning = null
        checkingUsername = true
        delay(350)
        val result = viewModel.repository.checkUsernameAvailable(cleaned, viewModel.currentUserId)
        checkingUsername = false
        val isFree = result.getOrNull()
        usernameAvailable = isFree
        if (isFree == false) {
            usernameError = "@$cleaned is already taken."
        } else if (isFree == null) {
            usernameWarning = "Could not pre-check — tap Complete Setup to verify live."
        }
    }

    val isSaving = uploadProgress != null
    val canSubmit = displayName.trim().isNotEmpty() &&
        validateUsername(username) == null &&
        usernameError == null &&
        !isSaving

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(Color(0xFFE6F2FF), Color(0xFFFFFFFF), Color(0xFFDCEBFF)))
            )
            .systemBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 480.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Set Up Your Profile",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Choose your unique @username so friends can find you instantly across all phones.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(24.dp))

            // Avatar picker
            Box(
                modifier = Modifier
                    .size(108.dp)
                    .clickable(enabled = !isSaving) {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                    .testTag("onboarding_avatar_picker"),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(100.dp)
                        .clip(CircleShape)
                        .border(2.5.dp, Brush.linearGradient(listOf(NeonCyan, NeonIndigo)), CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    if (pickedAvatarUri != null) {
                        AsyncImage(
                            model = pickedAvatarUri,
                            contentDescription = "Selected profile photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                        )
                    } else {
                        Icon(
                            Icons.Filled.Person,
                            contentDescription = "Profile photo placeholder",
                            tint = NeonCyan,
                            modifier = Modifier.size(46.dp),
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = NeonCyan,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(34.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Filled.CameraAlt,
                            contentDescription = "Pick photo",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            Text(
                text = if (pickedAvatarUri != null) "Tap to change photo" else "Add optional profile photo",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp, bottom = 20.dp),
            )

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it.take(60); saveError = null },
                label = { Text("Display Name") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_name_input"),
            )
            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = username,
                onValueChange = { username = normalizeUsername(it); saveError = null },
                label = { Text("Unique @username") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.AlternateEmail, contentDescription = null) },
                trailingIcon = {
                    when {
                        checkingUsername -> CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                        )
                        usernameAvailable == true && usernameError == null -> Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = "Username available",
                            tint = OnlineGreen,
                        )
                        usernameError != null -> Icon(
                            Icons.Filled.ErrorOutline,
                            contentDescription = "Username unavailable",
                            tint = DangerRed,
                        )
                    }
                },
                supportingText = {
                    when {
                        usernameError != null -> Text(usernameError.orEmpty(), color = DangerRed)
                        usernameAvailable == true -> Text("@$username is available!", color = OnlineGreen)
                        else -> Text("3–20 chars: lowercase letters, numbers, underscore")
                    }
                },
                isError = usernameError != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_username_input"),
            )
            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = bio,
                onValueChange = { bio = it.take(160) },
                label = { Text("Bio (optional)") },
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_bio_input"),
            )
            Spacer(modifier = Modifier.height(22.dp))

            if (!saveError.isNullOrBlank()) {
                Text(
                    text = saveError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = DangerRed,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                )
            }

            Button(
                onClick = {
                    saveError = null
                    viewModel.saveProfile(
                        displayName = displayName,
                        rawUsername = username,
                        bio = bio,
                        avatarUri = pickedAvatarUri,
                        onError = { err -> saveError = err },
                    )
                },
                enabled = canSubmit,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("complete_setup_button"),
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(uploadProgress.orEmpty())
                } else {
                    Text("Complete Setup", fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Text(
                    text = viewModel.currentUserEmail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.width(6.dp))
                TextButton(onClick = onSignOut) {
                    Text("Switch account")
                }
            }
        }
    }
}
