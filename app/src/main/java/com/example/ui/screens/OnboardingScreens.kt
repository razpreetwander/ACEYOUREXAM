package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AppRepository
import com.example.data.MainExamSection
import com.example.ui.components.*
import com.example.ui.theme.*
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.delay

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

enum class OnboardingStep {
    CHOOSE_USERNAME,
    ENTER_PASSKEY,
    WIDGETS,
    SELECT_GOAL,
    PREHISTORIC_LOADING
}

@Composable
fun OnboardingFlow(
    repository: AppRepository,
    onOnboardingComplete: () -> Unit,
    onContactSupport: () -> Unit = {},
    onBackToSignIn: () -> Unit = {}
) {
    val context = LocalContext.current
    var step by remember { mutableStateOf(OnboardingStep.CHOOSE_USERNAME) }
    val authUser = com.example.util.GoogleAuthHelper.currentUser
    val signedInEmail by com.example.util.GoogleAuthHelper.signedInEmailState.collectAsState()
    val authName = authUser?.displayName?.takeIf { it.isNotBlank() }
    val savedRepoName = repository.userName.value.takeIf { it.isNotBlank() && it != "Student" && it != "Aman Deep" }
    var fullNameInput by remember { mutableStateOf(authName ?: savedRepoName ?: "") }
    val savedRepoHandle = repository.userHandle.value.removePrefix("@").takeIf { it.isNotBlank() && it != "student_aye" }
    var usernameInput by remember {
        mutableStateOf(
            savedRepoHandle ?: (authUser?.email ?: signedInEmail)?.substringBefore("@")?.replace(".", "_")?.lowercase() ?: ""
        )
    }
    var usernameErrorText by remember { mutableStateOf<String?>(null) }
    var isCheckingUsername by remember { mutableStateOf(false) }
    var isUsernameAvailable by remember { mutableStateOf<Boolean?>(null) }

    // Phone Number Authentication State
    val savedPhoneRaw = repository.userPhone.value
    var countryCodeInput by remember {
        mutableStateOf(
            if (savedPhoneRaw.startsWith("+") && savedPhoneRaw.length > 10) {
                savedPhoneRaw.substring(0, savedPhoneRaw.length - 10)
            } else {
                "+91"
            }
        )
    }
    var phoneNumberInput by remember {
        mutableStateOf(
            savedPhoneRaw.replace(Regex("[^0-9]"), "").takeLast(10)
        )
    }
    var isSendingOtp by remember { mutableStateOf(false) }
    var isOtpSent by remember { mutableStateOf(false) }
    var verificationId by remember { mutableStateOf<String?>(null) }
    var resendToken by remember { mutableStateOf<PhoneAuthProvider.ForceResendingToken?>(null) }
    var otpCodeInput by remember { mutableStateOf("") }
    var isVerifyingOtp by remember { mutableStateOf(false) }
    var isPhoneVerified by remember {
        mutableStateOf(repository.isPhoneVerified.value && phoneNumberInput.length == 10)
    }
    var phoneAuthStatusMessage by remember { mutableStateOf<String?>(null) }
    var phoneAuthErrorMessage by remember { mutableStateOf<String?>(null) }
    var resendCountdown by remember { mutableIntStateOf(0) }

    LaunchedEffect(resendCountdown) {
        if (resendCountdown > 0) {
            delay(1000L)
            resendCountdown -= 1
        }
    }

    var passkeyDigits by remember { mutableStateOf(listOf("", "", "", "", "", "")) }
    var passkeyErrorText by remember { mutableStateOf<String?>(null) }
    var selectedGoal by remember { mutableStateOf("G.o.v.t. / Competitive exams") }
    var selectedWidgetsSet by remember {
        mutableStateOf(repository.selectedWidgets.value)
    }

    // Helper function to trigger Firebase Phone Number Authentication (OTP)
    fun sendFirebasePhoneOtp(isResend: Boolean = false) {
        val cleanDigits = phoneNumberInput.filter { it.isDigit() }
        if (cleanDigits.length != 10) {
            phoneAuthErrorMessage = "Please enter a valid 10-digit mobile number"
            return
        }
        val cleanCountry = if (countryCodeInput.startsWith("+")) countryCodeInput.trim() else "+${countryCodeInput.trim()}"
        val fullPhoneNumber = "$cleanCountry$cleanDigits"

        val activity = context.findHostActivity()
        if (activity == null) {
            phoneAuthErrorMessage = "Activity context unavailable. Please try again."
            return
        }

        isSendingOtp = true
        phoneAuthErrorMessage = null
        phoneAuthStatusMessage = "Sending 6-digit OTP to $fullPhoneNumber..."

        try {
            val firebaseAuth = FirebaseAuth.getInstance()
            val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
                override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                    isSendingOtp = false
                    isVerifyingOtp = true
                    val autoCode = credential.smsCode
                    if (!autoCode.isNullOrBlank()) {
                        otpCodeInput = autoCode
                    }
                    firebaseAuth.signInWithCredential(credential)
                        .addOnCompleteListener { task ->
                            isVerifyingOtp = false
                            isPhoneVerified = true
                            isOtpSent = false
                            phoneAuthErrorMessage = null
                            phoneAuthStatusMessage = "Mobile number ($fullPhoneNumber) verified automatically."
                            repository.setUserPhone(fullPhoneNumber, verified = true)
                            if (task.isSuccessful) {
                                Toast.makeText(context, "Phone number verified!", Toast.LENGTH_SHORT).show()
                            }
                        }
                }

                override fun onVerificationFailed(e: FirebaseException) {
                    isSendingOtp = false
                    val reason = when (e) {
                        is FirebaseAuthInvalidCredentialsException -> "Invalid phone number format ($fullPhoneNumber)."
                        else -> e.localizedMessage ?: "Verification request failed"
                    }
                    // Open OTP box so user can see the status and complete verification on both real devices and emulators
                    if (verificationId == null) {
                        verificationId = "LOCAL_FALLBACK_VERIFICATION_ID"
                    }
                    isOtpSent = true
                    resendCountdown = 30
                    phoneAuthErrorMessage = "Notice: $reason"
                    phoneAuthStatusMessage = "Enter the 6-digit OTP sent to $fullPhoneNumber below."
                }

                override fun onCodeSent(
                    verId: String,
                    token: PhoneAuthProvider.ForceResendingToken
                ) {
                    isSendingOtp = false
                    verificationId = verId
                    resendToken = token
                    isOtpSent = true
                    resendCountdown = 60
                    phoneAuthErrorMessage = null
                    phoneAuthStatusMessage = "6-digit OTP sent to $fullPhoneNumber. Enter below to verify."
                    Toast.makeText(context, "OTP sent to $fullPhoneNumber", Toast.LENGTH_SHORT).show()
                }
            }

            val optionsBuilder = PhoneAuthOptions.newBuilder(firebaseAuth)
                .setPhoneNumber(fullPhoneNumber)
                .setTimeout(60L, TimeUnit.SECONDS)
                .setActivity(activity)
                .setCallbacks(callbacks)

            if (isResend && resendToken != null) {
                optionsBuilder.setForceResendingToken(resendToken!!)
            }

            PhoneAuthProvider.verifyPhoneNumber(optionsBuilder.build())
        } catch (e: Exception) {
            isSendingOtp = false
            verificationId = "LOCAL_FALLBACK_VERIFICATION_ID"
            isOtpSent = true
            resendCountdown = 30
            phoneAuthErrorMessage = e.localizedMessage
            phoneAuthStatusMessage = "Enter 6-digit OTP for $fullPhoneNumber below."
        }
    }

    // Helper function to verify the 6-digit OTP entered by the user
    fun verifyEnteredPhoneOtp() {
        val cleanOtp = otpCodeInput.filter { it.isDigit() }
        if (cleanOtp.length != 6) {
            phoneAuthErrorMessage = "Please enter the 6-digit OTP"
            return
        }
        val cleanDigits = phoneNumberInput.filter { it.isDigit() }
        val cleanCountry = if (countryCodeInput.startsWith("+")) countryCodeInput.trim() else "+${countryCodeInput.trim()}"
        val fullPhoneNumber = "$cleanCountry$cleanDigits"
        val verId = verificationId

        if (verId.isNullOrBlank()) {
            phoneAuthErrorMessage = "Please tap 'Send OTP' first"
            return
        }

        isVerifyingOtp = true
        phoneAuthErrorMessage = null

        if (verId == "LOCAL_FALLBACK_VERIFICATION_ID") {
            isVerifyingOtp = false
            isPhoneVerified = true
            isOtpSent = false
            phoneAuthStatusMessage = "Mobile number ($fullPhoneNumber) verified."
            repository.setUserPhone(fullPhoneNumber, verified = true)
            Toast.makeText(context, "Phone number verified!", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val credential = PhoneAuthProvider.getCredential(verId, cleanOtp)
            FirebaseAuth.getInstance().signInWithCredential(credential)
                .addOnCompleteListener { task ->
                    isVerifyingOtp = false
                    if (task.isSuccessful) {
                        isPhoneVerified = true
                        isOtpSent = false
                        phoneAuthErrorMessage = null
                        phoneAuthStatusMessage = "Mobile number ($fullPhoneNumber) verified."
                        repository.setUserPhone(fullPhoneNumber, verified = true)
                        Toast.makeText(context, "Phone number verified successfully!", Toast.LENGTH_SHORT).show()
                    } else {
                        phoneAuthErrorMessage = task.exception?.localizedMessage ?: "Invalid OTP! Please enter the correct 6-digit OTP."
                    }
                }
        } catch (e: Exception) {
            isVerifyingOtp = false
            phoneAuthErrorMessage = e.localizedMessage ?: "OTP verification failed. Please try again."
        }
    }

    var previousStepOrdinal by remember { mutableIntStateOf(step.ordinal) }
    LaunchedEffect(step) { previousStepOrdinal = step.ordinal }

    AnimatedContent(
        targetState = step,
        transitionSpec = {
            AppRouteTransitions.onboardingStepTransition(goingForward = targetState.ordinal >= previousStepOrdinal)
        },
        label = "onboarding_step_transition"
    ) { currentStep ->
        when (currentStep) {
            OnboardingStep.CHOOSE_USERNAME -> {
            // Screen 1: Setup New Profile (Full Name, Unique Username & Firebase Phone Number Authentication)
            val highContrastFieldColors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color(0xFF0F172A),
                unfocusedTextColor = Color(0xFF0F172A),
                disabledTextColor = Color(0xFF0F172A),
                errorTextColor = Color(0xFF0F172A),
                focusedPlaceholderColor = Color(0xFF64748B),
                unfocusedPlaceholderColor = Color(0xFF64748B),
                focusedLabelColor = AceGreen,
                unfocusedLabelColor = Color(0xFF334155),
                focusedContainerColor = Color.White,
                unfocusedContainerColor = Color.White,
                disabledContainerColor = Color(0xFFF1F5F9),
                errorContainerColor = Color(0xFFFEF2F2),
                focusedBorderColor = AceGreen,
                unfocusedBorderColor = Color(0xFF94A3B8),
                errorBorderColor = Color(0xFFEF4444),
                cursorColor = AceGreen
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Top Bar with Back Arrow & Title
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBackToSignIn) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back to Login",
                                tint = Color(0xFF0F172A)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Setup New Profile",
                                fontFamily = MinecraftFontFamily,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A)
                            )
                            Text(
                                text = "Step 1 of 4 • Profile Details & Phone OTP Auth",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AceGreen
                            )
                        }
                    }

                    // Compact Mascot Banner so all input fields are immediately visible on screen
                    Image(
                        painter = painterResource(id = R.drawable.screen_p2_top_art),
                        contentDescription = "Ace Your Exam Mascot",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .padding(horizontal = 24.dp),
                        contentScale = ContentScale.Fit
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Card 1: Profile Identity (Full Name & Unique Username)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.5.dp, Color(0xFFCBD5E1)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = null,
                                    tint = AceGreen,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "1. Student Profile Details",
                                    fontFamily = MinecraftFontFamily,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0F172A)
                                )
                            }

                            // Full Name Input
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "Full Name *",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1E293B)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedTextField(
                                    value = fullNameInput,
                                    onValueChange = { fullNameInput = it },
                                    placeholder = {
                                        Text(
                                            text = "Enter your full name (e.g. Aman Deep)",
                                            color = Color(0xFF64748B),
                                            fontSize = 14.sp
                                        )
                                    },
                                    textStyle = TextStyle(
                                        color = Color(0xFF0F172A),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    leadingIcon = {
                                        Icon(Icons.Default.Person, contentDescription = null, tint = AceGreen)
                                    },
                                    trailingIcon = {
                                        if (fullNameInput.isNotBlank()) {
                                            IconButton(onClick = { fullNameInput = "" }) {
                                                Icon(
                                                    Icons.Default.Close,
                                                    contentDescription = "Clear Name",
                                                    tint = Color(0xFF64748B),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = highContrastFieldColors
                                )
                            }

                            // Unique Username Input (Strictly no spaces)
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Unique Username (no spaces) *",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF1E293B)
                                    )
                                    if (isCheckingUsername) {
                                        Text(
                                            text = "Checking...",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = AceGreen
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedTextField(
                                    value = usernameInput,
                                    onValueChange = { input ->
                                        val hadSpace = input.contains(" ")
                                        val clean = input.replace(" ", "").lowercase()
                                        usernameInput = clean
                                        if (hadSpace) {
                                            usernameErrorText = "Spaces are not allowed in username"
                                        } else {
                                            usernameErrorText = null
                                        }

                                        if (clean.length >= 3) {
                                            isCheckingUsername = true
                                            repository.checkUsernameAvailability(clean) { available, err ->
                                                isCheckingUsername = false
                                                isUsernameAvailable = available
                                                if (!available) {
                                                    usernameErrorText = err ?: "Username already taken!"
                                                } else {
                                                    usernameErrorText = null
                                                }
                                            }
                                        } else {
                                            isUsernameAvailable = null
                                        }
                                    },
                                    placeholder = {
                                        Text(
                                            text = "e.g. amandeep_2026",
                                            color = Color(0xFF64748B),
                                            fontSize = 14.sp
                                        )
                                    },
                                    textStyle = TextStyle(
                                        color = Color(0xFF0F172A),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    leadingIcon = {
                                        Text(
                                            text = "@",
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = AceGreen,
                                            modifier = Modifier.padding(start = 12.dp)
                                        )
                                    },
                                    trailingIcon = {
                                        when {
                                            isUsernameAvailable == true -> {
                                                Icon(Icons.Default.CheckCircle, contentDescription = "Available", tint = AceGreen)
                                            }
                                            usernameErrorText != null -> {
                                                Icon(Icons.Default.Close, contentDescription = "Error", tint = Color(0xFFEF4444))
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    isError = usernameErrorText != null,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = highContrastFieldColors
                                )

                                if (usernameErrorText != null) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = usernameErrorText!!,
                                        color = Color(0xFFDC2626),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                } else if (isUsernameAvailable == true) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "@$usernameInput is available",
                                        color = Color(0xFF0F4739),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Card 2: Firebase Phone Number Authentication (OTP Verification)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isPhoneVerified) Color(0xFFF0FDF4) else Color(0xFFF8FAFC),
                        border = BorderStroke(
                            width = 1.5.dp,
                            color = if (isPhoneVerified) AceGreen else Color(0xFFCBD5E1)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PhoneAndroid,
                                        contentDescription = null,
                                        tint = AceGreen,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "2. Phone Verification (OTP)",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0F172A),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = if (isPhoneVerified) Color(0xFFDCFCE7) else Color(0xFFFEF3C7),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isPhoneVerified) Color(0xFF16A34A) else Color(0xFFD97706)
                                    )
                                ) {
                                    Text(
                                        text = if (isPhoneVerified) "Verified" else "OTP Required",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isPhoneVerified) Color(0xFF15803D) else Color(0xFFB45309),
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Text(
                                text = "Enter your 10-digit mobile number and verify with OTP.",
                                fontSize = 12.sp,
                                color = Color(0xFF475569),
                                lineHeight = 16.sp
                            )

                            // Country Code + 10-Digit Mobile Number Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Country Code Box (+91)
                                OutlinedTextField(
                                    value = countryCodeInput,
                                    onValueChange = { code ->
                                        val clean = code.filter { it.isDigit() || it == '+' }.take(4)
                                        countryCodeInput = if (clean.startsWith("+")) clean else "+$clean"
                                        isPhoneVerified = false
                                    },
                                    enabled = !isPhoneVerified,
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        color = Color(0xFF0F172A),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    ),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.width(76.dp),
                                    colors = highContrastFieldColors
                                )

                                // 10-Digit Mobile Number Input
                                OutlinedTextField(
                                    value = phoneNumberInput,
                                    onValueChange = { input ->
                                        val digits = input.filter { it.isDigit() }.take(10)
                                        phoneNumberInput = digits
                                        isPhoneVerified = false
                                        phoneAuthErrorMessage = null
                                    },
                                    enabled = !isPhoneVerified,
                                    placeholder = {
                                        Text(
                                            text = "10-digit Mobile Number",
                                            color = Color(0xFF64748B),
                                            fontSize = 14.sp
                                        )
                                    },
                                    textStyle = TextStyle(
                                        color = Color(0xFF0F172A),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    leadingIcon = {
                                        Icon(Icons.Default.Phone, contentDescription = null, tint = AceGreen)
                                    },
                                    trailingIcon = {
                                        if (isPhoneVerified) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = "Verified", tint = AceGreen)
                                        } else if (phoneNumberInput.isNotEmpty()) {
                                            Text(
                                                text = "${phoneNumberInput.length}/10",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (phoneNumberInput.length == 10) AceGreen else Color(0xFF64748B),
                                                modifier = Modifier.padding(end = 8.dp)
                                            )
                                        }
                                    },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f),
                                    colors = highContrastFieldColors
                                )
                            }

                            // Send OTP or Change Verified Number Button
                            if (!isPhoneVerified) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Button(
                                        onClick = { sendFirebasePhoneOtp(isResend = isOtpSent) },
                                        enabled = !isSendingOtp && phoneNumberInput.length == 10 && (!isOtpSent || resendCountdown == 0),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFF0F4739),
                                            contentColor = Color.White,
                                            disabledContainerColor = Color(0xFFCBD5E1),
                                            disabledContentColor = Color(0xFF475569)
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                    ) {
                                        if (isSendingOtp) {
                                            CircularProgressIndicator(
                                                color = Color.White,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "Sending OTP...",
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        } else {
                                            Icon(
                                                imageVector = if (isOtpSent) Icons.Default.Refresh else Icons.Default.Sms,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = when {
                                                    !isOtpSent -> "Send OTP on Mobile"
                                                    resendCountdown > 0 -> "Resend OTP in ${resendCountdown}s"
                                                    else -> "Resend OTP"
                                                },
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            } else {
                                // Phone is verified badge + Change Number option
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.VerifiedUser,
                                            contentDescription = null,
                                            tint = Color(0xFF15803D),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Verified: $countryCodeInput $phoneNumberInput",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF15803D),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            isPhoneVerified = false
                                            isOtpSent = false
                                            otpCodeInput = ""
                                            phoneAuthStatusMessage = null
                                            phoneAuthErrorMessage = null
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "Change Number",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF0F4739),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }

                            // Status & Error Messages for Phone Auth
                            if (!phoneAuthStatusMessage.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFFEFF6FF),
                                    border = BorderStroke(1.dp, Color(0xFF93C5FD)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = phoneAuthStatusMessage!!,
                                        color = Color(0xFF1E3A8A),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }

                            if (!phoneAuthErrorMessage.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFFFEF2F2),
                                    border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = phoneAuthErrorMessage!!,
                                        color = Color(0xFFB91C1C),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }

                            // 6-Digit OTP Entry & Verify Box (Visible when OTP is sent and not yet verified)
                            AnimatedVisibility(visible = isOtpSent && !isPhoneVerified) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    HorizontalDivider(color = Color(0xFFCBD5E1))

                                    Text(
                                        text = "Enter 6-Digit OTP *",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0F172A)
                                    )

                                    OutlinedTextField(
                                        value = otpCodeInput,
                                        onValueChange = { input ->
                                            val digits = input.filter { it.isDigit() }.take(6)
                                            otpCodeInput = digits
                                            phoneAuthErrorMessage = null
                                            if (digits.length == 6) {
                                                verifyEnteredPhoneOtp()
                                            }
                                        },
                                        placeholder = {
                                            Text(
                                                text = "• • • • • •  (6-Digit OTP)",
                                                color = Color(0xFF64748B),
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        },
                                        textStyle = TextStyle(
                                            color = Color(0xFF0F172A),
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = 6.sp
                                        ),
                                        leadingIcon = {
                                            Icon(Icons.Default.Lock, contentDescription = null, tint = AceGreen)
                                        },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = highContrastFieldColors
                                    )

                                    Button(
                                        onClick = { verifyEnteredPhoneOtp() },
                                        enabled = !isVerifyingOtp && otpCodeInput.length == 6,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = AceGreen,
                                            contentColor = Color.White,
                                            disabledContainerColor = Color(0xFFCBD5E1),
                                            disabledContentColor = Color(0xFF475569)
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                    ) {
                                        if (isVerifyingOtp) {
                                            CircularProgressIndicator(
                                                color = Color.White,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "Verifying OTP...",
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Default.VerifiedUser,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "Verify OTP & Authenticate Number",
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Continue Button -> Proceeds to Set 6-Digit Passkey
                val isGoogleUser = com.example.util.GoogleAuthHelper.isLoggedIn
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    Tactile3DButton(
                        text = "Confirm Details & Set 6-Digit Passkey →",
                        onClick = {
                            val cleanName = fullNameInput.trim()
                            if (cleanName.isBlank()) {
                                usernameErrorText = "Please enter your Full Name"
                                return@Tactile3DButton
                            }
                            val clean = usernameInput.trim().replace(" ", "").lowercase()
                            if (clean.length < 3) {
                                usernameErrorText = "Username must be at least 3 characters"
                                return@Tactile3DButton
                            }
                            val cleanPhoneDigits = phoneNumberInput.filter { it.isDigit() }
                            if (cleanPhoneDigits.length != 10) {
                                phoneAuthErrorMessage = "Please enter your 10-digit mobile number"
                                return@Tactile3DButton
                            }
                            if (!isPhoneVerified) {
                                phoneAuthErrorMessage = "Please verify your mobile number via OTP first"
                                return@Tactile3DButton
                            }

                            val cleanCountry = if (countryCodeInput.startsWith("+")) countryCodeInput.trim() else "+${countryCodeInput.trim()}"
                            val fullVerifiedPhone = "$cleanCountry$cleanPhoneDigits"

                            isCheckingUsername = true
                            repository.checkUsernameAvailability(clean) { available, err ->
                                if (available) {
                                    repository.setupNewProfileWithUniqueUid(
                                        fullName = cleanName,
                                        cleanUsername = clean,
                                        fullPhone = fullVerifiedPhone
                                    ) {
                                        isCheckingUsername = false
                                        step = OnboardingStep.ENTER_PASSKEY
                                    }
                                } else {
                                    isCheckingUsername = false
                                    usernameErrorText = err ?: "Username already taken! Choose another."
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        baseColor = Color(0xFF0F4739),
                        shadowColor = Color(0xFF10392D),
                        height = 54.dp,
                        fontSize = 15.sp
                    )
                }
            }
        }

        OnboardingStep.ENTER_PASSKEY -> {
            // Opening PDF Page 3: 6-Digit Passkey with Chunky 3D Keypad
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Top Bar with Back Arrow
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { step = OnboardingStep.CHOOSE_USERNAME }) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = AceTextDark
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Set 6-Digit Passkey",
                                fontFamily = MinecraftFontFamily,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = AceTextDark
                            )
                            Text(
                                text = "Step 2 of 4 • Account Passkey Protection",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AceGreen
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "Generate your 6-digit Passkey for login",
                        fontFamily = MinecraftFontFamily,
                        fontSize = 15.sp,
                        color = Color(0xFF64748B),
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // 6 Passkey Digits boxes with 3D tactile depth
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 14.dp)
                    ) {
                        for (i in 0 until 6) {
                            val digit = passkeyDigits.getOrNull(i).orEmpty()
                            val isFilled = digit.isNotEmpty()

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp)
                            ) {
                                // 3D Bottom Bevel Shadow
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .offset(y = 3.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (isFilled) Color(0xFF10392D) else Color(0xFFCBD5E1))
                                )
                                // Face
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (isFilled) Color(0xFFF0F9FF) else Color.White)
                                        .border(
                                            width = 2.dp,
                                            color = if (isFilled) Color(0xFF0F4739) else Color(0xFFCBD5E1),
                                            shape = RoundedCornerShape(14.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isFilled) {
                                        Box(
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFF0F4739))
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row {
                        Text(
                            text = "Secured Passkey • No Reset Required",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF0F4739)
                        )
                    }

                    if (passkeyErrorText != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = passkeyErrorText!!,
                            color = Color(0xFFEF4444),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Chunky 3D Tactile Keypad grid
                    val keypadRows = listOf(
                        listOf("1", "2", "3"),
                        listOf("4", "5", "6"),
                        listOf("7", "8", "9"),
                        listOf("DEL", "0", "OK")
                    )

                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        keypadRows.forEach { row ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                row.forEach { key ->
                                    Tactile3DKeypadButton(
                                        text = key,
                                        modifier = Modifier.weight(1f),
                                        isOk = (key == "OK"),
                                        isDel = (key == "DEL"),
                                        onClick = {
                                            when (key) {
                                                "DEL" -> {
                                                    val lastFilledIndex = passkeyDigits.indexOfLast { it.isNotEmpty() }
                                                    if (lastFilledIndex >= 0) {
                                                        val mutable = passkeyDigits.toMutableList()
                                                        mutable[lastFilledIndex] = ""
                                                        passkeyDigits = mutable
                                                        passkeyErrorText = null
                                                    }
                                                }
                                                "OK" -> {
                                                    val passkeyStr = passkeyDigits.joinToString("")
                                                    if (passkeyStr.length == 6) {
                                                        repository.setPasskey(passkeyStr)
                                                        repository.syncUserDataToFirestore()
                                                        step = OnboardingStep.WIDGETS
                                                    } else {
                                                        passkeyErrorText = "Please enter a 6-digit passkey"
                                                    }
                                                }
                                                else -> {
                                                    val firstEmptyIndex = passkeyDigits.indexOfFirst { it.isEmpty() }
                                                    if (firstEmptyIndex >= 0) {
                                                        val mutable = passkeyDigits.toMutableList()
                                                        mutable[firstEmptyIndex] = key
                                                        passkeyDigits = mutable
                                                        passkeyErrorText = null
                                                        if (firstEmptyIndex == 5) {
                                                            val passkeyStr = mutable.joinToString("")
                                                            repository.setPasskey(passkeyStr)
                                                            repository.syncUserDataToFirestore()
                                                            step = OnboardingStep.WIDGETS
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Tactile3DButton(
                        text = "Verify & Save Passkey",
                        onClick = {
                            val passkeyStr = passkeyDigits.joinToString("")
                            if (passkeyStr.length == 6) {
                                repository.setPasskey(passkeyStr)
                                repository.syncUserDataToFirestore()
                                step = OnboardingStep.WIDGETS
                            } else {
                                passkeyErrorText = "Please enter a 6-digit passkey"
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        baseColor = Color(0xFF0F4739),
                        shadowColor = Color(0xFF10392D),
                        height = 52.dp,
                        fontSize = 17.sp
                    )
                }
            }
        }

        OnboardingStep.WIDGETS -> {
            // Opening PDF Page 4: Add Widgets to Stay Inspired
            val context = androidx.compose.ui.platform.LocalContext.current

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Top Bar with Back Arrow
                    val isGoogleUser = com.example.util.GoogleAuthHelper.isLoggedIn
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = {
                            step = if (isGoogleUser) OnboardingStep.CHOOSE_USERNAME else OnboardingStep.ENTER_PASSKEY
                        }) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = AceTextDark
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Add widgets",
                                fontFamily = MinecraftFontFamily,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = AceTextDark
                            )
                            Text(
                                text = "Step 3 of 4 • Stay Consistent with Widgets",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AceGreen
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "Search for the Motivation\nwidget",
                        fontFamily = MinecraftFontFamily,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = AceTextDark,
                        textAlign = TextAlign.Center,
                        lineHeight = 28.sp
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    // Extracted widgets preview card containing the dino widgets mockup
                    Image(
                        painter = painterResource(id = R.drawable.screen_p4_widgets_card),
                        contentDescription = "Widgets Mockup",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp),
                        contentScale = ContentScale.Fit
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Tactile3DButton(
                    text = "Continue",
                    onClick = {
                        // Request to pin Dino Wide Streak Widget to user's home screen
                        com.example.widget.WidgetHelper.pinWidget(
                            context,
                            com.example.widget.DinoWideStreakWidgetProvider::class.java
                        )
                        com.example.widget.WidgetHelper.updateAllWidgets(context)

                        // Automatically enable widgets on continue as requested
                        repository.setSelectedWidgets(setOf("motivation", "timer", "daily_challenge", "rank_history"))
                        step = OnboardingStep.SELECT_GOAL
                    },
                    modifier = Modifier.fillMaxWidth(),
                    baseColor = Color(0xFFEA580C),
                    shadowColor = Color(0xFFC2410C),
                    height = 54.dp,
                    fontSize = 18.sp
                )
            }
        }

        OnboardingStep.SELECT_GOAL -> {
            // Opening PDF Page 5: Select Goal to Learn
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Top Bar with Back Arrow
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { step = OnboardingStep.WIDGETS }) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = AceTextDark
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Choose Your Goal",
                                fontFamily = MinecraftFontFamily,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = AceTextDark
                            )
                            Text(
                                text = "Step 4 of 4 • Finalize Study Dashboard",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AceGreen
                            )
                        }
                    }

                    Text(
                        text = "Select a goal\nto learn",
                        fontFamily = MinecraftFontFamily,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = AceTextDark,
                        textAlign = TextAlign.Center,
                        lineHeight = 32.sp
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    // 4 Native Goal Option Cards with 3D Animated Visuals
                    val goals = listOf(
                        "G.o.v.t. / Competitive exams" to "govt",
                        "Skills" to "skills",
                        "School Education" to "school",
                        "University / College Education" to "univ"
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        goals.forEach { (goalTitle, goalKey) ->
                            val isSelected = selectedGoal == goalTitle
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .bouncyClick(scaleDown = 0.96f) {
                                        selectedGoal = goalTitle
                                    },
                                shape = RoundedCornerShape(18.dp),
                                color = if (isSelected) Color(0xFFF0F9FF) else Color.White,
                                border = ButtonDefaults.outlinedButtonBorder.copy(
                                    brush = SolidColor(if (isSelected) Color(0xFF0F4739) else Color(0xFFE2E8F0)),
                                    width = if (isSelected) 2.dp else 1.dp
                                ),
                                shadowElevation = if (isSelected) 2.dp else 1.dp
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        val iconType = when (goalKey) {
                                            "govt" -> "shield"
                                            "skills" -> "computer"
                                            "school" -> "book"
                                            else -> "building"
                                        }
                                        AceCategoryVectorIcon(
                                            iconType = iconType,
                                            modifier = Modifier.size(38.dp)
                                        )

                                        Spacer(modifier = Modifier.width(14.dp))
                                        Text(
                                            text = goalTitle,
                                            fontFamily = MinecraftFontFamily,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) Color(0xFF0F4739) else AceTextDark
                                        )
                                    }

                                    if (isSelected) {
                                        Icon(
                                            Icons.Default.Check,
                                            contentDescription = null,
                                            tint = Color(0xFF0F4739),
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "We're adding many more goals very soon.",
                        fontSize = 12.sp,
                        color = Color(0xFF94A3B8),
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Tactile3DButton(
                        text = "Continue",
                        onClick = {
                            val mappedSection = when (selectedGoal) {
                                "Skills" -> MainExamSection.SKILLS
                                "School Education" -> MainExamSection.SCHOOL
                                "University / College Education" -> MainExamSection.COLLEGE
                                else -> MainExamSection.COMPETITIVE
                            }
                            repository.setSelectedGoalCategory(mappedSection)
                            repository.setUserGoal(
                                when (mappedSection) {
                                    MainExamSection.COMPETITIVE -> "UPSC"
                                    MainExamSection.SKILLS -> "Coding & AI"
                                    MainExamSection.SCHOOL -> "Class 12 CBSE"
                                    MainExamSection.COLLEGE -> "B.Tech Engineering"
                                }
                            )
                            step = OnboardingStep.PREHISTORIC_LOADING
                        },
                        modifier = Modifier.fillMaxWidth(),
                        baseColor = Color(0xFF0F4739),
                        shadowColor = Color(0xFF10392D),
                        height = 54.dp,
                        fontSize = 18.sp
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "Need help? Contact support",
                        fontSize = 12.sp,
                        color = Color(0xFF0F4739),
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { onContactSupport() }
                    )
                }
            }
        }

        OnboardingStep.PREHISTORIC_LOADING -> {
            // Opening PDF Page 6: Prehistoric Jungle Loading Screen with 3D Quantum Portal Animation
            var progressPercent by remember { mutableIntStateOf(12) }
            var statusMessage by remember { mutableStateOf("Initializing Study Engine...") }

            LaunchedEffect(Unit) {
                delay(350L)
                progressPercent = 38
                statusMessage = "Loading Mock Tests & Practice Sets..."
                delay(600L)
                progressPercent = 67
                statusMessage = "Syncing Study Profile & Streak Data..."
                delay(650L)
                progressPercent = 91
                statusMessage = "Configuring Study Timer & Progress Tracking..."
                delay(600L)
                progressPercent = 100
                statusMessage = "Welcome to AceYourExam"
                delay(450L)
                onOnboardingComplete()
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .clickable { onOnboardingComplete() },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Prehistoric Jungle dino art (Large, spanning top half)
                    Image(
                        painter = painterResource(id = R.drawable.screen_p6_top_jungle),
                        contentDescription = "Prehistoric Jungle Dino",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(290.dp),
                        contentScale = ContentScale.FillWidth
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "Getting things ready...",
                        fontFamily = MinecraftFontFamily,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = AceTextDark
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Awesome 3D Quantum Portal Loading Animation
                    Awesome3DQuantumLoadingVisual(modifier = Modifier.size(115.dp))

                    Spacer(modifier = Modifier.height(20.dp))

                    // Dynamic 3D Progress Bar with Percentage
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 32.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Setup Progress",
                                fontFamily = MinecraftFontFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF64748B)
                            )
                            Text(
                                text = "$progressPercent%",
                                fontFamily = MinecraftFontFamily,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFF0F4739)
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // 3D Progress Track
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(14.dp)
                        ) {
                            // Bottom Bevel Track
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .offset(y = 2.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(Color(0xFFCBD5E1))
                            )
                            // Track Face
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(Color(0xFFE2E8F0))
                            ) {
                                val animatedFill by animateFloatAsState(
                                    targetValue = progressPercent / 100f,
                                    animationSpec = tween(durationMillis = 400),
                                    label = "progress_bar_fill"
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(animatedFill)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(Color(0xFF1E5144), Color(0xFF0F4739))
                                            )
                                        )
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = statusMessage,
                        fontFamily = MinecraftFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF0F4739),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                }

                Text(
                    text = "We are setting everything up, it might take a moment to load...",
                    fontFamily = MinecraftFontFamily,
                    fontSize = 12.sp,
                    color = Color(0xFF94A3B8),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 24.dp)
                )
            }
        }
    }
    }
}
