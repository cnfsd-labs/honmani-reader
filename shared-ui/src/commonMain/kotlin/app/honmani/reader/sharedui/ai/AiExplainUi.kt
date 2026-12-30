package app.honmani.reader.sharedui.ai

import app.honmani.reader.sharedui.resources.ai_settings_custom_model_wrong
import app.honmani.reader.sharedui.resources.error_key_storage
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.ai.AiError
import app.honmani.reader.data.ai.AiResult
import app.honmani.reader.data.ai.AiSentenceContext
import app.honmani.reader.data.ai.AiSettings
import app.honmani.reader.data.ai.AiTurn
import app.honmani.reader.data.ai.ExplainBlock
import app.honmani.reader.data.ai.ExplainInline
import app.honmani.reader.data.ai.ExplainMarkdown
import app.honmani.reader.data.ai.GeminiClient
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.ai_error_api_not_enabled
import app.honmani.reader.sharedui.resources.ai_error_disabled
import app.honmani.reader.sharedui.resources.ai_error_empty_or_blocked
import app.honmani.reader.sharedui.resources.ai_error_invalid_response
import app.honmani.reader.sharedui.resources.ai_error_missing_key
import app.honmani.reader.sharedui.resources.ai_error_network
import app.honmani.reader.sharedui.resources.ai_error_rate_limited
import app.honmani.reader.sharedui.resources.ai_error_server
import app.honmani.reader.sharedui.resources.ai_error_unauthorized
import app.honmani.reader.sharedui.resources.ai_explain_button
import app.honmani.reader.sharedui.resources.ai_explain_confusing_hint
import app.honmani.reader.sharedui.resources.ai_explain_disclaimer
import app.honmani.reader.sharedui.resources.ai_explain_followup_hint
import app.honmani.reader.sharedui.resources.ai_explain_loading
import app.honmani.reader.sharedui.resources.ai_explain_report
import app.honmani.reader.sharedui.resources.ai_explain_send
import app.honmani.reader.sharedui.resources.ai_explain_title
import app.honmani.reader.sharedui.resources.ai_report_body
import app.honmani.reader.sharedui.resources.ai_report_subject
import app.honmani.reader.sharedui.resources.ai_settings_custom_model_hint
import app.honmani.reader.sharedui.resources.ai_settings_disclosure_accept
import app.honmani.reader.sharedui.resources.ai_settings_disclosure_body
import app.honmani.reader.sharedui.resources.ai_settings_disclosure_title
import app.honmani.reader.sharedui.resources.ai_settings_key_clear
import app.honmani.reader.sharedui.resources.ai_settings_key_label
import app.honmani.reader.sharedui.resources.ai_settings_key_save
import app.honmani.reader.sharedui.resources.ai_settings_key_saved
import app.honmani.reader.sharedui.resources.ai_settings_model_label
import app.honmani.reader.sharedui.resources.ai_settings_reuse_google_key
import app.honmani.reader.sharedui.resources.ai_settings_reuse_google_key_details
import app.honmani.reader.sharedui.resources.ai_settings_summary
import app.honmani.reader.sharedui.resources.ai_settings_test
import app.honmani.reader.sharedui.resources.ai_settings_test_ok
import app.honmani.reader.sharedui.resources.ai_settings_title
import app.honmani.reader.sharedui.resources.ic_hidden
import app.honmani.reader.sharedui.resources.ic_visible
import app.honmani.reader.sharedui.resources.ocr_pdf_cancel
import app.honmani.reader.ui.theme.MotionSpinner
import app.honmani.reader.ui.theme.ja
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** The address of the privacy policy. */
private const val CONTACT_ADDRESS = "cnfsd.labs@gmail.com"

/** Mail programs cut or refuse very long messages opened by a link. */
private const val AI_REPORT_MAX = 1_200

/** One conversation about a sentence; outlives [AiExplainSection] being scrolled out of a list. */
class AiExplainState(context: AiSentenceContext) {
    internal var activeContext by mutableStateOf(context)
    var turns by mutableStateOf<List<AiTurn>>(emptyList())
    internal var initialQuestion by mutableStateOf("")
    internal var followUpInput by mutableStateOf("")
    var loading by mutableStateOf(false)
    var error by mutableStateOf<AiError?>(null)
}

/**
 * Optional BYOK AI sentence explanation section shown inside the dictionary lookup panel.
 *
 * Renders **only** when [aiSettings.isConfigured] is `true`. Supports an optional initial
 * "What's confusing?" question, multi-turn follow-ups, tappable Japanese inline runs via
 * [ExplainMarkdown], and an optional lazy [resolveContext] supplier invoked only when the user
 * explicitly triggers an explanation.
 */
