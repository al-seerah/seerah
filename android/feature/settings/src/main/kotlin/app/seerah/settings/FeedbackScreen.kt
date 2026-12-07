package app.seerah.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.seerah.designsystem.SeerahIcon
import app.seerah.designsystem.SeerahIcons
import app.seerah.designsystem.SeerahInfoBanner
import app.seerah.designsystem.SeerahMultilineField
import app.seerah.designsystem.SeerahPrimaryButton
import app.seerah.designsystem.SeerahScreenTopBar
import app.seerah.designsystem.SeerahTheme
import app.seerah.ui.toArabicIndicDigits
import kotlinx.coroutines.flow.distinctUntilChanged

/** Connects [FeedbackViewModel] to [FeedbackScreen]. */
@Composable
fun FeedbackRoute(onBack: () -> Unit, modifier: Modifier = Modifier, viewModel: FeedbackViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val messageFieldState = rememberTextFieldState(initialText = state.message)

    LaunchedEffect(state.draftRevision) {
        if (messageFieldState.text.toString() != state.message) {
            messageFieldState.setTextAndPlaceCursorAtEnd(state.message)
        }
    }

    LaunchedEffect(messageFieldState) {
        snapshotFlow { messageFieldState.text.toString() }
            .distinctUntilChanged()
            .collect { typed ->
                if (typed != viewModel.uiState.value.message) {
                    viewModel.onMessageChanged(typed)
                }
            }
    }

    FeedbackScreen(
        state = state,
        messageFieldState = messageFieldState,
        onSelectCategory = viewModel::onSelectCategory,
        onSubmit = viewModel::onSubmit,
        onBack = onBack,
        modifier = modifier,
    )
}

