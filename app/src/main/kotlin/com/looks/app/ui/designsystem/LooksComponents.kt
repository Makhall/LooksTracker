package com.looks.app.ui.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looks.app.ui.theme.LocalLooksExtendedColors
import com.looks.app.ui.theme.LooksTokens

@Composable
fun LooksCard(
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val hovered by interaction.collectIsHoveredAsState()
  var focused by remember { mutableStateOf(false) }
  val scale by animateFloatAsState(
    targetValue = if (pressed) 0.985f else 1f,
    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
    label = "LooksCardScale",
  )
  val shape = LooksTokens.CardShape
  val borderColor = if (focused) {
    MaterialTheme.colorScheme.primary
  } else {
    MaterialTheme.colorScheme.outlineVariant.copy(alpha = LooksTokens.OutlineAlpha)
  }
  val borderWidth = if (focused) 2.dp else 1.dp
  val interactive = if (onClick != null) {
    Modifier
      .clickable(
        interactionSource = interaction,
        indication = LocalIndication.current,
        onClick = onClick,
      )
      .pointerHoverIcon(PointerIcon.Hand)
      .hoverable(interaction)
      .onFocusChanged { focused = it.isFocused }
  } else {
    Modifier
  }

  val base = modifier
    .graphicsLayer {
      scaleX = scale
      scaleY = scale
    }
    .clip(shape)
    .background(MaterialTheme.colorScheme.surfaceContainer)
    .border(borderWidth, borderColor, shape)
    .then(interactive)

  Box(base) {
    Column(
      modifier = Modifier.padding(LooksTokens.CardPadding),
      content = content,
    )
    if (hovered && onClick != null) {
      Box(
        Modifier
          .matchParentSize()
          .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.06f)),
      )
    }
  }
}

enum class LooksButtonVariant { Primary, Tonal, Outlined, Text }

@Composable
fun LooksButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  variant: LooksButtonVariant = LooksButtonVariant.Primary,
  enabled: Boolean = true,
  loading: Boolean = false,
  leadingIcon: (@Composable () -> Unit)? = null,
) {
  val height = if (variant == LooksButtonVariant.Text) LooksTokens.TextButtonHeight else LooksTokens.ButtonHeight
  val content: @Composable RowScope.() -> Unit = {
    if (loading) {
      CircularProgressIndicator(
        modifier = Modifier.size(18.dp),
        strokeWidth = 2.dp,
        color = LocalContentColor.current,
      )
    } else {
      if (leadingIcon != null) {
        leadingIcon()
        Spacer(Modifier.width(8.dp))
      }
      Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
      )
    }
  }
  val buttonModifier = modifier
    .heightIn(min = height)
    .pointerHoverIcon(PointerIcon.Hand)
  val contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)
  when (variant) {
    LooksButtonVariant.Primary -> Button(
      onClick = onClick,
      modifier = buttonModifier,
      enabled = enabled && !loading,
      shape = LooksTokens.ButtonShape,
      contentPadding = contentPadding,
      content = content,
    )
    LooksButtonVariant.Tonal -> FilledTonalButton(
      onClick = onClick,
      modifier = buttonModifier,
      enabled = enabled && !loading,
      shape = LooksTokens.ButtonShape,
      contentPadding = contentPadding,
      content = content,
    )
    LooksButtonVariant.Outlined -> OutlinedButton(
      onClick = onClick,
      modifier = buttonModifier,
      enabled = enabled && !loading,
      shape = LooksTokens.ButtonShape,
      contentPadding = contentPadding,
      content = content,
    )
    LooksButtonVariant.Text -> TextButton(
      onClick = onClick,
      modifier = buttonModifier,
      enabled = enabled && !loading,
      shape = LooksTokens.ButtonShape,
      contentPadding = contentPadding,
      content = content,
    )
  }
}

