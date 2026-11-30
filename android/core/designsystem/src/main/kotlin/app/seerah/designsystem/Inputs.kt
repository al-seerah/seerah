package app.seerah.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign

/** Shows a multiline editor with caller-owned [state], [placeholder] and accessible field name. */
@Composable
fun SeerahMultilineField(
    state: TextFieldState,
    placeholder: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val interactions = remember { MutableInteractionSource() }
    val colors = SeerahTheme.colors
    val style = SeerahTheme.typography.body.copy(textAlign = TextAlign.Start)
    BasicTextField(
        state = state,
        enabled = enabled,
        interactionSource = interactions,
        textStyle = style.copy(color = if (enabled) colors.textPrimary else colors.textDisabled),
        cursorBrush = SolidColor(colors.focus),
        modifier = modifier
            .fillMaxWidth()
            .height(SeerahTheme.core.fieldHeight)
            .controlSurface(
                interactions,
                enabled,
                RoundedCornerShape(SeerahTheme.radius.md),
                colors.surfaceSunken,
                colors.borderSubtle,
            )
            .semantics { this.contentDescription = contentDescription },
        decorator = { innerTextField ->
            Box(
                Modifier.fillMaxWidth().padding(
                    horizontal = SeerahTheme.spacing.s4,
                    vertical = SeerahTheme.core.fieldVerticalPadding,
                ),
            ) {
                if (state.text.isEmpty()) {
                    Text(
                        placeholder,
                        modifier = Modifier.clearAndSetSemantics {},
                        style = style,
                        color = if (enabled) colors.textMuted else colors.textDisabled,
                    )
                }
                innerTextField()
            }
        },
    )
}

/**
 * Shows four ascending Amiri text sizes. [optionDescriptions] supplies the four accessible
 * labels in size order, while [sample] is the visible sample shared by every option.
 */
@Composable
fun SeerahTextSizeControl(
    sample: String,
    optionDescriptions: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = SeerahTheme.colors
    val metrics = SeerahTheme.core
    require(optionDescriptions.size == metrics.segmentFontSizes.size)
    require(selectedIndex in metrics.segmentFontSizes.indices)
    val groupShape = RoundedCornerShape(SeerahTheme.radius.md)
    val optionShape = RoundedCornerShape(metrics.segmentRadius)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surfaceSunken, groupShape)
            .border(SeerahTheme.borderWidths.hairline, colors.borderSubtle, groupShape)
            .selectableGroup()
            .padding(SeerahTheme.spacing.s1)
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(SeerahTheme.spacing.s1),
    ) {
        for ((index, fontSize) in metrics.segmentFontSizes.withIndex()) {
            val selected = selectedIndex == index
            val interactions = remember { MutableInteractionSource() }
            val foreground = when {
                !enabled -> colors.textDisabled
                selected -> colors.textPrimary
                else -> colors.textSecondary
            }
            val target = Modifier
                .weight(1f)
                .fillMaxHeight()
                .sizeIn(minWidth = SeerahTheme.sizes.touch, minHeight = SeerahTheme.sizes.touch)
            Box(
                modifier = (if (selected) target.cardShadow(optionShape) else target)
                    .controlSurface(
                        interactions,
                        enabled,
                        optionShape,
                        if (selected) colors.surfaceCard else Color.Transparent,
                    )
                    .selectable(selected, interactions, indication = null, enabled = enabled, role = Role.RadioButton) {
                        onSelect(index)
                    }
                    .semantics { contentDescription = optionDescriptions[index] },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    sample,
                    modifier = Modifier.clearAndSetSemantics {},
                    style = SeerahTheme.typography.narration.copy(
                        fontSize = fontSize,
                        lineHeight = fontSize * metrics.segmentLineHeightMultiplier,
                    ),
                    color = foreground,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
