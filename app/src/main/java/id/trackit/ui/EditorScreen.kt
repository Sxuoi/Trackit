package id.trackit.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import id.trackit.R
import id.trackit.core.Direction
import id.trackit.core.TxType
import java.time.ZoneId

@Composable
internal fun EditorScreen(editor: Editor, model: LedgerViewModel, zone: ZoneId) {
    val pending = editor is Editor.Pending
    val enabled = !model.busy
    var confirm by rememberSaveable { mutableStateOf(false) }
    var rejectedInput by rememberSaveable { mutableStateOf(false) }
    val removeLabel = stringResource(if (pending) R.string.dismiss else R.string.delete)
    BackHandler { model.closeEditor() }

    BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        // On short windows (especially landscape with the IME), let the actions scroll too.
        val compact = maxHeight < 200.dp + 160.dp * LocalDensity.current.fontScale
        val scroll = rememberScrollState()
        Column(if (compact) Modifier.verticalScroll(scroll) else Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 4.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(model::closeEditor, Modifier.size(48.dp), enabled = enabled) {
                    Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back))
                }
                Text(
                    stringResource(if (pending) R.string.review_transaction else R.string.edit_transaction),
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            val body = if (compact) Modifier else Modifier.weight(1f).verticalScroll(scroll)
            Column(
                body.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                AmountNote(editor.amount.toLongOrNull(), editor.direction)
                AmountField(editor, enabled, rejectedInput) { rejectedInput = it }
                DirectionSelector(editor, enabled)
                TypeSelector(editor, enabled)
                MerchantAndExclusion(editor, enabled)
                HorizontalDivider()
                OriginalNotification(editor, zone)
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                if (model.failed) {
                    Box(Modifier.padding(bottom = 12.dp)) { WriteError() }
                }
                Button(
                    onClick = model::save,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    shape = MaterialTheme.shapes.medium,
                    enabled = enabled && !rejectedInput && editor.details() != null,
                ) {
                    Text(stringResource(R.string.save), textAlign = TextAlign.Center)
                }
                TextButton(
                    onClick = { confirm = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    enabled = enabled,
                ) {
                    Text(removeLabel)
                }
            }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = {
                Text(stringResource(if (pending) R.string.confirm_dismiss else R.string.confirm_delete))
            },
            text = {
                Text(stringResource(if (pending) R.string.dismiss_warning else R.string.delete_warning))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirm = false
                        model.remove()
                    },
                    enabled = enabled,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(removeLabel)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun AmountNote(value: Long?, direction: Direction?) {
    val palette = MaterialTheme.trackit
    val colors = MaterialTheme.colorScheme
    // Show a typed zero, but keep the note dashed until the amount is valid.
    val amount = value?.takeIf { it > 0 }
    val note = amount?.let(Note::of)
    val solid = amount != null && direction == Direction.OUT
    val corner = 10.dp
    val style = MaterialTheme.typography.displayMedium
    BoxWithConstraints(Modifier.fillMaxWidth().clearAndSetSemantics { }) {
        // Keep the printing away from the digits, including during the denomination change.
        val paper = if (solid) {
            animateColorAsState(
                note?.let { palette.notes[it] } ?: colors.outline,
                animationSpec = tween(250),
                label = "Note paper",
            ).value
        } else {
            colors.surface
        }
        Box(
            Modifier.fillMaxWidth().height(minOf(maxWidth * 0.46f, 190.dp))
                .background(paper, RoundedCornerShape(corner)),
            contentAlignment = Alignment.Center,
        ) {
            // Crossfade the artwork only when the note changes, never the number being typed.
            Crossfade(
                targetState = amount?.let { note?.value ?: 0L },
                modifier = Modifier.matchParentSize(),
                animationSpec = tween(250),
                label = "Denomination",
            ) { denomination ->
                NoteMark(denomination, direction, Modifier.fillMaxSize(), corner = corner)
            }
            BasicText(
                text = value?.let { formatIdr(it) } ?: "Rp",
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    .drawBehind {
                        // Let the printing fade out behind the digits instead of cutting it off.
                        val reach = size.width / 2 + 18.dp.toPx()
                        val fade = Brush.radialGradient(
                            0f to paper, 0.72f to paper, 1f to paper.copy(alpha = 0f), center = center, radius = reach,
                        )
                        scale(1f, size.height * 1.05f / reach, center) { drawCircle(fade, reach, center) }
                    }
                    .padding(horizontal = 10.dp),
                style = style.copy(color = if (solid) palette.onNote else colors.onSurface, lineHeight = 1.16.em),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(5.sp, style.fontSize),
            )
        }
    }
}

@Composable
private fun AmountField(
    editor: Editor,
    enabled: Boolean,
    rejected: Boolean,
    onRejected: (Boolean) -> Unit,
) {
    val amount = parseAmount(editor.amount)
    val errorMessage = when {
        rejected -> stringResource(R.string.digits_only)
        editor.amount.isNotEmpty() && amount == null -> stringResource(R.string.invalid_amount, formatIdr(Long.MAX_VALUE))
        else -> null
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val style = MaterialTheme.typography.headlineMedium
        val measurer = rememberTextMeasurer()
        // Leave room for the prefix gap and cursor. Beyond Long.MAX_VALUE the field can still scroll.
        val width = measurer.measure("Rp" + groupDigits(editor.amount.take(19)), style, softWrap = false).size.width
        val fitted = with(LocalDensity.current) {
            val available = (maxWidth - 12.dp).toPx()
            if (width > available) style.copy(fontSize = (style.fontSize.toPx() * available / width).toSp())
            else style
        }
        HairlineField(
            value = editor.amount,
            onValueChange = { value ->
                // Reject the whole paste. Stripping punctuation could change its meaning.
                val valid = value.isAmountInput()
                onRejected(!valid)
                if (valid) editor.amount = value
            },
            label = stringResource(R.string.amount),
            enabled = enabled,
            textStyle = fitted,
            prefix = "Rp",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            singleLine = true,
            errorMessage = errorMessage,
            supportingText = errorMessage,
            visualTransformation = GroupedDigits,
        )
    }
}

@Composable
private fun HairlineField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    enabled: Boolean,
    textStyle: TextStyle,
    keyboardOptions: KeyboardOptions,
    singleLine: Boolean = false,
    prefix: String? = null,
    errorMessage: String? = null,
    supportingText: String? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
) {
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val colors = MaterialTheme.colorScheme
    val rule = when {
        errorMessage != null -> colors.error
        focused -> colors.primary
        else -> colors.outline
    }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.38f)
            .semantics { if (errorMessage != null) error(errorMessage) },
        enabled = enabled,
        singleLine = singleLine,
        keyboardOptions = keyboardOptions,
        interactionSource = interactions,
        visualTransformation = visualTransformation,
        textStyle = textStyle.copy(color = colors.onSurface),
        cursorBrush = SolidColor(rule),
        decorationBox = { input ->
            Column {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (errorMessage != null) colors.error else colors.onSurfaceVariant,
                )
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (prefix != null) {
                        Text(
                            prefix,
                            Modifier.padding(end = 8.dp).clearAndSetSemantics { },
                            style = textStyle,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Box(Modifier.weight(1f)) { input() }
                }
                HorizontalDivider(color = rule)
                if (supportingText != null) {
                    Text(
                        supportingText,
                        Modifier.padding(top = 5.dp),
                        style = MaterialTheme.typography.bodySmall.tabular,
                        color = if (errorMessage != null) colors.error else colors.onSurfaceVariant,
                    )
                }
            }
        },
    )
}

