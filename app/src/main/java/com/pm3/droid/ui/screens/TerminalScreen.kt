package com.pm3.droid.ui.screens

import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.widget.TextView
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.viewinterop.AndroidView
import com.pm3.droid.engine.Pm3Engine
import com.pm3.droid.model.ConnectionState
import com.pm3.droid.model.LogLevel

@Composable
fun TerminalScreen(
    engine: Pm3Engine,
    onShowSnackbar: (String) -> Unit = {}
) {
    val logs by engine.logs.collectAsState()
    val connState by engine.connectionState.collectAsState()
    var inputText by remember { mutableStateOf("") }
    val scrollState = rememberScrollState()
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

    // Build styled SpannableString for native TextView so it supports:
    // 1. Full system ActionMode menu (Copy, Share, Select All, Web Search, Translate, etc.)
    // 2. Smooth magnifier + character-by-character cursor dragging across lines
    val spannableLogs = remember(logs) {
        val sb = android.text.SpannableStringBuilder()
        logs.forEachIndexed { index, line ->
            val start = sb.length
            sb.append(line.text)
            val end = sb.length
            val colorInt = when (line.level) {
                LogLevel.SUCCESS -> android.graphics.Color.parseColor("#56D364")
                LogLevel.ERROR -> android.graphics.Color.parseColor("#FF7B72")
                LogLevel.WARNING -> android.graphics.Color.parseColor("#E3B341")
                LogLevel.INFO -> android.graphics.Color.parseColor("#79C0FF")
                LogLevel.COMMAND -> android.graphics.Color.parseColor("#D2A8FF")
                LogLevel.NORMAL -> android.graphics.Color.parseColor("#D0D7DE")
            }
            sb.setSpan(
                android.text.style.ForegroundColorSpan(colorInt),
                start,
                end,
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            if (line.level == LogLevel.COMMAND) {
                sb.setSpan(
                    android.text.style.StyleSpan(android.graphics.Typeface.BOLD),
                    start,
                    end,
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
            if (index < logs.lastIndex) {
                sb.append("\n")
            }
        }
        sb
    }

    var isSelectingText by remember { mutableStateOf(false) }

    LaunchedEffect(logs.size) {
        if (logs.isNotEmpty() && !isSelectingText) {
            scrollState.animateScrollTo(scrollState.maxValue)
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Iceman 实时终端",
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

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFF0E1318),
            tonalElevation = 2.dp
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(10.dp)
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxWidth(),
                    factory = { ctx ->
                        TextView(ctx).apply {
                            typeface = android.graphics.Typeface.MONOSPACE
                            textSize = 12f
                            setLineSpacing(4f, 1.0f)
                            setTextIsSelectable(true)
                            isFocusable = true
                            isFocusableInTouchMode = true
                            highlightColor = android.graphics.Color.parseColor("#4458A6FF")
                            customSelectionActionModeCallback = object : ActionMode.Callback {
                                override fun onCreateActionMode(mode: ActionMode?, menu: Menu?): Boolean {
                                    isSelectingText = true
                                    return true
                                }

                                override fun onPrepareActionMode(mode: ActionMode?, menu: Menu?): Boolean {
                                    return false
                                }

                                override fun onActionItemClicked(mode: ActionMode?, item: MenuItem?): Boolean {
                                    return false
                                }

                                override fun onDestroyActionMode(mode: ActionMode?) {
                                    isSelectingText = false
                                }
                            }
                        }
                    },
                    update = { tv ->
                        if (!tv.hasSelection()) {
                            tv.text = spannableLogs
                        }
                    }
                )
            }
        }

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
