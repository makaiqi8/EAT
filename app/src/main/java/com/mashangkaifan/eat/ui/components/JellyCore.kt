package com.mashangkaifan.eat.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.mashangkaifan.eat.ui.theme.*

@Composable
fun JellyBackground(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(Cream)) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(brush = Brush.radialGradient(listOf(CoralLight.copy(alpha = .55f), Color.Transparent)), center = Offset(size.width * .05f, size.height * .08f), radius = size.width * .65f)
            drawCircle(brush = Brush.radialGradient(listOf(SkyLight.copy(alpha = .55f), Color.Transparent)), center = Offset(size.width * .95f, size.height * .38f), radius = size.width * .6f)
            drawCircle(brush = Brush.radialGradient(listOf(MintLight.copy(alpha = .4f), Color.Transparent)), center = Offset(size.width * .2f, size.height * .88f), radius = size.width * .55f)
        }
        content()
    }
}

@Composable
fun JellyTile(
    modifier: Modifier = Modifier,
    colors: List<Color> = listOf(Color.White.copy(alpha = .96f), Color.White.copy(alpha = .86f)),
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(28.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .97f else 1f, spring(dampingRatio = .55f), label = "tilePress")
    val clickModifier = if (onClick == null) Modifier else Modifier.clickable(interactionSource = interactionSource, indication = LocalIndication.current, role = Role.Button, onClick = onClick)
    Box(
        modifier = modifier.graphicsLayer { scaleX = scale; scaleY = scale }
            .shadow(16.dp, shape, ambientColor = Color(0x14705C50), spotColor = Color(0x1F705C50))
            .background(Brush.linearGradient(colors), shape)
            .border(1.dp, Color.White.copy(alpha = .8f), shape).then(clickModifier),
        content = content,
    )
}

@Composable
fun JellyImage(model: Any, contentDescription: String?, modifier: Modifier = Modifier, crop: Boolean = false) {
    AsyncImage(model = model, contentDescription = contentDescription, modifier = modifier, contentScale = if (crop) ContentScale.Crop else ContentScale.Fit)
}

@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    Surface(onClick = onClick, enabled = enabled, shape = CircleShape, color = if (enabled) color else color.copy(alpha = .38f), contentColor = contentColor, shadowElevation = if (enabled) 6.dp else 0.dp, modifier = modifier.heightIn(min = 48.dp).testTag("button-$text")) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, null, Modifier.size(19.dp))
                Spacer(Modifier.width(7.dp))
            }
            Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }
}
