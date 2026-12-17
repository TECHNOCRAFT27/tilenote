package dev.tilenote.app.ui.workspace

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.tilenote.app.ui.UiState
import dev.tilenote.app.ui.WorkspaceViewModel
import dev.tilenote.app.ui.assistant.AssistantSettings
import dev.tilenote.app.ui.assistant.ExternalAssistant
import dev.tilenote.app.ui.assistant.LocalAssistant
import dev.tilenote.app.ui.theme.AppIcon
import dev.tilenote.app.ui.theme.AppIcons
import dev.tilenote.app.ui.theme.Ink
import dev.tilenote.core.document.calc.SmartCalc
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Which built-in tool the slide-over is showing. */
enum class ToolSheet { CALCULATOR, ASSISTANT }

private val SheetWidth = 320.dp

/**
 * A 320 dp card that slides over the right edge of the workspace. It replaces the old
 * modal dialogs so the page stays visible, and it is the only place the calculator and the
 * optional assistant live.
 */
@Composable
fun ToolSlideOver(
    visible: Boolean,
    sheet: ToolSheet,
    state: UiState,
    vm: WorkspaceViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize()) {
        AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.32f))
                    .clickable(role = Role.Button, onClick = onClose)
                    .semantics { contentDescription = "Close the tool panel" },
            )
        }
        AnimatedVisibility(
            visible = visible,
            modifier = Modifier.align(Alignment.CenterEnd),
            enter = slideInHorizontally(initialOffsetX = { it }),
            exit = slideOutHorizontally(targetOffsetX = { it }),
        ) {
            Column(
                Modifier
                    .width(SheetWidth)
                    .fillMaxHeight()
                    .background(Ink.Dock)
                    .border(1.dp, Ink.BorderStrong)
                    .padding(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(
                        icon = if (sheet == ToolSheet.CALCULATOR) {
                            AppIcons.Calculator
                        } else {
                            AppIcons.Assistant
                        },
                        description = null,
                        tint = Ink.Violet,
                        size = 20.dp,
                    )
                    Spacer(Modifier.width(9.dp))
                    Text(
                        text = if (sheet == ToolSheet.CALCULATOR) "Calculator" else "Assistant",
                        style = MaterialTheme.typography.titleLarge,
                        color = Ink.Text,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .size(32.dp)
                            .semantics { contentDescription = "Close" },
                    ) {
                        AppIcon(AppIcons.Close, null, Ink.Muted, size = 18.dp)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (sheet == ToolSheet.CALCULATOR) {
                        "Evaluated on this device. Drop the answer onto the open page."
                    } else {
                        "Runs on device by default; an external model is opt-in in Settings."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Ink.Muted,
                )
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = Ink.Hairline)
                Spacer(Modifier.height(14.dp))
                when (sheet) {
                    ToolSheet.CALCULATOR -> CalculatorPanel(vm = vm, onClose = onClose)
                    ToolSheet.ASSISTANT -> AssistantPanel(state = state, vm = vm, onClose = onClose)
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.CalculatorPanel(vm: WorkspaceViewModel, onClose: () -> Unit) {
    var expression by remember { mutableStateOf("") }
    val result = remember(expression) { SmartCalc.evaluate(expression) }
    val answer = (result as? SmartCalc.Result.Ok)?.let { SmartCalc.format(it.value) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = expression,
            onValueChange = { expression = it.take(120) },
            singleLine = true,
            label = { Text("Expression") },
            placeholder = { Text("12*(3+4)") },
            textStyle = MaterialTheme.typography.bodyLarge,
            colors = sheetFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = when (result) {
                is SmartCalc.Result.Ok -> "= ${SmartCalc.format(result.value)}"
                is SmartCalc.Result.Error -> if (expression.isBlank()) "" else result.message
            },
            style = MaterialTheme.typography.headlineSmall,
            color = if (result is SmartCalc.Result.Error) Ink.Danger else Ink.Text,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            QuickExpression("12*(3+4)") { expression = "12*(3+4)" }
            QuickExpression("240*15%") { expression = "240*15%" }
            QuickExpression("sqrt(2)") { expression = "sqrt(2)" }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Supports + − × ÷, powers, brackets, percent, pi and functions such as " +
                "sqrt, sin and log.",
            style = MaterialTheme.typography.bodySmall,
            color = Ink.Faint,
        )
        Spacer(Modifier.weight(1f))
        TextButton(
            onClick = {
                vm.addTextNote(expression.trim(), answer ?: return@TextButton)
                onClose()
            },
            enabled = answer != null,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "Insert on page",
                color = if (answer != null) Ink.Violet else Ink.Faint,
            )
        }
    }
}

@Composable
private fun QuickExpression(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(Ink.Raised)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Ink.Muted)
    }
}

