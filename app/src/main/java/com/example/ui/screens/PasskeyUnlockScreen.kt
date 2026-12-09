package com.example.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AppRepository
import com.example.ui.components.Tactile3DKeypadButton
import com.example.ui.theme.AceGreen
import com.example.ui.theme.AceTextDark
import com.example.ui.theme.MinecraftFontFamily

@Composable
fun PasskeyUnlockScreen(
    repository: AppRepository,
    onUnlockSuccess: () -> Unit,
    onSwitchAccount: () -> Unit
) {
    var passkeyDigits by remember { mutableStateOf(listOf("", "", "", "", "", "")) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val userName by repository.userName.collectAsState()
    val userHandle by repository.userHandle.collectAsState()

    fun handleDigitInput(key: String) {
        when (key) {
            "DEL" -> {
                val lastIdx = passkeyDigits.indexOfLast { it.isNotEmpty() }
                if (lastIdx >= 0) {
                    val mutable = passkeyDigits.toMutableList()
                    mutable[lastIdx] = ""
                    passkeyDigits = mutable
                    errorMessage = null
                }
            }
            "OK" -> {
                val entered = passkeyDigits.joinToString("")
                if (entered.length == 6) {
                    if (repository.verifyPasskey(entered)) {
                        onUnlockSuccess()
                    } else {
                        errorMessage = "Incorrect Passkey! Please try again."
                        passkeyDigits = listOf("", "", "", "", "", "")
                    }
                } else {
                    errorMessage = "Please enter all 6 digits"
                }
            }
            else -> {
                val firstEmpty = passkeyDigits.indexOfFirst { it.isEmpty() }
                if (firstEmpty >= 0) {
                    val mutable = passkeyDigits.toMutableList()
                    mutable[firstEmpty] = key
                    passkeyDigits = mutable
                    errorMessage = null

                    if (firstEmpty == 5) {
                        val entered = mutable.joinToString("")
                        if (repository.verifyPasskey(entered)) {
                            onUnlockSuccess()
                        } else {
                            errorMessage = "Incorrect Passkey! Please try again."
                            passkeyDigits = listOf("", "", "", "", "", "")
                        }
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            Spacer(modifier = Modifier.height(20.dp))

            // Lock Icon with Glow
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFE6F4EA)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = AceGreen,
                    modifier = Modifier.size(36.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Enter Passkey",
                fontFamily = MinecraftFontFamily,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = AceTextDark
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Welcome back, $userName ($userHandle)!\nEnter your 6-digit secure passkey to unlock.",
                fontSize = 14.sp,
                color = Color(0xFF64748B),
                textAlign = TextAlign.Center,
                lineHeight = 20.sp
            )

            Spacer(modifier = Modifier.height(28.dp))

            // 6 Passkey Digits boxes with 3D tactile depth
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 12.dp)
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

            if (errorMessage != null) {
                Text(
                    text = errorMessage!!,
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            } else {
                Spacer(modifier = Modifier.height(20.dp))
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Chunky 3D Tactile Keypad grid
            val keypadRows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
                listOf("DEL", "0", "OK")
            )

            com.example.ui.components.ScreenEnterMotion(
                style = com.example.ui.components.EntranceStyle.SLIDE_END
            ) {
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
                                    onClick = { handleDigitInput(key) }
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        var showResetDialog by remember { mutableStateOf(false) }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "Forgot / Reset Passkey?",
                fontSize = 13.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFFDC2626),
                modifier = Modifier
                    .clickable { showResetDialog = true }
                    .padding(6.dp)
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Switch Account option
            Text(
                text = "Switch Account / Login with Another ID",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0F4739),
                modifier = Modifier
                    .clickable { onSwitchAccount() }
                    .padding(8.dp)
            )
        }

        if (showResetDialog) {
            var newPass by remember { mutableStateOf("") }
            var confirmPass by remember { mutableStateOf("") }
            var resetErr by remember { mutableStateOf<String?>(null) }
            AlertDialog(
                onDismissRequest = { showResetDialog = false },
                containerColor = Color.White,
                title = {
                    Text("Reset 6-Digit Passkey", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color(0xFF0F4739))
                },
                text = {
                    Column {
                        Text(
                            text = "Set a new 6-digit passkey for $userName ($userHandle):",
                            fontSize = 12.5.sp,
                            color = Color(0xFF64748B)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = newPass,
                            onValueChange = {
                                if (it.length <= 6 && it.all { c -> c.isDigit() }) {
                                    newPass = it
                                    resetErr = null
                                }
                            },
                            label = { Text("New 6-Digit Passkey") },
                            singleLine = true
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = confirmPass,
                            onValueChange = {
                                if (it.length <= 6 && it.all { c -> c.isDigit() }) {
                                    confirmPass = it
                                    resetErr = null
                                }
                            },
                            label = { Text("Confirm 6-Digit Passkey") },
                            singleLine = true
                        )
                        if (resetErr != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(resetErr!!, color = Color(0xFFDC2626), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            when {
                                newPass.length != 6 -> resetErr = "Passkey must be 6 digits"
                                newPass != confirmPass -> resetErr = "Passkeys do not match"
                                else -> {
                                    repository.resetPasskey(newPass)
                                    showResetDialog = false
                                    onUnlockSuccess()
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F4739))
                    ) {
                        Text("Reset & Unlock", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showResetDialog = false }) {
                        Text("Cancel", color = Color(0xFF64748B))
                    }
                }
            )
        }
    }
}