@Composable
fun AiExplainSection(
    context: AiSentenceContext,
    // Pass both to keep the conversation while the section is out of sight.
    state: AiExplainState = remember(context) { AiExplainState(context) },
    scope: CoroutineScope = rememberCoroutineScope(),
    aiSettings: AiSettings,
    geminiClient: GeminiClient,
    onLookupJapanese: (String) -> Unit,
    modifier: Modifier = Modifier,
    resolveContext: (suspend () -> AiSentenceContext)? = null,
) {
    val actions = LocalPlatformActions.current
    // Observe flows so changes in Settings recompose immediately.
    val enabled by aiSettings.enabled.collectAsState()
    val hasDedicatedKey by aiSettings.hasDedicatedKey.collectAsState()
    val reuseGoogleKey by aiSettings.reuseGoogleCloudKey.collectAsState()
    val configured = remember(enabled, hasDedicatedKey, reuseGoogleKey) { aiSettings.isConfigured }
    if (!configured) return

    fun triggerExplain(question: String?, isFollowUp: Boolean) {
        if (state.loading || state.activeContext.selectedSentence.isBlank()) return
        val cleanQuestion = question?.trim()?.ifEmpty { null }
        state.loading = true
        state.error = null
        scope.launch {
            try {
                val ctx = if (!isFollowUp && resolveContext != null) {
                    try {
                        resolveContext()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        state.activeContext
                    }
                } else {
                    state.activeContext
                }
                state.activeContext = ctx
                val priorHistory = if (isFollowUp) state.turns else emptyList()
                when (val result = geminiClient.explainSentence(ctx, userQuestion = cleanQuestion, history = priorHistory)) {
                    is AiResult.Success -> {
                        val asked = listOfNotNull(cleanQuestion?.let { AiTurn(GeminiClient.ROLE_USER, it) })
                        state.turns = priorHistory + asked + AiTurn(GeminiClient.ROLE_MODEL, result.text)
                        if (isFollowUp) state.followUpInput = "" else state.initialQuestion = ""
                    }
                    is AiResult.Failure -> {
                        state.error = result.error
                    }
                }
            } finally {
                // Also when cancelled: the buttons wait for this.
                state.loading = false
            }
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(Res.string.ai_explain_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )

            if (state.turns.isEmpty()) {
                OutlinedTextField(
                    value = state.initialQuestion,
                    onValueChange = { state.initialQuestion = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text(stringResource(Res.string.ai_explain_confusing_hint)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { triggerExplain(state.initialQuestion, isFollowUp = false) }),
                )
                Button(
                    onClick = { triggerExplain(state.initialQuestion, isFollowUp = false) },
                    enabled = !state.loading && state.activeContext.selectedSentence.isNotBlank(),
                ) {
                    Text(stringResource(Res.string.ai_explain_button))
                }
            } else {
                state.turns.forEachIndexed { index, turn ->
                    if (index > 0) HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    if (turn.role == GeminiClient.ROLE_USER) {
                        Text(
                            text = turn.text,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else {
                        val blocks = remember(turn.text) { ExplainMarkdown.parse(turn.text) }
                        ExplainMarkdownContent(
                            blocks = blocks,
                            onLookupJapanese = onLookupJapanese,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = state.followUpInput,
                        onValueChange = { state.followUpInput = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        placeholder = { Text(stringResource(Res.string.ai_explain_followup_hint)) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (state.followUpInput.isNotBlank()) triggerExplain(state.followUpInput, isFollowUp = true)
                            },
                        ),
                    )
                    Button(
                        onClick = { triggerExplain(state.followUpInput, isFollowUp = true) },
                        enabled = !state.loading && state.followUpInput.isNotBlank(),
                    ) {
                        Text(stringResource(Res.string.ai_explain_send))
                    }
                }
            }

            if (state.loading) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MotionSpinner(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(
                        text = stringResource(Res.string.ai_explain_loading),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            state.error?.let { err ->
                Text(
                    text = aiErrorMessage(err),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Text(
                text = stringResource(Res.string.ai_explain_disclaimer),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Google Play asks for a way to report AI answers to the developer.
            val answer = state.turns.lastOrNull { it.role == GeminiClient.ROLE_MODEL }?.text
            if (answer != null) {
                val subject = stringResource(Res.string.ai_report_subject)
                val body = stringResource(Res.string.ai_report_body, answer.take(AI_REPORT_MAX))
                TextButton(onClick = { actions.composeEmail(CONTACT_ADDRESS, subject, body) }) {
                    Text(stringResource(Res.string.ai_explain_report))
                }
            }
        }
    }
}

@Composable
private fun ExplainMarkdownContent(
    blocks: List<ExplainBlock>,
    onLookupJapanese: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (block in blocks) {
            when (block) {
                is ExplainBlock.Heading -> {
                    val style = when (block.level) {
                        1, 2 -> MaterialTheme.typography.titleSmall
                        else -> MaterialTheme.typography.labelLarge
                    }
                    ExplainInlineText(
                        inlines = block.inlines,
                        style = style.ja(),
                        onLookupJapanese = onLookupJapanese,
                    )
                }

                is ExplainBlock.Bullet -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        ExplainInlineText(
                            inlines = block.inlines,
                            style = MaterialTheme.typography.bodyMedium.ja(),
                            onLookupJapanese = onLookupJapanese,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                is ExplainBlock.Paragraph -> {
                    ExplainInlineText(
                        inlines = block.inlines,
                        style = MaterialTheme.typography.bodyMedium.ja(),
                        onLookupJapanese = onLookupJapanese,
                    )
                }
            }
        }
    }
}

@Composable
private fun ExplainInlineText(
    inlines: List<ExplainInline>,
    style: androidx.compose.ui.text.TextStyle,
    onLookupJapanese: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val jpColor = MaterialTheme.colorScheme.primary
    val codeBg = MaterialTheme.colorScheme.surfaceContainerHighest
    val annotated = remember(inlines, jpColor, codeBg) {
        buildAnnotatedString {
            for (inline in inlines) {
                val spanStyle = SpanStyle(
                    fontWeight = if (inline.bold) FontWeight.SemiBold else null,
                    fontFamily = if (inline.code) FontFamily.Monospace else null,
                    background = if (inline.code) codeBg else androidx.compose.ui.graphics.Color.Unspecified,
                    color = if (inline.isJapanese) jpColor else androidx.compose.ui.graphics.Color.Unspecified,
                    textDecoration = if (inline.isJapanese) TextDecoration.Underline else null,
                )
                if (inline.isJapanese) {
                    val query = inline.text
                    withLink(
                        LinkAnnotation.Clickable(
                            tag = "jp",
                            linkInteractionListener = { onLookupJapanese(query) },
                        ),
                    ) {
                        withStyle(spanStyle) { append(inline.text) }
                    }
                } else {
                    withStyle(spanStyle) { append(inline.text) }
                }
            }
        }
    }
    Text(
        text = annotated,
        style = style,
        modifier = modifier,
    )
}

/**
 * Settings section for configuring optional BYOK Gemini AI explanations.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiSettingsSection(
    aiSettings: AiSettings,
    geminiClient: GeminiClient,
    hasGoogleCloudKey: Boolean,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val enabled by aiSettings.enabled.collectAsState()
    val hasDedicatedKey by aiSettings.hasDedicatedKey.collectAsState()
    val reuseGoogleKey by aiSettings.reuseGoogleCloudKey.collectAsState()
    val activeModel by aiSettings.model.collectAsState()
    val privacyAccepted by aiSettings.privacyAccepted.collectAsState()

    var showDisclosure by remember { mutableStateOf(false) }
    var keyInput by remember { mutableStateOf("") }
    var showKeyPlain by remember { mutableStateOf(false) }
    var customModelInput by remember(activeModel) {
        mutableStateOf(if (activeModel in AiSettings.PRESET_MODELS) "" else activeModel)
    }
    var testing by remember { mutableStateOf(false) }
    var testMessage by remember { mutableStateOf<String?>(null) }
    var testIsError by remember { mutableStateOf(false) }

    val testOkLabel = stringResource(Res.string.ai_settings_test_ok)
    val keyNotStoredLabel = stringResource(Res.string.error_key_storage)
    // Decrypts the key: not at every recomposition.
    val hasKey = remember(hasDedicatedKey, reuseGoogleKey, hasGoogleCloudKey) { aiSettings.resolveApiKey() != null }

    if (showDisclosure) {
        AlertDialog(
            onDismissRequest = { showDisclosure = false },
            title = { Text(stringResource(Res.string.ai_settings_disclosure_title)) },
            text = { Text(stringResource(Res.string.ai_settings_disclosure_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        aiSettings.setPrivacyAccepted(true)
                        aiSettings.setEnabled(true)
                        showDisclosure = false
                    },
                ) {
                    Text(stringResource(Res.string.ai_settings_disclosure_accept))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDisclosure = false }) {
                    Text(stringResource(Res.string.ocr_pdf_cancel))
                }
            },
        )
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(stringResource(Res.string.ai_settings_title), style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = stringResource(Res.string.ai_settings_summary),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = { turnOn ->
                        if (turnOn && !privacyAccepted) {
                            showDisclosure = true
                        } else {
                            aiSettings.setEnabled(turnOn)
                        }
                    },
                )
            }

            if (enabled) {
                HorizontalDivider()

                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(Res.string.ai_settings_key_label)) },
                    supportingText = if (hasDedicatedKey) {
                        { Text(stringResource(Res.string.ai_settings_key_saved)) }
                    } else {
                        null
                    },
                    visualTransformation = if (showKeyPlain) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showKeyPlain = !showKeyPlain }) {
                            Icon(
                                painter = painterResource(if (showKeyPlain) Res.drawable.ic_hidden else Res.drawable.ic_visible),
                                contentDescription = null,
                            )
                        }
                    },
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (aiSettings.setApiKey(keyInput)) {
                                keyInput = ""
                                testMessage = null
                            } else {
                                testIsError = true
                                testMessage = keyNotStoredLabel
                            }
                        },
                        enabled = keyInput.isNotBlank(),
                    ) {
                        Text(stringResource(Res.string.ai_settings_key_save))
                    }
                    if (hasDedicatedKey) {
                        OutlinedButton(
                            onClick = {
                                aiSettings.setApiKey("")
                                keyInput = ""
                                testMessage = null
                            },
                        ) {
                            Text(stringResource(Res.string.ai_settings_key_clear))
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = stringResource(Res.string.ai_settings_reuse_google_key),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = stringResource(Res.string.ai_settings_reuse_google_key_details),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = reuseGoogleKey,
                        onCheckedChange = { aiSettings.setReuseGoogleCloudKey(it) },
                        enabled = hasGoogleCloudKey || reuseGoogleKey,
                    )
                }

                HorizontalDivider()

                Text(
                    text = stringResource(Res.string.ai_settings_model_label),
                    style = MaterialTheme.typography.titleSmall,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (preset in AiSettings.PRESET_MODELS) {
                        FilterChip(
                            selected = activeModel == preset,
                            onClick = {
                                aiSettings.setModel(preset)
                                customModelInput = ""
                            },
                            label = { Text(preset) },
                        )
                    }
                }

                val customModel = AiSettings.modelIdOrNull(customModelInput)
                val customModelWrong = customModelInput.isNotBlank() && customModel == null
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = customModelInput,
                        onValueChange = { customModelInput = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        placeholder = { Text(stringResource(Res.string.ai_settings_custom_model_hint)) },
                        isError = customModelWrong,
                        supportingText = if (customModelWrong) {
                            { Text(stringResource(Res.string.ai_settings_custom_model_wrong)) }
                        } else {
                            null
                        },
                    )
                    OutlinedButton(
                        onClick = {
                            val clean = customModel ?: return@OutlinedButton
                            aiSettings.setModel(clean)
                            customModelInput = if (clean in AiSettings.PRESET_MODELS) "" else clean
                        },
                        enabled = customModel != null,
                    ) {
                        Text(stringResource(Res.string.ai_settings_key_save))
                    }
                }

                Spacer(Modifier.height(4.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = {
                            if (testing) return@OutlinedButton
                            testing = true
                            testMessage = null
                            scope.launch {
                                when (val result = geminiClient.testConnection()) {
                                    is AiResult.Success -> {
                                        testIsError = false
                                        testMessage = testOkLabel
                                    }
                                    is AiResult.Failure -> {
                                        testIsError = true
                                        testMessage = aiErrorText(result.error)
                                    }
                                }
                                testing = false
                            }
                        },
                        enabled = !testing && hasKey,
                    ) {
                        Text(stringResource(Res.string.ai_settings_test))
                    }
                    if (testing) {
                        MotionSpinner(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    }
                }

                testMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (testIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                }

                Text(
                    text = stringResource(Res.string.ai_settings_disclosure_body),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun aiErrorMessage(error: AiError): String = when (error) {
    is AiError.Network -> stringResource(aiErrorRes(error), error.message)
    is AiError.Server -> stringResource(aiErrorRes(error), error.status, error.message)
    else -> stringResource(aiErrorRes(error))
}

/** As [aiErrorMessage], outside of a composition. */
suspend fun aiErrorText(error: AiError): String = when (error) {
    is AiError.Network -> getString(aiErrorRes(error), error.message)
    is AiError.Server -> getString(aiErrorRes(error), error.status, error.message)
    else -> getString(aiErrorRes(error))
}

private fun aiErrorRes(error: AiError): StringResource = when (error) {
    AiError.Disabled -> Res.string.ai_error_disabled
    AiError.MissingKey -> Res.string.ai_error_missing_key
    AiError.Unauthorized -> Res.string.ai_error_unauthorized
    AiError.ApiNotEnabled -> Res.string.ai_error_api_not_enabled
    AiError.RateLimited -> Res.string.ai_error_rate_limited
    AiError.EmptyOrBlocked -> Res.string.ai_error_empty_or_blocked
    AiError.InvalidResponse -> Res.string.ai_error_invalid_response
    is AiError.Network -> Res.string.ai_error_network
    is AiError.Server -> Res.string.ai_error_server
}
