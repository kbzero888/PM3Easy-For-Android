package com.pm3.droid.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pm3.droid.engine.Pm3Engine
import com.pm3.droid.model.ConnectionState
import com.pm3.droid.model.LogLevel

@Composable
fun TerminalScreen(
    engine: Pm3Engine,
    onShowSnackbar: (String) -> Unit
) {
    val logs by engine.logs.collectAsState()
    val connState by engine.connectionState.collectAsState()
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val clipboardManager = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val quickCmds = listOf(
        "hf search",
        "lf search",
        "hf mf autopwn",
        "hf 14a sniff -c -r",
        "hf list 14a",
        "hw tune",
        "hw version",
        "script list"
    )

    LaunchedEffect(logs.size) {
        if (logs.isNotEmpty()) {
            listState.animateScrollToItem(logs.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(onTap = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                })
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Toolbar row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Iceman 实时终端（长按日志可自由选词复制）",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (connState == ConnectionState.BUSY) {
                    FilledTonalButton(
                        onClick = { engine.sendInterrupt() },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Icon(Icons.Default.StopCircle, contentDescription = "中断", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("中断 Ctrl+C", fontSize = 12.sp)
                    }
                }
                IconButton(
                    onClick = {
                        val allText = logs.joinToString("\n") { it.text }
                        clipboardManager.setText(AnnotatedString(allText))
                        onShowSnackbar("已复制全部终端日志")
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "复制全部", modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = { engine.clearLogs() },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "清空日志", modifier = Modifier.size(18.dp))
                }
            }
        }

        // Terminal output console with SelectionContainer
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFF0E1318),
            tonalElevation = 2.dp
        ) {
            SelectionContainer {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(logs, key = { it.id }) { line ->
                        val textColor = when (line.level) {
                            LogLevel.SUCCESS -> Color(0xFF56D364)
                            LogLevel.ERROR -> Color(0xFFFF7B72)
                            LogLevel.WARNING -> Color(0xFFE3B341)
                            LogLevel.INFO -> Color(0xFF79C0FF)
                            LogLevel.COMMAND -> Color(0xFFD2A8FF)
                            LogLevel.NORMAL -> Color(0xFFD0D7DE)
                        }
                        Text(
                            text = line.text,
                            color = textColor,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = if (line.level == LogLevel.COMMAND) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
        }

        // Quick command chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            quickCmds.forEach { cmd ->
                SuggestionChip(
                    onClick = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        engine.sendCommand(cmd)
                    },
                    label = {
                        Text(
                            text = cmd,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp
                        )
                    }
                )
            }
        }

        // Command input bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                placeholder = { Text("输入 pm3 指令 (如 hf mf dump)...", fontSize = 13.sp) },
                textStyle = LocalTextStyle.current.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp
                ),
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (inputText.isNotBlank()) {
                            engine.sendCommand(inputText)
                            inputText = ""
                        }
                        focusManager.clearFocus()
                        keyboardController?.hide()
                    }
                )
            )
            FilledIconButton(
                onClick = {
                    if (inputText.isNotBlank()) {
                        engine.sendCommand(inputText)
                        inputText = ""
                    }
                    focusManager.clearFocus()
                    keyboardController?.hide()
                },
                modifier = Modifier.size(48.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "发送指令")
            }
        }
    }
}
