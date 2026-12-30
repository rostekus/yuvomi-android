package dev.rostekus.yuvomi.ui.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import dev.rostekus.yuvomi.data.net.CustomHeader

@Composable
fun CustomHeadersEditor(
    headers: List<CustomHeader>,
    onHeadersChange: (List<CustomHeader>) -> Unit,
    initiallyExpanded: Boolean = false
) {
    var expanded by remember { mutableStateOf(initiallyExpanded || headers.isNotEmpty()) }
    val revealedIndices = remember { mutableStateMapOf<Int, Boolean>() }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TextButton(onClick = { expanded = !expanded }) {
                Text("Custom headers (${headers.size})")
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
            if (expanded) {
                TextButton(
                    onClick = {
                        val existingNames = headers.map { it.name.trim().lowercase() }.toSet()
                        val toAdd = buildList {
                            if ("cf-access-client-id" !in existingNames) {
                                add(CustomHeader("CF-Access-Client-Id", ""))
                            }
                            if ("cf-access-client-secret" !in existingNames) {
                                add(CustomHeader("CF-Access-Client-Secret", ""))
                            }
                        }
                        if (toAdd.isNotEmpty()) {
                            onHeadersChange(headers + toAdd)
                        }
                    }
                ) {
                    Text("+ Cloudflare Access")
                }
            }
        }

        if (expanded) {
            Text(
                text = "Sent only to your configured server origin. Values are masked and encrypted at rest.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                headers.forEachIndexed { index, header ->
                    val isRevealed = revealedIndices[index] == true
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = header.name,
                            onValueChange = { newName ->
                                onHeadersChange(headers.toMutableList().apply {
                                    this[index] = header.copy(name = newName)
                                })
                            },
                            label = { Text("Name") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = header.value,
                            onValueChange = { newVal ->
                                onHeadersChange(headers.toMutableList().apply {
                                    this[index] = header.copy(value = newVal)
                                })
                            },
                            label = { Text("Value") },
                            singleLine = true,
                            visualTransformation = if (isRevealed) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                IconButton(onClick = { revealedIndices[index] = !isRevealed }) {
                                    Icon(
                                        imageVector = if (isRevealed) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (isRevealed) "Hide value" else "Show value"
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                revealedIndices.clear()
                                onHeadersChange(headers.toMutableList().apply { removeAt(index) })
                            }
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove header")
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = { onHeadersChange(headers + CustomHeader("", "")) },
                modifier = Modifier.padding(top = 8.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Text("Add header", modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}
