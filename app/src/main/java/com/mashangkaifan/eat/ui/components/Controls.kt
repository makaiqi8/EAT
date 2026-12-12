package com.mashangkaifan.eat.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mashangkaifan.eat.ui.theme.*

@Composable
fun TopBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("back")) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回") }
        } else Spacer(Modifier.width(12.dp))
        Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, textAlign = if (onBack == null) TextAlign.Start else TextAlign.Center)
        Row(verticalAlignment = Alignment.CenterVertically, content = actions)
        if (onBack != null) Spacer(Modifier.width(12.dp))
    }
}

@Composable
fun SectionHeader(title: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        if (action != null && onAction != null) TextButton(onClick = onAction) { Text(action) }
    }
}

@Composable
fun QuantityStepper(recipeId: String, quantity: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (quantity > 0) {
            IconButton(onClick = { onChange(-1) }, modifier = Modifier.testTag("remove-$recipeId")) { Icon(Icons.Rounded.Remove, "减少一份") }
            Text("$quantity", Modifier.testTag("quantity-$recipeId"), style = MaterialTheme.typography.titleMedium)
        }
        IconButton(onClick = { onChange(1) }, modifier = Modifier.size(48.dp).background(MaterialTheme.colorScheme.primary, CircleShape).testTag("add-$recipeId")) {
            Icon(Icons.Rounded.Add, "增加一份", tint = androidx.compose.ui.graphics.Color.White)
        }
    }
}

@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier, actionText: String? = null, onAction: (() -> Unit)? = null) {
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(82.dp).background(GrapeLight, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.RiceBowl, null, Modifier.size(42.dp), tint = Grape)
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MutedInk, textAlign = TextAlign.Center)
        if (actionText != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            PillButton(actionText, onAction)
        }
    }
}

@Composable
fun ErrorState(message: String, onRetry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Rounded.ErrorOutline, null, Modifier.size(48.dp), tint = ErrorRed)
        Spacer(Modifier.height(12.dp))
        Text(message, color = MutedInk, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        PillButton("重新加载", onRetry, icon = Icons.Rounded.Refresh)
    }
}


@Composable
fun InfoChip(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector? = null) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .75f)) {
        Row(Modifier.padding(horizontal = 11.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, null, Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
            }
            Text(text, style = MaterialTheme.typography.labelMedium)
        }
    }
}
