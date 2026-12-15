package com.example.ui.screens

import android.app.Activity
import com.example.util.PlayBillingManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import com.example.ui.components.AppRouteTransitions
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppRepository
import com.example.data.DiamondPackage
import com.example.data.PaymentConfig
import com.example.ui.components.CyanDiamondIcon
import com.example.ui.components.Tactile3DButton
import com.example.ui.theme.AceGreen
import com.example.ui.theme.AceGreenDark
import com.example.ui.theme.AceTextDark
import com.example.ui.theme.MinecraftFontFamily
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SetTargetScreen(
    repository: AppRepository,
    onBack: () -> Unit,
    onGoToFocus: () -> Unit,
    initialTab: Int = 0
) {
    androidx.activity.compose.BackHandler { onBack() }
    val context = LocalContext.current

    val userDiamonds by repository.userDiamonds.collectAsState()
    val paymentConfig by repository.paymentConfig.collectAsState()
    val dailyStudyTargetMinutes by repository.dailyStudyTargetMinutes.collectAsState()
    val todayStudyMinutes by repository.todayStudyMinutes.collectAsState()
    val studyRewardDiamondsPerHour by repository.studyRewardDiamondsPerHour.collectAsState()
    val customTargetRewardMap by repository.customTargetRewardMap.collectAsState()

    // 0 = 💎 Buy Diamonds (Instant), 1 = ⏱️ Study Timer (Earn Free Diamonds)
    var activeTab by remember { mutableIntStateOf(initialTab) }
    var lastPurchasedDiamondsBanner by remember { mutableStateOf<Int?>(null) }

    val packages = remember(paymentConfig.diamondPackages) {
        paymentConfig.diamondPackages.ifEmpty { PaymentConfig.defaultDiamondPackages() }
    }
    var selectedPackId by remember(packages) {
        mutableStateOf(packages.getOrNull(1)?.id ?: packages.first().id)
    }
    val selectedPack = packages.firstOrNull { it.id == selectedPackId } ?: packages.first()

    var selectedMins by remember { mutableIntStateOf(dailyStudyTargetMinutes) }
    // false = Minutes (मिनट), true = Hours (घंटे)
    var isHoursUnit by remember { mutableStateOf(false) }
    var isCustomEditing by remember { mutableStateOf(false) }

    fun formatValueForUnit(mins: Int, hoursMode: Boolean): String {
        return if (!hoursMode) {
            mins.toString()
        } else {
            val hrs = mins / 60.0
            if (hrs % 1.0 == 0.0) {
                hrs.toInt().toString()
            } else {
                String.format(java.util.Locale.US, "%.1f", hrs).trimEnd('0').trimEnd('.')
            }
        }
    }

    var customInputText by remember { mutableStateOf(formatValueForUnit(selectedMins, isHoursUnit)) }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    fun applyCustomInput(text: String, hoursMode: Boolean) {
        val cleaned = text.trim()
        val parsed = cleaned.toDoubleOrNull()
        if (parsed != null && parsed > 0.0) {
            val newMins = if (hoursMode) {
                (parsed * 60.0).roundToInt().coerceIn(1, 1440)
            } else {
                parsed.roundToInt().coerceIn(1, 1440)
            }
            selectedMins = newMins
        }
    }

    fun switchUnitMode(toHours: Boolean) {
        if (isHoursUnit == toHours) return
        if (isCustomEditing) {
            val typed = customInputText.trim().toDoubleOrNull()
            if (typed != null && typed > 0.0) {
                if (toHours) {
                    if (typed <= 24.0 && selectedMins == typed.roundToInt()) {
                        selectedMins = (typed * 60.0).roundToInt().coerceIn(1, 1440)
                        customInputText = formatValueForUnit(selectedMins, true)
                    } else {
                        customInputText = formatValueForUnit(selectedMins, true)
                    }
                } else {
                    customInputText = selectedMins.toString()
                }
            } else {
                customInputText = formatValueForUnit(selectedMins, toHours)
            }
        } else {
            customInputText = formatValueForUnit(selectedMins, toHours)
        }
        isHoursUnit = toHours
    }

    LaunchedEffect(isCustomEditing) {
        if (isCustomEditing) {
            try {
                focusRequester.requestFocus()
            } catch (_: Exception) {}
        }
    }

    val options = listOf(30, 45, 60, 90, 120, 180, 240, 300, 360)
    val diamondReward = remember(selectedMins, studyRewardDiamondsPerHour, customTargetRewardMap) {
        repository.calculateDailyTargetDiamondReward(selectedMins)
    }

    val orangePrimary = Color(0xFFF97316)
    val orangeDeep = Color(0xFFEA580C)
    val orangeShadow = Color(0xFFC2410C)
    val orangeBorder = Color(0xFFFFB074)

    val bluePrimary = Color(0xFF0284C7)
    val blueDeep = Color(0xFF0369A1)
    val blueShadow = Color(0xFF075985)

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CyanDiamondIcon(modifier = Modifier.size(22.dp))
                        Text(
                            text = if (activeTab == 0) "Diamond Store" else "Daily Study Target",
                            fontFamily = MinecraftFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 19.sp,
                            color = Color.Black
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("set_target_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.Black
                        )
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = Color.White,
                    navigationIconContentColor = Color.Black,
                    titleContentColor = Color.Black
                )
            )
        },
        containerColor = Color(0xFFF8FAFC)
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // ================= 1. LIVE DIAMOND WALLET HEADER CARD =================
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .offset(y = 4.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color(0xFF10392D))
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = AceGreenDark,
                    border = BorderStroke(1.5.dp, AceGreen.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "WALLET BALANCE",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White.copy(alpha = 0.85f),
                                letterSpacing = 0.8.sp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CyanDiamondIcon(modifier = Modifier.size(26.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "$userDiamonds",
                                    fontSize = 28.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color.White
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Diamonds",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFA7F3D0)
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CyanDiamondIcon(modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "${paymentConfig.baseDiamonds} = ₹${paymentConfig.baseRupees}",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }

            // Purchase Success Banner
            if (lastPurchasedDiamondsBanner != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFDCFCE7),
                    border = BorderStroke(1.5.dp, Color(0xFF22C55E))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = Color(0xFF15803D),
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Added +$lastPurchasedDiamondsBanner Diamonds to your wallet",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF166534)
                        )
                    }
                }
            }

            // ================= 2. TWO CLEAN TABS =================
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 18.dp),
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFFE2E8F0),
                border = BorderStroke(1.dp, Color(0xFFCBD5E1))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Tab 0: Buy Diamonds
                    val isBuySelected = activeTab == 0
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clickable { activeTab = 0 }
                            .testTag("tab_buy_diamonds"),
                        shape = RoundedCornerShape(12.dp),
                        color = if (isBuySelected) Color.White else Color.Transparent,
                        shadowElevation = if (isBuySelected) 3.dp else 0.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            CyanDiamondIcon(modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Buy Diamonds",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isBuySelected) blueDeep else Color(0xFF475569),
                                maxLines = 1
                            )
                        }
                    }

                    // Tab 1: Study Timer
                    val isTimerSelected = activeTab == 1
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clickable { activeTab = 1 }
                            .testTag("tab_study_timer"),
                        shape = RoundedCornerShape(12.dp),
                        color = if (isTimerSelected) Color.White else Color.Transparent,
                        shadowElevation = if (isTimerSelected) 3.dp else 0.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Timer,
                                contentDescription = null,
                                tint = if (isTimerSelected) orangeDeep else Color(0xFF475569),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Study Timer",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isTimerSelected) orangeDeep else Color(0xFF475569),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            AnimatedContent(
                targetState = activeTab,
                transitionSpec = {
                    AppRouteTransitions.tabTransition(initialState, targetState)
                },
                label = "set_target_tab_transition"
            ) { tab ->
                if (tab == 0) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Text(
                                text = "Diamond Packs",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = AceTextDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Unlock paid tests & series",
                                fontSize = 12.sp,
                                color = Color(0xFF64748B),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFE0F2FE),
                            border = BorderStroke(1.dp, Color(0xFF7DD3FC))
                        ) {
                            Text(
                                text = "Google Play",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = blueDeep,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // All Diamond Purchase Plans synced in real-time from payment_config.diamondPackages
                    packages.forEachIndexed { index, pack ->
                        val isSelected = pack.id == selectedPack.id
                        val isPopular = index == 1 || pack.label.contains("Popular", ignoreCase = true)

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 3.dp)
                                .testTag("diamond_plan_${pack.id}")
                                .clickable { selectedPackId = pack.id }
                        ) {
                            // 3D Bottom Bevel
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .offset(y = 4.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(if (isSelected) blueShadow else Color(0xFFCBD5E1))
                            )

                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                color = if (isSelected) Color(0xFFF0F9FF) else Color.White,
                                border = BorderStroke(
                                    width = if (isSelected) 2.dp else 1.2.dp,
                                    color = if (isSelected) bluePrimary else Color(0xFFE2E8F0)
                                )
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
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(46.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(
                                                    Brush.verticalGradient(
                                                        if (isSelected) {
                                                            listOf(Color(0xFFBAE6FD), Color(0xFFE0F2FE))
                                                        } else {
                                                            listOf(Color(0xFFF1F5F9), Color(0xFFE2E8F0))
                                                        }
                                                    )
                                                )
                                                .border(
                                                    1.dp,
                                                    if (isSelected) Color(0xFF38BDF8) else Color(0xFFCBD5E1),
                                                    RoundedCornerShape(14.dp)
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CyanDiamondIcon(modifier = Modifier.size(26.dp))
                                        }

                                        Spacer(modifier = Modifier.width(12.dp))

                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = pack.label,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = if (isSelected) blueDeep else Color(0xFF64748B),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                if (isPopular) {
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = Color(0xFFFEF3C7),
                                                        border = BorderStroke(1.dp, Color(0xFFF59E0B))
                                                    ) {
                                                        Text(
                                                            text = "BEST VALUE",
                                                            fontSize = 9.sp,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            color = Color(0xFFB45309),
                                                            maxLines = 1,
                                                            softWrap = false,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = "${pack.diamonds} Diamonds",
                                                fontSize = 17.sp,
                                                fontWeight = FontWeight.Black,
                                                color = AceTextDark,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }

                                    // Price Badge
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isSelected) AceGreenDark else Color(0xFFF1F5F9),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isSelected) AceGreenDark else Color(0xFFCBD5E1)
                                        )
                                    ) {
                                        Text(
                                            text = "₹${pack.priceInr}",
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Black,
                                            color = if (isSelected) Color.White else AceTextDark,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Prominent 3D Buy Now Button via Google Play (In-App Billing)
                    Tactile3DButton(
                        text = "Buy ${selectedPack.diamonds} Diamonds • ₹${selectedPack.priceInr}",
                        onClick = {
                            val act = context as? Activity
                            if (act != null) {
                                PlayBillingManager.launchDiamondPurchase(act, selectedPack) { success, msg ->
                                    android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_LONG).show()
                                    if (success) {
                                        repository.creditPurchasedDiamonds(
                                            selectedPack.diamonds,
                                            selectedPack.id,
                                            selectedPack.priceInr
                                        )
                                        lastPurchasedDiamondsBanner = selectedPack.diamonds
                                    }
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("buy_diamonds_upi_button"),
                        height = 54.dp,
                        fontSize = 14.sp,
                        baseColor = AceGreenDark,
                        shadowColor = Color(0xFF10392D)
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Quick Switch Card to Tab 2: Study Timer (Earn Free Diamonds)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { activeTab = 1 },
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFFFFF7ED),
                        border = BorderStroke(1.2.dp, Color(0xFFFED7AA))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Timer,
                                    contentDescription = null,
                                    tint = orangeDeep,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "Earn Free Diamonds via Study Timer",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF9A3412)
                                    )
                                    LiveStudyTargetProgressText(
                                        repository = repository,
                                        dailyStudyTargetMinutes = dailyStudyTargetMinutes,
                                        diamondReward = diamondReward
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = orangeDeep
                            ) {
                                Text(
                                    text = "Open Timer",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                // ================= TAB 2: ⏱️ STUDY TIMER (EARN FREE DIAMONDS) =================
                // 3D Elevated Orange Selected-Time Card (Tap to enter custom time, Swipe Up/Down on unit for Hours/Minutes)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                        .testTag("orange_selected_time_card")
                        .clickable {
                            if (!isCustomEditing) {
                                customInputText = formatValueForUnit(selectedMins, isHoursUnit)
                                isCustomEditing = true
                            }
                        }
                ) {
                    // 3D Bottom Bevel Shadow
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .offset(y = 6.dp)
                            .clip(RoundedCornerShape(28.dp))
                            .background(orangeShadow)
                    )

                    // Top Orange Card Face
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(28.dp),
                        color = orangeDeep,
                        border = BorderStroke(2.dp, orangeBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = if (isCustomEditing) "ENTER CUSTOM TARGET" else "SELECTED STUDY TIME",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color.White.copy(alpha = 0.92f),
                                    letterSpacing = 1.5.sp
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Custom Time",
                                    tint = Color.White.copy(alpha = 0.9f),
                                    modifier = Modifier.size(14.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                // Editable or Displayed Time Number
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(
                                            if (isCustomEditing) Color.White.copy(alpha = 0.2f)
                                            else Color.Transparent
                                        )
                                        .border(
                                            width = if (isCustomEditing) 1.5.dp else 0.dp,
                                            color = if (isCustomEditing) Color.White else Color.Transparent,
                                            shape = RoundedCornerShape(16.dp)
                                        )
                                        .clickable {
                                            customInputText = formatValueForUnit(selectedMins, isHoursUnit)
                                            isCustomEditing = true
                                        }
                                        .padding(horizontal = if (isCustomEditing) 14.dp else 4.dp, vertical = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isCustomEditing) {
                                        BasicTextField(
                                            value = customInputText,
                                            onValueChange = { newVal ->
                                                val filtered = newVal.filter { it.isDigit() || it == '.' }.take(5)
                                                customInputText = filtered
                                                applyCustomInput(filtered, isHoursUnit)
                                            },
                                            textStyle = TextStyle(
                                                fontSize = 54.sp,
                                                fontWeight = FontWeight.Black,
                                                color = Color.White,
                                                fontFamily = MinecraftFontFamily,
                                                textAlign = TextAlign.Center
                                            ),
                                            cursorBrush = SolidColor(Color.White),
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(
                                                keyboardType = KeyboardType.Decimal,
                                                imeAction = ImeAction.Done
                                            ),
                                            keyboardActions = KeyboardActions(
                                                onDone = {
                                                    applyCustomInput(customInputText, isHoursUnit)
                                                    isCustomEditing = false
                                                    focusManager.clearFocus()
                                                }
                                            ),
                                            modifier = Modifier
                                                .widthIn(min = 80.dp, max = 170.dp)
                                                .focusRequester(focusRequester)
                                                .testTag("custom_time_input")
                                        )
                                    } else {
                                        Text(
                                            text = formatValueForUnit(selectedMins, isHoursUnit),
                                            fontSize = 60.sp,
                                            fontWeight = FontWeight.Black,
                                            color = Color.White,
                                            fontFamily = MinecraftFontFamily
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                // Swipeable Unit Selector:
                                // Swipe UP -> HOURS (घंटे), Swipe DOWN -> MINUTES (मिनट)
                                var verticalDragAccumulator by remember { mutableFloatStateOf(0f) }
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color.White.copy(alpha = 0.22f),
                                    border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.55f)),
                                    modifier = Modifier
                                        .testTag("unit_selector_box")
                                        .pointerInput(isHoursUnit, isCustomEditing, selectedMins) {
                                            detectVerticalDragGestures(
                                                onDragStart = { verticalDragAccumulator = 0f },
                                                onVerticalDrag = { change, dragAmount ->
                                                    change.consume()
                                                    verticalDragAccumulator += dragAmount
                                                    if (verticalDragAccumulator < -12f) {
                                                        switchUnitMode(true)
                                                        verticalDragAccumulator = 0f
                                                    } else if (verticalDragAccumulator > 12f) {
                                                        switchUnitMode(false)
                                                        verticalDragAccumulator = 0f
                                                    }
                                                }
                                            )
                                        }
                                        .clickable {
                                            switchUnitMode(!isHoursUnit)
                                        }
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.KeyboardArrowUp,
                                            contentDescription = "Toggle Minutes / Hours",
                                            tint = Color.White,
                                            modifier = Modifier
                                                .size(18.dp)
                                                .clickable { switchUnitMode(!isHoursUnit) }
                                        )
                                        Text(
                                            text = if (isHoursUnit) "HOURS" else "MINUTES",
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White
                                        )
                                        Icon(
                                            imageVector = Icons.Default.KeyboardArrowDown,
                                            contentDescription = "Toggle Minutes / Hours",
                                            tint = Color.White,
                                            modifier = Modifier
                                                .size(18.dp)
                                                .clickable { switchUnitMode(!isHoursUnit) }
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = if (isCustomEditing) {
                                    "Swipe unit UP for Hours (▲) or DOWN for Minutes (▼) • Total: $selectedMins min"
                                } else {
                                    "Tap orange box for custom time • Swipe unit ▲ Hours / ▼ Minutes"
                                },
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White.copy(alpha = 0.95f),
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            // Diamond Reward Badge inside Orange Card
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color.White.copy(alpha = 0.22f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CyanDiamondIcon(modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Every $selectedMins Min Round Reward: +$diamondReward Diamonds",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            LiveStudyRoundsText(
                                repository = repository,
                                selectedMins = selectedMins,
                                todayStudyMinutes = todayStudyMinutes,
                                diamondReward = diamondReward
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(26.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Choose your target",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = AceTextDark
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "More hours = More ",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = orangeDeep
                        )
                        CyanDiamondIcon(modifier = Modifier.size(13.dp))
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    maxItemsInEachRow = 3,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    options.forEach { mins ->
                        val isSelected = selectedMins == mins
                        val optionDiamonds = repository.calculateDailyTargetDiamondReward(mins)

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(62.dp)
                                .testTag("target_option_$mins")
                                .clickable {
                                    isCustomEditing = false
                                    focusManager.clearFocus()
                                    selectedMins = mins
                                    customInputText = formatValueForUnit(mins, isHoursUnit)
                                }
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .offset(y = 5.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (isSelected) orangeShadow else Color(0xFFCBD5E1))
                            )

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (isSelected) orangePrimary else Color.White)
                                    .border(
                                        2.dp,
                                        if (isSelected) orangeBorder else Color(0xFFE2E8F0),
                                        RoundedCornerShape(16.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = "$mins min",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isSelected) Color.White else AceTextDark
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            text = "+$optionDiamonds ",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) Color.White.copy(alpha = 0.95f) else orangeDeep
                                        )
                                        CyanDiamondIcon(modifier = Modifier.size(12.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(36.dp))

                // Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                            .clickable {
                                if (isCustomEditing) {
                                    applyCustomInput(customInputText, isHoursUnit)
                                    isCustomEditing = false
                                }
                                repository.setDailyStudyTargetMinutes(selectedMins)
                                onGoToFocus()
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .offset(y = 4.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0xFF0F4739).copy(alpha = 0.2f))
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White)
                                .border(2.dp, Color(0xFF0F4739), RoundedCornerShape(16.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.PlayArrow, null, tint = Color(0xFF0F4739))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Study Now", fontWeight = FontWeight.Bold, color = Color(0xFF0F4739))
                            }
                        }
                    }

                    Tactile3DButton(
                        text = "Save Target",
                        onClick = {
                            if (isCustomEditing) {
                                applyCustomInput(customInputText, isHoursUnit)
                                isCustomEditing = false
                            }
                            repository.setDailyStudyTargetMinutes(selectedMins)
                            onBack()
                        },
                        modifier = Modifier
                            .weight(1.2f)
                            .testTag("save_target_button"),
                        height = 52.dp,
                        baseColor = orangeDeep,
                        shadowColor = orangeShadow
                    )
                }
                }
            }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun LiveStudyTargetProgressText(
    repository: AppRepository,
    dailyStudyTargetMinutes: Int,
    diamondReward: Int
) {
    val todayStudySeconds by repository.todayStudySeconds.collectAsState()
    val liveStudiedFormatted = "${todayStudySeconds / 60}m %02ds".format(todayStudySeconds % 60)
    Text(
        text = "Today: $liveStudiedFormatted / $dailyStudyTargetMinutes min (+$diamondReward Diamonds)",
        fontSize = 11.5.sp,
        color = Color(0xFFC2410C)
    )
}

@Composable
private fun LiveStudyRoundsText(
    repository: AppRepository,
    selectedMins: Int,
    todayStudyMinutes: Int,
    diamondReward: Int
) {
    val todayStudySeconds by repository.todayStudySeconds.collectAsState()
    val liveStudiedFormatted = "${todayStudySeconds / 60}m %02ds".format(todayStudySeconds % 60)
    val safeSel = selectedMins.coerceAtLeast(1)
    val completedRounds = todayStudyMinutes / safeSel
    val nextRoundTarget = (completedRounds + 1) * safeSel
    Text(
        text = if (completedRounds > 0) {
            "$completedRounds Round(s) Done (+${completedRounds * diamondReward} Diamonds) • $liveStudiedFormatted / $nextRoundTarget min"
        } else {
            "Active today: $liveStudiedFormatted / $safeSel min"
        },
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Bold,
        color = Color(0xFFFEF08A),
        textAlign = TextAlign.Center
    )
}
