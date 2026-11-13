package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AppRepository
import com.example.ui.components.GoogleSignInButton
import com.example.ui.components.Tactile3DButton
import com.example.ui.theme.AceGreen
import com.example.ui.theme.AceTextDark
import com.example.ui.theme.MinecraftFontFamily
import com.example.util.GoogleAuthHelper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignInScreen(
    repository: AppRepository,
    onSignInSuccess: () -> Unit,
    onNavigateToOnboarding: () -> Unit = {}
) {
    val context = LocalContext.current
    val isSigningIn by GoogleAuthHelper.isSigningIn.collectAsState()
    val accessControlState by repository.accessControlState.collectAsState()

    var isUsernameLoginMode by remember { mutableStateOf(false) }
    var usernameInput by remember { mutableStateOf("") }
    var passkeyInput by remember { mutableStateOf("") }
    var isPasskeyVisible by remember { mutableStateOf(false) }
    var loginError by remember { mutableStateOf<String?>(null) }
    var isLoggingInWithPasskey by remember { mutableStateOf(false) }

    var lastBackPressMillis by remember { mutableLongStateOf(0L) }
    BackHandler {
        if (isUsernameLoginMode) {
            isUsernameLoginMode = false
            loginError = null
        } else {
            val now = System.currentTimeMillis()
            if (now - lastBackPressMillis < 2000L) {
                (context as? android.app.Activity)?.finish()
            } else {
                lastBackPressMillis = now
                Toast.makeText(context, "Press back again to exit", Toast.LENGTH_SHORT).show()
            }
        }
    }

    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(accessControlState.isTempBlocked, accessControlState.suspensionUntilMillis) {
        while (accessControlState.isTempBlocked) {
            nowMillis = System.currentTimeMillis()
            if (accessControlState.suspensionUntilMillis in 1L..nowMillis) {
                repository.clearAccessControlBlockNotice()
                break
            }
            kotlinx.coroutines.delay(15_000L)
        }
    }

    val activeBlockMessage = if (accessControlState.isBlockedFromApp(nowMillis)) {
        accessControlState.formatBlockMessage(nowMillis)
    } else {
        null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top Art with intact artwork & AceYourExam logo
        Image(
            painter = painterResource(id = R.drawable.screen_p2_top_art),
            contentDescription = "Ace Your Exam Logo & Mascot",
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .aspectRatio(1080f / 880f),
            contentScale = ContentScale.Fit
        )

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = "Educational Revaluation",
            fontFamily = MinecraftFontFamily,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = AceGreen
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Prominent Red Error Box ONLY when Account is Deleted, Permanently Banned, or Temporarily Blocked by Admin
        if (!activeBlockMessage.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFFFEF2F2),
                border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFFDC2626)),
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Default.Block,
                        contentDescription = "Access Blocked",
                        tint = Color(0xFFDC2626),
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = activeBlockMessage,
                        color = Color(0xFFB91C1C),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 18.sp,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        } else if (!loginError.isNullOrBlank() &&
                   !loginError!!.contains("No credentials available", ignoreCase = true) &&
                   !loginError!!.contains("no credential", ignoreCase = true) &&
                   !loginError!!.contains("cancel", ignoreCase = true) &&
                   !loginError!!.contains("dismiss", ignoreCase = true)) {
            // General login warning notice (e.g. incorrect passkey)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFFFFFBEB),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF59E0B)),
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "Notice",
                        tint = Color(0xFFD97706),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = loginError!!,
                        color = Color(0xFF92400E),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }

        // Toggle between Google and Username+Passkey Login
        Row(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFF1F5F9),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(4.dp)) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (!isUsernameLoginMode) Color.White else Color.Transparent,
                        shadowElevation = if (!isUsernameLoginMode) 2.dp else 0.dp,
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                isUsernameLoginMode = false
                                loginError = null
                            }
                    ) {
                        Text(
                            text = "Google Sign-In",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (!isUsernameLoginMode) AceTextDark else Color(0xFF64748B),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 10.dp)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isUsernameLoginMode) Color.White else Color.Transparent,
                        shadowElevation = if (isUsernameLoginMode) 2.dp else 0.dp,
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                isUsernameLoginMode = true
                                loginError = null
                            }
                    ) {
                        Text(
                            text = "Username & Passkey",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isUsernameLoginMode) AceTextDark else Color(0xFF64748B),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 10.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        if (!isUsernameLoginMode) {
            // Google Sign-In & Guest Mode
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "Welcome back, Aspirant!",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF64748B),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(4.dp))

                GoogleSignInButton(
                    onClick = {
                        loginError = null
                        GoogleAuthHelper.signInWithGoogle(
                            context = context,
                            repository = repository,
                            onSuccess = { onSignInSuccess() },
                            onError = { errMsg ->
                                loginError = errMsg
                            }
                        )
                    },
                    isLoading = isSigningIn,
                    text = "Sign in with Google"
                )

                // Username & Passkey Login Switch Button
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFF8FAFC),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFCBD5E1)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            isUsernameLoginMode = true
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 13.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Key,
                            contentDescription = null,
                            tint = Color(0xFF475569),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Login with Username & Passkey",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF334155)
                        )
                    }
                }
            }
        } else {
            // Username & Passkey Login Form
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Enter your unique Username, Phone Number or UID (1, 2, 3...) and 6-digit Passkey to login.",
                    fontSize = 14.sp,
                    color = Color(0xFF64748B),
                    textAlign = TextAlign.Center
                )

                // Username, Phone or UID field (No spaces allowed)
                OutlinedTextField(
                    value = usernameInput,
                    onValueChange = { input ->
                        val noSpaces = input.replace(" ", "_").lowercase()
                        usernameInput = noSpaces
                        loginError = null
                    },
                    label = { Text("Username, Phone or UID") },
                    placeholder = { Text("Enter Username, 10-digit Phone or UID") },
                    leadingIcon = {
                        Icon(Icons.Default.Person, contentDescription = null, tint = AceGreen)
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color(0xFF0F172A),
                        unfocusedTextColor = Color(0xFF0F172A),
                        focusedPlaceholderColor = Color(0xFF94A3B8),
                        unfocusedPlaceholderColor = Color(0xFF94A3B8),
                        focusedLabelColor = AceGreen,
                        unfocusedLabelColor = Color(0xFF64748B),
                        focusedContainerColor = Color(0xFFF8FAFC),
                        unfocusedContainerColor = Color(0xFFF8FAFC),
                        focusedBorderColor = AceGreen,
                        unfocusedBorderColor = Color(0xFFCBD5E1)
                    )
                )

                // 6-digit Passkey field with Eye visibility toggle button
                OutlinedTextField(
                    value = passkeyInput,
                    onValueChange = {
                        if (it.length <= 6 && it.all { char -> char.isDigit() }) {
                            passkeyInput = it
                            loginError = null
                        }
                    },
                    label = { Text("6-Digit Passkey") },
                    placeholder = { Text("123456") },
                    leadingIcon = {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = AceGreen)
                    },
                    trailingIcon = {
                        IconButton(onClick = { isPasskeyVisible = !isPasskeyVisible }) {
                            Icon(
                                imageVector = if (isPasskeyVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                contentDescription = if (isPasskeyVisible) "Hide Passkey" else "Show Passkey",
                                tint = Color(0xFF64748B)
                            )
                        }
                    },
                    visualTransformation = if (isPasskeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (isPasskeyVisible) KeyboardType.Number else KeyboardType.NumberPassword
                    ),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color(0xFF0F172A),
                        unfocusedTextColor = Color(0xFF0F172A),
                        focusedPlaceholderColor = Color(0xFF94A3B8),
                        unfocusedPlaceholderColor = Color(0xFF94A3B8),
                        focusedLabelColor = AceGreen,
                        unfocusedLabelColor = Color(0xFF64748B),
                        focusedContainerColor = Color(0xFFF8FAFC),
                        unfocusedContainerColor = Color(0xFFF8FAFC),
                        focusedBorderColor = AceGreen,
                        unfocusedBorderColor = Color(0xFFCBD5E1)
                    )
                )

                if (loginError != null) {
                    Text(
                        text = loginError!!,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Tactile3DButton(
                    text = if (isLoggingInWithPasskey) "Verifying..." else "Login with Passkey",
                    onClick = {
                        if (usernameInput.isBlank()) {
                            loginError = "Please enter your username, phone or UID"
                            return@Tactile3DButton
                        }
                        if (passkeyInput.length != 6) {
                            loginError = "Please enter all 6 digits of passkey"
                            return@Tactile3DButton
                        }
                        isLoggingInWithPasskey = true
                        loginError = null
                        repository.loginWithUsernameAndPasskey(usernameInput, passkeyInput) { success, error ->
                            isLoggingInWithPasskey = false
                            if (success) {
                                Toast.makeText(context, "Login successful!", Toast.LENGTH_SHORT).show()
                                onSignInSuccess()
                            } else {
                                loginError = error ?: "Login failed"
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    baseColor = Color(0xFF0F4739),
                    shadowColor = Color(0xFF10392D),
                    height = 52.dp,
                    fontSize = 16.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
}