@Composable
fun LooksTextField(
  value: String,
  onValueChange: (String) -> Unit,
  label: String,
  modifier: Modifier = Modifier,
  supportingText: String? = null,
  isError: Boolean = false,
  singleLine: Boolean = true,
  keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
  visualTransformation: VisualTransformation = VisualTransformation.None,
  trailingIcon: (@Composable () -> Unit)? = null,
) {
  val supportingContent: (@Composable () -> Unit)? = if (supportingText != null) {
    { Text(supportingText, style = MaterialTheme.typography.bodySmall) }
  } else {
    null
  }
  TextField(
    value = value,
    onValueChange = onValueChange,
    modifier = modifier.fillMaxWidth(),
    label = { Text(label) },
    supportingText = supportingContent,
    isError = isError,
    singleLine = singleLine,
    keyboardOptions = keyboardOptions,
    visualTransformation = visualTransformation,
    trailingIcon = trailingIcon,
    shape = LooksTokens.FieldShape,
    colors = TextFieldDefaults.colors(
      focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
      unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
      disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f),
      focusedIndicatorColor = MaterialTheme.colorScheme.primary,
      unfocusedIndicatorColor = Color.Transparent,
      errorIndicatorColor = MaterialTheme.colorScheme.error,
      cursorColor = MaterialTheme.colorScheme.primary,
    ),
  )
}

enum class LooksStatusTone { Positive, Neutral, Warning, Error }

@Composable
fun LooksStatusPill(
  text: String,
  modifier: Modifier = Modifier,
  tone: LooksStatusTone = LooksStatusTone.Neutral,
) {
  val extended = LocalLooksExtendedColors.current
  val background: Color
  val foreground: Color
  when (tone) {
    LooksStatusTone.Positive -> {
      background = extended.successContainer
      foreground = extended.onSuccessContainer
    }
    LooksStatusTone.Warning -> {
      background = extended.warningContainer
      foreground = extended.onWarningContainer
    }
    LooksStatusTone.Error -> {
      background = MaterialTheme.colorScheme.errorContainer
      foreground = MaterialTheme.colorScheme.onErrorContainer
    }
    LooksStatusTone.Neutral -> {
      background = MaterialTheme.colorScheme.surfaceContainerHigh
      foreground = MaterialTheme.colorScheme.onSurfaceVariant
    }
  }
  Surface(
    modifier = modifier,
    shape = CircleShape,
    color = background,
    contentColor = foreground,
    tonalElevation = 0.dp,
  ) {
    Text(
      text = text,
      modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
      style = MaterialTheme.typography.labelSmall.copy(
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.2.sp,
      ),
    )
  }
}

@Composable
fun LooksLiveDot(modifier: Modifier = Modifier) {
  val success = LocalLooksExtendedColors.current.success
  Box(
    modifier = modifier
      .size(13.dp)
      .background(success.copy(alpha = 0.14f), CircleShape),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      Modifier
        .size(7.dp)
        .background(success, CircleShape),
    )
  }
}

enum class LooksAvatarTone { Primary, Peer }

@Composable
fun LooksAvatar(
  initials: String,
  modifier: Modifier = Modifier,
  size: Dp = 40.dp,
  tone: LooksAvatarTone = LooksAvatarTone.Primary,
) {
  val extended = LocalLooksExtendedColors.current
  val background = if (tone == LooksAvatarTone.Peer) {
    extended.peerContainer
  } else {
    MaterialTheme.colorScheme.primaryContainer
  }
  val foreground = if (tone == LooksAvatarTone.Peer) {
    extended.onPeerContainer
  } else {
    MaterialTheme.colorScheme.onPrimaryContainer
  }
  Box(
    modifier = modifier
      .size(size)
      .clip(CircleShape)
      .background(background),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = initials,
      color = foreground,
      style = MaterialTheme.typography.labelLarge.copy(
        fontWeight = FontWeight.Bold,
        fontSize = (size.value * 0.34f).sp,
      ),
    )
  }
}

