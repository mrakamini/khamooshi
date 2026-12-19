package ir.khamooshi.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import ir.khamooshi.app.R
import ir.khamooshi.app.ui.theme.LocalPalette
import ir.khamooshi.app.ui.theme.OnPrimary
import ir.khamooshi.app.ui.theme.PrimaryEnd
import ir.khamooshi.app.ui.theme.PrimaryStart
import ir.khamooshi.app.ui.theme.neuInteractive
import ir.khamooshi.app.ui.theme.pressed
import ir.khamooshi.app.ui.theme.primary
import ir.khamooshi.app.ui.theme.raised

/** A raised panel with the 24dp radius. */
@Composable
fun NeuPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().raised(LocalPalette.current, 24.dp), content = content)
}

/** The orange call-to-action. 58dp high, radius 22dp. */
@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val p = LocalPalette.current
    val interaction = remember { MutableInteractionSource() }
    val isPressed by interaction.collectIsPressedAsState()
    val isFocused by interaction.collectIsFocusedAsState()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .primary(p, 22.dp, isPressed, isFocused)
            .clip(RoundedCornerShape(22.dp))
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) OnPrimary else OnPrimary.copy(alpha = 0.55f),
            textAlign = TextAlign.Center,
        )
    }
}

/** A raised button that becomes pressed while touched. */
@Composable
fun NeuButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: Int? = null,
    minHeight: androidx.compose.ui.unit.Dp = 58.dp,
    radius: androidx.compose.ui.unit.Dp = 22.dp,
    onClick: () -> Unit,
) {
    val p = LocalPalette.current
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .heightIn(min = minHeight)
            .neuInteractive(p, interaction, radius)
            .clip(RoundedCornerShape(radius))
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(painterResource(icon), contentDescription = null, tint = p.accent, modifier = Modifier.size(28.dp))
            Spacer(Modifier.height(10.dp))
        }
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) p.text else p.secondaryText,
            textAlign = TextAlign.Center,
        )
    }
}

/** Round back button. In right-to-left layout the arrow points right. */
@Composable
fun BackButton(onClick: () -> Unit) = RoundIconButton(R.drawable.ic_back, "برگشت", onClick)

/** A round 48dp raised button with one icon. */
@Composable
fun RoundIconButton(icon: Int, description: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(48.dp)
            .neuInteractive(p, interaction, 24.dp)
            .clip(CircleShape)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = p.accent, modifier = Modifier.size(24.dp))
    }
}

@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.headlineMedium,
        color = LocalPalette.current.text,
        modifier = modifier.semantics { heading() },
    )
}

@Composable
fun Secondary(text: String, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Start) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = LocalPalette.current.secondaryText, textAlign = align, modifier = modifier)
}

@Composable
fun TextLink(text: String, onClick: () -> Unit) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium.copy(textDecoration = TextDecoration.Underline),
        color = LocalPalette.current.secondaryText,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
    )
}

/**
 * On/off control. Orange track when on, and the state is also spoken as text for TalkBack.
 */
@Composable
fun NeuToggle(checked: Boolean, label: String, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val p = LocalPalette.current
    val track = Modifier.width(60.dp).height(34.dp)
    Box(
        modifier = Modifier
            .size(width = 72.dp, height = 48.dp)
            .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .semantics {
                contentDescription = label
                stateDescription = if (checked) "روشن" else "خاموش"
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            track.then(
                if (checked) {
                    Modifier.clip(RoundedCornerShape(17.dp)).background(Brush.linearGradient(listOf(PrimaryStart, PrimaryEnd)))
                } else {
                    Modifier.pressed(p, 17.dp)
                },
            ),
        ) {
            Box(
                Modifier
                    .align(if (checked) Alignment.CenterEnd else Alignment.CenterStart)
                    .offset(x = if (checked) (-4).dp else 4.dp)
                    .size(26.dp)
                    .shadow(3.dp, CircleShape)
                    .background(if (enabled) Color.White else p.pressed, CircleShape),
            )
        }
    }
}

/** No copy/paste menu at all. Used where typing by hand is the point. */
private object NoToolbar : TextToolbar {
    override val status: TextToolbarStatus = TextToolbarStatus.Hidden
    override fun hide() = Unit
    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?,
    ) = Unit
}

/** A pressed-in text box. With [noPaste], the paste menu is gone and big insertions are refused. */
@Composable
fun NeuTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    minHeight: androidx.compose.ui.unit.Dp = 140.dp,
    noPaste: Boolean = false,
    singleLine: Boolean = false,
) {
    val p = LocalPalette.current
    val field = @Composable {
        BasicTextField(
            value = value,
            onValueChange = { new ->
                // A whole sentence appearing at once is a paste, not typing.
                if (noPaste && new.length - value.length > 12) return@BasicTextField
                onValueChange(new)
            },
            singleLine = singleLine,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = p.text),
            cursorBrush = SolidColor(p.accent),
            keyboardOptions = KeyboardOptions.Default,
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = minHeight)
                .pressed(p, 24.dp)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) {
                        Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = p.secondaryText)
                    }
                    inner()
                }
            },
        )
    }
    if (noPaste) CompositionLocalProvider(LocalTextToolbar provides NoToolbar) { field() } else field()
}

/** "مرحله ۱ از ۳" with a back button and three progress bars. */
@Composable
fun StepHeader(step: Int, total: Int, onBack: () -> Unit) {
    val p = LocalPalette.current
    Column {
        // Right-to-left: the back button sits at the far right, the title next to it.
        Row(verticalAlignment = Alignment.CenterVertically) {
            BackButton(onBack)
            Text(
                "مرحله ${Fa.digits(step)} از ${Fa.digits(total)}",
                style = MaterialTheme.typography.titleMedium,
                color = p.text,
                modifier = Modifier.padding(start = 16.dp),
            )
        }
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(total) { i ->
                Box(
                    Modifier
                        .weight(1f)
                        .height(10.dp)
                        .then(
                            if (i < step) {
                                Modifier.clip(RoundedCornerShape(5.dp)).background(Brush.linearGradient(listOf(PrimaryStart, PrimaryEnd)))
                            } else {
                                Modifier.pressed(p, 5.dp)
                            },
                        ),
                )
            }
        }
    }
}
