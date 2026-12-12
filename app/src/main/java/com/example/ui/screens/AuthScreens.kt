package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppMessages
import com.example.ui.SplashUiState
import com.example.ui.components.CosmicBackground
import com.example.ui.components.GlossyPillButton
import com.example.ui.components.GlossyStyle
import com.example.ui.components.InlineErrorBanner
import com.example.ui.components.LudoStarEmblemCanvas
import com.example.ui.components.NeonCard
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyMidnight
import com.example.ui.theme.NavySurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun SplashScreen(
    splashState: SplashUiState,
    onAuthenticated: () -> Unit,
    onUnauthenticated: () -> Unit,
    onRetry: () -> Unit,
    onGoToLogin: () -> Unit
) {
    LaunchedEffect(splashState) {
        when (splashState) {
            is SplashUiState.Authenticated -> onAuthenticated()
            is SplashUiState.Unauthenticated -> onUnauthenticated()
            else -> Unit
        }
    }

    val pulse = rememberInfiniteTransition(label = "splash_pulse")
    val logoScale by pulse.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(tween(950, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "logo_scale"
    )
    val barProgress by pulse.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bar_progress"
    )

    CosmicBackground {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.widthIn(max = 420.dp)
            ) {
                LudoStarEmblemCanvas(
                    modifier = Modifier
                        .size(210.dp)
                        .scale(logoScale)
                )

                Text(
                    text = "Ludo Arena",
                    style = MaterialTheme.typography.displaySmall,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold,
                    color = GoldPrimary
                )
                Text(
                    text = "Play • Win • Compete",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(12.dp))

                when (splashState) {
                    is SplashUiState.Loading, is SplashUiState.Authenticated, is SplashUiState.Unauthenticated -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.84f)
                                .height(16.dp)
                                .clip(RoundedCornerShape(50))
                                .background(NavySurfaceElevated)
                                .border(1.5.dp, GoldPrimary.copy(alpha = 0.7f), RoundedCornerShape(50))
                                .padding(3.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(barProgress)
                                    .clip(RoundedCornerShape(50))
                                    .background(Brush.horizontalGradient(listOf(GoldAmber, GoldPrimary)))
                            )
                        }
                        Text(
                            text = "Loading…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                    is SplashUiState.ServerUnavailable -> {
                        InlineErrorBanner(message = splashState.message)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            GlossyPillButton(
                                text = "Retry",
                                icon = Icons.Filled.Refresh,
                                style = GlossyStyle.GOLD,
                                onClick = onRetry,
                                modifier = Modifier.weight(1f).testTag("splash_retry_button")
                            )
                            OutlinedButton(
                                onClick = onGoToLogin,
                                modifier = Modifier.weight(1f).height(52.dp).testTag("splash_login_button")
                            ) {
                                Text("Login", color = TextPrimary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LoginScreen(
    isLoading: Boolean,
    errorMessage: String?,
    onLogin: (String, String) -> Unit,
    onNavigateToRegister: () -> Unit,
    onNavigateToForgotPassword: () -> Unit,
    onClearError: () -> Unit
) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    val focusManager = LocalFocusManager.current

    val displayedError = localError ?: errorMessage

    fun submit() {
        focusManager.clearFocus()
        when {
            username.trim().isEmpty() -> localError = "Please enter your username."
            password.isEmpty() -> localError = "Please enter your password."
            else -> onLogin(username.trim(), password)
        }
    }

    CosmicBackground {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                LudoStarEmblemCanvas(modifier = Modifier.size(130.dp))
                Text(
                    text = "Welcome to Ludo Arena",
                    style = MaterialTheme.typography.headlineMedium,
                    color = GoldPrimary,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Sign in with your username to join live multiplayer matches",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )

                NeonCard(
                    glowColors = listOf(CyanAccent.copy(alpha = 0.8f), ElectricBlue.copy(alpha = 0.8f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.padding(20.dp)
                    ) {
                        Text("Account Sign In", style = MaterialTheme.typography.titleLarge, color = TextPrimary)

                        if (!displayedError.isNullOrBlank()) {
                            InlineErrorBanner(message = displayedError)
                        }

                        OutlinedTextField(
                            value = username,
                            onValueChange = {
                                username = it.filter { ch -> !ch.isWhitespace() }.take(20)
                                localError = null
                                onClearError()
                            },
                            label = { Text("Username") },
                            placeholder = { Text("Enter your username") },
                            leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null, tint = CyanAccent) },
                            singleLine = true,
                            enabled = !isLoading,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Next),
                            colors = ludoFieldColors(),
                            modifier = Modifier.fillMaxWidth().testTag("login_username_input")
                        )

                        OutlinedTextField(
                            value = password,
                            onValueChange = {
                                password = it
                                localError = null
                                onClearError()
                            },
                            label = { Text("Password") },
                            placeholder = { Text("Enter your password") },
                            leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null, tint = CyanAccent) },
                            trailingIcon = {
                                IconButton(
                                    onClick = { passwordVisible = !passwordVisible },
                                    modifier = Modifier.testTag("login_password_toggle")
                                ) {
                                    Icon(
                                        imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                        tint = TextSecondary
                                    )
                                }
                            },
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            singleLine = true,
                            enabled = !isLoading,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submit() }),
                            colors = ludoFieldColors(),
                            modifier = Modifier.fillMaxWidth().testTag("login_password_input")
                        )

                        Row(
                            horizontalArrangement = Arrangement.End,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            TextButton(
                                onClick = {
                                    onClearError()
                                    onNavigateToForgotPassword()
                                },
                                enabled = !isLoading,
                                modifier = Modifier.testTag("login_forgot_password_button")
                            ) {
                                Text("Forgot Password?", color = CyanAccent, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        GlossyPillButton(
                            text = if (isLoading) "Signing in…" else "Sign In",
                            style = GlossyStyle.GREEN,
                            enabled = !isLoading,
                            isLoading = isLoading,
                            onClick = { submit() },
                            modifier = Modifier.fillMaxWidth().testTag("login_submit_button")
                        )

                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Don't have an account?", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            TextButton(
                                onClick = {
                                    onClearError()
                                    onNavigateToRegister()
                                },
                                enabled = !isLoading,
                                modifier = Modifier.testTag("go_to_register_button")
                            ) {
                                Text("Register", color = GoldPrimary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RegisterScreen(
    isLoading: Boolean,
    errorMessage: String?,
    onRegister: (username: String, email: String, password: String, confirmPassword: String, referralCode: String) -> Unit,
    onNavigateToLogin: () -> Unit,
    onClearError: () -> Unit
) {
    var username by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var referralCode by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var confirmVisible by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    val focusManager = LocalFocusManager.current

    val displayedError = localError ?: errorMessage

    fun submit() {
        focusManager.clearFocus()
        val cleanUsername = username.trim()
        val cleanEmail = email.trim().lowercase()
        when {
            !AppMessages.isValidUsername(cleanUsername) ->
                localError = "Username must be 3–20 characters (letters, numbers, or _)."
            !AppMessages.isValidEmail(cleanEmail) ->
                localError = "Please enter a valid email address."
            !AppMessages.isValidPassword(password) ->
                localError = "Password must be between 6 and 72 characters."
            password != confirmPassword ->
                localError = "Passwords do not match."
            else -> onRegister(cleanUsername, cleanEmail, password, confirmPassword, referralCode.trim().uppercase())
        }
    }

    CosmicBackground {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                Text("Create Account", style = MaterialTheme.typography.headlineMedium, color = GoldPrimary, fontWeight = FontWeight.Bold)
                Text(
                    "Register with your username and Gmail to play live Ludo matches",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )

                NeonCard(
                    glowColors = listOf(GoldPrimary.copy(alpha = 0.8f), ElectricBlue.copy(alpha = 0.8f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(20.dp)
                    ) {
                        if (!displayedError.isNullOrBlank()) {
                            InlineErrorBanner(message = displayedError)
                        }

                        OutlinedTextField(
                            value = username,
                            onValueChange = { input ->
                                username = input.filter { it.isLetterOrDigit() || it == '_' }.take(20)
                                localError = null
                                onClearError()
                            },
                            label = { Text("Username") },
                            placeholder = { Text("3–20 chars (letters, numbers, _)") },
                            leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null, tint = CyanAccent) },
                            singleLine = true,
                            enabled = !isLoading,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Next),
                            colors = ludoFieldColors(),
                            modifier = Modifier.fillMaxWidth().testTag("register_username_input")
                        )

                        OutlinedTextField(
                            value = email,
                            onValueChange = { input ->
                                email = input.filter { !it.isWhitespace() }.take(120)
                                localError = null
                                onClearError()
                            },
                            label = { Text("Email") },
                            placeholder = { Text("example@gmail.com") },
                            leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null, tint = CyanAccent) },
                            singleLine = true,
                            enabled = !isLoading,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                            colors = ludoFieldColors(),
                            modifier = Modifier.fillMaxWidth().testTag("register_email_input")
                        )

                        OutlinedTextField(
                            value = password,
                            onValueChange = {
                                password = it.take(72)
                                localError = null
                                onClearError()
                            },
                            label = { Text("Password") },
                            placeholder = { Text("Minimum 6 characters") },
                            leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null, tint = CyanAccent) },
                            trailingIcon = {
                                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                    Icon(
                                        imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = "Toggle password visibility",
                                        tint = TextSecondary
                                    )
                                }
                            },
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            singleLine = true,
                            enabled = !isLoading,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                            colors = ludoFieldColors(),
                            modifier = Modifier.fillMaxWidth().testTag("register_password_input")
                        )

                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = {
                                confirmPassword = it.take(72)
                                localError = null
                                onClearError()
                            },
                            label = { Text("Confirm Password") },
                            placeholder = { Text("Re-enter password") },
                            leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null, tint = CyanAccent) },
                            trailingIcon = {
                                IconButton(onClick = { confirmVisible = !confirmVisible }) {
                                    Icon(
                                        imageVector = if (confirmVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = "Toggle confirm password visibility",
                                        tint = TextSecondary
                                    )
                                }
                            },
                            visualTransformation = if (confirmVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            singleLine = true,
                            enabled = !isLoading,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                            colors = ludoFieldColors(),
                            modifier = Modifier.fillMaxWidth().testTag("register_confirm_input")
                        )

                        OutlinedTextField(
                            value = referralCode,
                            onValueChange = {
                                referralCode = it.trim().uppercase().take(24)
                                localError = null
                                onClearError()
                            },
                            label = { Text("Referral Code") },
                            placeholder = { Text("Enter referral code") },
                            leadingIcon = { Icon(Icons.Filled.CardGiftcard, contentDescription = null, tint = CyanAccent) },
                            singleLine = true,
                            enabled = !isLoading,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submit() }),
                            colors = ludoFieldColors(),
                            modifier = Modifier.fillMaxWidth().testTag("register_referral_input")
                        )

                        GlossyPillButton(
                            text = if (isLoading) "Creating Account…" else "Create Account",
                            style = GlossyStyle.GREEN,
                            enabled = !isLoading,
                            isLoading = isLoading,
                            onClick = { submit() },
                            modifier = Modifier.fillMaxWidth().testTag("register_submit_button")
                        )

                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Already have an account?", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            TextButton(
                                onClick = {
                                    onClearError()
                                    onNavigateToLogin()
                                },
                                enabled = !isLoading,
                                modifier = Modifier.testTag("go_to_login_button")
                            ) {
                                Text("Sign In", color = GoldPrimary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ForgotPasswordScreen(
    isLoading: Boolean,
    errorMessage: String?,
    onSendCode: (String) -> Unit,
    onAlreadyHaveCode: (String) -> Unit,
    onClearError: () -> Unit,
    onBack: () -> Unit
) {
    var email by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }
    val focusManager = LocalFocusManager.current
    val displayedError = localError ?: errorMessage

    fun submit() {
        focusManager.clearFocus()
        val clean = email.trim().lowercase()
        if (!AppMessages.isValidEmail(clean)) {
            localError = "Please enter a valid Gmail or email address."
        } else {
            onSendCode(clean)
        }
    }

    CosmicBackground {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, enabled = !isLoading) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                    }
                    Text(
                        text = "Forgot Password",
                        style = MaterialTheme.typography.headlineSmall,
                        color = GoldPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = "Enter your registered Gmail address and we will send you a 6-digit password reset code.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )

                NeonCard(
                    glowColors = listOf(CyanAccent.copy(alpha = 0.8f), ElectricBlue.copy(alpha = 0.8f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.padding(20.dp)
                    ) {
                        if (!displayedError.isNullOrBlank()) {
                            InlineErrorBanner(message = displayedError)
                        }

                        OutlinedTextField(
                            value = email,
                            onValueChange = {
                                email = it.filter { ch -> !ch.isWhitespace() }.take(120)
                                localError = null
                                onClearError()
                            },
                            label = { Text("Registered Email") },
                            placeholder = { Text("example@gmail.com") },
                            leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null, tint = CyanAccent) },
                            singleLine = true,
                            enabled = !isLoading,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submit() }),
                            colors = ludoFieldColors(),
                            modifier = Modifier.fillMaxWidth().testTag("forgot_email_input")
                        )

                        GlossyPillButton(
                            text = if (isLoading) "Sending Code…" else "Send Reset Code",
                            style = GlossyStyle.GOLD,
                            enabled = !isLoading,
                            isLoading = isLoading,
                            onClick = { submit() },
                            modifier = Modifier.fillMaxWidth().testTag("forgot_password_submit_button")
                        )

                        TextButton(
                            onClick = {
                                onClearError()
                                onAlreadyHaveCode(email.trim().lowercase())
                            },
                            enabled = !isLoading,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) {
                            Text("I already have a 6-digit code", color = CyanAccent)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ResetPasswordScreen(
    initialEmail: String,
    isLoading: Boolean,
    errorMessage: String?,
    infoMessage: String?,
    onResetPassword: (email: String, code: String, newPassword: String, confirmPassword: String) -> Unit,
    onResendCode: (String) -> Unit,
    onClearError: () -> Unit,
    onBack: () -> Unit
) {
    var email by remember(initialEmail) { mutableStateOf(initialEmail) }
    var code by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passVisible by remember { mutableStateOf(false) }
    var confirmVisible by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    val focusManager = LocalFocusManager.current
    val displayedError = localError ?: errorMessage

    fun submit() {
        focusManager.clearFocus()
        val cleanEmail = email.trim().lowercase()
        val cleanCode = code.trim()
        when {
            !AppMessages.isValidEmail(cleanEmail) ->
                localError = "Please enter your registered email address."
            !Regex("^\\d{6}$").matches(cleanCode) ->
                localError = "Enter the 6-digit code sent to your Gmail."
            !AppMessages.isValidPassword(newPassword) ->
                localError = "New password must be 6–72 characters."
            newPassword != confirmPassword ->
                localError = "Passwords do not match."
            else -> onResetPassword(cleanEmail, cleanCode, newPassword, confirmPassword)
        }
    }

    CosmicBackground {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, enabled = !isLoading) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                    }
                    Text(
                        text = "Reset Password",
                        style = MaterialTheme.typography.headlineSmall,
                        color = GoldPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }

                NeonCard(
                    glowColors = listOf(GoldPrimary.copy(alpha = 0.8f), CyanAccent.copy(alpha = 0.8f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(20.dp)
                    ) {
                        if (!infoMessage.isNullOrBlank()) {
                            Surface(
                                color = EmeraldContainer,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, EmeraldAccent.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(12.dp)
                                ) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = EmeraldAccent)
                                    Text(infoMessage, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                }
                            }
                        }

                        if (!displayedError.isNullOrBlank()) {
                            InlineErrorBanner(message = displayedError)
                        }

                        OutlinedTextField(
                            value = email,
                            onValueChange = {
                                email = it.filter { ch -> !ch.isWhitespace() }.take(120)
                                localError = null
                                onClearError()
                            },
                            label = { Text("Email") },
                            placeholder = { Text("example@gmail.com") },
                            leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null, tint = CyanAccent) },
                            singleLine = true,
                            enabled = !isLoading,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                            colors = ludoFieldColors(),
                            modifier = Modifier.fillMaxWidth().testTag("reset_email_input")
                        )

                        OutlinedTextField(
                            value = code,
                            onValueChange = {
                                code = it.filter { ch -> ch.isDigit() }.take(6)
                                localError = null
                                onClearError()
                            },
                            label = { Text("6-Digit Verification Code") },
                            placeholder = { Text("e.g. 482910") },
                            leadingIcon = { Icon(Icons.Filled.Pin, contentDescription = null, tint = GoldPrimary) },
                            singleLine = true,
                            enabled = !isLoading,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                            colors = ludoFieldColors(),
                            modifier = Modifier.fillMaxWidth().testTag("reset_code_input")
                        )

                        OutlinedTextField(
                            value = newPassword,
                            onValueChange = {
                                newPassword = it.take(72)
                                localError = null
                                onClearError()
                            },
                            label = { Text("New Password") },
                            placeholder = { Text("Minimum 6 characters") },
                            leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null, tint = CyanAccent) },
                            trailingIcon = {
                                IconButton(onClick = { passVisible = !passVisible }) {
                                    Icon(
                                        imageVector = if (passVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = "Toggle password visibility",
                                        tint = TextSecondary
                                    )
                                }
                            },
                            visualTransformation = if (passVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            singleLine = true,
                            enabled = !isLoading,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                            colors = ludoFieldColors(),
                            modifier = Modifier.fillMaxWidth().testTag("reset_new_password_input")
                        )

                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = {
                                confirmPassword = it.take(72)
                                localError = null
                                onClearError()
                            },
                            label = { Text("Confirm New Password") },
                            placeholder = { Text("Re-enter new password") },
                            leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null, tint = CyanAccent) },
                            trailingIcon = {
                                IconButton(onClick = { confirmVisible = !confirmVisible }) {
                                    Icon(
                                        imageVector = if (confirmVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = "Toggle confirm password visibility",
                                        tint = TextSecondary
                                    )
                                }
                            },
                            visualTransformation = if (confirmVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            singleLine = true,
                            enabled = !isLoading,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submit() }),
                            colors = ludoFieldColors(),
                            modifier = Modifier.fillMaxWidth().testTag("reset_confirm_password_input")
                        )

                        GlossyPillButton(
                            text = if (isLoading) "Updating Password…" else "Reset Password",
                            style = GlossyStyle.GREEN,
                            enabled = !isLoading,
                            isLoading = isLoading,
                            onClick = { submit() },
                            modifier = Modifier.fillMaxWidth().testTag("reset_password_submit_button")
                        )

                        TextButton(
                            onClick = {
                                onClearError()
                                val clean = email.trim().lowercase()
                                if (!AppMessages.isValidEmail(clean)) {
                                    localError = "Enter your email first to resend code."
                                } else {
                                    onResendCode(clean)
                                }
                            },
                            enabled = !isLoading,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) {
                            Text("Resend Verification Code", color = CyanAccent)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ludoFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = CyanAccent,
    unfocusedBorderColor = NavyBorder,
    focusedContainerColor = NavyMidnight.copy(alpha = 0.65f),
    unfocusedContainerColor = NavyMidnight.copy(alpha = 0.55f),
    focusedLabelColor = CyanAccent,
    unfocusedLabelColor = TextSecondary,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    cursorColor = GoldPrimary
)
