package be.marche.travaux.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import be.marche.travaux.R
import be.marche.travaux.core.formatDuration
import be.marche.travaux.data.remote.dto.NamedRef
import be.marche.travaux.data.remote.dto.Period
import be.marche.travaux.data.remote.dto.Permissions
import be.marche.travaux.data.remote.dto.PlanningEntry
import be.marche.travaux.ui.theme.AppTravauxTheme
import be.marche.travaux.ui.theme.LocalDoneColors
import java.time.LocalDate

@Composable
fun TaskCard(
    entry: PlanningEntry,
    today: LocalDate,
    onOpen: () -> Unit,
    onFeedback: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        onClick = onOpen,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier
                .height(IntrinsicSize.Min)
                .padding(16.dp),
        ) {
            DayBar(entry.period)
            Column(
                Modifier
                    .weight(1f)
                    .padding(start = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    entry.periodLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    entry.description,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                if (entry.locations.isNotEmpty()) Detail(Icons.Outlined.Place, entry.locations.joinToString(", "))
                if (entry.employees.isNotEmpty()) {
                    Detail(Icons.Outlined.Group, entry.employees.joinToString(", ") { it.name })
                }
                if (entry.hasFeedback || entry.can.giveFeedback) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        entry.durationMinutes?.let { DoneBadge(it) }
                        Spacer(Modifier.weight(1f))
                        if (entry.can.giveFeedback) {
                            FeedbackButton(prominent = entry.awaitsFeedback(today), onClick = onFeedback)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeedbackButton(prominent: Boolean, onClick: () -> Unit) {
    val modifier = Modifier.heightIn(min = 48.dp)
    val label = stringResource(R.string.task_feedback)
    if (prominent) {
        Button(
            onClick = onClick,
            modifier = modifier,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            ),
        ) { Text(label) }
    } else {
        OutlinedButton(onClick = onClick, modifier = modifier) { Text(label) }
    }
}

/** The day from top to bottom: the filled part is when the task takes place. */
@Composable
fun DayBar(period: Period, modifier: Modifier = Modifier) {
    val filled = MaterialTheme.colorScheme.primary
    val empty = MaterialTheme.colorScheme.outlineVariant
    Column(
        modifier
            .width(8.dp)
            .fillMaxHeight(),
        verticalArrangement = Arrangement.spacedBy(if (period == Period.FULL_DAY) 0.dp else 3.dp),
    ) {
        val top = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)
        val bottom = RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp)
        Spacer(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(if (period == Period.AFTERNOON) empty else filled, top),
        )
        Spacer(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(if (period == Period.MORNING) empty else filled, bottom),
        )
    }
}

@Composable
fun DoneBadge(minutes: Int, modifier: Modifier = Modifier) {
    val colors = LocalDoneColors.current
    Surface(color = colors.container, contentColor = colors.onContainer, shape = MaterialTheme.shapes.small, modifier = modifier) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Filled.Check, contentDescription = null, Modifier.size(18.dp))
            Text(
                stringResource(R.string.task_done_in, formatDuration(minutes)),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun Detail(icon: ImageVector, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val color = MaterialTheme.colorScheme.onSurfaceVariant
        Icon(icon, contentDescription = null, Modifier.size(20.dp), tint = color)
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = color,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Preview
@Composable
private fun TaskCardPreview() {
    AppTravauxTheme {
        TaskCard(
            entry = PlanningEntry(
                id = 1,
                date = LocalDate.of(2026, 4, 15),
                period = Period.MORNING,
                periodLabel = "Matin",
                description = "Taille des haies",
                locations = listOf("Rue du Parc 12", "Dépôt"),
                team = NamedRef(1, "Voirie"),
                category = null,
                employees = listOf(NamedRef(1, "Dupont Alain")),
                isEligible = true,
                durationMinutes = null,
                hasFeedback = false,
                feedbackBy = null,
                can = Permissions(update = false, delete = false, giveFeedback = true),
            ),
            today = LocalDate.of(2026, 4, 15),
            onOpen = {},
            onFeedback = {},
        )
    }
}
