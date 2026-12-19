package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.PromptTemplateEntity
import com.example.ui.theme.CoralCritical
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.IndigoContainer
import com.example.ui.theme.IndigoOnContainer
import com.example.ui.theme.MintContainer
import com.example.ui.theme.MintPrimary
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceHigh
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack

@Composable
fun PromptTemplateDrawerSheet(
    templates: List<PromptTemplateEntity>,
    activeSystemPrompt: String,
    onInsertTemplate: (PromptTemplateEntity) -> Unit,
    onSaveTemplate: (id: Long?, title: String, badge: String, prompt: String, applyNow: Boolean) -> Unit,
    onDeleteTemplate: (PromptTemplateEntity) -> Unit,
    onCloseDrawer: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var editingTemplate by remember { mutableStateOf<PromptTemplateEntity?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<PromptTemplateEntity?>(null) }

    val filtered = remember(templates, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) templates
        else templates.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.badge.contains(q, ignoreCase = true) ||
                it.prompt.contains(q, ignoreCase = true)
        }
    }

    ModalDrawerSheet(
        drawerContainerColor = SlateSurface,
        drawerContentColor = TextPrimary,
        modifier = Modifier.width(326.dp).fillMaxHeight()
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .background(IndigoContainer, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Bookmarks,
                            contentDescription = null,
                            tint = IndigoOnContainer,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Prompt Library",
                            style = MaterialTheme.typography.titleLarge.copy(color = TextPrimary)
                        )
                        Text(
                            text = "System templates · Saved locally",
                            style = MaterialTheme.typography.labelSmall.copy(color = TextMuted)
                        )
                    }
                }
                IconButton(
                    onClick = onCloseDrawer,
                    modifier = Modifier.testTag("close_template_drawer_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close prompt library",
                        tint = TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // New Template Button
            Button(
                onClick = { showCreateDialog = true },
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("new_template_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MintPrimary,
                    contentColor = VoidBlack
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("New Prompt Template", fontWeight = FontWeight.SemiBold)
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Search / filter field
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        "Filter templates…",
                        style = MaterialTheme.typography.bodySmall.copy(color = TextMuted)
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("template_search_field"),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = VoidBlack,
                    unfocusedContainerColor = VoidBlack,
                    focusedBorderColor = MintPrimary,
                    unfocusedBorderColor = HairlineBorder,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    cursorColor = MintPrimary
                ),
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary)
            )

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = HairlineBorder)
            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "TEMPLATES (${filtered.size})",
                style = MaterialTheme.typography.labelSmall.copy(color = TextMuted)
            )
            Spacer(modifier = Modifier.height(8.dp))

            if (filtered.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Bookmarks,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = if (searchQuery.isBlank()) "No templates saved yet" else "No matching templates",
                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.id }) { template ->
                        val isActive = template.prompt.trim() == activeSystemPrompt.trim()
                        TemplateCard(
                            template = template,
                            isActive = isActive,
                            onInsert = { onInsertTemplate(template) },
                            onEdit = { editingTemplate = template },
                            onDelete = { pendingDelete = template }
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        TemplateEditorDialog(
            initial = null,
            onDismiss = { showCreateDialog = false },
            onSave = { title, badge, prompt, applyNow ->
                onSaveTemplate(null, title, badge, prompt, applyNow)
                showCreateDialog = false
            }
        )
    }

    editingTemplate?.let { target ->
        TemplateEditorDialog(
            initial = target,
            onDismiss = { editingTemplate = null },
            onSave = { title, badge, prompt, applyNow ->
                onSaveTemplate(target.id, title, badge, prompt, applyNow)
                editingTemplate = null
            }
        )
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = SlateSurface,
            title = { Text("Delete Template?", color = TextPrimary) },
            text = {
                Text(
                    "Remove \"${target.title}\" from your local prompt library?",
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteTemplate(target)
                        pendingDelete = null
                    },
                    modifier = Modifier.testTag("confirm_delete_template_button")
                ) {
                    Text("Delete", color = CoralCritical, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun TemplateCard(
    template: PromptTemplateEntity,
    isActive: Boolean,
    onInsert: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onInsert() }
            .testTag("template_card_${template.id}"),
        shape = RoundedCornerShape(14.dp),
        color = if (isActive) MintContainer.copy(alpha = 0.45f) else SlateSurfaceHigh,
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) MintPrimary.copy(alpha = 0.7f) else HairlineBorder
        )
    ) {
        Column(
            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 11.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = template.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        color = if (isActive) MintPrimary else TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (isActive) MintContainer else IndigoContainer
                ) {
                    Text(
                        text = template.badge,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (isActive) MintPrimary else IndigoOnContainer,
                            fontWeight = FontWeight.Medium
                        ),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        maxLines = 1
                    )
                }
            }

            Text(
                text = template.prompt,
                style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 6.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    onClick = onInsert,
                    shape = RoundedCornerShape(8.dp),
                    color = if (isActive) MintPrimary else SlateSurface,
                    border = if (isActive) null else BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier.testTag("insert_template_${template.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isActive) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = VoidBlack,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = if (isActive) "Active" else "Insert",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = if (isActive) VoidBlack else MintPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.testTag("edit_template_${template.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Edit template",
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_template_${template.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete template",
                            tint = CoralCritical.copy(alpha = 0.85f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TemplateEditorDialog(
    initial: PromptTemplateEntity?,
    onDismiss: () -> Unit,
    onSave: (title: String, badge: String, prompt: String, applyNow: Boolean) -> Unit
) {
    var title by remember(initial) { mutableStateOf(initial?.title.orEmpty()) }
    var badge by remember(initial) { mutableStateOf(initial?.badge.orEmpty()) }
    var prompt by remember(initial) { mutableStateOf(initial?.prompt.orEmpty()) }
    var applyNow by remember { mutableStateOf(true) }

    val canSave = title.isNotBlank() && prompt.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SlateSurface,
        title = {
            Text(
                text = if (initial == null) "New Prompt Template" else "Edit Template",
                style = MaterialTheme.typography.titleLarge.copy(color = TextPrimary)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(48) },
                    label = { Text("Template Title") },
                    placeholder = { Text("e.g., Code Reviewer") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("template_title_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MintPrimary,
                        unfocusedBorderColor = HairlineBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedLabelColor = MintPrimary,
                        unfocusedLabelColor = TextMuted
                    )
                )
                OutlinedTextField(
                    value = badge,
                    onValueChange = { badge = it.take(14) },
                    label = { Text("Short Tag / Badge") },
                    placeholder = { Text("e.g., Review") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("template_badge_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MintPrimary,
                        unfocusedBorderColor = HairlineBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedLabelColor = MintPrimary,
                        unfocusedLabelColor = TextMuted
                    )
                )
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text("System Prompt") },
                    placeholder = { Text("Define role, tone, constraints, and formatting rules…") },
                    modifier = Modifier.fillMaxWidth().height(140.dp).testTag("template_prompt_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MintPrimary,
                        unfocusedBorderColor = HairlineBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedLabelColor = MintPrimary,
                        unfocusedLabelColor = TextMuted
                    )
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { applyNow = !applyNow },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = applyNow,
                        onCheckedChange = { applyNow = it },
                        colors = CheckboxDefaults.colors(
                            checkedColor = MintPrimary,
                            checkmarkColor = VoidBlack,
                            uncheckedColor = TextMuted
                        )
                    )
                    Text(
                        text = "Apply as active system prompt",
                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title, badge, prompt, applyNow) },
                enabled = canSave,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MintPrimary,
                    contentColor = VoidBlack
                ),
                modifier = Modifier.testTag("save_template_button")
            ) {
                Text("Save", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}