@Composable
private fun ColumnScope.AssistantPanel(state: UiState, vm: WorkspaceViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    val settings = remember { AssistantSettings(context) }
    val configured = settings.isConfigured
    val host = settings.host
    val scope = rememberCoroutineScope()

    var question by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf<String?>(null) }
    var canInsert by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun useLocal() {
        val reply = LocalAssistant.reply(question, state)
        answer = reply.text
        canInsert = reply.insertable && state.page != null
        error = null
        busy = false
    }

    fun useExternal() {
        if (!configured) {
            useLocal()
            return
        }
        busy = true
        error = null
        answer = null
        canInsert = false
        val prompt = question.ifBlank { "Summarise this page." }
        val contextText = LocalAssistant.pageContext(state)
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                ExternalAssistant.ask(settings, prompt, contextText)
            }
            busy = false
            result.onSuccess {
                answer = it
                canInsert = state.page != null
                error = null
            }.onFailure {
                error = it.message ?: "The request failed."
            }
        }
    }

    Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(Ink.Raised)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(AppIcons.Assistant, null, Ink.Violet, size = 16.dp)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = if (configured) "External model · $host" else "On-device only",
                    style = MaterialTheme.typography.labelMedium,
                    color = Ink.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (configured) {
                        "Only this question and page details are sent, over HTTPS."
                    } else {
                        "Counts, outline, date and sums work offline."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Ink.Muted,
                )
            }
        }
        OutlinedTextField(
            value = question,
            onValueChange = { question = it.take(500) },
            label = { Text("Ask about this page") },
            placeholder = { Text("summary · outline · date · calc 8*7") },
            textStyle = MaterialTheme.typography.bodyMedium,
            colors = sheetFieldColors(),
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
            maxLines = 4,
        )
        if (busy) {
            Text(
                text = "Asking the configured endpoint…",
                style = MaterialTheme.typography.labelMedium,
                color = Ink.Muted,
            )
        }
        if (error != null) {
            Text(
                text = error!!,
                style = MaterialTheme.typography.labelMedium,
                color = Ink.Danger,
            )
        }
        if (answer != null) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(Ink.Panel)
                    .border(1.dp, Ink.Hairline, RoundedCornerShape(9.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = answer!!,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Ink.Text,
                )
                TextButton(
                    onClick = {
                        vm.addAssistantNote(answer!!)
                        onClose()
                    },
                    enabled = canInsert,
                ) {
                    Text(
                        text = if (canInsert) "Insert on page" else "Read-only answer",
                        color = if (canInsert) Ink.Violet else Ink.Faint,
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TextButton(onClick = { useLocal() }, enabled = !busy) {
                Text("On device", color = Ink.Muted)
            }
            TextButton(onClick = { useExternal() }, enabled = !busy) {
                Text(if (configured) "Ask model" else "Ask", color = Ink.Violet)
            }
        }
    }
}

@Composable
private fun sheetFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Ink.Text,
    unfocusedTextColor = Ink.Text,
    cursorColor = Ink.Violet,
    focusedBorderColor = Ink.Violet,
    unfocusedBorderColor = Ink.Hairline,
)
