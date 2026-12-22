package be.marche.travaux.ui.intervention

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import be.marche.travaux.R
import be.marche.travaux.core.ApiFailure
import be.marche.travaux.core.formatDateTime
import be.marche.travaux.core.formatFileSize
import be.marche.travaux.data.remote.dto.FollowUp
import be.marche.travaux.data.remote.dto.InterventionDocument
import be.marche.travaux.data.repository.FollowUpRepository
import be.marche.travaux.ui.common.Notice
import be.marche.travaux.ui.common.readableWidth
import be.marche.travaux.ui.common.text

/** A list centred on wide screens, like the details. */
@Composable
private fun TabList(content: LazyListScope.() -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.readableWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

/** Loading, failure and empty states shared by both tabs. */
private fun <T> LazyListScope.listStates(
    items: List<T>?,
    failure: ApiFailure?,
    empty: String,
    onRetry: () -> Unit,
    retry: String,
) {
    if (failure != null) item { Notice(failure.text(), action = retry, onAction = onRetry) }
    when {
        items == null && failure == null -> item {
            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }

        items?.isEmpty() == true -> item {
            Text(
                empty,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
    }
}

@Composable
fun FollowUpsTab(
    state: FollowUpsUiState,
    canAdd: Boolean,
    onRetry: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (FollowUp) -> Unit,
    onDelete: (FollowUp) -> Unit,
    onDismissActionFailure: () -> Unit,
) {
    val retry = stringResource(R.string.action_retry)
    val empty = stringResource(R.string.follow_up_none)
    TabList {
        state.actionFailure?.let { failure ->
            item { Notice(failure.text(), action = stringResource(R.string.action_ok), onAction = onDismissActionFailure) }
        }
        if (canAdd) {
            item {
                OutlinedButton(onClick = onAdd) {
                    Icon(Icons.Outlined.Add, contentDescription = null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.follow_up_add))
                }
            }
        }
        listStates(state.followUps, state.failure, empty, onRetry, retry)
        items(state.followUps.orEmpty(), key = { it.id }) { followUp ->
            FollowUpCard(
                followUp,
                isDeleting = state.deletingId == followUp.id,
                onEdit = { onEdit(followUp) },
                onDelete = { onDelete(followUp) },
            )
        }
    }
}

@Composable
private fun FollowUpCard(followUp: FollowUp, isDeleting: Boolean, onEdit: () -> Unit, onDelete: () -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, top = 12.dp, end = 4.dp, bottom = 4.dp)) {
            Text(followUp.content, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(end = 12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    followUpByline(followUp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 12.dp),
                )
                if (isDeleting) {
                    CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.dp)
                } else {
                    if (followUp.canUpdate) {
                        IconButton(onClick = onEdit) { Icon(Icons.Outlined.Edit, stringResource(R.string.follow_up_edit)) }
                    }
                    if (followUp.canDelete) {
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Outlined.Delete, stringResource(R.string.follow_up_delete))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun followUpByline(followUp: FollowUp): String {
    val parts = listOfNotNull(followUp.author?.name, followUp.createdAt?.formatDateTime())
    val edited = followUp.updatedAt != null && followUp.createdAt != null && followUp.updatedAt != followUp.createdAt
    return parts.joinToString(" · ") + if (edited) " · " + stringResource(R.string.follow_up_edited) else ""
}

@Composable
fun FollowUpEditorDialog(
    editor: FollowUpEditor,
    onContentChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val canDictate = remember { canDictate(context.packageManager) }
    val noDictation = stringResource(R.string.follow_up_dictate_unavailable)
    val prompt = stringResource(R.string.follow_up_dictate_prompt)
    // The latest text, for the result that comes back after the system's voice screen.
    val currentContent = androidx.compose.runtime.rememberUpdatedState(editor.content)
    val dictate = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (result.resultCode == Activity.RESULT_OK && !spoken.isNullOrBlank()) {
            onContentChange(appendDictation(currentContent.value, spoken))
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (editor.followUpId == null) R.string.follow_up_new_title else R.string.follow_up_edit_title))
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = editor.content,
                    onValueChange = onContentChange,
                    label = { Text(stringResource(R.string.follow_up_content)) },
                    isError = editor.contentError,
                    supportingText = {
                        Text(
                            if (editor.contentError) {
                                stringResource(R.string.follow_up_content_error, FollowUpRepository.MAX_LENGTH)
                            } else {
                                "${editor.content.length} / ${FollowUpRepository.MAX_LENGTH}"
                            },
                        )
                    },
                    trailingIcon = if (canDictate) {
                        {
                            IconButton(
                                onClick = {
                                    try {
                                        dictate.launch(dictationIntent(prompt))
                                    } catch (_: ActivityNotFoundException) {
                                        Toast.makeText(context, noDictation, Toast.LENGTH_SHORT).show()
                                    }
                                },
                                enabled = !editor.isSaving,
                            ) { Icon(Icons.Outlined.Mic, stringResource(R.string.follow_up_dictate)) }
                        }
                    } else {
                        null
                    },
                    minLines = 4,
                    maxLines = 10,
                    enabled = !editor.isSaving,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (editor.followUpId == null) {
                    Text(
                        stringResource(R.string.follow_up_email_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                editor.failure?.let { Notice(it.text()) }
                if (editor.isSaving) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(onClick = onSave, enabled = !editor.isSaving) { Text(stringResource(R.string.follow_up_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !editor.isSaving) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

/** The system's voice screen, in French: the app needs no microphone permission. */
private fun dictationIntent(prompt: String): Intent =
    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-BE")
        .putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)

/** Visible thanks to the `<queries>` of the manifest. */
private fun canDictate(packages: PackageManager): Boolean =
    packages.queryIntentActivities(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH), 0).isNotEmpty()

/** What was said goes after the text already typed, as a new sentence. */
internal fun appendDictation(content: String, spoken: String): String {
    val said = spoken.trim().replaceFirstChar { it.titlecase(java.util.Locale.FRENCH) }
    val before = content.trimEnd()
    return if (before.isEmpty()) said else "$before $said"
}

@Composable
fun DocumentsTab(
    state: DocumentsUiState,
    canAdd: Boolean,
    onRetry: () -> Unit,
    onTakePhoto: () -> Unit,
    onPickFile: () -> Unit,
    onOpen: (InterventionDocument) -> Unit,
    onDelete: (InterventionDocument) -> Unit,
) {
    val retry = stringResource(R.string.action_retry)
    val empty = stringResource(R.string.document_none)
    TabList {
        if (canAdd) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onTakePhoto, enabled = !state.isUploading) {
                            Icon(Icons.Outlined.PhotoCamera, contentDescription = null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.document_take_photo))
                        }
                        OutlinedButton(onClick = onPickFile, enabled = !state.isUploading) {
                            Icon(Icons.Outlined.AttachFile, contentDescription = null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.document_pick_file))
                        }
                    }
                    if (state.isUploading) {
                        Text(stringResource(R.string.document_uploading), style = MaterialTheme.typography.bodyMedium)
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    } else {
                        Text(
                            stringResource(R.string.document_accepted),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        listStates(state.documents, state.failure, empty, onRetry, retry)
        items(state.documents.orEmpty(), key = { it.id }) { document ->
            DocumentRow(
                document,
                isOpening = state.openingId == document.id,
                isDeleting = state.deletingId == document.id,
                onOpen = { onOpen(document) },
                onDelete = { onDelete(document) },
            )
        }
    }
}

@Composable
private fun DocumentRow(
    document: InterventionDocument,
    isOpening: Boolean,
    isDeleting: Boolean,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val icon = when {
        document.isImage -> Icons.Outlined.Image
        document.isPdf -> Icons.Outlined.PictureAsPdf
        else -> Icons.Outlined.Description
    }
    val details = listOfNotNull(
        formatFileSize(document.size),
        document.uploader?.name,
        document.createdAt?.formatDateTime(),
    ).joinToString(" · ")
    OutlinedCard(Modifier.fillMaxWidth()) {
        ListItem(
            leadingContent = { Icon(icon, contentDescription = null) },
            headlineContent = { Text(document.originalName, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            supportingContent = { Text(details) },
            trailingContent = when {
                isOpening || isDeleting -> {
                    { CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp) }
                }

                document.canDelete -> {
                    {
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Outlined.Delete, stringResource(R.string.document_delete))
                        }
                    }
                }

                else -> null
            },
            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.clickable(
                enabled = !isOpening && !isDeleting,
                onClickLabel = stringResource(R.string.document_open),
                onClick = onOpen,
            ),
        )
    }
}

@Composable
fun DocumentMessage.text(): String = when (this) {
    DocumentMessage.Uploaded -> stringResource(R.string.document_uploaded)
    DocumentMessage.Deleted -> stringResource(R.string.document_deleted)
    DocumentMessage.TooLarge -> stringResource(R.string.document_too_large)
    DocumentMessage.WrongType -> stringResource(R.string.document_wrong_type)
    DocumentMessage.Unreadable -> stringResource(R.string.document_unreadable)
    DocumentMessage.Refused -> stringResource(R.string.document_refused)
    is DocumentMessage.Failure -> error.text()
}