/**
 * Feedback form and status states aligned with the approved Penpot `Feedback` boards:
 * `Empty`, `Ready to send`, `Sending`, `Sent`, and `Failed`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FeedbackScreen(
    state: FeedbackUiState,
    messageFieldState: TextFieldState,
    onSelectCategory: (FeedbackCategory?) -> Unit,
    onSubmit: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    val typography = SeerahTheme.typography

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfacePage)
            .imePadding(),
    ) {
        SeerahScreenTopBar(
            title = stringResource(R.string.feedback_title),
            backDescription = stringResource(R.string.settings_back),
            onBack = onBack,
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.s6, vertical = spacing.s3),
            verticalArrangement = Arrangement.spacedBy(spacing.s4),
        ) {
            if (!state.isSupported) {
                SeerahInfoBanner(message = stringResource(R.string.feedback_unsupported_notice))
            } else if (state.phase is FeedbackPhase.Sent) {
                FeedbackSentContent(onDone = onBack)
            } else {
                val isSending = state.phase is FeedbackPhase.Sending

                if (state.phase is FeedbackPhase.Failed) {
                    FeedbackFailedBanner(kind = state.phase.kind)
                }

                Text(
                    text = stringResource(R.string.feedback_intro_body),
                    style = typography.body,
                    color = colors.textSecondary,
                )

                Text(
                    text = stringResource(R.string.feedback_category_heading),
                    style = typography.label,
                    color = colors.textAccent,
                    modifier = Modifier.semantics { heading() },
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.s2),
                    verticalArrangement = Arrangement.spacedBy(spacing.s2),
                ) {
                    FeedbackCategoryChip(
                        label = stringResource(R.string.feedback_category_issue),
                        selected = state.category == FeedbackCategory.ISSUE,
                        enabled = !isSending,
                        onClick = { onSelectCategory(FeedbackCategory.ISSUE) },
                    )
                    FeedbackCategoryChip(
                        label = stringResource(R.string.feedback_category_suggestion),
                        selected = state.category == FeedbackCategory.SUGGESTION,
                        enabled = !isSending,
                        onClick = { onSelectCategory(FeedbackCategory.SUGGESTION) },
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(spacing.s2)) {
                    SeerahMultilineField(
                        state = messageFieldState,
                        placeholder = stringResource(R.string.feedback_message_placeholder),
                        contentDescription = stringResource(R.string.feedback_message_field_description),
                        enabled = !isSending,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Text(
                            text = stringResource(
                                R.string.feedback_char_counter,
                                state.codePointCount.toArabicIndicDigits(),
                                MAX_FEEDBACK_CODE_POINTS.toArabicIndicDigits(),
                            ),
                            style = typography.supporting,
                            color = if (state.codePointCount >= MAX_FEEDBACK_CODE_POINTS) {
                                colors.textAccent
                            } else {
                                colors.textMuted
                            },
                        )
                    }
                }

                SettingsCard {
                    Text(
                        text = stringResource(R.string.feedback_disclosure_body),
                        style = typography.supporting,
                        color = colors.textSecondary,
                    )
                }

                if (isSending) {
                    SettingsCard {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = colors.actionPrimaryBg,
                            trackColor = colors.borderSubtle,
                        )
                        Text(
                            text = stringResource(R.string.feedback_sending_status),
                            style = typography.label,
                            color = colors.textPrimary,
                        )
                        Text(
                            text = stringResource(R.string.feedback_sending_draft_note),
                            style = typography.supporting,
                            color = colors.textSecondary,
                        )
                    }
                }

                val submitLabel = if (state.phase is FeedbackPhase.Failed) {
                    stringResource(R.string.feedback_retry_action)
                } else {
                    stringResource(R.string.feedback_submit_action)
                }
                SeerahPrimaryButton(
                    label = submitLabel,
                    onClick = onSubmit,
                    enabled = state.canSubmit,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun FeedbackCategoryChip(label: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    val shape = RoundedCornerShape(SeerahTheme.radius.md)
    val interactions = remember { MutableInteractionSource() }
    val background = when {
        !enabled -> colors.surfaceSunken
        selected -> colors.surfaceSelected
        else -> colors.surfaceCard
    }
    val borderColor = if (selected && enabled) colors.borderStrong else colors.borderSubtle
    val foreground = when {
        !enabled -> colors.textDisabled
        selected -> colors.textPrimary
        else -> colors.textSecondary
    }
    Surface(
        modifier = Modifier
            .sizeIn(minHeight = SeerahTheme.sizes.touch)
            .clickable(
                interactionSource = interactions,
                indication = null,
                enabled = enabled,
                role = Role.Checkbox,
                onClick = onClick,
            ),
        shape = shape,
        color = background,
        border = BorderStroke(SeerahTheme.borderWidths.hairline, borderColor),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = spacing.s4, vertical = spacing.s2),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = SeerahTheme.typography.label,
                color = foreground,
            )
        }
    }
}

@Composable
private fun FeedbackFailedBanner(kind: FeedbackFailureKind) {
    val colors = SeerahTheme.colors
    val typography = SeerahTheme.typography
    val detail = when (kind) {
        FeedbackFailureKind.NETWORK -> stringResource(R.string.feedback_failed_network)
        FeedbackFailureKind.RATE_LIMITED -> stringResource(R.string.feedback_failed_rate_limited)
        FeedbackFailureKind.SERVER -> stringResource(R.string.feedback_failed_server)
        FeedbackFailureKind.VALIDATION -> stringResource(R.string.feedback_failed_validation)
    }
    SettingsCard {
        Text(
            text = stringResource(R.string.feedback_failed_title),
            style = typography.subtitle,
            color = colors.textDanger,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = detail,
            style = typography.bodySmall,
            color = colors.textSecondary,
        )
    }
}

@Composable
private fun FeedbackSentContent(onDone: () -> Unit) {
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    val typography = SeerahTheme.typography
    SettingsCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = spacing.s2),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            SeerahIcon(SeerahIcons.Check, contentDescription = null, tint = colors.textAccent)
            Text(
                text = stringResource(R.string.feedback_sent_title),
                style = typography.headline,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(R.string.feedback_sent_body),
                style = typography.body,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
    SeerahPrimaryButton(
        label = stringResource(R.string.feedback_done_action),
        onClick = onDone,
        modifier = Modifier.fillMaxWidth(),
    )
}
