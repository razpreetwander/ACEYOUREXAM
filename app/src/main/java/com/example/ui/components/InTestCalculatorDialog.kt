package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.util.Locale
import kotlin.math.sqrt

/**
 * Lightweight in-test calculator dialog (inspired by Testbook's exam calculator)
 * so students can perform quick arithmetic without leaving the mock test screen.
 */
@Composable
fun InTestCalculatorDialog(onDismiss: () -> Unit) {
    var display by remember { mutableStateOf("0") }
    var storedValue by remember { mutableStateOf<Double?>(null) }
    var pendingOp by remember { mutableStateOf<String?>(null) }
    var resetOnNextDigit by remember { mutableStateOf(false) }

    fun formatNum(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return "Error"
        val longVal = value.toLong()
        return if (value == longVal.toDouble()) {
            longVal.toString()
        } else {
            String.format(Locale.US, "%.6f", value).trimEnd('0').trimEnd('.')
        }
    }

    fun applyOp(a: Double, b: Double, op: String): Double = when (op) {
        "+" -> a + b
        "-" -> a - b
        "×" -> a * b
        "÷" -> if (b == 0.0) Double.NaN else a / b
        else -> b
    }

    fun onDigit(d: String) {
        if (display == "Error" || resetOnNextDigit) {
            display = if (d == ".") "0." else d
            resetOnNextDigit = false
        } else {
            if (d == "." && display.contains(".")) return
            display = if (display == "0" && d != ".") d else display + d
        }
    }

    fun onOperator(op: String) {
        val current = display.toDoubleOrNull() ?: return
        if (storedValue != null && pendingOp != null && !resetOnNextDigit) {
            val res = applyOp(storedValue!!, current, pendingOp!!)
            storedValue = res
            display = formatNum(res)
        } else {
            storedValue = current
        }
        pendingOp = op
        resetOnNextDigit = true
    }

    fun onEquals() {
        val current = display.toDoubleOrNull() ?: return
        val op = pendingOp ?: return
        val base = storedValue ?: return
        val res = applyOp(base, current, op)
        display = formatNum(res)
        storedValue = null
        pendingOp = null
        resetOnNextDigit = true
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
            tonalElevation = 8.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Exam Calculator",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = Color(0xFF0F172A)
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF64748B))
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF1F5F9), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    if (pendingOp != null && storedValue != null) {
                        Text(
                            text = "${formatNum(storedValue!!)} $pendingOp",
                            fontSize = 12.sp,
                            color = Color(0xFF64748B),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = display,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A),
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                val rows = listOf(
                    listOf("C", "√", "%", "÷"),
                    listOf("7", "8", "9", "×"),
                    listOf("4", "5", "6", "-"),
                    listOf("1", "2", "3", "+"),
                    listOf("0", ".", "⌫", "=")
                )

                rows.forEach { row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        row.forEach { label ->
                            val isOp = label in setOf("÷", "×", "-", "+", "=")
                            val isUtil = label in setOf("C", "√", "%", "⌫")
                            val bgColor = when {
                                label == "=" -> Color(0xFF2563EB)
                                isOp -> Color(0xFFE0E7FF)
                                isUtil -> Color(0xFFF1F5F9)
                                else -> Color(0xFFF8FAFC)
                            }
                            val textColor = when {
                                label == "=" -> Color.White
                                isOp -> Color(0xFF1D4ED8)
                                label == "C" -> Color(0xFFDC2626)
                                else -> Color(0xFF0F172A)
                            }

                            Button(
                                onClick = {
                                    when (label) {
                                        "C" -> {
                                            display = "0"
                                            storedValue = null
                                            pendingOp = null
                                            resetOnNextDigit = false
                                        }
                                        "⌫" -> {
                                            if (display == "Error" || resetOnNextDigit) {
                                                display = "0"
                                                resetOnNextDigit = false
                                            } else {
                                                display = if (display.length <= 1) "0" else display.dropLast(1)
                                            }
                                        }
                                        "√" -> {
                                            val v = display.toDoubleOrNull() ?: return@Button
                                            display = if (v < 0) "Error" else formatNum(sqrt(v))
                                            resetOnNextDigit = true
                                        }
                                        "%" -> {
                                            val v = display.toDoubleOrNull() ?: return@Button
                                            display = formatNum(v / 100.0)
                                            resetOnNextDigit = true
                                        }
                                        "+", "-", "×", "÷" -> onOperator(label)
                                        "=" -> onEquals()
                                        else -> onDigit(label)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = bgColor, contentColor = textColor),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                if (label == "⌫") {
                                    Icon(Icons.Default.Backspace, contentDescription = "Backspace", modifier = Modifier.size(18.dp))
                                } else {
                                    Text(text = label, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
