package be.marche.travaux.ui.intervention

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import be.marche.travaux.R
import be.marche.travaux.core.formatDate
import be.marche.travaux.data.remote.dto.Intervention
import be.marche.travaux.data.remote.dto.PriorityRef

/** From this level, the priority is shown in amber, as something that needs attention. */
private const val HIGH_PRIORITY = 3

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InterventionCard(intervention: Intervention, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        onClick = onOpen,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                stringResource(R.string.intervention_number, intervention.id),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                intervention.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            intervention.building?.let { Detail(Icons.Outlined.Apartment, it.name) }
            Detail(
                Icons.Outlined.Event,
                stringResource(R.string.intervention_introduced_short, intervention.introducedOn.formatDate()),
            )
            InterventionTags(intervention, Modifier.padding(top = 4.dp))
        }
    }
}

/** Priority, status, and what is unusual: not validated yet, archived, assigned to a private company. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InterventionTags(intervention: Intervention, modifier: Modifier = Modifier) {
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        intervention.priority?.let { PriorityTag(it) }
        intervention.status?.let { Tag(it.name) }
        if (!intervention.isPublished) Tag(intervention.workflowStateLabel)
        if (intervention.isArchived) Tag(stringResource(R.string.intervention_archived))
        if (intervention.isAssignedToPrivate) Tag(stringResource(R.string.intervention_private))
    }
}

@Composable
private fun PriorityTag(priority: PriorityRef) {
    if (priority.level >= HIGH_PRIORITY) {
        Tag(
            priority.name,
            container = MaterialTheme.colorScheme.tertiaryContainer,
            content = MaterialTheme.colorScheme.onTertiaryContainer,
        )
    } else {
        Tag(priority.name)
    }
}

@Composable
private fun Tag(
    text: String,
    container: Color = MaterialTheme.colorScheme.secondaryContainer,
    content: Color = MaterialTheme.colorScheme.onSecondaryContainer,
) {
    Surface(color = container, contentColor = content, shape = MaterialTheme.shapes.small) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun Detail(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, contentDescription = null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