/** Shows 31000 as 31.000 while the value itself stays plain digits. */
private object GroupedDigits : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val grouped = groupDigits(text.text)
        return TransformedText(AnnotatedString(grouped), object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = groupedOffset(text.length, offset)
            override fun transformedToOriginal(offset: Int) = offset - grouped.take(offset).count { it == '.' }
        })
    }
}

@Composable
private fun FieldLabel(label: Int) {
    Text(
        stringResource(label),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun DirectionSelector(editor: Editor, enabled: Boolean) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FieldLabel(R.string.direction)
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup()
                .alpha(if (enabled) 1f else 0.38f).clip(shape).border(1.dp, colors.outline, shape),
        ) {
            for (option in listOf(Direction.OUT, Direction.IN)) {
                if (option == Direction.IN) VerticalDivider(color = colors.outline)
                val selected = editor.direction == option
                Box(
                    Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp)
                        .background(if (selected) colors.primary else Color.Transparent)
                        .selectable(selected, enabled = enabled, role = Role.RadioButton) { editor.direction = option }
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(if (option == Direction.OUT) R.string.money_out else R.string.money_in),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) colors.onPrimary else colors.onSurface,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TypeSelector(editor: Editor, enabled: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FieldLabel(R.string.type_label)
        FlowRow(
            Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (option in TxType.entries) {
                FilterChip(
                    selected = editor.type == option,
                    onClick = { editor.selectType(option) },
                    label = {
                        Text(
                            stringResource(option.label),
                            Modifier.padding(vertical = 6.dp),
                            textAlign = TextAlign.Center,
                        )
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                    enabled = enabled,
                    shape = MaterialTheme.shapes.small,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                )
            }
        }
    }
}

@Composable
private fun MerchantAndExclusion(editor: Editor, enabled: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HairlineField(
            value = editor.merchant,
            onValueChange = { editor.merchant = it },
            label = stringResource(R.string.merchant),
            enabled = enabled,
            textStyle = MaterialTheme.typography.bodyLarge,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        )
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(
                value = editor.excluded,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = editor::setExclusion,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(R.string.exclude),
                Modifier.weight(1f).alpha(if (enabled) 1f else 0.38f),
                style = MaterialTheme.typography.bodyLarge,
            )
            Switch(checked = editor.excluded, onCheckedChange = null, enabled = enabled)
        }
    }
}

@Composable
private fun OriginalNotification(editor: Editor, zone: ZoneId) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(R.string.notification),
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when (editor) {
            is Editor.Pending -> ReviewNotification(editor.item, zone)
            is Editor.Existing -> {
                val row = editor.row
                NotificationQuote(row.rawText)
                NotificationSource(row.sourcePackage, row.occurredAtMillis, zone)
                if (row.duplicateOfId != null) {
                    Text(
                        stringResource(R.string.duplicate_help),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