@Composable
fun LooksSectionLabel(
  text: String,
  modifier: Modifier = Modifier,
) {
  Text(
    text = text.uppercase(),
    modifier = modifier,
    style = MaterialTheme.typography.labelSmall.copy(
      fontWeight = FontWeight.SemiBold,
      letterSpacing = 0.6.sp,
    ),
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
}

@Composable
fun LooksStatusRow(
  title: String,
  subtitle: String,
  modifier: Modifier = Modifier,
  status: @Composable () -> Unit,
) {
  val largeText = LocalDensity.current.fontScale >= 1.5f
  if (largeText) {
    Column(
      modifier = modifier
        .fillMaxWidth()
        .heightIn(min = LooksTokens.MinTouchTarget),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Column {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(
          subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      status()
    }
  } else {
    Row(
      modifier = modifier
        .fillMaxWidth()
        .heightIn(min = LooksTokens.MinTouchTarget),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(
          subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      status()
    }
  }
}

@Composable
fun LooksExpandableSection(
  label: String,
  expanded: Boolean,
  onExpandedChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
  count: String? = null,
  content: @Composable () -> Unit,
) {
  val chevronRotation by animateFloatAsState(
    targetValue = if (expanded) 180f else 0f,
    animationSpec = tween(200),
    label = "LooksExpandableChevron",
  )
  Column(modifier) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = LooksTokens.MinTouchTarget)
        .pointerHoverIcon(PointerIcon.Hand)
        .clickable { onExpandedChange(!expanded) }
        .semantics {
          stateDescription = if (expanded) "Expanded" else "Collapsed"
        }
        .padding(horizontal = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      LooksSectionLabel(label)
      if (count != null) {
        Spacer(Modifier.width(6.dp))
        Text(
          text = count,
          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.primary,
        )
      }
      Spacer(Modifier.weight(1f))
      Icon(
        imageVector = Icons.Filled.KeyboardArrowDown,
        contentDescription = if (expanded) "Collapse $label" else "Expand $label",
        modifier = Modifier.rotate(chevronRotation),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    AnimatedVisibility(
      visible = expanded,
      enter = expandVertically(
        animationSpec = tween(250),
        expandFrom = Alignment.Top,
      ) + fadeIn(animationSpec = tween(250)),
      exit = shrinkVertically(
        animationSpec = tween(250),
        shrinkTowards = Alignment.Top,
      ) + fadeOut(animationSpec = tween(250)),
    ) {
      content()
    }
  }
}

enum class LooksPermissionState { Granted, Required }

@Composable
fun LooksPermissionRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  state: LooksPermissionState,
  modifier: Modifier = Modifier,
  onAllow: () -> Unit = {},
) {
  val extended = LocalLooksExtendedColors.current
  val largeText = LocalDensity.current.fontScale >= 1.5f
  if (largeText) {
    Column(
      modifier = modifier
        .fillMaxWidth()
        .heightIn(min = 60.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Box(
          modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.primary,
          )
        }
        Column(Modifier.weight(1f)) {
          Text(title, style = MaterialTheme.typography.titleSmall)
          Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      PermissionStatus(state = state, onAllow = onAllow, successColor = extended.success)
    }
  } else {
    Row(
      modifier = modifier
        .fillMaxWidth()
        .heightIn(min = 60.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier = Modifier
          .size(30.dp)
          .clip(CircleShape)
          .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          modifier = Modifier.size(16.dp),
          tint = MaterialTheme.colorScheme.primary,
        )
      }
      Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(
          subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      PermissionStatus(state = state, onAllow = onAllow, successColor = extended.success)
    }
  }
}

@Composable
private fun PermissionStatus(
  state: LooksPermissionState,
  onAllow: () -> Unit,
  successColor: Color,
) {
  when (state) {
    LooksPermissionState.Granted -> Text(
      text = "Granted",
      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
      color = successColor,
    )
    LooksPermissionState.Required -> TextButton(onClick = onAllow) {
      Text(
        text = "Allow",
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
      )
    }
  }
}
